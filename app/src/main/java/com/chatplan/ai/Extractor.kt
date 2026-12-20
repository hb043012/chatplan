package com.chatplan.ai

import com.chatplan.BuildConfig
import com.chatplan.data.DetectedCandidate
import com.chatplan.data.ScheduleStatus
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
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
            "\\d{1,2}월|\\d{1,2}일|오전|오후|저녁|점심|아침|회의|약속|미팅|예약|모임|정모|마감|일정|만나|취소|미루|연기|변경",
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

/** 파일 분석 응답 {"schedules": [...]}을 검증한다. 형식이 틀린 항목은 건너뛰고, 전체가 JSON이 아니면 JSONException. */
fun parseSchedules(raw: String): List<Triple<Extracted, String, String>> {
    val start = raw.indexOf('{')
    val end = raw.lastIndexOf('}')
    if (start < 0 || end < start) throw JSONException("JSON이 없음")
    val arr = JSONObject(raw.substring(start, end + 1)).optJSONArray("schedules") ?: return emptyList()
    return (0 until arr.length()).mapNotNull { i ->
        val o = arr.optJSONObject(i) ?: return@mapNotNull null
        val ex = runCatching { parseExtracted(o.toString()) }.getOrNull()?.takeIf { it.hasSchedule } ?: return@mapNotNull null
        Triple(ex.copy(type = "NEW"), o.toString(), o.str("quote") ?: ex.title)
    }
}

/** 감지 후보에 저장된 AI 결과. 없거나 깨졌으면 null. */
fun DetectedCandidate.extracted(): Extracted? = aiResultJson?.let { runCatching { parseExtracted(it) }.getOrNull() }

private fun JSONObject.str(key: String) =
    if (isNull(key)) null else optString(key).trim().takeIf { it.isNotEmpty() && it != "null" }

private fun JSONObject.time(key: String) =
    str(key)?.let { runCatching { LocalTime.parse(it.padStart(5, '0')) }.getOrNull()?.toString() }

object Extractor {
    // 모델이 단종되면 이 이름만 바꾸면 된다
    private const val MODEL = "gemini-3.5-flash-lite"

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
            val raw = generate(prompt)
            try {
                return parseExtracted(raw) to raw.trim()
            } catch (e: JSONException) {
                // 다음 시도로 넘어간다
            }
        }
        throw MalformedAiResponse()
    }

    /**
     * 대화 내보내기 파일 전체에서 앞으로의 일정을 모두 찾는다. (결과, 결과 JSON, 근거 메시지) 목록.
     * shortcut: 긴 파일은 마지막 MAX_FILE_CHARS자만 분석, 더 길게 보려면 구간을 나눠 여러 번 호출
     */
    suspend fun extractAll(text: String, now: Long): List<Triple<Extracted, String, String>> {
        val prompt = buildFilePrompt(text.takeLast(MAX_FILE_CHARS), now)
        repeat(2) {
            val raw = generate(prompt)
            try {
                return parseSchedules(raw)
            } catch (e: JSONException) {
                // 다음 시도로 넘어간다
            }
        }
        throw MalformedAiResponse()
    }

    private const val MAX_FILE_CHARS = 15_000

    private fun buildFilePrompt(text: String, now: Long): String {
        val today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
            .format(DateTimeFormatter.ofPattern("yyyy-MM-dd (E)", Locale.KOREAN))
        return """
너는 메신저 대화 내보내기 파일에서 일정을 찾아 JSON으로 정리하는 도우미다.
오늘: $today

대화 파일 내용:
$text

대화에서 정해진 약속·회의·예약·마감을 모두 찾아 아래 형식의 JSON 하나만 출력한다.
{"schedules": [{"hasSchedule": true, "title": "짧은 제목", "date": "YYYY-MM-DD", "startTime": "HH:mm 또는 null", "endTime": "HH:mm 또는 null", "location": "장소 또는 null", "status": "CONFIRMED 또는 TENTATIVE", "preparation": ["준비물"], "quote": "근거가 된 메시지 원문 한 줄"}]}
일정이 없으면 {"schedules": []} 만 출력한다.

규칙:
- "내일", "금요일" 같은 상대 날짜는 그 메시지가 보내진 날짜를 기준으로 실제 날짜로 바꾼다.
- 같은 약속이 여러 번 언급되면 마지막으로 정해진 내용 하나만 쓴다. 취소된 약속은 뺀다.
- 오늘보다 이전 날짜의 일정은 뺀다.
- 시간은 24시간제로 쓴다. 시간이 없으면 startTime은 null.
- 아직 정해지지 않았으면 TENTATIVE, 확정이면 CONFIRMED.
""".trim()
    }

    /** AI Studio 키가 있으면 Gemini REST API를 직접 부르고, 없으면 Firebase AI Logic을 쓴다. */
    private suspend fun generate(prompt: String): String =
        if (BuildConfig.GEMINI_API_KEY.isNotEmpty()) {
            withContext(Dispatchers.IO) { callGeminiRest(prompt, BuildConfig.GEMINI_API_KEY) }
        } else {
            model.generateContent(prompt).text.orEmpty()
        }

    // shortcut: 키가 APK에 들어가므로 과제·시연용, 배포하려면 Firebase AI Logic(결제 등록)이나 서버 프록시로 바꾼다
    private fun callGeminiRest(prompt: String, key: String): String {
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
        val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$MODEL:generateContent").openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            conn.setRequestProperty("x-goog-api-key", key)
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            if (conn.responseCode !in 200..299) {
                // 네트워크·쿼터·키 오류는 IOException → Pipeline이 '분석 대기'로 저장하고 나중에 다시 시도
                val error = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IOException("Gemini API ${conn.responseCode}: ${error.take(300)}")
            }
            val res = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            return res.optJSONArray("candidates")?.optJSONObject(0)
                ?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)
                ?.optString("text").orEmpty()
        } finally {
            conn.disconnect()
        }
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
- UPDATE면 date·startTime은 바뀐 뒤의 값, CANCEL이면 취소되는 약속의 날짜·시간을 쓴다. 앞의 대화에서 찾을 수 없으면 기준 시각의 날짜를 쓴다.
- 시간이 없으면 startTime은 null.
- "11시까지 제출"처럼 마감 시각이 있으면 그 시각을 startTime으로 쓴다.
""".trim()
    }
}
