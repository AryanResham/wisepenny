package com.aryan.expensetracker.core.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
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
    // green used as text, an icon or a cursor; colorScheme.primary is the green fill only
    val greenText: Color,
    // the spending card and tag overview card: green in light, slate in dark
    val heroFill: Color,
    val onHero: Color,
    val onHeroSecondary: Color,
    // base of every rgba(255,255,255,a) overlay
    val overlay: Color,
    val onBubbleSecondary: Color,
    val selectedSegment: Color,
    val toggleKnob: Color,
    val placeholder: Color,
    val scrim: Color,
    val reviewPillFill: Color,
    val reviewPillText: Color,
)

private val LIGHT_EXTRA_COLORS = ExtraColors(
    divider = DesignTokens.DIVIDER,
    accentLine = DesignTokens.ACCENT_LINE,
    accentStrong = DesignTokens.ACCENT_STRONG,
    danger = DesignTokens.DANGER,
    askFill = DesignTokens.ASK_FILL,
    trackOff = DesignTokens.TRACK_OFF,
    greenText = DesignTokens.PRIMARY,
    heroFill = DesignTokens.PRIMARY,
    onHero = DesignTokens.ON_PRIMARY,
    onHeroSecondary = DesignTokens.SOFT_FILL,
    overlay = DesignTokens.OVERLAY_WHITE,
    onBubbleSecondary = DesignTokens.SOFT_FILL,
    selectedSegment = DesignTokens.SURFACE,
    toggleKnob = DesignTokens.SURFACE,
    placeholder = DesignTokens.TEXT_SECONDARY,
    scrim = DesignTokens.SCRIM,
    reviewPillFill = DesignTokens.REVIEW_PILL_FILL,
    reviewPillText = DesignTokens.REVIEW_PILL_TEXT,
)

// the markup swaps the light accent line for the dark green text colour on lines and chevrons
private val DARK_EXTRA_COLORS = ExtraColors(
    divider = DesignTokens.DARK_DIVIDER,
    accentLine = DesignTokens.DARK_GREEN_TEXT,
    accentStrong = DesignTokens.ACCENT_STRONG,
    danger = DesignTokens.DARK_DANGER,
    askFill = DesignTokens.DARK_TINTED_PANEL,
    trackOff = DesignTokens.DARK_TRACK_OFF,
    greenText = DesignTokens.DARK_GREEN_TEXT,
    heroFill = DesignTokens.DARK_SOFT_FILL,
    onHero = DesignTokens.DARK_TEXT,
    onHeroSecondary = DesignTokens.DARK_TEXT_ON_SOFT_CARD,
    overlay = DesignTokens.OVERLAY_WHITE,
    onBubbleSecondary = DesignTokens.DARK_BUBBLE_TEXT_SECONDARY,
    selectedSegment = DesignTokens.DARK_SELECTED_SEGMENT,
    toggleKnob = DesignTokens.DARK_TEXT,
    placeholder = DesignTokens.DARK_PLACEHOLDER,
    scrim = DesignTokens.DARK_SCRIM,
    reviewPillFill = DesignTokens.DARK_REVIEW_PILL_FILL,
    reviewPillText = DesignTokens.DARK_REVIEW_PILL_TEXT,
)

val LocalExtraColors = staticCompositionLocalOf { LIGHT_EXTRA_COLORS }

// every role is set, because any role left out falls back to material's baseline purple
private val LIGHT_COLOR_SCHEME = lightColorScheme(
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

// the same role list as light, mapped to the slate palette; no role is left at material's default
private val DARK_COLOR_SCHEME = darkColorScheme(
    primary = DesignTokens.DARK_PRIMARY,
    onPrimary = DesignTokens.DARK_ON_PRIMARY,
    primaryContainer = DesignTokens.DARK_SOFT_FILL,
    onPrimaryContainer = DesignTokens.DARK_GREEN_TEXT,
    inversePrimary = DesignTokens.DARK_GREEN_TEXT,
    secondary = DesignTokens.DARK_PRIMARY,
    onSecondary = DesignTokens.DARK_ON_PRIMARY,
    secondaryContainer = DesignTokens.DARK_SOFT_FILL,
    onSecondaryContainer = DesignTokens.DARK_GREEN_TEXT,
    tertiary = DesignTokens.DARK_RECEIVED,
    onTertiary = DesignTokens.DARK_ON_PRIMARY,
    tertiaryContainer = DesignTokens.DARK_SOFT_FILL,
    onTertiaryContainer = DesignTokens.DARK_RECEIVED,
    background = DesignTokens.DARK_BACKGROUND,
    onBackground = DesignTokens.DARK_TEXT,
    surface = DesignTokens.DARK_SURFACE,
    onSurface = DesignTokens.DARK_TEXT,
    surfaceVariant = DesignTokens.DARK_SOFT_FILL,
    onSurfaceVariant = DesignTokens.DARK_TEXT_SECONDARY,
    surfaceTint = DesignTokens.DARK_SURFACE,
    inverseSurface = DesignTokens.DARK_TEXT,
    inverseOnSurface = DesignTokens.DARK_BACKGROUND,
    error = DesignTokens.DARK_WARNING,
    onError = DesignTokens.DARK_ON_PRIMARY,
    errorContainer = DesignTokens.DARK_BACKGROUND,
    onErrorContainer = DesignTokens.DARK_WARNING,
    outline = DesignTokens.DARK_INPUT_BORDER,
    outlineVariant = DesignTokens.DARK_BORDER,
    surfaceBright = DesignTokens.DARK_SURFACE,
    surfaceDim = DesignTokens.DARK_BACKGROUND,
    surfaceContainerLowest = DesignTokens.DARK_SURFACE,
    surfaceContainerLow = DesignTokens.DARK_SURFACE,
    surfaceContainer = DesignTokens.DARK_SURFACE,
    surfaceContainerHigh = DesignTokens.DARK_SURFACE,
    surfaceContainerHighest = DesignTokens.DARK_SOFT_FILL,
)

// the system theme by default, or the one pinned in Settings; both palettes come from DesignTokens
@Composable
fun ExpenseTrackerTheme(isDark: Boolean, content: @Composable () -> Unit) {
    val extra = if (isDark) DARK_EXTRA_COLORS else LIGHT_EXTRA_COLORS
    val scheme = if (isDark) DARK_COLOR_SCHEME else LIGHT_COLOR_SCHEME
    CompositionLocalProvider(LocalExtraColors provides extra) {
        MaterialTheme(colorScheme = scheme, typography = AppTypography, content = content)
    }
}
