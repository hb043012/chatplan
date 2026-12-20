@file:OptIn(ExperimentalMaterial3Api::class)

package com.chatplan.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.chatplan.core.DeviceCalendar
import com.chatplan.core.Prefs
import com.chatplan.data.MonitoredSource
import kotlinx.coroutines.launch

private fun openListenerSettings(ctx: Context) = ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))

private fun openAppNotificationSettings(ctx: Context) = ctx.startActivity(
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName),
)

// ───────── 권한 안내(온보딩) ─────────
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val perms = rememberPermState()
    val scope = rememberCoroutineScope()
    val askPost = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Scaffold { pad ->
        Column(
            Modifier.padding(pad).padding(24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(AccentGradient).padding(24.dp)) {
                Text("챗플랜", style = MaterialTheme.typography.headlineMedium, color = OnAccent)
                Text("대화 속 약속을 바로 일정으로", style = MaterialTheme.typography.titleMedium, color = OnAccent.copy(alpha = 0.9f))
            }
            PermissionCard(
                title = "1. 알림 접근 권한",
                desc = "선택한 메신저 알림에서 약속을 찾기 위해 필요해요. 감지 대상으로 고른 앱·채팅방의 메시지만 읽어요.\n" +
                    "목록에서 챗플랜이 회색으로 막혀 있으면: 앱 정보 → 오른쪽 위 ⋮ → '제한된 설정 허용' 후 다시 시도하세요.",
                granted = perms.listener,
            ) { openListenerSettings(ctx) }
            PermissionCard(
                title = "2. 알림 표시 권한",
                desc = "찾은 일정을 '등록할까요?' 알림으로 알려드리고, 일정 전에 리마인드해요.",
                granted = perms.post,
            ) {
                if (Build.VERSION.SDK_INT >= 33) askPost.launch(Manifest.permission.POST_NOTIFICATIONS) else openAppNotificationSettings(ctx)
            }
            Text(
                "알림이 오지 않은 메시지(보고 있던 채팅방, 내가 보낸 메시지)는 복사한 뒤 빠른 설정의 [일정 만들기] 타일이나 메신저의 [공유] → 챗플랜으로 등록할 수 있어요.",
                style = MaterialTheme.typography.bodySmall,
            )
            Button(
                onClick = {
                    scope.launch {
                        Prefs.set(ctx, Prefs.ONBOARDED, true)
                        onDone()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (perms.listener && perms.post) "시작하기" else "나중에 하고 시작하기") }
        }
    }
}

@Composable
private fun PermissionCard(title: String, desc: String, granted: Boolean, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(desc, style = MaterialTheme.typography.bodySmall)
            Button(onClick = onClick, enabled = !granted) { Text(if (granted) "허용됨" else "허용하러 가기") }
        }
    }
}

// ───────── 설정 ─────────
@Composable
fun SettingsScreen(nav: NavController, vm: SettingsViewModel = viewModel()) {
    val ctx = LocalContext.current
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val perms = rememberPermState()

    Scaffold(topBar = { TopAppBar(title = { Text("설정") }) }) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
            Group("권한") {
            ListItem(
                headlineContent = { Text("알림 접근 (메신저 감지)") },
                supportingContent = { Text(if (perms.listener) "허용됨" else "꺼져 있어요 · 눌러서 설정") },
                modifier = Modifier.clickable { openListenerSettings(ctx) },
            )
            ListItem(
                headlineContent = { Text("알림 표시 (제안·리마인드)") },
                supportingContent = { Text(if (perms.post) "허용됨" else "꺼져 있어요 · 눌러서 설정") },
                modifier = Modifier.clickable { openAppNotificationSettings(ctx) },
            )
            }
            Group("감지") {
            ListItem(
                headlineContent = { Text("감지 대상 관리") },
                supportingContent = { Text("감지할 앱과 채팅방 선택") },
                modifier = Modifier.clickable { nav.navigate(Routes.SOURCES) },
            )
            ListItem(
                headlineContent = { Text("미확정 일정도 제안") },
                supportingContent = { Text("\"3시쯤 어때?\" 같은 메시지도 알려줘요") },
                trailingContent = {
                    Switch(checked = prefs?.get(Prefs.SUGGEST_TENTATIVE) ?: true, onCheckedChange = { vm.set(Prefs.SUGGEST_TENTATIVE, it) })
                },
            )
            }
            Group("일정") {
            CalendarSyncItem(prefs?.get(Prefs.SYNC_CALENDAR) ?: false) { vm.set(Prefs.SYNC_CALENDAR, it) }
            ListItem(
                headlineContent = { Text("기본 알림 시점") },
                trailingContent = { RemindPicker(prefs?.get(Prefs.REMIND_MINUTES) ?: 60) { vm.set(Prefs.REMIND_MINUTES, it) } },
            )
            }
            Group("데이터") {
            ListItem(
                headlineContent = { Text("무시한 감지 후보 모두 삭제") },
                modifier = Modifier.clickable {
                    vm.deleteIgnored()
                    Toast.makeText(ctx, "삭제했어요", Toast.LENGTH_SHORT).show()
                },
            )
            }
            Text(
                "감지 대상으로 고른 채팅방의 메시지만 처리하고, 일정이 없는 메시지는 저장하지 않아요. 감지 후보의 원본 메시지는 30일 뒤 자동 삭제돼요.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

/** 기기 캘린더 연동 스위치. 켤 때 캘린더 권한을 요청하고, 거부되면 켜지 않는다. */
@Composable
private fun CalendarSyncItem(on: Boolean, onChange: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) onChange(true) else Toast.makeText(ctx, "캘린더 권한이 필요해요", Toast.LENGTH_SHORT).show()
    }
    ListItem(
        headlineContent = { Text("기기 캘린더에도 저장") },
        supportingContent = { Text("등록·수정·삭제를 구글·삼성 캘린더에 함께 반영해요") },
        trailingContent = {
            Switch(checked = on && DeviceCalendar.hasPermission(ctx), onCheckedChange = { want ->
                when {
                    !want -> onChange(false)
                    DeviceCalendar.hasPermission(ctx) -> onChange(true)
                    else -> ask.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
                }
            })
        },
    )
}

