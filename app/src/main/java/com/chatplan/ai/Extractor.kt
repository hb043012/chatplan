package com.chatplan.ai

import com.chatplan.data.DetectedCandidate
import com.chatplan.data.ScheduleStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.generationConfig
import org.json.JSONException
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** AI가 메시지에서 뽑은 일정 정보 */
data class Extracted(
    val hasSchedule: Boolean,
    val title: String = "",
    val date: String? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val location: String? = null,
    val status: String = ScheduleStatus.CONFIRMED,
    val type: String = "NEW",
    val preparation: List<String> = emptyList(),
)

class MalformedAiResponse : Exception("AI 응답 형식이 올바르지 않음")

/** AI 호출 전 1차 필터: 날짜·시간·약속 관련 단어가 없으면 AI를 부르지 않는다. */
object Keywords {
    private val pattern = Regex(
        "오늘|내일|모레|글피|다음\\s?주|이번\\s?주|주말|[월화수목금토일]요일|\\d{1,2}\\s?시|\\d{1,2}\\s?[/.]\\s?\\d{1,2}|" +
            "\\d{1,2}월|\\d{1,2}일|오전|오후|저녁|점심|아침|회의|약속|미팅|예약|모임|정모|마감|일정|만나",
    )

    fun mayHaveSchedule(text: String) = pattern.containsMatchIn(text)
}

/** AI 응답에서 JSON을 꺼내 검증한다. JSON이 아니면 JSONException. */
fun parseExtracted(raw: String): Extracted {
    val start = raw.indexOf('{')
    val end = raw.lastIndexOf('}')
    if (start < 0 || end < start) throw JSONException("JSON이 없음")
    val o = JSONObject(raw.substring(start, end + 1))
    if (!o.optBoolean("hasSchedule")) return Extracted(hasSchedule = false)
    // 날짜를 못 정한 메시지("다음에 보자")는 일정으로 보지 않는다
    val date = o.str("date")?.takeIf { runCatching { LocalDate.parse(it) }.isSuccess } ?: return Extracted(hasSchedule = false)
    return Extracted(
        hasSchedule = true,
        title = o.str("title") ?: "새 일정",
        date = date,
        startTime = o.time("startTime"),
        endTime = o.time("endTime"),
        location = o.str("location"),
        status = if (o.str("status") == ScheduleStatus.TENTATIVE) ScheduleStatus.TENTATIVE else ScheduleStatus.CONFIRMED,
        type = o.str("type")?.takeIf { it in setOf("NEW", "UPDATE", "CANCEL") } ?: "NEW",
        preparation = o.optJSONArray("preparation")?.let { a -> List(a.length()) { a.optString(it) }.filter { it.isNotBlank() } }
            ?: emptyList(),
    )
}

/** 감지 후보에 저장된 AI 결과. 없거나 깨졌으면 null. */
fun DetectedCandidate.extracted(): Extracted? = aiResultJson?.let { runCatching { parseExtracted(it) }.getOrNull() }

private fun JSONObject.str(key: String) =
    if (isNull(key)) null else optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }

private fun JSONObject.time(key: String) =
    str(key)?.let { runCatching { LocalTime.parse(it.padStart(5, '0')) }.getOrNull()?.toString() }

object Extractor {
    // 모델이 단종되면 이 이름만 바꾸면 된다
    private const val MODEL = "gemini-2.5-flash"

    private val model by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = MODEL,
            generationConfig = generationConfig { responseMimeType = "application/json" },
        )
    }

    /** messages: 같은 채팅방의 최근 대화(마지막이 분석할 메시지). 결과와 원본 JSON을 돌려준다. */
    suspend fun extract(messages: List<String>, receivedAt: Long): Pair<Extracted, String> {
        val prompt = buildPrompt(messages, receivedAt)
        repeat(2) { // 형식이 깨지면 한 번 더 요청
            val raw = model.generateContent(prompt).text.orEmpty()
            try {
                return parseExtracted(raw) to raw.trim()
            } catch (e: JSONException) {
                // 다음 시도로 넘어간다
            }
        }
        throw MalformedAiResponse()
    }

    fun buildPrompt(messages: List<String>, receivedAt: Long): String {
        val base = Instant.ofEpochMilli(receivedAt).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd (E) HH:mm", Locale.KOREAN))
        return """
너는 메신저 대화에서 일정을 찾아 JSON으로 정리하는 도우미다.
기준 시각(메시지를 받은 시각): $base

대화 (위가 오래된 것, 마지막 줄이 분석할 새 메시지):
${messages.joinToString("\n") { "- $it" }}

마지막 메시지에 약속·회의·예약·마감 같은 일정이 있으면 아래 형식의 JSON 하나만 출력한다. 앞의 대화는 문맥 참고용이다.
{"hasSchedule": true, "title": "짧은 제목", "date": "YYYY-MM-DD", "startTime": "HH:mm 또는 null", "endTime": "HH:mm 또는 null", "location": "장소 또는 null", "status": "CONFIRMED 또는 TENTATIVE", "type": "NEW 또는 UPDATE 또는 CANCEL", "preparation": ["준비물"]}
일정이 없으면 {"hasSchedule": false} 만 출력한다.

규칙:
- "내일", "다음 주 금요일" 같은 상대 날짜는 기준 시각을 기준으로 실제 날짜로 바꾼다.
- 시간은 24시간제로 쓴다. "오후 3시"는 15:00. 오전/오후가 없으면 문맥상 자연스러운 쪽을 고른다.
- "3시쯤 어때?", "가능하실까요?"처럼 아직 정해지지 않았으면 TENTATIVE, 확정이면 CONFIRMED.
- 이미 잡힌 약속을 옮기면 UPDATE, 취소하면 CANCEL, 새 약속이면 NEW.
- 시간이 없으면 startTime은 null.
""".trim()
    }
}
