package com.chatplan.core

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.chatplan.MainActivity
import com.chatplan.R
import com.chatplan.ai.Extracted
import com.chatplan.dao
import com.chatplan.data.CandidateType
import com.chatplan.data.DetectedCandidate
import com.chatplan.data.Schedule
import com.chatplan.data.ScheduleStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** 출처 앱 짧은 이름 (카톡, 디코 …) */
fun appLabel(ctx: Context, pkg: String?): String = when (pkg) {
    null -> "직접"
    com.chatplan.data.FILE_SOURCE -> "파일"
    "com.kakao.talk" -> "카톡"
    "com.discord" -> "디코"
    "jp.naver.line.android" -> "라인"
    "org.telegram.messenger", "org.telegram.messenger.web" -> "텔레"
    "com.samsung.android.messaging", "com.google.android.apps.messaging" -> "문자"
    else -> runCatching { ctx.packageManager.run { getApplicationLabel(getApplicationInfo(pkg, 0)).toString() } }.getOrDefault(pkg)
}

object Notifier {
    private const val CH_SUGGEST = "suggest"
    private const val CH_REMIND = "remind"
    private const val REMIND_NOTIFICATION_BASE = 1_000_000
    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    const val ACTION_REGISTER = "com.chatplan.REGISTER"
    const val ACTION_IGNORE = "com.chatplan.IGNORE"
    const val ACTION_REMIND = "com.chatplan.REMIND"
    const val EXTRA_ID = "id"
    const val EXTRA_OPEN = "open"
    const val EXTRA_EDIT_CANDIDATE = "editCandidate"

    fun createChannels(ctx: Context) {
        NotificationManagerCompat.from(ctx).createNotificationChannelsCompat(
            listOf(
                NotificationChannelCompat.Builder(CH_SUGGEST, NotificationManagerCompat.IMPORTANCE_HIGH).setName("일정 제안").build(),
                NotificationChannelCompat.Builder(CH_REMIND, NotificationManagerCompat.IMPORTANCE_DEFAULT).setName("일정 리마인드").build(),
            ),
        )
    }

    fun canPost(ctx: Context) = NotificationManagerCompat.from(ctx).areNotificationsEnabled()

