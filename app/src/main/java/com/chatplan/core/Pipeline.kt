package com.chatplan.core

import android.content.Context
import android.util.Log
import com.chatplan.ai.Extracted
import com.chatplan.ai.Extractor
import com.chatplan.ai.MalformedAiResponse
import com.chatplan.ai.extracted
import com.chatplan.dao
import com.chatplan.data.CandidateState
import com.chatplan.data.DetectedCandidate
import com.chatplan.data.Schedule
import com.chatplan.data.ScheduleStatus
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
        val skip = !ex.hasSchedule || (ex.status == ScheduleStatus.TENTATIVE && !Prefs.suggestTentative(ctx))
        if (skip) {
            // 일정이 없는 메시지는 저장하지 않는다 (개인정보 보호)
            if (c.id != 0L) ctx.dao.delete(c)
            return true
        }
        val saved = upsert(ctx, c.copy(aiResultJson = json, type = ex.type, state = CandidateState.SUGGESTED))
        Notifier.suggest(ctx, saved, ex, findConflict(ctx, ex.date!!, ex.startTime, ex.endTime))
        return true
    }

    /** 새 후보면 추가, 있던 후보면 갱신. id가 채워진 후보를 돌려준다. */
    private suspend fun upsert(ctx: Context, c: DetectedCandidate): DetectedCandidate =
        if (c.id == 0L) c.copy(id = ctx.dao.insert(c)) else c.also { ctx.dao.update(it) }

    suspend fun startup(ctx: Context) {
        ctx.dao.deleteCandidatesBefore(System.currentTimeMillis() - KEEP_MILLIS) // 원본 메시지는 30일 보관
        retryPending(ctx)
    }

    /** 일정 저장 + 리마인드 예약. 후보에서 온 일정이면 후보를 '등록됨'으로 바꾼다. */
    suspend fun saveSchedule(ctx: Context, s: Schedule, candidate: DetectedCandidate?): Long {
        val id = ctx.dao.save(s)
        Notifier.cancelReminder(ctx, id)
        Notifier.scheduleReminder(ctx, s.copy(id = id))
        candidate?.let {
            ctx.dao.update(it.copy(state = CandidateState.REGISTERED))
            Notifier.cancel(ctx, it.id)
        }
        return id
    }

    /** 제안 알림·감지함의 [등록] */
    suspend fun register(ctx: Context, c: DetectedCandidate) {
        val ex = c.extracted()?.takeIf { it.hasSchedule } ?: return
        val s = ex.toSchedule(Prefs.remind(ctx)).copy(sourceApp = c.sourceApp, sourceRoom = c.sourceRoom, candidateId = c.id)
        saveSchedule(ctx, s, c)
    }

    suspend fun ignore(ctx: Context, c: DetectedCandidate) {
        ctx.dao.update(c.copy(state = CandidateState.IGNORED))
        Notifier.cancel(ctx, c.id)
    }

    suspend fun delete(ctx: Context, s: Schedule) {
        ctx.dao.delete(s)
        Notifier.cancelReminder(ctx, s.id)
    }

    /** 같은 날 시간이 겹치는 기존 일정. 종일 일정은 충돌로 보지 않는다. */
    suspend fun findConflict(ctx: Context, date: String, start: String?, end: String?, excludeId: Long = 0): Schedule? {
        if (start == null) return null
        return ctx.dao.onDate(date).firstOrNull { other ->
            other.id != excludeId && other.startTime != null && overlaps(start, end, other.startTime, other.endTime)
        }
    }
}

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
