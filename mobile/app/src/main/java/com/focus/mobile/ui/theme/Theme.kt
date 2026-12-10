package com.focus.mobile.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** 与 Web 端 main.css 的设计 tokens 对齐 */
object FocusColors {
    val Accent = Color(0xFF4772FA)
    val AccentSoft = Color(0xFFEEF2FF)
    val Ink = Color(0xFF202124)
    val Ink2 = Color(0xFF5F6368)
    val Muted = Color(0xFF9AA0A6)
    val Line = Color(0xFFEBEDF0)
    val BgSoft = Color(0xFFF7F8FA)
    val Danger = Color(0xFFE05C5C)
    val DangerSoft = Color(0x1FE05C5C)
    val Success = Color(0xFF22A06B)
    val SuccessSoft = Color(0x1F22A06B)
}

private val LightColors = lightColorScheme(
    primary = FocusColors.Accent,
    onPrimary = Color.White,
    primaryContainer = FocusColors.AccentSoft,
    onPrimaryContainer = FocusColors.Ink,
    secondary = FocusColors.Success,
    onSecondary = Color.White,
    background = Color.White,
    onBackground = FocusColors.Ink,
    surface = Color.White,
    onSurface = FocusColors.Ink,
    surfaceVariant = FocusColors.BgSoft,
    onSurfaceVariant = FocusColors.Ink2,
    outline = FocusColors.Line,
    outlineVariant = FocusColors.Line,
    error = FocusColors.Danger,
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(6),
    small = RoundedCornerShape(8),
    medium = RoundedCornerShape(12),
    large = RoundedCornerShape(16),
    extraLarge = RoundedCornerShape(20),
)

private val AppTypography = Typography(
    headlineLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.SemiBold),
    headlineMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontSize = 15.sp),
    bodyMedium = TextStyle(fontSize = 13.5.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp),
    labelSmall = TextStyle(fontSize = 11.sp),
)

@Composable
fun FocusTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        shapes = AppShapes,
        typography = AppTypography,
        content = content,
    )
}
