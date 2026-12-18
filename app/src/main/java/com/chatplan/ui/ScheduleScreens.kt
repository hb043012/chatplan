@file:OptIn(ExperimentalMaterial3Api::class)

package com.chatplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.chatplan.ai.parseExtracted
import com.chatplan.core.appLabel
import com.chatplan.core.prettyDate
import com.chatplan.core.remindLabel
import com.chatplan.core.timeText
import com.chatplan.data.CandidateState
import com.chatplan.data.DetectedCandidate
import com.chatplan.data.Schedule
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val RECEIVED_FORMAT = DateTimeFormatter.ofPattern("MM/dd HH:mm")
private fun receivedText(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(RECEIVED_FORMAT)

// ───────── 화면 1. 메인(홈) ─────────
@Composable
fun HomeScreen(nav: NavController, vm: MainViewModel = viewModel()) {
    val upcoming by vm.upcoming.collectAsStateWithLifecycle()
    val waiting by vm.waitingCount.collectAsStateWithLifecycle()
    val perms = rememberPermState()
    val today = LocalDate.now().toString()
    val (todayList, later) = upcoming.partition { it.date == today }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("챗플랜") },
                actions = { IconButton(onClick = { nav.navigate("settings") }) { Icon(Icons.Default.Settings, "설정") } },
            )
        },
        floatingActionButton = { FloatingActionButton(onClick = { nav.navigate("edit") }) { Icon(Icons.Default.Add, "일정 추가") } },
    ) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!perms.listener || !perms.post) item {
                Card(
                    onClick = { nav.navigate("onboarding") },
                    colors = CardDefaults.cardColors(containerColor = Amber.copy(alpha = 0.18f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        if (!perms.listener) "⚠️ 알림 접근 권한이 꺼져 있어 메신저 일정을 감지할 수 없어요. 눌러서 설정하기"
                        else "⚠️ 알림 표시 권한이 꺼져 있어 제안 알림이 오지 않아요. 눌러서 설정하기",
                        Modifier.padding(14.dp), color = AmberText,
                    )
                }
            }
            if (waiting > 0) item {
                Card(
                    onClick = { nav.navigate("inbox") },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("✨ 새로 감지된 일정 ${waiting}개 · 확인하기 >", Modifier.padding(16.dp), style = MaterialTheme.typography.titleMedium)
                }
            }
            item { SectionTitle("오늘 ${prettyDate(today)}") }
            if (todayList.isEmpty()) item { EmptyText("오늘 일정이 없어요") }
            items(todayList, key = { it.id }) { s -> ScheduleCard(s, showDate = false) { nav.navigate("detail/${s.id}") } }
            item { SectionTitle("다가오는 일정") }
            if (later.isEmpty()) item { EmptyText("다가오는 일정이 없어요") }
            items(later, key = { it.id }) { s -> ScheduleCard(s) { nav.navigate("detail/${s.id}") } }
            item { Spacer(Modifier.height(72.dp)) } // FAB에 가리지 않게
        }
    }
}

// ───────── 화면 2. 캘린더 ─────────
@Composable
fun CalendarScreen(nav: NavController, vm: MainViewModel = viewModel()) {
    var month by rememberSaveable { mutableStateOf(YearMonth.now()) }
    var selected by rememberSaveable { mutableStateOf(LocalDate.now()) }
    val list by remember(month) { vm.month(month) }.collectAsStateWithLifecycle(emptyList())
    val byDate = list.groupBy { it.date }

    Scaffold(
        topBar = { TopAppBar(title = { Text("캘린더") }) },
        floatingActionButton = { FloatingActionButton(onClick = { nav.navigate("edit?date=$selected") }) { Icon(Icons.Default.Add, "이 날짜에 일정 추가") } },
    ) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "이전 달") }
                Text("${month.year}년 ${month.monthValue}월", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "다음 달") }
            }
            Row {
                listOf("일", "월", "화", "수", "목", "금", "토").forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium)
                }
            }
            val offset = month.atDay(1).dayOfWeek.value % 7 // 일요일부터 시작
            val cells: List<LocalDate?> = List(offset) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
            cells.chunked(7).forEach { week ->
                Row {
                    week.forEach { d ->
                        DayCell(d, Modifier.weight(1f), selected = d == selected, hasEvent = d != null && byDate.containsKey(d.toString())) {
                            if (d != null) selected = d
                        }
                    }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("${prettyDate(selected.toString())} 일정", style = MaterialTheme.typography.titleSmall)
            val day = byDate[selected.toString()].orEmpty()
            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (day.isEmpty()) item { EmptyText("일정이 없어요") }
                items(day, key = { it.id }) { s -> ScheduleCard(s, showDate = false) { nav.navigate("detail/${s.id}") } }
            }
        }
    }
}

