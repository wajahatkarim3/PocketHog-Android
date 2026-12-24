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

// Denim for the pocket, orange for its stitching.
private val light = lightColorScheme(
    primary = Color(0xFF27406F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCE5F7),
    onPrimaryContainer = Color(0xFF14284F),
    secondary = Color(0xFF4A5C80),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCE5F7),
    onSecondaryContainer = Color(0xFF14284F),
    tertiary = Color(0xFFB34A12),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE1CF),
    onTertiaryContainer = Color(0xFF5E2405),
    background = Color(0xFFF3F5F9),
    onBackground = Color(0xFF172033),
    surface = Color(0xFFF3F5F9),
    onSurface = Color(0xFF172033),
    surfaceVariant = Color(0xFFE5E9F1),
    onSurfaceVariant = Color(0xFF56617A),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color.White,
    surfaceContainerHigh = Color(0xFFEDF0F6),
    surfaceContainerHighest = Color(0xFFE5E9F1),
    outline = Color(0xFF7D879C),
    outlineVariant = Color(0xFFDDE2EC),
    error = Color(0xFFB3261E),
    errorContainer = Color(0xFFFBE0DD),
    onErrorContainer = Color(0xFF6A130D),
)

private val dark = darkColorScheme(
    primary = Color(0xFFAFC5F2),
    onPrimary = Color(0xFF14284F),
    primaryContainer = Color(0xFF2B4272),
    onPrimaryContainer = Color(0xFFDCE5F7),
    secondary = Color(0xFFB6C3DD),
    onSecondary = Color(0xFF1F2C47),
    secondaryContainer = Color(0xFF2B4272),
    onSecondaryContainer = Color(0xFFDCE5F7),
    tertiary = Color(0xFFFFB088),
    onTertiary = Color(0xFF562105),
    tertiaryContainer = Color(0xFF6E3010),
    onTertiaryContainer = Color(0xFFFFE1CF),
    background = Color(0xFF10151E),
    onBackground = Color(0xFFE6EAF3),
    surface = Color(0xFF10151E),
    onSurface = Color(0xFFE6EAF3),
    surfaceVariant = Color(0xFF283040),
    onSurfaceVariant = Color(0xFFA3AEC4),
    surfaceContainerLowest = Color(0xFF0C1017),
    surfaceContainerLow = Color(0xFF1A202C),
    surfaceContainer = Color(0xFF1A202C),
    surfaceContainerHigh = Color(0xFF232B3A),
    surfaceContainerHighest = Color(0xFF2B3444),
    outline = Color(0xFF7D879C),
    outlineVariant = Color(0xFF2B3444),
    error = Color(0xFFF2A49D),
    errorContainer = Color(0xFF5C1F1A),
    onErrorContainer = Color(0xFFFBE0DD),
)

/** Series colors keep this order: neighbours stay apart for color-blind readers. */
@Immutable
data class ChartColors(val series: List<Color>, val muted: Color, val good: Color, val bad: Color, val sequential: Color)

private val lightCharts = ChartColors(
    series = listOf(0xFF257DE0, 0xFFF47230, 0xFF00B894, 0xFFF2A600, 0xFFEE7FAC, 0xFF008A17, 0xFF6A4CE2, 0xFFEC4647).map(::Color),
    muted = Color(0xFFB3BBCB),
    good = Color(0xFF0B7A36),
    bad = Color(0xFFB3261E),
    sequential = Color(0xFF1A62B5),
)
private val darkCharts = ChartColors(
    series = listOf(0xFF338CED, 0xFFE76624, 0xFF00A888, 0xFFD28E05, 0xFFE24D8B, 0xFF0AAC23, 0xFF9887EF, 0xFFEB6263).map(::Color),
    muted = Color(0xFF5A657B),
    good = Color(0xFF6BD08D),
    bad = Color(0xFFF2A49D),
    sequential = Color(0xFF2F7CD3),
)

private val LocalChartColors = staticCompositionLocalOf { lightCharts }

val MaterialTheme.chart: ChartColors
    @Composable get() = LocalChartColors.current

private val base = Typography()
private fun TextStyle.tuned(weight: FontWeight, spacing: Float = 0f) = copy(fontWeight = weight, letterSpacing = spacing.sp, fontFeatureSettings = "tnum")

private val typography = Typography(
    displaySmall = base.displaySmall.tuned(FontWeight.SemiBold, -0.5f),
    headlineMedium = base.headlineMedium.tuned(FontWeight.SemiBold, -0.4f),
    headlineSmall = base.headlineSmall.tuned(FontWeight.SemiBold, -0.3f),
    titleLarge = base.titleLarge.tuned(FontWeight.SemiBold, -0.2f),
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
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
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
