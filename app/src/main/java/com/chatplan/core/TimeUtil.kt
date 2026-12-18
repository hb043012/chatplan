package com.chatplan.core

import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

fun minutesOf(time: String) = time.substringBefore(':').toInt() * 60 + time.substringAfter(':').toInt()

/** 두 시간대가 겹치는지. 종료 시간이 없거나 시작보다 이르면 1시간짜리로 본다. */
fun overlaps(aStart: String, aEnd: String?, bStart: String, bEnd: String?): Boolean {
    fun range(s: String, e: String?): Pair<Int, Int> {
        val start = minutesOf(s)
        val end = e?.let(::minutesOf)?.takeIf { it > start } ?: (start + 60)
        return start to end
    }
    val (s1, e1) = range(aStart, aEnd)
    val (s2, e2) = range(bStart, bEnd)
    return s1 < e2 && s2 < e1
}

/** 2026-12-12 → 12/12(금) */
fun prettyDate(date: String): String = runCatching {
    val d = LocalDate.parse(date)
    "${d.monthValue}/${d.dayOfMonth}(${d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.KOREAN)})"
}.getOrDefault(date)

fun timeText(start: String?, end: String?) = when {
    start == null -> "종일"
    end == null -> start
    else -> "$start ~ $end"
}

val REMIND_OPTIONS = listOf(-1 to "알림 없음", 0 to "정시", 10 to "10분 전", 30 to "30분 전", 60 to "1시간 전", 1440 to "하루 전")

fun remindLabel(minutes: Int) = REMIND_OPTIONS.firstOrNull { it.first == minutes }?.second ?: "${minutes}분 전"
