@file:OptIn(ExperimentalMaterial3Api::class)

package com.chatplan.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.chatplan.ai.Extracted
import com.chatplan.ai.extracted
import com.chatplan.core.appLabel
import com.chatplan.core.prettyDate
import com.chatplan.core.remindLabel
import com.chatplan.core.timeText
import com.chatplan.data.CandidateState
import com.chatplan.data.CandidateType
import com.chatplan.data.DetectedCandidate
import com.chatplan.data.Schedule
import com.chatplan.data.ScheduleStatus
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val RECEIVED_FORMAT = DateTimeFormatter.ofPattern("MM/dd HH:mm")
private val HEADER_DATE = DateTimeFormatter.ofPattern("M월 d일 EEEE", Locale.KOREAN)
private fun receivedText(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(RECEIVED_FORMAT)

// ───────── 화면 1. 메인(홈) ─────────
@Composable
fun HomeScreen(nav: NavController, vm: MainViewModel = viewModel()) {
    val upcoming by vm.upcoming.collectAsStateWithLifecycle()
    val waiting by vm.waitingCount.collectAsStateWithLifecycle()
    val perms = rememberPermState()
    val ctx = LocalContext.current
    val today = LocalDate.now().toString()
    // 출처 앱별 필터 (문자처럼 패키지가 여러 개인 앱은 짧은 이름으로 묶는다)
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    val labels = upcoming.map { appLabel(ctx, it.sourceApp) }.distinct()
    val shown = if (filter == null) upcoming else upcoming.filter { appLabel(ctx, it.sourceApp) == filter }
    val (todayList, later) = shown.partition { it.date == today }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { nav.navigate(Routes.edit()) },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("일정 추가") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { pad ->
        LazyColumn(
            // 왼쪽 위에서 번지는 라벤더 글로우
            Modifier.background(Brush.radialGradient(listOf(Lavender.copy(alpha = 0.22f), Color.Transparent), center = Offset.Zero, radius = 1100f)).padding(pad),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(LocalDate.now().format(HEADER_DATE), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            if (todayList.isEmpty()) "오늘은 여유로워요" else "오늘 일정 ${todayList.size}개",
                            style = MaterialTheme.typography.headlineMedium,
                        )
                    }
                }
            }
            if (!perms.listener || !perms.post) item {
                Card(
                    onClick = { nav.navigate(Routes.ONBOARDING) },
                    colors = CardDefaults.cardColors(containerColor = Amber.copy(alpha = 0.16f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = AmberText)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            if (!perms.listener) "알림 접근 권한이 꺼져 있어 메신저 일정을 감지할 수 없어요. 눌러서 설정하기"
                            else "알림 표시 권한이 꺼져 있어 제안 알림이 오지 않아요. 눌러서 설정하기",
                            color = AmberText, style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }
            if (waiting > 0) item {
                Row(
                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(AccentGradient)
                        .clickable(onClickLabel = "감지함 열기") { nav.navigate(Routes.INBOX) }.padding(20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("대화에서 찾은 일정", color = OnAccent.copy(alpha = 0.85f), style = MaterialTheme.typography.labelLarge)
                        Text("${waiting}개 확인하기", color = OnAccent, style = MaterialTheme.typography.titleLarge)
                    }
                    Box(Modifier.size(40.dp).clip(CircleShape).background(OnAccent.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = OnAccent)
                    }
                }
            }
            if (labels.size > 1) item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("전체") })
                    labels.forEach { l -> FilterChip(selected = filter == l, onClick = { filter = if (filter == l) null else l }, label = { Text(l) }) }
                }
            }
            item { SectionTitle("오늘") }
            if (todayList.isEmpty()) item { EmptyText("오늘 일정이 없어요") }
            items(todayList, key = { it.id }) { s -> ScheduleCard(s, showDate = false) { nav.navigate(Routes.detail(s.id)) } }
            item { SectionTitle("다가오는 일정") }
            if (later.isEmpty()) item { EmptyText("다가오는 일정이 없어요") }
            items(later, key = { it.id }) { s -> ScheduleCard(s) { nav.navigate(Routes.detail(s.id)) } }
            item { Spacer(Modifier.height(80.dp)) } // FAB에 가리지 않게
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
        floatingActionButton = {
            FloatingActionButton(
                onClick = { nav.navigate(Routes.edit(date = selected.toString())) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) { Icon(Icons.Default.Add, "이 날짜에 일정 추가") }
        },
    ) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp)) {
            MonthGrid(month, selected, eventDates = byDate.keys, onMonthChange = { month = it }, onSelect = { selected = it })
            SectionTitle("${prettyDate(selected.toString())} 일정")
            val day = byDate[selected.toString()].orEmpty()
            LazyColumn(contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (day.isEmpty()) item { EmptyText("일정이 없어요") }
                items(day, key = { it.id }) { s -> ScheduleCard(s, showDate = false) { nav.navigate(Routes.detail(s.id)) } }
            }
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    selected: LocalDate,
    eventDates: Set<String>,
    onMonthChange: (YearMonth) -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onMonthChange(month.minusMonths(1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "이전 달") }
                Text("${month.year}년 ${month.monthValue}월", Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { onMonthChange(month.plusMonths(1)) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "다음 달") }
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
                        DayCell(d, Modifier.weight(1f), selected = d == selected, hasEvent = d != null && d.toString() in eventDates) {
                            if (d != null) onSelect(d)
                        }
                    }
                    repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun DayCell(d: LocalDate?, modifier: Modifier, selected: Boolean, hasEvent: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.aspectRatio(1f).padding(2.dp).clip(shape)
            .background(if (selected) colors.primary else Color.Transparent)
            .then(if (d == LocalDate.now() && !selected) Modifier.border(1.5.dp, colors.primary, shape) else Modifier)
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
                fontWeight = if (selected || d == LocalDate.now()) FontWeight.Bold else null,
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

    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.importChat(it) } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("감지함") },
                actions = {
                    TextButton(enabled = !vm.importing, onClick = { pickFile.launch(arrayOf("text/plain")) }) { Text("대화 파일 분석") }
                },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad)) {
            if (vm.importing) LinearProgressIndicator(Modifier.fillMaxWidth())
            TabRow(selectedTabIndex = tab) {
                listOf("대기 $waiting", "등록됨", "무시됨").forEachIndexed { i, title ->
                    Tab(selected = tab == i, onClick = { tab = i }, text = { Text(title) }, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    CandidateCard(c, onRegister = { vm.register(c) }, onEdit = { nav.navigate(Routes.edit(cand = c.id)) }, onIgnore = { vm.ignore(c) })
                }
            }
        }
    }
}