@Composable
private fun DayCell(d: LocalDate?, modifier: Modifier, selected: Boolean, hasEvent: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.aspectRatio(1f).padding(2.dp).clip(CircleShape)
            .background(if (selected) colors.primary else Color.Transparent)
            .clickable(enabled = d != null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (d != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "${d.dayOfMonth}",
                color = when {
                    selected -> colors.onPrimary
                    d == LocalDate.now() -> colors.primary
                    else -> colors.onSurface
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            Box(
                Modifier.size(5.dp).clip(CircleShape)
                    .background(if (!hasEvent) Color.Transparent else if (selected) colors.onPrimary else colors.primary),
            )
        }
    }
}

// ───────── 화면 3. 감지함 ─────────
private val TAB_STATES = listOf(CandidateState.WAITING, listOf(CandidateState.REGISTERED), listOf(CandidateState.IGNORED))

@Composable
fun InboxScreen(nav: NavController, vm: MainViewModel = viewModel()) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val list by remember(tab) { vm.candidates(TAB_STATES[tab]) }.collectAsStateWithLifecycle(emptyList())
    val waiting by vm.waitingCount.collectAsStateWithLifecycle()

    Scaffold(topBar = { TopAppBar(title = { Text("감지함") }) }) { pad ->
        Column(Modifier.padding(pad)) {
            TabRow(selectedTabIndex = tab) {
                listOf("대기 $waiting", "등록됨", "무시됨").forEachIndexed { i, title ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title) })
                }
            }
            LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (list.isEmpty()) item { EmptyText("감지된 일정이 없어요") }
                if (tab == 0 && list.any { it.state != CandidateState.SUGGESTED }) item {
                    OutlinedButton(onClick = { vm.retry() }) { Text("분석 대기 항목 다시 분석") }
                }
                if (tab == 2 && list.isNotEmpty()) item {
                    TextButton(onClick = { vm.deleteIgnored() }) { Text("무시한 항목 모두 삭제") }
                }
                items(list, key = { it.id }) { c ->
                    CandidateCard(c, onRegister = { vm.register(c) }, onEdit = { nav.navigate("edit?cand=${c.id}") }, onIgnore = { vm.ignore(c) })
                }
            }
        }
    }
}

@Composable
private fun CandidateCard(c: DetectedCandidate, onRegister: () -> Unit, onEdit: () -> Unit, onIgnore: () -> Unit) {
    val ctx = LocalContext.current
    val ex = remember(c.aiResultJson) { c.aiResultJson?.let { runCatching { parseExtracted(it) }.getOrNull() } }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SourceBadge(c.sourceApp)
                Spacer(Modifier.width(8.dp))
                Text("${appLabel(ctx, c.sourceApp)} · ${c.sourceRoom}", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(receivedText(c.receivedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("\"${c.originalText}\"", style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            when {
                ex != null && ex.hasSchedule -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("→ ${prettyDate(ex.date!!)} ${timeText(ex.startTime, ex.endTime)} ${ex.title}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    if (ex.status == "TENTATIVE") TentativeChip()
                }
                c.state == CandidateState.PENDING -> Text("⏳ 분석 대기 (네트워크가 연결되면 다시 분석해요)", color = AmberText, style = MaterialTheme.typography.bodySmall)
                c.state == CandidateState.FAILED -> Text("⚠️ 수동 확인 필요", color = AmberText, style = MaterialTheme.typography.bodySmall)
            }
            when (c.state) {
                CandidateState.SUGGESTED -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRegister) { Text("등록") }
                    OutlinedButton(onClick = onEdit) { Text("수정") }
                    TextButton(onClick = onIgnore) { Text("무시") }
                }
                CandidateState.PENDING, CandidateState.FAILED -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onEdit) { Text("직접 입력") }
                    TextButton(onClick = onIgnore) { Text("무시") }
                }
            }
        }
    }
}

