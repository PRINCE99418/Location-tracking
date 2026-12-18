package net.tracenet.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class AppThemeMode(val storageKey: String, val label: String) {
    DYNAMIC_AUTO("DYNAMIC_AUTO", "DYNAMIC AUTO"),
    ARCTIC_DARK("ARCTIC_DARK", "ARCTIC DARK"),
    ARCTIC_LIGHT("ARCTIC_LIGHT", "ARCTIC LIGHT");

    companion object {
        fun fromKey(raw: String?): AppThemeMode =
            entries.firstOrNull { it.storageKey == raw } ?: DYNAMIC_AUTO
    }
}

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
    val onPrimaryInverted: Color,
    val isLight: Boolean = false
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
        onPrimaryInverted = TraceColors.Black,
        isLight = false
    )
}

private val ArcticDarkColorScheme = darkColorScheme(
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

private val ArcticLightColorScheme = lightColorScheme(
    primary = TraceColors.LightPrimary,
    onPrimary = TraceColors.LightOnPrimary,
    primaryContainer = TraceColors.LightGlassDeep,
    onPrimaryContainer = TraceColors.LightPrimary,
    secondary = TraceColors.LightPrimaryDim,
    onSecondary = TraceColors.LightOnPrimary,
    secondaryContainer = TraceColors.LightBgPanel,
    onSecondaryContainer = TraceColors.LightText,
    tertiary = TraceColors.LightInfo,
    onTertiary = TraceColors.LightOnPrimary,
    background = TraceColors.LightBgRoot,
    onBackground = TraceColors.LightText,
    surface = TraceColors.LightBgPanel,
    onSurface = TraceColors.LightText,
    surfaceVariant = TraceColors.LightBgElevated,
    onSurfaceVariant = TraceColors.LightTextMuted,
    outline = TraceColors.LightBorder,
    outlineVariant = TraceColors.LightBorder,
    error = TraceColors.LightDanger,
    onError = TraceColors.LightOnPrimary
)

private val FrostedGlassShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

private fun semanticFromDynamicScheme(
    scheme: ColorScheme,
    isLight: Boolean
): TraceSemanticColors {
    return if (isLight) {
        TraceSemanticColors(
            bgRoot = lerp(scheme.background, TraceColors.LightBgRoot, 0.35f),
            bgPanel = lerp(scheme.surfaceContainerLow, TraceColors.LightBgPanel, 0.25f),
            bgElevated = scheme.surfaceContainerLowest,
            glassDeep = lerp(scheme.primaryContainer, TraceColors.LightGlassDeep, 0.30f),
            glassHighlight = scheme.onSurface,
            glowBlue = lerp(scheme.primary, TraceColors.LightGlowBlue, 0.35f),
            border = lerp(scheme.outlineVariant, TraceColors.LightBorder, 0.35f),
            primary = scheme.primary,
            primaryDim = scheme.secondary,
            warn = TraceColors.LightWarn,
            danger = scheme.error,
            info = scheme.tertiary,
            text = scheme.onBackground,
            textMuted = scheme.onSurfaceVariant,
            onPrimaryInverted = scheme.onPrimary,
            isLight = true
        )
    } else {
        TraceSemanticColors(
            bgRoot = lerp(scheme.background, TraceColors.BgRoot, 0.35f),
            bgPanel = lerp(scheme.surfaceContainerLow, TraceColors.BgPanel, 0.35f),
            bgElevated = lerp(scheme.surfaceContainerHigh, TraceColors.BgElevated, 0.30f),
            glassDeep = lerp(scheme.surfaceContainerLowest, TraceColors.GlassDeep, 0.40f),
            glassHighlight = lerp(scheme.primary, TraceColors.GlassHighlight, 0.45f),
            glowBlue = lerp(scheme.primary, TraceColors.GlowBlue, 0.40f),
            border = lerp(scheme.outline, TraceColors.Border, 0.35f),
            primary = scheme.primary,
            primaryDim = scheme.secondary,
            warn = TraceColors.Warn,
            danger = scheme.error,
            info = scheme.tertiary,
            text = scheme.onBackground,
            textMuted = scheme.onSurfaceVariant,
            onPrimaryInverted = scheme.onPrimary,
            isLight = false
        )
    }
}

@Composable
fun TraceNetTheme(
    themeMode: AppThemeMode = AppThemeMode.DYNAMIC_AUTO,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.ARCTIC_DARK -> true
        AppThemeMode.ARCTIC_LIGHT -> false
        AppThemeMode.DYNAMIC_AUTO -> systemDark
    }
    val useDynamic = themeMode == AppThemeMode.DYNAMIC_AUTO && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val colorScheme = when {
        useDynamic && useDark -> dynamicDarkColorScheme(context)
        useDynamic && !useDark -> dynamicLightColorScheme(context)
        useDark -> ArcticDarkColorScheme
        else -> ArcticLightColorScheme
    }

    val semanticColors = when {
        useDynamic -> semanticFromDynamicScheme(colorScheme, isLight = !useDark)
        useDark -> TraceSemanticColors(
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
            onPrimaryInverted = TraceColors.Black,
            isLight = false
        )
        else -> TraceSemanticColors(
            bgRoot = TraceColors.LightBgRoot,
            bgPanel = TraceColors.LightBgPanel,
            bgElevated = TraceColors.LightBgElevated,
            glassDeep = TraceColors.LightGlassDeep,
            glassHighlight = TraceColors.LightGlassHighlight,
            glowBlue = TraceColors.LightGlowBlue,
            border = TraceColors.LightBorder,
            primary = TraceColors.LightPrimary,
            primaryDim = TraceColors.LightPrimaryDim,
            warn = TraceColors.LightWarn,
            danger = TraceColors.LightDanger,
            info = TraceColors.LightInfo,
            text = TraceColors.LightText,
            textMuted = TraceColors.LightTextMuted,
            onPrimaryInverted = TraceColors.LightOnPrimary,
            isLight = true
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !useDark
            controller.isAppearanceLightNavigationBars = !useDark
        }
    }

    CompositionLocalProvider(LocalTraceColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TraceTypography,
            shapes = FrostedGlassShapes,
            content = content
        )
    }
}
