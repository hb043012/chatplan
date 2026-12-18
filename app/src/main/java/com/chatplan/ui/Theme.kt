package com.chatplan.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

val Indigo = Color(0xFF4F46E5)
val LightPurple = Color(0xFFEEF2FF)
val Amber = Color(0xFFF59E0B)
val AmberText = Color(0xFFB45309)

private val Light = lightColorScheme(
    primary = Indigo,
    onPrimary = Color.White,
    primaryContainer = LightPurple,
    onPrimaryContainer = Color(0xFF312E81),
    secondaryContainer = LightPurple,
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA5B4FC),
    onPrimary = Color(0xFF1E1B4B),
    primaryContainer = Color(0xFF3730A3),
    onPrimaryContainer = LightPurple,
)

// 제목 20sp, 본문 16sp, 보조 13sp (기획서 디자인 가이드)
private val AppTypography = Typography().run {
    copy(
        titleLarge = titleLarge.copy(fontSize = 20.sp),
        bodyLarge = bodyLarge.copy(fontSize = 16.sp),
        bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    )
}

@Composable
fun ChatPlanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        typography = AppTypography,
        content = content,
    )
}
