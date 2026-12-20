package com.chatplan.core

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.util.Log
import com.chatplan.data.Schedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** 기기 캘린더(구글·삼성 캘린더)에 일정을 함께 저장한다. 설정에서 켜고 캘린더 권한이 있을 때만 동작. */
object DeviceCalendar {
    fun hasPermission(ctx: Context) = listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        .all { ctx.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** 이벤트를 추가하거나 고치고 이벤트 id를 돌려준다. 실패하면 기존 id를 그대로 돌려준다. */
    suspend fun upsert(ctx: Context, s: Schedule): Long? = withContext(Dispatchers.IO) {
        try {
            val cr = ctx.contentResolver
            val values = values(s)
            val existing = s.deviceEventId
            if (existing != null && cr.update(ContentUris.withAppendedId(Events.CONTENT_URI, existing), values, null, null) > 0) {
                return@withContext existing
            }
            val calendarId = calendarId(ctx) ?: createLocalCalendar(ctx) ?: return@withContext existing
            values.put(Events.CALENDAR_ID, calendarId)
            cr.insert(Events.CONTENT_URI, values)?.let { ContentUris.parseId(it) } ?: existing
        } catch (e: SecurityException) {
            Log.w("ChatPlan", "캘린더 권한 없음", e)
            s.deviceEventId
        }
    }

    suspend fun delete(ctx: Context, eventId: Long?) {
        if (eventId == null) return
        withContext(Dispatchers.IO) {
            runCatching { ctx.contentResolver.delete(ContentUris.withAppendedId(Events.CONTENT_URI, eventId), null, null) }
        }
    }

    /** 쓰기 가능한 캘린더 중 기본(primary) 캘린더 */
    private fun calendarId(ctx: Context): Long? = ctx.contentResolver.query(
        Calendars.CONTENT_URI,
        arrayOf(Calendars._ID, Calendars.IS_PRIMARY),
        "${Calendars.VISIBLE} = 1 AND ${Calendars.CALENDAR_ACCESS_LEVEL} >= ${Calendars.CAL_ACCESS_CONTRIBUTOR}",
        null,
        "${Calendars.IS_PRIMARY} DESC",
    )?.use { if (it.moveToFirst()) it.getLong(0) else null }

    /** 기기에 쓸 수 있는 캘린더가 하나도 없으면(캘린더 앱 미설치 등) 기기 안에만 있는 챗플랜 캘린더를 만든다. */
    private fun createLocalCalendar(ctx: Context): Long? {
        val uri = Calendars.CONTENT_URI.buildUpon()
            .appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER, "true")
            .appendQueryParameter(Calendars.ACCOUNT_NAME, LOCAL_ACCOUNT)
            .appendQueryParameter(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            .build()
        val values = ContentValues().apply {
            put(Calendars.ACCOUNT_NAME, LOCAL_ACCOUNT)
            put(Calendars.ACCOUNT_TYPE, CalendarContract.ACCOUNT_TYPE_LOCAL)
            put(Calendars.NAME, LOCAL_ACCOUNT)
            put(Calendars.CALENDAR_DISPLAY_NAME, "챗플랜")
            put(Calendars.CALENDAR_COLOR, 0xFFD4FF3A.toInt())
            put(Calendars.CALENDAR_ACCESS_LEVEL, Calendars.CAL_ACCESS_OWNER)
            put(Calendars.OWNER_ACCOUNT, LOCAL_ACCOUNT)
            put(Calendars.VISIBLE, 1)
            put(Calendars.SYNC_EVENTS, 1)
        }
        return ctx.contentResolver.insert(uri, values)?.let { ContentUris.parseId(it) }
    }

    private const val LOCAL_ACCOUNT = "chatplan"

    private fun values(s: Schedule) = ContentValues().apply {
        val date = LocalDate.parse(s.date)
        put(Events.TITLE, s.title)
        put(Events.EVENT_LOCATION, s.location)
        put(Events.DESCRIPTION, listOfNotNull(s.memo, "챗플랜에서 등록").joinToString("\n"))
        if (s.startTime == null) {
            // 종일 일정은 UTC 자정 기준이어야 한다
            put(Events.ALL_DAY, 1)
            put(Events.EVENT_TIMEZONE, "UTC")
            put(Events.DTSTART, date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
            put(Events.DTEND, date.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        } else {
            val zone = ZoneId.systemDefault()
            val start = date.atTime(LocalTime.parse(s.startTime)).atZone(zone)
            val end = s.endTime?.let { date.atTime(LocalTime.parse(it)).atZone(zone) }?.takeIf { it.isAfter(start) } ?: start.plusHours(1)
            put(Events.ALL_DAY, 0)
            put(Events.EVENT_TIMEZONE, zone.id)
            put(Events.DTSTART, start.toInstant().toEpochMilli())
            put(Events.DTEND, end.toInstant().toEpochMilli())
        }
    }
}
