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
    // stands in for initials when the payee is a handle like Q30103640@YBL
    val Payee: ImageVector = strokeIcon("Payee", "M16 8a4 4 0 1 1-8 0a4 4 0 1 1 8 0M5 20c0-3.5 3-6 7-6s7 2.5 7 6", 1.8f)
    val Pencil: ImageVector = strokeIcon("Pencil", "M4 20h4L19 9l-4-4L4 16zM13.5 6.5l4 4", 2f)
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
