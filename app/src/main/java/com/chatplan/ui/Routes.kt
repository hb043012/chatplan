package com.chatplan.ui

/** 내비게이션 경로. 화면 이동 문자열은 여기서만 만든다. */
object Routes {
    const val ONBOARDING = "onboarding"
    const val HOME = "home"
    const val CALENDAR = "calendar"
    const val INBOX = "inbox"
    const val SETTINGS = "settings"
    const val SOURCES = "sources"
    const val DETAIL = "detail/{id}"
    const val EDIT = "edit?id={id}&cand={cand}&date={date}"

    fun detail(id: Long) = "detail/$id"

    /** id: 수정할 일정, cand: 감지 후보, date: 캘린더에서 고른 날짜. 모두 없으면 새 일정. */
    fun edit(id: Long? = null, cand: Long? = null, date: String? = null): String {
        val query = listOfNotNull(id?.let { "id=$it" }, cand?.let { "cand=$it" }, date?.let { "date=$it" })
        return if (query.isEmpty()) "edit" else "edit?" + query.joinToString("&")
    }
}
