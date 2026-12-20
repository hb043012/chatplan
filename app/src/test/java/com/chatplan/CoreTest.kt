package com.chatplan

import com.chatplan.ai.Keywords
import com.chatplan.ai.parseExtracted
import com.chatplan.ai.parseSchedules
import com.chatplan.core.applyChange
import com.chatplan.data.Schedule
import com.chatplan.core.overlaps
import com.chatplan.core.prettyDate
import org.json.JSONException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    @Test
    fun keywordFilter() {
        assertTrue(Keywords.mayHaveSchedule("금요일 3시에 도서관에서 회의해요"))
        assertTrue(Keywords.mayHaveSchedule("12/15(월) 14:30 예약되었습니다"))
        assertTrue(Keywords.mayHaveSchedule("다음 주 토요일 7시 정모~"))
        assertFalse(Keywords.mayHaveSchedule("ㅋㅋㅋ 알겠어"))
    }

    @Test
    fun parseAiResponse() {
        val ex = parseExtracted(
            """```json
            {"hasSchedule": true, "title": "도서관 회의", "date": "2026-12-12", "startTime": "9:00", "endTime": null,
             "location": "도서관", "status": "TENTATIVE", "type": "NEW", "preparation": ["발표 자료"]}
            ```""",
        )
        assertTrue(ex.hasSchedule)
        assertEquals("09:00", ex.startTime)
        assertNull(ex.endTime)
        assertEquals("TENTATIVE", ex.status)
        assertEquals(listOf("발표 자료"), ex.preparation)

        assertFalse(parseExtracted("""{"hasSchedule": false}""").hasSchedule)
        // 날짜가 없거나 형식이 틀리면 일정으로 보지 않는다
        assertFalse(parseExtracted("""{"hasSchedule": true, "title": "다음에 보자", "date": null}""").hasSchedule)
        assertThrows(JSONException::class.java) { parseExtracted("일정이 없습니다") }
    }

    @Test
    fun conflict() {
        assertTrue(overlaps("15:00", null, "15:30", "16:30")) // 종료 없음 = 1시간
        assertFalse(overlaps("15:00", "16:00", "16:00", "17:00")) // 끝과 시작이 맞닿으면 겹치지 않음
        assertTrue(overlaps("14:00", "18:00", "15:00", "15:30"))
    }

    @Test
    fun dateLabel() {
        assertEquals("12/12(토)", prettyDate("2026-12-12"))
    }

    @Test
    fun fileSchedules() {
        val list = parseSchedules(
            """{"schedules": [
              {"hasSchedule": true, "title": "스터디", "date": "2026-12-23", "startTime": "19:00", "quote": "수요일 7시 스터디"},
              {"hasSchedule": true, "title": "날짜 없음", "date": null},
              "깨진 항목"
            ]}""",
        )
        assertEquals(1, list.size) // 날짜 없는 항목·형식이 틀린 항목은 건너뛴다
        assertEquals("스터디", list[0].first.title)
        assertEquals("수요일 7시 스터디", list[0].third)
        assertTrue(parseSchedules("""{"schedules": []}""").isEmpty())
    }

    @Test
    fun applyUpdate() {
        val old = Schedule(id = 3, title = "롤", date = "2026-12-21", startTime = "21:00", location = "PC방", memo = "메모")
        val ex = parseExtracted("""{"hasSchedule": true, "title": "롤", "date": "2026-12-21", "startTime": "22:00", "type": "UPDATE"}""")
        val changed = old.applyChange(ex)
        assertEquals("22:00", changed.startTime)
        assertEquals("PC방", changed.location) // 말하지 않은 값은 유지
        assertEquals("메모", changed.memo)
        assertEquals(3L, changed.id)
    }
}
