package com.aryan.expensetracker.feature.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

@Composable
fun TagPill(tag: String) {
    Text(
        text = tag,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

// untagged is shown, not hidden: a dashed outline reads as "still to do" without shouting
@Composable
fun UntaggedPill() {
    Text(
        text = "Untagged",
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
        color = LocalExtraColors.current.greenText,
        maxLines = 1,
        modifier = Modifier
            .dashedOutline(LocalExtraColors.current.accentStrong)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

// compose has no dashed border modifier, so the outline is drawn by hand, inset by half the stroke
private fun Modifier.dashedOutline(color: Color): Modifier = drawBehind {
    val strokeWidth = 1.dp.toPx()
    val dashes = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))
    drawRoundRect(
        color = color,
        topLeft = Offset(strokeWidth / 2, strokeWidth / 2),
        size = Size(size.width - strokeWidth, size.height - strokeWidth),
        cornerRadius = CornerRadius(6.dp.toPx()),
        style = Stroke(width = strokeWidth, pathEffect = dashes),
    )
}