@Composable
private fun CandidateCard(c: DetectedCandidate, onRegister: () -> Unit, onEdit: () -> Unit, onIgnore: () -> Unit) {
    val ctx = LocalContext.current
    val ex = remember(c.aiResultJson) { c.extracted() }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SourceBadge(c.sourceApp)
                Spacer(Modifier.width(8.dp))
                Text("${appLabel(ctx, c.sourceApp)} · ${c.sourceRoom}", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(receivedText(c.receivedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MessageBubble(c.originalText, maxLines = 3)
            if (c.type != CandidateType.NEW && c.state == CandidateState.SUGGESTED) Text(
                if (c.type == CandidateType.UPDATE) "이 채팅방에서 등록한 일정의 변경 제안이에요" else "이 채팅방에서 등록한 일정의 취소 제안이에요",
                color = AmberText, style = MaterialTheme.typography.bodySmall,
            )
            when {
                ex != null && ex.hasSchedule -> ExtractedSummary(ex)
                c.state == CandidateState.PENDING -> Text("분석 대기 중 · 네트워크가 연결되면 다시 분석해요", color = AmberText, style = MaterialTheme.typography.bodySmall)
                c.state == CandidateState.FAILED -> Text("자동 분석 실패 · 직접 확인해 주세요", color = AmberText, style = MaterialTheme.typography.bodySmall)
            }
            when (c.state) {
                CandidateState.SUGGESTED -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRegister, modifier = Modifier.weight(1f)) {
                        Text(when (c.type) { CandidateType.UPDATE -> "기존 일정 변경"; CandidateType.CANCEL -> "기존 일정 취소"; else -> "등록" })
                    }
                    if (c.type == CandidateType.NEW) OutlinedButton(onClick = onEdit) { Text("수정") }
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

/** AI가 뽑은 일정 요약 박스 */
@Composable
private fun ExtractedSummary(ex: Extracted) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.primaryContainer, shape = MaterialTheme.shapes.small) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.DateRange, contentDescription = null, tint = colors.primary)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(ex.title, style = MaterialTheme.typography.titleSmall, color = colors.onPrimaryContainer)
                Text("${prettyDate(ex.date!!)} ${timeText(ex.startTime, ex.endTime)}", style = MaterialTheme.typography.bodySmall, color = colors.onPrimaryContainer)
            }
            if (ex.status == ScheduleStatus.TENTATIVE) TentativeChip()
        }
    }
}

// ───────── 화면 4. 일정 상세 ─────────
private val FULL_DATE = DateTimeFormatter.ofPattern("yyyy.MM.dd (E)", Locale.KOREAN)

@Composable
fun DetailScreen(nav: NavController, id: Long, vm: MainViewModel = viewModel()) {
    val ctx = LocalContext.current
    val flow = remember(id) { vm.schedule(id) }
    val s by flow.collectAsStateWithLifecycle(null)
    // 보고 있던 일정이 알림의 [일정 취소] 등으로 지워지면 빈 화면 대신 이전 화면으로 돌아간다
    LaunchedEffect(flow) {
        var shown = false
        flow.collect { if (it != null) shown = true else if (shown) nav.popBackStack() }
    }
    val candidate by produceState<DetectedCandidate?>(null, s?.candidateId) { value = s?.candidateId?.let { vm.candidate(it) } }
    var confirmDelete by remember { mutableStateOf(false) }

    Scaffold(topBar = { TopAppBar(title = { Text("일정 상세") }, navigationIcon = { BackButton(nav) }) }) { pad ->
        val sch = s ?: return@Scaffold
        Column(
            Modifier.padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (sch.status == ScheduleStatus.TENTATIVE) TentativeChip() else ConfirmedChip()
            Text(sch.title, style = MaterialTheme.typography.headlineMedium)
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    InfoRow(Icons.Default.DateRange, "${LocalDate.parse(sch.date).format(FULL_DATE)} · ${timeText(sch.startTime, sch.endTime)}")
                    sch.location?.let { InfoRow(Icons.Default.Place, it) }
                    sch.memo?.let { InfoRow(Icons.Default.Edit, it) }
                    InfoRow(Icons.Default.Notifications, remindLabel(sch.remindMinutes))
                }
            }
            if (sch.sourceApp != null) {
                SectionTitle("출처")
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            SourceBadge(sch.sourceApp)
                            Spacer(Modifier.width(10.dp))
                            Text("${appLabel(ctx, sch.sourceApp)} · ${sch.sourceRoom.orEmpty()}", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                            candidate?.let { Text(receivedText(it.receivedAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        candidate?.let { MessageBubble(it.originalText) }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { nav.navigate(Routes.edit(id = sch.id)) }, modifier = Modifier.weight(1f)) { Text("수정") }
                Button(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.errorContainer, contentColor = MaterialTheme.colorScheme.onErrorContainer),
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
