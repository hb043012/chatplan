package com.chatplan.ui

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.navigation.NavController
import com.chatplan.core.Notifier
import com.chatplan.core.appLabel
import com.chatplan.core.prettyDate
import com.chatplan.data.Schedule
import com.chatplan.data.ScheduleStatus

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
private fun Pill(text: String, bg: Color, fg: Color, icon: ImageVector? = null) {
    Surface(color = bg, shape = CircleShape) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
            }
            Text(text, color = fg, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun TentativeChip() = Pill("미확정", Amber.copy(alpha = 0.18f), AmberText, Icons.Default.Warning)

@Composable
fun ConfirmedChip() = Pill("확정", MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer, Icons.Default.Check)

@Composable
fun ScheduleCard(s: Schedule, showDate: Boolean = true, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tentative = s.status == ScheduleStatus.TENTATIVE
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.height(IntrinsicSize.Min).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            // 왼쪽 시간 블록
            Column(Modifier.width(56.dp)) {
                Text(s.startTime ?: "종일", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                s.endTime?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant) }
            }
            Box(
                Modifier.width(4.dp).fillMaxHeight().clip(CircleShape)
                    .background(if (tentative) SolidColor(Amber) else AccentGradient),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (showDate) Text(prettyDate(s.date), style = MaterialTheme.typography.labelMedium, color = colors.primary)
                Text(s.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                listOfNotNull(s.location, s.sourceRoom).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (tentative) Box(Modifier.padding(top = 4.dp)) { TentativeChip() }
            }
            Spacer(Modifier.width(8.dp))
            SourceBadge(s.sourceApp)
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp))
}

@Composable
fun EmptyText(text: String) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Text(
            text, Modifier.padding(vertical = 28.dp), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 상세 화면의 아이콘 + 내용 한 줄 */
@Composable
fun InfoRow(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(12.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(8.dp).size(20.dp))
        }
        Spacer(Modifier.width(14.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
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

/** 버튼 안의 아이콘 + 글자 */
@Composable
fun IconText(icon: ImageVector, text: String) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
    Spacer(Modifier.width(8.dp))
    Text(text)
}

/** 메신저 원본 메시지를 말풍선 모양으로 */
@Composable
fun MessageBubble(text: String, maxLines: Int = Int.MAX_VALUE) {
    Surface(color = MaterialTheme.colorScheme.background, shape = RoundedCornerShape(4.dp, 16.dp, 16.dp, 16.dp)) {
        Text(
            text, Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.bodyMedium, maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        )
    }
}
