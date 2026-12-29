package com.speedmath.app.ui.theme

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.speedmath.app.data.repository.ThemeMode

@Immutable
data class SpeedMathColors(
    val ground: Color,
    val surfaceLowest: Color,
    val surface: Color,
    val raised: Color,
    val surfaceHighest: Color,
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
    val dataAccentSoft: Color,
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

@Immutable
data class SpeedMathMotion(
    val reduceMotion: Boolean
) {
    fun <T> fastSpatial(): FiniteAnimationSpec<T> = if (reduceMotion) snap() else spring(
        dampingRatio = 0.72f,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> defaultSpatial(): FiniteAnimationSpec<T> = if (reduceMotion) snap() else spring(
        dampingRatio = 0.8f,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> fastEffects(): FiniteAnimationSpec<T> = if (reduceMotion) snap() else spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMedium
    )

    fun <T> defaultEffects(): FiniteAnimationSpec<T> = if (reduceMotion) snap() else spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    fun <T> expressivePop(): FiniteAnimationSpec<T> = if (reduceMotion) snap() else spring(
        dampingRatio = 0.58f,
        stiffness = Spring.StiffnessMedium
    )
}

private val LightTokens = SpeedMathColors(
    ground = Color(0xFFF6F7F9),
    surfaceLowest = Color(0xFFFFFFFF),
    surface = Color(0xFFFFFFFF),
    raised = Color(0xFFF0F2F5),
    surfaceHighest = Color(0xFFE5E8EC),
    active = Color(0xFFEAECEF),
    border = Color(0xFFE5E7EB),
    rule = Color(0xFFF1F3F5),
    controlBorder = Color(0xFFD0D5DD),
    text = Color(0xFF101214),
    muted = Color(0xFF5A5F66),
    faint = Color(0xFF6B7078),
    primaryFill = Color(0xFF141619),
    primaryInk = Color(0xFFFFFFFF),
    dataAccent = Color(0xFF0D7A6F),
    dataAccentSoft = Color(0xFFE2F3F0),
    positive = Color(0xFF1F7A4C),
    positiveBg = Color(0xFFDCFCE7),
    positiveInk = Color(0xFF052E16),
    negative = Color(0xFFC4242A),
    negativeBg = Color(0xFFFEECEB),
    negativeInk = Color(0xFF7F1D1D),
    warningBg = Color(0xFFFFFBEB),
    warningBorder = Color(0xFFFDE68A),
    warningInk = Color(0xFF92400E),
    gridLine = Color(0xFFE5E7EB),
    isDark = false
)

private val DarkTokens = SpeedMathColors(
    ground = Color(0xFF050607),
    surfaceLowest = Color(0xFF0D0E10),
    surface = Color(0xFF121316),
    raised = Color(0xFF1B1D21),
    surfaceHighest = Color(0xFF25282E),
    active = Color(0xFF23262B),
    border = Color(0xFF23262B),
    rule = Color(0xFF1A1C20),
    controlBorder = Color(0xFF3E434D),
    text = Color(0xFFF7F8FA),
    muted = Color(0xFFB3B8C2),
    faint = Color(0xFF8E95A2),
    primaryFill = Color(0xFFF7F8FA),
    primaryInk = Color(0xFF101214),
    dataAccent = Color(0xFF2DD4BF),
    dataAccentSoft = Color(0xFF102A27),
    positive = Color(0xFF3FC07A),
    positiveBg = Color(0xFF12291B),
    positiveInk = Color(0xFF4ADE80),
    negative = Color(0xFFE5566F),
    negativeBg = Color(0xFF2B141A),
    negativeInk = Color(0xFFFB7185),
    warningBg = Color(0xFF261E0C),
    warningBorder = Color(0xFF6B4E12),
    warningInk = Color(0xFFFCD34D),
    gridLine = Color(0xFF26292F),
    isDark = true
)

val LocalSpeedMathColors = staticCompositionLocalOf { LightTokens }
val LocalSpeedMathMotion = staticCompositionLocalOf { SpeedMathMotion(reduceMotion = false) }

private val SpeedMathTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 44.sp,
        lineHeight = 50.sp,
        letterSpacing = (-0.8).sp,
        fontFeatureSettings = "tnum"
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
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
        fontWeight = FontWeight.SemiBold,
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
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp)
)

private fun isAnimatorReduced(context: Context): Boolean {
    return runCatching {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }.getOrDefault(false)
}

@Composable
fun SpeedMathTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val tokens = if (darkTheme) DarkTokens else LightTokens
    val motion = remember(context) { SpeedMathMotion(reduceMotion = isAnimatorReduced(context)) }
    val materialScheme = if (darkTheme) {
        darkColorScheme(
            primary = tokens.primaryFill,
            onPrimary = tokens.primaryInk,
            secondary = tokens.dataAccent,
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
            secondary = tokens.dataAccent,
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

    CompositionLocalProvider(
        LocalSpeedMathColors provides tokens,
        LocalSpeedMathMotion provides motion
    ) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = SpeedMathTypography,
            shapes = SpeedMathShapes,
            content = content
        )
    }
}
