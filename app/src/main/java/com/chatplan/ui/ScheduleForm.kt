@file:OptIn(ExperimentalMaterial3Api::class)

package com.chatplan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chatplan.ai.Extracted
import com.chatplan.core.REMIND_OPTIONS
import com.chatplan.core.minutesOf
import com.chatplan.core.remindLabel
import com.chatplan.data.Schedule
import com.chatplan.data.ScheduleStatus
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 등록/수정 화면과 빠른 분석 창이 함께 쓰는 입력 상태 */
class FormState {
    var title by mutableStateOf("")
    var date by mutableStateOf(LocalDate.now())
    var start by mutableStateOf<String?>(null) // null이면 종일
    var end by mutableStateOf<String?>(null)
    var location by mutableStateOf("")
    var memo by mutableStateOf("")
    var remind by mutableIntStateOf(60)
    var status by mutableStateOf(ScheduleStatus.CONFIRMED)

    val error: String?
        get() {
            val s = start
            val e = end
            return when {
                title.isBlank() -> "제목을 입력하세요"
                s != null && e != null && minutesOf(e) <= minutesOf(s) -> "종료 시간이 시작 시간보다 늦어야 해요"
                else -> null
            }
        }

    fun fill(s: Schedule) {
        title = s.title; date = LocalDate.parse(s.date); start = s.startTime; end = s.endTime
        location = s.location.orEmpty(); memo = s.memo.orEmpty(); remind = s.remindMinutes; status = s.status
    }

    fun fill(ex: Extracted) {
        title = ex.title; ex.date?.let { date = LocalDate.parse(it) }; start = ex.startTime; end = ex.endTime
        location = ex.location.orEmpty(); status = ex.status
        if (ex.preparation.isNotEmpty()) memo = ex.preparation.joinToString(prefix = "준비물: ")
    }

    /** base가 있으면 id·출처 등을 유지한 채 입력값만 바꾼다. */
    fun toSchedule(base: Schedule?) = (base ?: Schedule(title = "", date = "")).copy(
        title = title.trim(),
        date = date.toString(),
        startTime = start,
        endTime = if (start == null) null else end,
        location = location.trim().ifEmpty { null },
        memo = memo.trim().ifEmpty { null },
        status = status,
        remindMinutes = remind,
    )
}

private val DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy.MM.dd (E)", Locale.KOREAN)

@Composable
fun ScheduleForm(f: FormState, conflict: Schedule?, modifier: Modifier = Modifier) {
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf<String?>(null) } // "start" 또는 "end"

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(f.title, { f.title = it }, label = { Text("제목") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = { pickDate = true }, modifier = Modifier.fillMaxWidth()) { IconText(Icons.Default.DateRange, f.date.format(DATE_FORMAT)) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = f.start == null, onCheckedChange = { allDay ->
                if (allDay) {
                    f.start = null
                    f.end = null
                } else {
                    f.start = "09:00"
                }
            })
            Text("종일")
            Text("   상태: ", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Checkbox(checked = f.status == ScheduleStatus.TENTATIVE, onCheckedChange = { f.status = if (it) ScheduleStatus.TENTATIVE else ScheduleStatus.CONFIRMED })
            Text("미확정")
        }
        f.start?.let { start ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { pickTime = "start" }, modifier = Modifier.weight(1f)) { Text(start) }
                Text("~")
                OutlinedButton(onClick = { pickTime = "end" }, modifier = Modifier.weight(1f)) { Text(f.end ?: "종료 시간") }
            }
        }
        OutlinedTextField(f.location, { f.location = it }, label = { Text("장소") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(f.memo, { f.memo = it }, label = { Text("메모·준비물") }, minLines = 2, modifier = Modifier.fillMaxWidth())
        RemindPicker(f.remind) { f.remind = it }
        conflict?.let { Text("${it.startTime} '${it.title}' 일정과 시간이 겹쳐요", color = AmberText, style = MaterialTheme.typography.bodyMedium) }
        f.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
    }

    if (pickDate) DatePick(f.date, { f.date = it }) { pickDate = false }
    pickTime?.let { which ->
        TimePick(
            initial = if (which == "start") f.start else f.end ?: f.start,
            onPick = { if (which == "start") { f.start = it } else { f.end = it } },
            onDismiss = { pickTime = null },
        )
    }
}

@Composable
fun RemindPicker(value: Int, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) { IconText(Icons.Default.Notifications, "알림: ${remindLabel(value)}") }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            REMIND_OPTIONS.forEach { (minutes, label) ->
                DropdownMenuItem(text = { Text(label) }, onClick = {
                    onChange(minutes)
                    open = false
                })
            }
        }
    }
}

@Composable
private fun DatePick(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // DatePicker는 UTC 자정 기준 밀리초를 쓴다
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onDismiss()
            }) { Text("확인") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    ) { DatePicker(state) }
}

@Composable
private fun TimePick(initial: String?, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val m = initial?.let(::minutesOf) ?: (9 * 60)
    val state = rememberTimePickerState(initialHour = m / 60, initialMinute = m % 60, is24Hour = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                onPick("%02d:%02d".format(state.hour, state.minute))
                onDismiss()
            }) { Text("확인") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
        text = { TimePicker(state) },
    )
}
