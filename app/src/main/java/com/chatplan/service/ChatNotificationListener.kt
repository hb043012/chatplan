package com.chatplan.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.chatplan.ai.Keywords
import com.chatplan.core.Pipeline
import com.chatplan.dao
import com.chatplan.data.MonitoredSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ChatMessage(val room: String, val text: String)

/**
 * 알림에서 채팅방과 본문을 꺼낸다. 미리보기가 꺼져 본문이 없으면 null.
 * shortcut: 대화형 알림(MessagingStyle)의 공통 필드만 읽음, 형식이 다른 메신저가 생기면 앱별 분기를 추가
 */
fun parseNotification(n: Notification): ChatMessage? {
    if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
    val e = n.extras
    val text = e.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val room = (
        e.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) // 단체방 이름
            ?: e.getCharSequence(Notification.EXTRA_SUB_TEXT) // 카카오톡 단체방, 디스코드 "서버 · #채널"
            ?: e.getCharSequence(Notification.EXTRA_TITLE) // 1:1 대화는 보낸 사람
        )?.toString()?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return ChatMessage(room, text)
}

class ChatNotificationListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sourceLock = Mutex()
    private val recent = HashMap<String, ArrayDeque<String>>() // 채팅방별 최근 메시지 5개 (AI 문맥용)
    private val seen = LinkedHashSet<String>() // 같은 알림 중복 수신 제거

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val msg = parseNotification(sbn.notification) ?: return
        if (!seen.add("${sbn.key}|${msg.text}")) return
        if (seen.size > 300) seen.remove(seen.first())
        scope.launch { handle(sbn.packageName, msg, sbn.postTime) }
    }

    private suspend fun handle(pkg: String, msg: ChatMessage, postedAt: Long) {
        val dao = applicationContext.dao
        val allowed = sourceLock.withLock {
            val sources = dao.sourcesOf(pkg)
            val app = sources.firstOrNull { it.roomName == null }
            if (app == null || !app.enabled) return@withLock false
            val rooms = sources.filter { it.roomName != null }
            // 처음 본 채팅방은 목록에 꺼진 상태로 추가해, 사용자가 감지 대상 설정에서 고를 수 있게 한다
            if (rooms.none { it.roomName == msg.room }) {
                dao.insert(MonitoredSource(packageName = pkg, appName = app.appName, roomName = msg.room, enabled = false))
            }
            // 고른 채팅방이 하나도 없으면 앱 전체를 감지한다
            val picked = rooms.filter { it.enabled }
            picked.isEmpty() || picked.any { it.roomName == msg.room }
        }
        if (!allowed) return

        val context = synchronized(recent) {
            recent.getOrPut("$pkg|${msg.room}") { ArrayDeque() }.apply {
                addLast(msg.text)
                while (size > 5) removeFirst()
            }.toList()
        }
        if (!Keywords.mayHaveSchedule(msg.text)) return
        Pipeline.process(applicationContext, pkg, msg.room, context, postedAt)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