/** 설정 항목 묶음: 제목 + 흰 카드. 카드 안 ListItem 배경을 카드색으로 맞춘다. */
@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp))
    val cs = MaterialTheme.colorScheme
    MaterialTheme(colorScheme = cs.copy(surface = cs.surfaceContainerHighest)) {
        Card(Modifier.fillMaxWidth()) { Column(content = content) }
    }
}

// ───────── 감지 대상 설정 ─────────
@Composable
fun SourcesScreen(nav: NavController, vm: SettingsViewModel = viewModel()) {
    val sources by vm.sources.collectAsStateWithLifecycle()
    val groups = sources.groupBy { it.packageName }

    Scaffold(topBar = { TopAppBar(title = { Text("감지 대상 설정") }, navigationIcon = { BackButton(nav) }) }) { pad ->
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp)) {
            groups.forEach { (pkg, rows) ->
                val app = rows.firstOrNull { it.roomName == null } ?: return@forEach
                val rooms = rows.filter { it.roomName != null }
                item(key = "app-$pkg") {
                    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        SourceBadge(pkg)
                        Spacer(Modifier.width(12.dp))
                        Text(app.appName, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Switch(checked = app.enabled, onCheckedChange = { vm.toggle(app) })
                    }
                }
                if (app.enabled) {
                    item(key = "all-$pkg") {
                        Text(
                            if (rooms.none { it.enabled }) "전체 채팅방 감지 중 (아래에서 고르면 고른 방만 감지)" else "선택한 채팅방만 감지",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 40.dp),
                        )
                    }
                    items(rooms, key = { it.id }) { r -> RoomRow(r, onToggle = { vm.toggle(r) }, onDelete = { vm.delete(r) }) }
                    item(key = "add-$pkg") { AddRoomRow { vm.addRoom(app, it) } }
                }
                item(key = "div-$pkg") { HorizontalDivider(Modifier.padding(top = 8.dp)) }
            }
            item {
                Text(
                    "메신저 앱의 '알림 미리보기'가 켜져 있어야 감지돼요. 알림이 온 채팅방은 자동으로 목록에 추가돼요.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    }
}

@Composable
private fun RoomRow(r: MonitoredSource, onToggle: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.padding(start = 28.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = r.enabled, onCheckedChange = { onToggle() })
        Text(r.roomName.orEmpty(), Modifier.weight(1f))
        IconButton(onClick = onDelete) { Icon(Icons.Default.Close, "채팅방 삭제") }
    }
}

@Composable
private fun AddRoomRow(onAdd: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    Row(Modifier.padding(start = 40.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(name, { name = it }, placeholder = { Text("채팅방 이름") }, singleLine = true, modifier = Modifier.weight(1f))
        TextButton(
            enabled = name.isNotBlank(),
            onClick = {
                onAdd(name)
                name = ""
            },
        ) { Text("추가") }
    }
}
