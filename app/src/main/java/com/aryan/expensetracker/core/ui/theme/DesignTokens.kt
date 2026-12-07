package com.aryan.expensetracker.core.ui.theme

import androidx.compose.ui.graphics.Color

// version 4 HANDOFF tokens, light and dark; no other file may write a hex colour
object DesignTokens {
    val BACKGROUND: Color = Color(0xFFFAFBF5)
    val SURFACE: Color = Color(0xFFFFFFFF)
    val BORDER: Color = Color(0xFFE6EAD6)
    val INPUT_BORDER: Color = Color(0xFFDDE3C8)
    val DIVIDER: Color = Color(0xFFEEF1E2)
    val PRIMARY: Color = Color(0xFF52694B)
    val ON_PRIMARY: Color = Color(0xFFFFFFFF)
    val SOFT_FILL: Color = Color(0xFFEDF1D6)
    // accents fail text contrast, so they are for lines and icons only
    val ACCENT_LINE: Color = Color(0xFF9DC08B)
    val ACCENT_STRONG: Color = Color(0xFF609966)
    val TEXT: Color = Color(0xFF263022)
    val TEXT_SECONDARY: Color = Color(0xFF5B6B55)
    val RECEIVED: Color = Color(0xFF3F7446)
    val WARNING: Color = Color(0xFF7A4A12)
    // the destructive action's red, from Txn.dc.html "Delete transaction"
    val DANGER: Color = Color(0xFF9A2F1F)
    // the ask block under a note card, from Chat.dc.html; reserved for phase 3 by task 11
    val ASK_FILL: Color = Color(0xFFF6F8EC)
    // switch track when off (Balance.dc.html)
    val TRACK_OFF: Color = Color(0xFFC9D1B5)
    // the filters sheet's dim: the text colour at 45%, as the design's rgba(38,48,34,.45)
    val SCRIM: Color = Color(0x73263022)
    // white overlays (quote fill, scope pill, card hairline) are white in both themes
    val OVERLAY_WHITE: Color = Color(0xFFFFFFFF)
    // the Chat header's "N to review" pill: rgba(82,105,75,0.12) behind #40513B text
    val REVIEW_PILL_FILL: Color = Color(0x1F52694B)
    val REVIEW_PILL_TEXT: Color = Color(0xFF40513B)

    // dark: HANDOFF "Dark mode"; the off-track is from BalanceDark.dc.html
    val DARK_BACKGROUND: Color = Color(0xFF0F1418)
    val DARK_SURFACE: Color = Color(0xFF171E24)
    val DARK_SOFT_FILL: Color = Color(0xFF222B33)
    val DARK_SELECTED_SEGMENT: Color = Color(0xFF2E3A44)
    val DARK_BORDER: Color = Color(0xFF1E262D)
    val DARK_INPUT_BORDER: Color = Color(0xFF2A343C)
    val DARK_DIVIDER: Color = Color(0xFF1B2228)
    val DARK_TINTED_PANEL: Color = Color(0xFF131A1F)
    val DARK_TEXT: Color = Color(0xFFE4E9ED)
    val DARK_TEXT_SECONDARY: Color = Color(0xFFA0AAB3)
    val DARK_PLACEHOLDER: Color = Color(0xFF78838C)
    val DARK_TEXT_ON_SOFT_CARD: Color = Color(0xFFB6BFC7)
    val DARK_PRIMARY: Color = Color(0xFF6E9470)
    val DARK_ON_PRIMARY: Color = Color(0xFF0F1418)
    val DARK_BUBBLE_TEXT_SECONDARY: Color = Color(0xFF38463A)
    val DARK_GREEN_TEXT: Color = Color(0xFF8DB38C)
    val DARK_RECEIVED: Color = Color(0xFF7FC98A)
    val DARK_WARNING: Color = Color(0xFFE0A85A)
    val DARK_DANGER: Color = Color(0xFFF08A7A)
    val DARK_TRACK_OFF: Color = Color(0xFF36424B)
    // rgba(0,0,0,0.62)
    val DARK_SCRIM: Color = Color(0x9E000000)
    // rgba(141,179,140,0.18) behind #A9CBA8 text
    val DARK_REVIEW_PILL_FILL: Color = Color(0x2E8DB38C)
    val DARK_REVIEW_PILL_TEXT: Color = Color(0xFFA9CBA8)

    // system bars draw nothing behind themselves; the screen's own background shows through
    val SYSTEM_BAR_SCRIM: Int = android.graphics.Color.TRANSPARENT
}
