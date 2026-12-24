package com.wajahatkarim.pockethog.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.core.view.WindowCompat
import com.wajahatkarim.pockethog.data.ThemeMode

// PostHog's cream, ink, amber and orange. Its bright orange is too faint for small text on cream, so text in the light
// theme uses a deeper shade and the bright one is kept for marks.
private val light = lightColorScheme(
    primary = Color(0xFFB83A00),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFBE3B3),
    onPrimaryContainer = Color(0xFF111111),
    secondary = Color(0xFF5B5C55),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFBE3B3),
    onSecondaryContainer = Color(0xFF111111),
    tertiary = Color(0xFFF54E00),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFFFDDCB),
    onTertiaryContainer = Color(0xFF6B2200),
    background = Color(0xFFEEEFE9),
    onBackground = Color(0xFF111111),
    surface = Color(0xFFEEEFE9),
    onSurface = Color(0xFF111111),
    surfaceVariant = Color(0xFFE1E3DA),
    onSurfaceVariant = Color(0xFF5B5C55),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFEEEFE9),
    surfaceContainerHighest = Color(0xFFE5E7E0),
    outline = Color(0xFF85867C),
    outlineVariant = Color(0xFFDADBD2),
    error = Color(0xFFB3202A),
    errorContainer = Color(0xFFFBDDDC),
    onErrorContainer = Color(0xFF6B0F16),
)

private val dark = darkColorScheme(
    primary = Color(0xFFF7A501),
    onPrimary = Color(0xFF111111),
    primaryContainer = Color(0xFF54401A),
    onPrimaryContainer = Color(0xFFFFE2A8),
    secondary = Color(0xFFB0B1B6),
    onSecondary = Color(0xFF1D1F27),
    secondaryContainer = Color(0xFF54401A),
    onSecondaryContainer = Color(0xFFFFE2A8),
    tertiary = Color(0xFFF7A501),
    onTertiary = Color(0xFF111111),
    tertiaryContainer = Color(0xFF6B2E10),
    onTertiaryContainer = Color(0xFFFFDDCB),
    background = Color(0xFF1D1F27),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF1D1F27),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF3A3D47),
    onSurfaceVariant = Color(0xFFB0B1B6),
    surfaceContainerLowest = Color(0xFF16181E),
    surfaceContainerLow = Color(0xFF282B33),
    surfaceContainer = Color(0xFF282B33),
    surfaceContainerHigh = Color(0xFF32353F),
    surfaceContainerHighest = Color(0xFF3A3D47),
    outline = Color(0xFF85878F),
    outlineVariant = Color(0xFF3F424C),
    error = Color(0xFFFF9C92),
    errorContainer = Color(0xFF5E1F1C),
    onErrorContainer = Color(0xFFFBDDDC),
)

/** PostHog's amber button with its darker edge, the same in both themes. */
object Amber {
    val face = Color(0xFFF7A501)
    val edge = Color(0xFFB17816)
    val ink = Color(0xFF111111)
}

/** Series colors keep this order: neighbours stay apart for color-blind readers. */
@Immutable
data class ChartColors(val series: List<Color>, val muted: Color, val good: Color, val bad: Color, val sequential: Color)

private val lightCharts = ChartColors(
    series = listOf(0xFF1D4AFF, 0xFFF47230, 0xFF00B894, 0xFFF2A600, 0xFFEE7FAC, 0xFF008A17, 0xFF6A4CE2, 0xFFEC4647).map(::Color),
    muted = Color(0xFFB4B6AB),
    good = Color(0xFF2C6B00),
    bad = Color(0xFFB3202A),
    sequential = Color(0xFF1D4AFF),
)
private val darkCharts = ChartColors(
    series = listOf(0xFF5177FF, 0xFFE76624, 0xFF00A888, 0xFFD28E05, 0xFFE24D8B, 0xFF0AAC23, 0xFF9887EF, 0xFFEB6263).map(::Color),
    muted = Color(0xFF6C6F7A),
    good = Color(0xFF8CCB5E),
    bad = Color(0xFFFF9C92),
    sequential = Color(0xFF3F66F5),
)

private val LocalChartColors = staticCompositionLocalOf { lightCharts }

val MaterialTheme.chart: ChartColors
    @Composable get() = LocalChartColors.current

private val base = Typography()
private fun TextStyle.tuned(weight: FontWeight, spacing: Float = 0f) = copy(fontWeight = weight, letterSpacing = spacing.sp, fontFeatureSettings = "tnum")

private val typography = Typography(
    displaySmall = base.displaySmall.tuned(FontWeight.Bold, -0.5f),
    headlineMedium = base.headlineMedium.tuned(FontWeight.Bold, -0.4f),
    headlineSmall = base.headlineSmall.tuned(FontWeight.Bold, -0.3f),
    titleLarge = base.titleLarge.tuned(FontWeight.Bold, -0.2f),
    titleMedium = base.titleMedium.tuned(FontWeight.SemiBold),
    titleSmall = base.titleSmall.tuned(FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.tuned(FontWeight.Normal),
    bodyMedium = base.bodyMedium.tuned(FontWeight.Normal),
    bodySmall = base.bodySmall.tuned(FontWeight.Normal),
    labelLarge = base.labelLarge.tuned(FontWeight.Medium),
    labelMedium = base.labelMedium.tuned(FontWeight.Medium),
    labelSmall = base.labelSmall.tuned(FontWeight.Medium),
)

private val shapes = Shapes(
    small = RoundedCornerShape(6.dp),
    medium = RoundedCornerShape(10.dp),
    large = RoundedCornerShape(12.dp),
)

@Composable
fun PocketHogTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val useDark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !useDark
            isAppearanceLightNavigationBars = !useDark
        }
    }
    CompositionLocalProvider(LocalChartColors provides if (useDark) darkCharts else lightCharts) {
        MaterialTheme(if (useDark) dark else light, shapes, typography, content)
    }
}
