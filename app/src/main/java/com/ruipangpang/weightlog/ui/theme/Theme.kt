package com.ruipangpang.weightlog.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * 全局色彩令牌（集中管理，组件内不散写魔法色）。
 * 风格：白色为主 + 活力橙强调 + 毛玻璃轻拟物 + 酷安式灵动胶囊导航。
 */
object AppColors {
    // 背景与表面
    val Bg = Color(0xFFFFF8F2)
    val BgTint = Color(0xFFFFEFE3)
    val Card = Color(0xFFFFFFFF)
    val Surface = Card

    // 活力橙主色阶
    val Primary = Color(0xFFFF7A1A)
    val PrimaryDark = Color(0xFFE85D04)
    val PrimaryDeep = Color(0xFFC2410C)
    val PrimaryLight = Color(0xFFFFF0E3)
    val PrimarySoft = Color(0xFFFFDCC0)
    val OrangeGlow = Color(0x33FF8A2B)
    val GoldSoft = Color(0xFFFFB347)

    // 毛玻璃专用（8 位 AARRGGBB，透明度在前）
    val GlassStrong = Color(0xF6FFFFFF)  // 96% 白：底部导航与聊天小窗
    val GlassMedium = Color(0xD9FFFFFF)  // 85% 白：主卡片
    val GlassSoft = Color(0xB8FFFFFF)    // 72% 白：次级容器/小窗内层
    val GlassTint = Color(0xD9FFF4EA)    // 暖橙调玻璃
    val HighlightBorder = Color(0xF5FFFFFF)
    val GlassShadow = Color(0x1AFF7A1A)  // 10% 橙色柔影
    val Scrim = Color(0x33000000)

    // 文字与线条
    val Text = Color(0xFF1F242C)
    val TextSoft = Color(0xFF353C46)
    val TextSub = Color(0xFF5E6774)
    val TextMuted = Color(0xFF98A1AE)
    val Muted = TextMuted
    val Line = Color(0xFFF2ECE6)
    val Divider = Color(0xFFF6F1EC)

    // 状态色
    val Good = Color(0xFF1E9E6A)
    val GoodBg = Color(0xFFE7F7EF)
    val Warn = Color(0xFFD9532B)
    val Danger = Color(0xFFE05252)
    val WarnBg = Color(0xFFFFEEEB)
    val Info = Color(0xFF2B7DE9)

    // 兼容旧组件名的别名
    val Accent = Primary
    val AccentDark = PrimaryDark
    val GhostBorder = PrimarySoft
    val GhostBg = PrimaryLight
    val AiBoxBg = Color(0xFFFFF9F4)
    val Grid = Color(0xFFF4EFEA)
    val FieldDisabled = Color(0xFFF7F4F1)

    // 渐变配方（135° 近似方向）
    val PrimaryGradient = Brush.linearGradient(
        colors = listOf(Color(0xFFFF9A3D), Color(0xFFFF6A00)),
    )
    val PrimaryGradientDeep = Brush.linearGradient(
        colors = listOf(Primary, PrimaryDark),
    )

    /** 暖白 172° 五段渐变打底，让毛玻璃有柔和折射底。 */
    val BackdropGradient = Brush.linearGradient(
        0.0f to Color(0xFFFFF1E4),
        0.28f to Color(0xFFFFFAF5),
        0.55f to Color(0xFFFFFFFF),
        0.8f to Color(0xFFFFF6EE),
        1.0f to Color(0xFFFFEDE0),
    )
}

private val LightColors = lightColorScheme(
    primary = AppColors.Primary,
    onPrimary = Color.White,
    primaryContainer = AppColors.PrimaryLight,
    onPrimaryContainer = AppColors.PrimaryDeep,
    secondary = AppColors.GoldSoft,
    onSecondary = Color.White,
    background = AppColors.Bg,
    onBackground = AppColors.Text,
    surface = AppColors.Card,
    onSurface = AppColors.Text,
    surfaceVariant = AppColors.PrimaryLight,
    onSurfaceVariant = AppColors.TextSub,
    outline = AppColors.Line,
    outlineVariant = AppColors.Line,
    error = AppColors.Warn,
    onError = Color.White,
)

private val AppTypography = Typography(
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, lineHeight = 26.sp),
    titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Medium, lineHeight = 21.sp),
    titleSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 19.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, letterSpacing = 0.2.sp),
)

@Composable
fun WeightLogTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = AppTypography,
        content = content,
    )
}
