package com.chatplan

import com.chatplan.ai.Keywords
import com.chatplan.ai.parseExtracted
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
}