// ───────── 화면 4. 일정 상세 ─────────
private val FULL_DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd (E)", Locale.KOREAN)

@Composable
fun DetailScreen(nav: NavController, id: Long, vm: MainViewModel = viewModel()) {
    val ctx = LocalContext.current
    val s by remember(id) { vm.schedule(id) }.collectAsStateWithLifecycle(null)
    val candidate by produceState<DetectedCandidate?>(null, s?.candidateId) { value = s?.candidateId?.let { vm.candidate(it) } }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(topBar = { TopAppBar(title = { Text("일정 상세") }, navigationIcon = { BackButton(nav) }) }) { pad ->
        val sch = s ?: return@Scaffold
        Column(
            Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(sch.title, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                if (sch.status == "TENTATIVE") TentativeChip() else ConfirmedChip()
            }
            Text("📅  ${LocalDate.parse(sch.date).format(FULL_DATE)}")
            Text("🕒  ${timeText(sch.startTime, sch.endTime)}")
            sch.location?.let { Text("📍  $it") }
            sch.memo?.let { Text("📝  $it") }
            Text("⏰  ${remindLabel(sch.remindMinutes)}")
            if (sch.sourceApp != null) {
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                Text("출처", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SourceBadge(sch.sourceApp)
                    Spacer(Modifier.width(8.dp))
                    Text("${appLabel(ctx, sch.sourceApp)} · ${sch.sourceRoom.orEmpty()}")
                }
                candidate?.let {
                    Text("\"${it.originalText}\"  · ${receivedText(it.receivedAt)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { nav.navigate("edit?id=${sch.id}") }, modifier = Modifier.weight(1f)) { Text("수정") }
                Button(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("삭제") }
            }
        }
        if (confirmDelete) AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("일정을 삭제할까요?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete(sch)
                    nav.popBackStack()
                }) { Text("삭제") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("취소") } },
        )
    }
}

// ───────── 화면 5. 등록 / 수정 ─────────
@Composable
fun EditScreen(nav: NavController, vm: EditViewModel = viewModel()) {
    val f = vm.form
    var conflict by remember { mutableStateOf<Schedule?>(null) }
    var askPast by remember { mutableStateOf(false) }
    LaunchedEffect(f.date, f.start, f.end, vm.loaded) { conflict = vm.conflict() }
    val done: () -> Unit = { nav.popBackStack() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (vm.isNew) "일정 등록" else "일정 수정") },
                navigationIcon = { BackButton(nav) },
                actions = {
                    TextButton(enabled = vm.loaded && f.error == null, onClick = {
                        if (f.date.isBefore(LocalDate.now())) {
                            askPast = true
                        } else {
                            vm.save(done)
                        }
                    }) { Text("저장") }
                },
            )
        },
    ) { pad ->
        if (vm.loaded) ScheduleForm(f, conflict, Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()))
    }
    if (askPast) AlertDialog(
        onDismissRequest = { askPast = false },
        title = { Text("지난 날짜예요. 저장할까요?") },
        confirmButton = {
            TextButton(onClick = {
                askPast = false
                vm.save(done)
            }) { Text("저장") }
        },
        dismissButton = { TextButton(onClick = { askPast = false }) { Text("취소") } },
    )
}
