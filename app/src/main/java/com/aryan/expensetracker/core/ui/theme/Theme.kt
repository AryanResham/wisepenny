package com.aryan.expensetracker.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// the tokens material has no role for; screens read them as LocalExtraColors.current
data class ExtraColors(
    val divider: Color,
    val accentLine: Color,
    val accentStrong: Color,
    val danger: Color,
    val askFill: Color,
    val trackOff: Color,
)

private val APP_EXTRA_COLORS = ExtraColors(
    divider = DesignTokens.DIVIDER,
    accentLine = DesignTokens.ACCENT_LINE,
    accentStrong = DesignTokens.ACCENT_STRONG,
    danger = DesignTokens.DANGER,
    askFill = DesignTokens.ASK_FILL,
    trackOff = DesignTokens.TRACK_OFF,
)

val LocalExtraColors = staticCompositionLocalOf { APP_EXTRA_COLORS }

// every role is set, because any role left out falls back to material's baseline purple
private val APP_COLOR_SCHEME = lightColorScheme(
    primary = DesignTokens.PRIMARY,
    onPrimary = DesignTokens.ON_PRIMARY,
    primaryContainer = DesignTokens.SOFT_FILL,
    onPrimaryContainer = DesignTokens.PRIMARY,
    inversePrimary = DesignTokens.ACCENT_LINE,
    secondary = DesignTokens.PRIMARY,
    onSecondary = DesignTokens.ON_PRIMARY,
    secondaryContainer = DesignTokens.SOFT_FILL,
    onSecondaryContainer = DesignTokens.PRIMARY,
    tertiary = DesignTokens.RECEIVED,
    onTertiary = DesignTokens.ON_PRIMARY,
    tertiaryContainer = DesignTokens.SOFT_FILL,
    onTertiaryContainer = DesignTokens.RECEIVED,
    background = DesignTokens.BACKGROUND,
    onBackground = DesignTokens.TEXT,
    surface = DesignTokens.SURFACE,
    onSurface = DesignTokens.TEXT,
    surfaceVariant = DesignTokens.SOFT_FILL,
    onSurfaceVariant = DesignTokens.TEXT_SECONDARY,
    surfaceTint = DesignTokens.SURFACE,
    inverseSurface = DesignTokens.TEXT,
    inverseOnSurface = DesignTokens.BACKGROUND,
    error = DesignTokens.WARNING,
    onError = DesignTokens.ON_PRIMARY,
    errorContainer = DesignTokens.BACKGROUND,
    onErrorContainer = DesignTokens.WARNING,
    outline = DesignTokens.INPUT_BORDER,
    outlineVariant = DesignTokens.BORDER,
    surfaceBright = DesignTokens.SURFACE,
    surfaceDim = DesignTokens.BACKGROUND,
    surfaceContainerLowest = DesignTokens.SURFACE,
    surfaceContainerLow = DesignTokens.SURFACE,
    surfaceContainer = DesignTokens.SURFACE,
    surfaceContainerHigh = DesignTokens.SURFACE,
    surfaceContainerHighest = DesignTokens.SOFT_FILL,
)

// light only for now: one fixed palette, so the app looks the same on every phone
@Composable
fun ExpenseTrackerTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalExtraColors provides APP_EXTRA_COLORS) {
        MaterialTheme(colorScheme = APP_COLOR_SCHEME, typography = AppTypography, content = content)
    }
}
