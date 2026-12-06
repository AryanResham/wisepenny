package com.aryan.expensetracker.core.ui.theme

import androidx.compose.ui.graphics.Color

// every colour from the version 2 HANDOFF "Design tokens"; no other file may write a hex colour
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
    // system bars draw nothing behind themselves; the screen's own background shows through
    val SYSTEM_BAR_SCRIM: Int = android.graphics.Color.TRANSPARENT
}
