package net.tracenet.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class TraceSemanticColors(
    val bgRoot: Color,
    val bgPanel: Color,
    val bgElevated: Color,
    val glassDeep: Color,
    val glassHighlight: Color,
    val glowBlue: Color,
    val border: Color,
    val primary: Color,
    val primaryDim: Color,
    val warn: Color,
    val danger: Color,
    val info: Color,
    val text: Color,
    val textMuted: Color,
    val onPrimaryInverted: Color
)

val LocalTraceColors = staticCompositionLocalOf {
    TraceSemanticColors(
        bgRoot = TraceColors.BgRoot,
        bgPanel = TraceColors.BgPanel,
        bgElevated = TraceColors.BgElevated,
        glassDeep = TraceColors.GlassDeep,
        glassHighlight = TraceColors.GlassHighlight,
        glowBlue = TraceColors.GlowBlue,
        border = TraceColors.Border,
        primary = TraceColors.Primary,
        primaryDim = TraceColors.PrimaryDim,
        warn = TraceColors.Warn,
        danger = TraceColors.Danger,
        info = TraceColors.Info,
        text = TraceColors.Text,
        textMuted = TraceColors.TextMuted,
        onPrimaryInverted = TraceColors.Black
    )
}

private val ArcticGlassColorScheme = darkColorScheme(
    primary = TraceColors.Primary,
    onPrimary = TraceColors.Black,
    primaryContainer = TraceColors.BgElevated,
    onPrimaryContainer = TraceColors.Primary,
    secondary = TraceColors.PrimaryDim,
    onSecondary = TraceColors.Text,
    secondaryContainer = TraceColors.BgPanel,
    onSecondaryContainer = TraceColors.Text,
    tertiary = TraceColors.Info,
    onTertiary = TraceColors.Black,
    background = TraceColors.BgRoot,
    onBackground = TraceColors.Text,
    surface = TraceColors.BgPanel,
    onSurface = TraceColors.Text,
    surfaceVariant = TraceColors.BgElevated,
    onSurfaceVariant = TraceColors.TextMuted,
    outline = TraceColors.Border,
    outlineVariant = TraceColors.Border,
    error = TraceColors.Danger,
    onError = TraceColors.Black
)

private val FrostedGlassShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TraceNetTheme(
    content: @Composable () -> Unit
) {
    val semanticColors = TraceSemanticColors(
        bgRoot = TraceColors.BgRoot,
        bgPanel = TraceColors.BgPanel,
        bgElevated = TraceColors.BgElevated,
        glassDeep = TraceColors.GlassDeep,
        glassHighlight = TraceColors.GlassHighlight,
        glowBlue = TraceColors.GlowBlue,
        border = TraceColors.Border,
        primary = TraceColors.Primary,
        primaryDim = TraceColors.PrimaryDim,
        warn = TraceColors.Warn,
        danger = TraceColors.Danger,
        info = TraceColors.Info,
        text = TraceColors.Text,
        textMuted = TraceColors.TextMuted,
        onPrimaryInverted = TraceColors.Black
    )
    CompositionLocalProvider(LocalTraceColors provides semanticColors) {
        MaterialTheme(
            colorScheme = ArcticGlassColorScheme,
            typography = TraceTypography,
            shapes = FrostedGlassShapes,
            content = content
        )
    }
}
