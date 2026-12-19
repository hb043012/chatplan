package com.chatplan.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Lime = Color(0xFFD4FF3A)
val Mint = Color(0xFF7CF5C4)
val Lavender = Color(0xFF8B7CFF)
val OnAccent = Color(0xFF0B0B0F) // 라임 위 글자
val Amber = Color(0xFFF59E0B)
val AmberText = Color(0xFFFFC266)

/** 홈 배너·강조 영역용 그라데이션 */
val AccentGradient = Brush.linearGradient(listOf(Lime, Mint))

// 다크 전용 테마: 거의 검정 배경 + 라임 포인트 + 라벤더 보조
private val Dark = darkColorScheme(
    primary = Lime,
    onPrimary = OnAccent,
    primaryContainer = Color(0xFF2A3212),
    onPrimaryContainer = Lime,
    secondary = Lavender,
    onSecondary = OnAccent,
    secondaryContainer = Color(0xFF26223F),
    onSecondaryContainer = Color(0xFFD9D3FF),
    background = Color(0xFF0B0B0F),
    surface = Color(0xFF0B0B0F),
    onSurface = Color(0xFFF2F2F5),
    onSurfaceVariant = Color(0xFF9A9AA8),
    surfaceContainerHighest = Color(0xFF17171F), // 카드
    surfaceContainerHigh = Color(0xFF1C1C26), // 다이얼로그
    surfaceContainer = Color(0xFF111117), // 하단 내비게이션
    outline = Color(0xFF3A3A48),
    outlineVariant = Color(0xFF262630),
    errorContainer = Color(0xFF3B1418),
    onErrorContainer = Color(0xFFFFB4B4),
)

// 제목은 굵고 촘촘하게, 본문 16sp, 보조 13sp (기획서 디자인 가이드)
private val AppTypography = Typography().run {
    copy(
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
        titleLarge = titleLarge.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        titleSmall = titleSmall.copy(fontWeight = FontWeight.SemiBold),
        bodyLarge = bodyLarge.copy(fontSize = 16.sp),
        bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

private val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp), // 카드
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun ChatPlanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Dark,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
