package com.chatplan.core

import android.content.Context
import android.util.Log
import com.chatplan.ai.Extracted
import com.chatplan.ai.Extractor
import com.chatplan.ai.MalformedAiResponse
import com.chatplan.ai.extracted
import com.chatplan.dao
import com.chatplan.data.CandidateState
import com.chatplan.data.CandidateType
import com.chatplan.data.FILE_SOURCE
import com.chatplan.data.DetectedCandidate
import com.chatplan.data.Schedule
import com.chatplan.data.ScheduleStatus
import java.time.LocalDate
import kotlin.coroutines.cancellation.CancellationException

/** 감지 → AI 분석 → 제안 → 등록 흐름 */
object Pipeline {
    private const val TAG = "ChatPlan"
    private const val KEEP_MILLIS = 30L * 24 * 60 * 60 * 1000
    private const val DAY_MILLIS = 24L * 60 * 60 * 1000

    /** 알림 감지 서비스에서 호출. messages의 마지막이 새 메시지. */
    suspend fun process(ctx: Context, pkg: String, room: String, messages: List<String>, receivedAt: Long) {
        // 재부팅 등으로 같은 알림이 다시 올라와도 중복 제안하지 않는다
        if (ctx.dao.countSame(pkg, room, messages.last(), receivedAt - DAY_MILLIS) > 0) return
        val candidate = DetectedCandidate(
            sourceApp = pkg, sourceRoom = room, originalText = messages.last(),
            receivedAt = receivedAt, state = CandidateState.PENDING,
        )
        analyze(ctx, candidate, messages)
    }

    /** 분석 대기·실패 후보를 다시 분석한다. 앱을 열 때와 감지함의 [다시 분석]에서 호출. */
    suspend fun retryPending(ctx: Context) {
        for (c in ctx.dao.retryable()) {
            if (!analyze(ctx, c, listOf(c.originalText))) return // 아직 오프라인이면 다음 기회에
        }
    }

