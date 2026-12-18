package com.chatplan.ui

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation.NavController
import com.chatplan.core.Notifier
import com.chatplan.core.appLabel
import com.chatplan.core.prettyDate
import com.chatplan.core.timeText
import com.chatplan.data.Schedule

/** 출처 앱 아이콘. 앱이 없거나 직접 입력이면 짧은 이름 칩. */
@Composable
fun SourceBadge(pkg: String?) {
    val ctx = LocalContext.current
    val icon = remember(pkg) {
        pkg?.let { runCatching { ctx.packageManager.getApplicationIcon(it).toBitmap(96, 96).asImageBitmap() }.getOrNull() }
    }
    if (icon != null) {
        Image(icon, contentDescription = appLabel(ctx, pkg), modifier = Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)))
    } else {
        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
            Text(appLabel(ctx, pkg), Modifier.padding(horizontal = 6.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
fun TentativeChip() {
    Surface(color = Amber.copy(alpha = 0.18f), shape = RoundedCornerShape(8.dp)) {
        Text("⚠️ 미확정", Modifier.padding(horizontal = 8.dp, vertical = 3.dp), color = AmberText, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun ConfirmedChip() {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(8.dp)) {
        Text("확정", Modifier.padding(horizontal = 8.dp, vertical = 3.dp), color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
fun ScheduleCard(s: Schedule, showDate: Boolean = true, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            SourceBadge(s.sourceApp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    listOfNotNull(if (showDate) prettyDate(s.date) else null, timeText(s.startTime, s.endTime)).joinToString(" "),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(s.title, style = MaterialTheme.typography.titleMedium)
                listOfNotNull(s.location, s.sourceRoom).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (s.status == "TENTATIVE") TentativeChip()
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
}

@Composable
fun EmptyText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun BackButton(nav: NavController) {
    IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로") }
}

data class PermState(val listener: Boolean, val post: Boolean)

fun readPerms(ctx: Context) = PermState(
    listener = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName),
    post = Notifier.canPost(ctx),
)

/** 권한 상태. 설정 화면에서 돌아오면(onResume) 다시 읽는다. */
@Composable
fun rememberPermState(): PermState {
    val ctx = LocalContext.current
    var state by remember { mutableStateOf(readPerms(ctx)) }
    LifecycleResumeEffect(Unit) {
        state = readPerms(ctx)
        onPauseOrDispose { }
    }
    return state
}