    /**
     * "📅 [카톡 · 팀플방] 12/12(금) 15:00 도서관 회의" 제안 알림 + [등록][수정][무시].
     * target이 있으면 기존 일정 변경·취소 제안 + [변경/취소][무시].
     */
    @SuppressLint("MissingPermission")
    fun suggest(ctx: Context, c: DetectedCandidate, ex: Extracted, conflict: Schedule?, target: Schedule? = null) {
        if (!canPost(ctx)) return // 권한이 없으면 감지함에만 쌓인다
        val newText = "${prettyDate(ex.date!!)} ${timeText(ex.startTime, ex.endTime)}"
        val (question, confirm) = when {
            target != null && ex.type == CandidateType.CANCEL -> "일정을 취소할까요?" to "일정 취소"
            target != null && ex.type == CandidateType.UPDATE -> "일정을 바꿀까요?" to "변경"
            else -> "등록할까요?" to "등록"
        }
        val body = buildString {
            when {
                target != null && ex.type == CandidateType.CANCEL ->
                    append("'${target.title}' ${prettyDate(target.date)} ${timeText(target.startTime, target.endTime)}")
                target != null && ex.type == CandidateType.UPDATE ->
                    append("'${target.title}' ${prettyDate(target.date)} ${timeText(target.startTime, target.endTime)} → $newText")
                else -> {
                    append("$newText ${ex.title}")
                    ex.location?.let { append(" · $it") }
                }
            }
            if (ex.status == ScheduleStatus.TENTATIVE) append("  ⚠️ 미확정")
            conflict?.let { append("\n⚠️ 기존 일정 '${it.title}'와 겹쳐요") }
        }
        val id = c.id.toInt()
        val builder = NotificationCompat.Builder(ctx, CH_SUGGEST)
            .setSmallIcon(R.drawable.ic_stat_calendar)
            .setContentTitle("📅 [${appLabel(ctx, c.sourceApp)} · ${c.sourceRoom}] $question")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openApp(ctx, id * 4, Intent().putExtra(EXTRA_OPEN, "inbox")))
            .addAction(0, confirm, broadcast(ctx, id * 4 + 1, ACTION_REGISTER, c.id))
        // 변경·취소는 기존 일정을 고치는 것이라 새 일정 폼([수정])은 띄우지 않는다
        if (target == null) builder.addAction(0, "수정", openApp(ctx, id * 4 + 2, Intent().putExtra(EXTRA_EDIT_CANDIDATE, c.id)))
        val notification = builder
            .addAction(0, "무시", broadcast(ctx, id * 4 + 3, ACTION_IGNORE, c.id))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(id, notification)
    }

    fun cancel(ctx: Context, candidateId: Long) = NotificationManagerCompat.from(ctx).cancel(candidateId.toInt())

    // shortcut: 기기를 재부팅하면 예약된 리마인드가 사라짐, BOOT_COMPLETED 수신기로 다시 예약하면 해결
    fun scheduleReminder(ctx: Context, s: Schedule) {
        if (s.remindMinutes < 0) return
        val at = runCatching {
            LocalDate.parse(s.date).atTime(s.startTime?.let(LocalTime::parse) ?: LocalTime.of(9, 0))
                .minusMinutes(s.remindMinutes.toLong())
                .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }.getOrNull() ?: return
        if (at <= System.currentTimeMillis()) return
        ctx.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, remindIntent(ctx, s.id))
    }

    fun cancelReminder(ctx: Context, scheduleId: Long) =
        ctx.getSystemService(AlarmManager::class.java).cancel(remindIntent(ctx, scheduleId))

    @SuppressLint("MissingPermission")
    fun remind(ctx: Context, s: Schedule) {
        if (!canPost(ctx)) return
        val text = listOfNotNull("${prettyDate(s.date)} ${timeText(s.startTime, s.endTime)}", s.location).joinToString(" · ")
        val notification = NotificationCompat.Builder(ctx, CH_REMIND)
            .setSmallIcon(R.drawable.ic_stat_calendar)
            .setContentTitle("⏰ ${s.title}")
            .setContentText(text)
            .setContentIntent(openApp(ctx, REMIND_NOTIFICATION_BASE + s.id.toInt(), Intent()))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(REMIND_NOTIFICATION_BASE + s.id.toInt(), notification)
    }

    private fun openApp(ctx: Context, requestCode: Int, extras: Intent) = PendingIntent.getActivity(
        ctx, requestCode,
        Intent(ctx, MainActivity::class.java).putExtras(extras).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        FLAGS,
    )

    private fun broadcast(ctx: Context, requestCode: Int, action: String, id: Long) = PendingIntent.getBroadcast(
        ctx, requestCode, Intent(ctx, ActionReceiver::class.java).setAction(action).putExtra(EXTRA_ID, id), FLAGS,
    )

    private fun remindIntent(ctx: Context, scheduleId: Long) = broadcast(ctx, scheduleId.toInt(), ACTION_REMIND, scheduleId)
}

/** 알림 버튼([등록]/[무시])과 리마인드 알람을 받는다. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        val id = intent.getLongExtra(Notifier.EXTRA_ID, 0)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    Notifier.ACTION_REGISTER -> ctx.dao.candidate(id)?.let { Pipeline.register(ctx, it) }
                    Notifier.ACTION_IGNORE -> ctx.dao.candidate(id)?.let { Pipeline.ignore(ctx, it) }
                    Notifier.ACTION_REMIND -> ctx.dao.schedule(id)?.let { Notifier.remind(ctx, it) }
                }
            } finally {
                pending.finish()
            }
        }
    }
}
