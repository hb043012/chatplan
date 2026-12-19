package com.chatplan.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Violet = Color(0xFF6C47FF)
val Pink = Color(0xFFFF5C8A)
val Amber = Color(0xFFF59E0B)
val AmberText = Color(0xFFB45309)

/** 홈 배너·강조 영역용 그라데이션 */
val AccentGradient = Brush.linearGradient(listOf(Violet, Pink))

private val Light = lightColorScheme(
    primary = Violet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE8FF),
    onPrimaryContainer = Color(0xFF2A1580),
    secondaryContainer = Color(0xFFEDE8FF),
    onSecondaryContainer = Color(0xFF2A1580),
    background = Color(0xFFF5F5F9),
    surface = Color(0xFFF5F5F9),
    onSurface = Color(0xFF16161D),
    onSurfaceVariant = Color(0xFF5E5E6E),
    surfaceContainerHighest = Color.White, // 카드
    surfaceContainerHigh = Color.White, // 다이얼로그
    surfaceContainer = Color.White, // 하단 내비게이션
    outlineVariant = Color(0xFFE4E4EC),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFB4A3FF),
    onPrimary = Color(0xFF22106B),
    primaryContainer = Color(0xFF3A2A8C),
    onPrimaryContainer = Color(0xFFEDE8FF),
    secondaryContainer = Color(0xFF3A2A8C),
    onSecondaryContainer = Color(0xFFEDE8FF),
    background = Color(0xFF0F0F14),
    surface = Color(0xFF0F0F14),
    onSurface = Color(0xFFEDEDF3),
    onSurfaceVariant = Color(0xFFA6A6B5),
    surfaceContainerHighest = Color(0xFF1C1C24),
    surfaceContainerHigh = Color(0xFF1C1C24),
    surfaceContainer = Color(0xFF16161D),
    outlineVariant = Color(0xFF2A2A34),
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
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
