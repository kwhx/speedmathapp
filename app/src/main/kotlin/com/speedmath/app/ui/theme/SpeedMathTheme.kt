package com.speedmath.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.speedmath.app.data.repository.ThemeMode

@Immutable
data class SpeedMathColors(
    val ground: Color,
    val surface: Color,
    val raised: Color,
    val active: Color,
    val border: Color,
    val rule: Color,
    val controlBorder: Color,
    val text: Color,
    val muted: Color,
    val faint: Color,
    val primaryFill: Color,
    val primaryInk: Color,
    val dataAccent: Color,
    val positive: Color,
    val positiveBg: Color,
    val positiveInk: Color,
    val negative: Color,
    val negativeBg: Color,
    val negativeInk: Color,
    val warningBg: Color,
    val warningBorder: Color,
    val warningInk: Color,
    val gridLine: Color,
    val isDark: Boolean
)

private val LightTokens = SpeedMathColors(
    ground = Color(0xFFF9FAFB),
    surface = Color(0xFFFFFFFF),
    raised = Color(0xFFF3F4F6),
    active = Color(0xFFEEEEEE),
    border = Color(0xFFE8E8E8),
    rule = Color(0xFFF2F2F2),
    controlBorder = Color(0xFFD1D5DB),
    text = Color(0xFF111111),
    muted = Color(0xFF5F6368),
    faint = Color(0xFF6B6B6B),
    primaryFill = Color(0xFF1D1F20),
    primaryInk = Color(0xFFFFFFFF),
    dataAccent = Color(0xFF0F766E),
    positive = Color(0xFF247B50),
    positiveBg = Color(0xFFDCFAE5),
    positiveInk = Color(0xFF04250E),
    negative = Color(0xFFC4242A),
    negativeBg = Color(0xFFFFEDEA),
    negativeInk = Color(0xFF831C1E),
    warningBg = Color(0xFFFFFBEB),
    warningBorder = Color(0xFFFDE68A),
    warningInk = Color(0xFF92400E),
    gridLine = Color(0xFFE5E5E5),
    isDark = false
)

private val DarkTokens = SpeedMathColors(
    ground = Color(0xFF000000),
    surface = Color(0xFF111111),
    raised = Color(0xFF1D1D1D),
    active = Color(0xFF222222),
    border = Color(0xFF242424),
    rule = Color(0xFF1A1A1A),
    controlBorder = Color(0xFF444444),
    text = Color(0xFFFFFFFF),
    muted = Color(0xFFB4B4B4),
    faint = Color(0xFF949494),
    primaryFill = Color(0xFFFFFFFF),
    primaryInk = Color(0xFF111111),
    dataAccent = Color(0xFF2DD4BF),
    positive = Color(0xFF3FC07A),
    positiveBg = Color(0xFF172A1D),
    positiveInk = Color(0xFF3FC07A),
    negative = Color(0xFFE5566F),
    negativeBg = Color(0xFF2C1A20),
    negativeInk = Color(0xFFE5566F),
    warningBg = Color(0xFF261E0C),
    warningBorder = Color(0xFF6B4E12),
    warningInk = Color(0xFFFCD34D),
    gridLine = Color(0xFF2B2B2B),
    isDark = true
)

val LocalSpeedMathColors = staticCompositionLocalOf { LightTokens }

private val SpeedMathTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp,
        fontFeatureSettings = "tnum"
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        fontFeatureSettings = "tnum"
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        fontFeatureSettings = "tnum"
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    )
)

private val SpeedMathShapes = Shapes(
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(10.dp)
)

@Composable
fun SpeedMathTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val tokens = if (darkTheme) DarkTokens else LightTokens
    val materialScheme = if (darkTheme) {
        darkColorScheme(
            primary = tokens.primaryFill,
            onPrimary = tokens.primaryInk,
            background = tokens.ground,
            onBackground = tokens.text,
            surface = tokens.surface,
            onSurface = tokens.text,
            surfaceVariant = tokens.raised,
            onSurfaceVariant = tokens.muted,
            outline = tokens.border,
            error = tokens.negative
        )
    } else {
        lightColorScheme(
            primary = tokens.primaryFill,
            onPrimary = tokens.primaryInk,
            background = tokens.ground,
            onBackground = tokens.text,
            surface = tokens.surface,
            onSurface = tokens.text,
            surfaceVariant = tokens.raised,
            onSurfaceVariant = tokens.muted,
            outline = tokens.border,
            error = tokens.negative
        )
    }

    CompositionLocalProvider(LocalSpeedMathColors provides tokens) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = SpeedMathTypography,
            shapes = SpeedMathShapes,
            content = content
        )
    }
}

