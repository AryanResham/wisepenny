package com.aryan.expensetracker.core.ui.theme

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// the design's outline icons, copied from the svg paths in design-handoff/version 2/screens
object LineIcons {
    val ChevronLeft: ImageVector = strokeIcon("ChevronLeft", "M15 6l-6 6 6 6", 2f)
    val ChevronRight: ImageVector = strokeIcon("ChevronRight", "M9 6l6 6-6 6", 2f)
    val Search: ImageVector = strokeIcon("Search", "M18 11a7 7 0 1 1-14 0a7 7 0 1 1 14 0M20 20l-3.5-3.5", 2f)
    val ListBullets: ImageVector =
        strokeIcon("ListBullets", "M9 6h11M9 12h11M9 18h11M4.5 6h.01M4.5 12h.01M4.5 18h.01", 1.8f)
    val Chat: ImageVector = strokeIcon("Chat", "M4 5h16v11H9l-5 4z", 1.8f)
    // the Settings tab gear from version 4 Main.dc.html: the toothed outline plus a hub circle r=3
    val Gear: ImageVector = strokeIcon(
        "Gear",
        "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73" +
            "l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73" +
            "l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44" +
            "a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39" +
            "a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73" +
            "l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z" +
            "M15 12a3 3 0 1 1-6 0a3 3 0 1 1 6 0",
        1.8f,
    )
    // stands in for initials when the payee is a handle like Q30103640@YBL
    val Payee: ImageVector = strokeIcon("Payee", "M16 8a4 4 0 1 1-8 0a4 4 0 1 1 8 0M5 20c0-3.5 3-6 7-6s7 2.5 7 6", 1.8f)
    val Pencil: ImageVector = strokeIcon("Pencil", "M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4", 2f)
    val Link: ImageVector = strokeIcon("Link", "M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1", 2.2f)
    val Wallet: ImageVector = strokeIcon("Wallet", "M5 6h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2zM14.5 12a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0", 2f)
    // a phone with an arrow across it, for payments made over UPI
    val Upi: ImageVector = strokeIcon("Upi", "M8 3h8a1.5 1.5 0 0 1 1.5 1.5v15a1.5 1.5 0 0 1-1.5 1.5H8a1.5 1.5 0 0 1-1.5-1.5v-15A1.5 1.5 0 0 1 8 3zM9 11.5h6M12.5 8.5l3 3-3 3M10.5 18h3", 1.8f)
    val Bank: ImageVector = strokeIcon("Bank", "M3 10l9-5 9 5M5 10v8M9.5 10v8M14.5 10v8M19 10v8M3 20h18", 2.2f)
    val Alert: ImageVector = strokeIcon("Alert", "M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0M12 7.5v5.5M12 16.5h.01", 2.2f)
    val Undo: ImageVector = strokeIcon("Undo", "M8 6l-4 4 4 4M4 10h11a5 5 0 0 1 0 10h-3", 2f)
    val Send: ImageVector = strokeIcon("Send", "M5 12h13M13 6l6 6-6 6", 2f)
    val Check: ImageVector = strokeIcon("Check", "M5 12.5l4.5 4.5L19 7.5", 2.2f)
    val Reply: ImageVector = strokeIcon("Reply", "M10 6l-6 6 6 6M4 12h10a6 6 0 0 1 6 6", 2f)
    val Close: ImageVector = strokeIcon("Close", "M6 6l12 12M18 6L6 18", 2f)
    val Sliders: ImageVector = strokeIcon(
        "Sliders",
        "M4 7h10M18 7h2M4 17h4M12 17h8M18 7a2 2 0 1 1-4 0a2 2 0 1 1 4 0M12 17a2 2 0 1 1-4 0a2 2 0 1 1 4 0",
        1.8f,
    )
    // the theme switch's knob: a sun (light) with a ring r=4 and eight rays, a crescent moon (dark)
    val Sun: ImageVector = strokeIcon(
        "Sun",
        "M16 12a4 4 0 1 1-8 0a4 4 0 1 1 8 0M12 2.5V5M12 19v2.5M2.5 12H5M19 12h2.5" +
            "M5.3 5.3l1.75 1.75M16.95 16.95l1.75 1.75M5.3 18.7l1.75-1.75M16.95 7.05l1.75-1.75",
        2f,
    )
    val Moon: ImageVector = strokeIcon("Moon", "M20 14.5A8 8 0 1 1 9.5 4a6.5 6.5 0 0 0 10.5 10.5z", 2f)
    val ChevronUp: ImageVector = strokeIcon("ChevronUp", "M6 15l6-6 6 6", 2f)
    val ChevronDown: ImageVector = strokeIcon("ChevronDown", "M6 9l6 6 6-6", 2f)
    // Chat.dc.html's three dots are filled circles of radius 1.6, not strokes
    val MoreDots: ImageVector = fillIcon(
        "MoreDots",
        "M3.4 12a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0" +
            "M10.4 12a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0" +
            "M17.4 12a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0",
    )
}

// a 24x24 stroke-only vector from svg path data, drawn the way the design's svgs are
private fun strokeIcon(name: String, pathData: String, strokeWidth: Float): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(pathData),
        fill = null,
        stroke = SolidColor(DesignTokens.TEXT),
        strokeLineWidth = strokeWidth,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
    ).build()

// a 24x24 filled vector from svg path data; Icon's tint recolours it like the stroke icons
private fun fillIcon(name: String, pathData: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).addPath(
        pathData = addPathNodes(pathData),
        fill = SolidColor(DesignTokens.TEXT),
    ).build()
