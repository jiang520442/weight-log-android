package com.ruipangpang.weightlog.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** 与桌面版 web/style.css 的配色一一对应。 */
object AppColors {
    val Bg = Color(0xFFF6F6F3)
    val Card = Color(0xFFFFFFFF)
    val Line = Color(0xFFE3E3DC)
    val Divider = Color(0xFFF1F1EC)
    val Text = Color(0xFF26262A)
    val TextSoft = Color(0xFF3A3A3E)
    val Muted = Color(0xFF6F6F6A)
    val Accent = Color(0xFF185FA5)
    val AccentDark = Color(0xFF14528F)
    val Warn = Color(0xFFA8452D)
    val Good = Color(0xFF1D6B4F)
    val GhostBorder = Color(0xFFCFE0EF)
    val GhostBg = Color(0xFFF2F7FC)
    val AiBoxBg = Color(0xFFFBFBF8)
    val Grid = Color(0xFFEFEFEA)
    val FieldDisabled = Color(0xFFF4F4F1)
}

private val LightColors = lightColorScheme(
    primary = AppColors.Accent,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEAF7),
    onPrimaryContainer = Color(0xFF0F3E6C),
    secondary = AppColors.Good,
    onSecondary = Color.White,
    background = AppColors.Bg,
    onBackground = AppColors.Text,
    surface = AppColors.Card,
    onSurface = AppColors.Text,
    surfaceVariant = Color(0xFFF1F1EC),
    onSurfaceVariant = AppColors.Muted,
    outline = AppColors.Line,
    outlineVariant = AppColors.Line,
    error = AppColors.Warn,
    onError = Color.White,
)

private val AppTypography = Typography(
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 21.sp),
    titleSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 19.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 12.sp, letterSpacing = 0.6.sp),
)

@Composable
fun WeightLogTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = AppTypography,
        content = content,
    )
}