    /**
     * 후보를 AI로 분석해 결과에 따라 저장·제안·삭제한다.
     * 네트워크·API 오류로 분석하지 못했으면 '분석 대기'로 남기고 false.
     */
    private suspend fun analyze(ctx: Context, c: DetectedCandidate, messages: List<String>): Boolean {
        val (ex, json) = try {
            Extractor.extract(messages, c.receivedAt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: MalformedAiResponse) {
            upsert(ctx, c.copy(state = CandidateState.FAILED))
            return true
        } catch (e: Exception) {
            Log.w(TAG, "AI 분석 실패, 분석 대기로 저장", e)
            upsert(ctx, c)
            return false
        }
        val target = findTarget(ctx, c, ex)
        val skip = !ex.hasSchedule || (ex.status == ScheduleStatus.TENTATIVE && !Prefs.suggestTentative(ctx)) ||
            (ex.type == CandidateType.CANCEL && target == null) // 취소할 일정이 없으면 알릴 것도 없다
        if (skip) {
            // 일정이 없는 메시지는 저장하지 않는다 (개인정보 보호)
            if (c.id != 0L) ctx.dao.delete(c)
            return true
        }
        val saved = upsert(ctx, c.copy(aiResultJson = json, type = ex.type, state = CandidateState.SUGGESTED))
        val conflict = if (ex.type == CandidateType.CANCEL) null else findConflict(ctx, ex.date!!, ex.startTime, ex.endTime, target?.id ?: 0)
        Notifier.suggest(ctx, saved, ex, conflict, target)
        return true
    }

    /** 새 후보면 추가, 있던 후보면 갱신. id가 채워진 후보를 돌려준다. */
    private suspend fun upsert(ctx: Context, c: DetectedCandidate): DetectedCandidate =
        if (c.id == 0L) c.copy(id = ctx.dao.insert(c)) else c.also { ctx.dao.update(it) }

    suspend fun startup(ctx: Context) {
        ctx.dao.deleteCandidatesBefore(System.currentTimeMillis() - KEEP_MILLIS) // 원본 메시지는 30일 보관
        retryPending(ctx)
    }

    /** 일정 저장 + 리마인드 예약 + (설정 시) 기기 캘린더 반영. 후보에서 온 일정이면 후보를 '등록됨'으로 바꾼다. */
    suspend fun saveSchedule(ctx: Context, s: Schedule, candidate: DetectedCandidate?): Long {
        val id = ctx.dao.save(s)
        var saved = s.copy(id = id)
        if (Prefs.syncCalendar(ctx) && DeviceCalendar.hasPermission(ctx)) {
            val eventId = DeviceCalendar.upsert(ctx, saved)
            if (eventId != saved.deviceEventId) {
                saved = saved.copy(deviceEventId = eventId)
                ctx.dao.save(saved)
            }
        }
        Notifier.cancelReminder(ctx, id)
        Notifier.scheduleReminder(ctx, saved)
        candidate?.let { markRegistered(ctx, it) }
        return id
    }

    private suspend fun markRegistered(ctx: Context, c: DetectedCandidate) {
        ctx.dao.update(c.copy(state = CandidateState.REGISTERED))
        Notifier.cancel(ctx, c.id)
    }

    /**
     * 변경·취소 메시지가 가리키는 기존 일정: 같은 채팅방에서 등록한 앞으로의 일정 중 가장 최근 것.
     * 취소는 날짜가 같은 일정을 우선한다.
     */
    suspend fun findTarget(ctx: Context, c: DetectedCandidate, ex: Extracted): Schedule? {
        if (ex.type == CandidateType.NEW || c.sourceApp == FILE_SOURCE) return null
        val list = ctx.dao.fromRoom(c.sourceApp, c.sourceRoom, LocalDate.now().toString())
        return if (ex.type == CandidateType.CANCEL) list.firstOrNull { it.date == ex.date } ?: list.firstOrNull() else list.firstOrNull()
    }

    /** 제안 알림·감지함의 [등록]. 변경 제안이면 기존 일정을 고치고, 취소 제안이면 기존 일정을 지운다. */
    suspend fun register(ctx: Context, c: DetectedCandidate) {
        val ex = c.extracted()?.takeIf { it.hasSchedule } ?: return
        val target = findTarget(ctx, c, ex)
        when {
            target != null && ex.type == CandidateType.CANCEL -> {
                delete(ctx, target)
                markRegistered(ctx, c)
            }
            target != null && ex.type == CandidateType.UPDATE -> saveSchedule(ctx, target.applyChange(ex), c)
            ex.type == CandidateType.CANCEL -> ignore(ctx, c) // 그 사이 대상 일정이 지워졌다
            else -> {
                val s = ex.toSchedule(Prefs.remind(ctx)).copy(sourceApp = c.sourceApp, sourceRoom = c.sourceRoom, candidateId = c.id)
                saveSchedule(ctx, s, c)
            }
        }
    }

    /**
     * 대화 내보내기 파일(.txt)을 분석해 찾은 일정을 감지함에 '제안됨'으로 넣는다. 넣은 개수를 돌려준다.
     * 네트워크·AI 오류는 호출한 쪽으로 던진다.
     */
    suspend fun importChat(ctx: Context, fileName: String, text: String): Int {
        val now = System.currentTimeMillis()
        val today = LocalDate.now().toString()
        var count = 0
        for ((ex, json, quote) in Extractor.extractAll(text, now)) {
            if (ex.date!! < today) continue // 지난 일정은 제안하지 않는다
            if (ex.status == ScheduleStatus.TENTATIVE && !Prefs.suggestTentative(ctx)) continue
            if (ctx.dao.countSame(FILE_SOURCE, fileName, quote, now - DAY_MILLIS) > 0) continue // 같은 파일을 다시 불러온 경우
            ctx.dao.insert(
                DetectedCandidate(
                    sourceApp = FILE_SOURCE, sourceRoom = fileName, originalText = quote, receivedAt = now,
                    aiResultJson = json, type = CandidateType.NEW, state = CandidateState.SUGGESTED,
                ),
            )
            count++
        }
        return count
    }

    suspend fun ignore(ctx: Context, c: DetectedCandidate) {
        ctx.dao.update(c.copy(state = CandidateState.IGNORED))
        Notifier.cancel(ctx, c.id)
    }

    suspend fun delete(ctx: Context, s: Schedule) {
        ctx.dao.delete(s)
        Notifier.cancelReminder(ctx, s.id)
        DeviceCalendar.delete(ctx, s.deviceEventId)
    }

    /** 같은 날 시간이 겹치는 기존 일정. 종일 일정은 충돌로 보지 않는다. */
    suspend fun findConflict(ctx: Context, date: String, start: String?, end: String?, excludeId: Long = 0): Schedule? {
        if (start == null) return null
        return ctx.dao.onDate(date).firstOrNull { other ->
            other.id != excludeId && other.startTime != null && overlaps(start, end, other.startTime, other.endTime)
        }
    }
}

/** 변경 제안을 기존 일정에 반영: 새로 말한 값만 바꾸고 나머지(제목·메모·알림)는 유지 */
fun Schedule.applyChange(ex: Extracted) = copy(
    date = ex.date!!,
    startTime = ex.startTime ?: startTime,
    endTime = if (ex.startTime != null) ex.endTime else endTime,
    location = ex.location ?: location,
    status = ex.status,
)

fun Extracted.toSchedule(remindMinutes: Int) = Schedule(
    title = title,
    date = date!!,
    startTime = startTime,
    endTime = endTime,
    location = location,
    memo = preparation.takeIf { it.isNotEmpty() }?.joinToString(prefix = "준비물: "),
    status = status,
    remindMinutes = remindMinutes,
)
