package com.chatplan

import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.chatplan.ai.Extractor
import com.chatplan.core.Pipeline
import com.chatplan.core.Prefs
import com.chatplan.data.Schedule
import com.chatplan.ui.AmberText
import com.chatplan.ui.ChatPlanTheme
import com.chatplan.ui.FormState
import com.chatplan.ui.ScheduleForm
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

/** 빠른 설정 타일(복사한 메시지) 또는 공유하기(ACTION_SEND)로 열리는 작은 분석 창 */
class QuickAnalyzeActivity : ComponentActivity() {
    private val input = mutableStateOf<String?>(null) // null = 아직 클립보드를 읽지 않음
    private var inputRead = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (intent.action == Intent.ACTION_SEND) {
            input.value = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            inputRead = true
        }
        setContent { ChatPlanTheme { QuickAnalyze(input.value, onClose = ::finish) } }
    }

    // Android 10부터 백그라운드에서는 클립보드를 못 읽는다. 창이 포커스를 받은 뒤에 읽는다.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || inputRead) return
        inputRead = true
        val clip = getSystemService(ClipboardManager::class.java).primaryClip
        input.value = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
    }
}

private enum class Phase { INPUT, LOADING, FORM }

@Composable
private fun QuickAnalyze(initial: String?, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember(initial) { mutableStateOf(initial.orEmpty()) }
    var phase by remember { mutableStateOf(Phase.INPUT) }
    var notice by remember { mutableStateOf<String?>(null) }
    var conflict by remember { mutableStateOf<Schedule?>(null) }
    val form = remember { FormState() }

    fun analyze() {
        phase = Phase.LOADING
        notice = null
        scope.launch {
            form.remind = Prefs.remind(ctx)
            try {
                val (ex, _) = Extractor.extract(listOf(text), System.currentTimeMillis())
                if (ex.hasSchedule) {
                    form.fill(ex)
                } else {
                    notice = "일정을 찾지 못했어요. 직접 입력할까요?"
                    form.memo = text
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notice = "AI 분석에 실패했어요. 직접 입력해 주세요."
                form.memo = text
            }
            phase = Phase.FORM
        }
    }

    LaunchedEffect(initial) { if (!initial.isNullOrBlank()) analyze() }
    LaunchedEffect(form.date, form.start, form.end, phase) {
        if (phase == Phase.FORM) conflict = Pipeline.findConflict(ctx, form.date.toString(), form.start, form.end)
    }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).imePadding(), contentAlignment = Alignment.Center) {
        Card(Modifier.padding(20.dp).fillMaxWidth()) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("📅 일정 만들기", style = MaterialTheme.typography.titleLarge)
                when {
                    initial == null -> Text("복사한 메시지를 읽는 중…")
                    phase == Phase.LOADING -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator()
                        Text("AI가 일정을 찾고 있어요…")
                    }
                    phase == Phase.INPUT -> {
                        if (initial.orEmpty().isBlank()) Text("복사한 메시지가 없어요. 메시지를 붙여 넣거나 직접 입력하세요.", color = AmberText)
                        OutlinedTextField(text, { text = it }, label = { Text("메시지") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { analyze() }, enabled = text.isNotBlank()) { Text("분석") }
                            OutlinedButton(onClick = { phase = Phase.FORM }) { Text("직접 입력") }
                            TextButton(onClick = onClose) { Text("닫기") }
                        }
                    }
                    else -> {
                        notice?.let { Text(it, color = AmberText) }
                        if (text.isNotBlank()) {
                            Text("\"$text\"", maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                        }
                        ScheduleForm(form, conflict, Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = onClose) { Text("취소") }
                            Button(
                                enabled = form.error == null,
                                onClick = {
                                    scope.launch {
                                        Pipeline.saveSchedule(ctx, form.toSchedule(null), null)
                                        Toast.makeText(ctx, "일정을 저장했어요", Toast.LENGTH_SHORT).show()
                                        onClose()
                                    }
                                },
                            ) { Text("저장") }
                        }
                    }
                }
            }
        }
    }
}
