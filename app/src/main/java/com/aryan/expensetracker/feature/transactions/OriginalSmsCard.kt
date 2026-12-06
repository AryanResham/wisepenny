package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.config.AppConfig

// the bank's text, kept so a row can always be checked against what actually arrived
@Composable
fun OriginalSmsCard(message: String) {
    var isExpanded by remember(message) { mutableStateOf(false) }
    var isClipped by remember(message) { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(text = "Original SMS", style = MaterialTheme.typography.labelMedium)
        SelectionContainer {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = if (isExpanded) Int.MAX_VALUE else AppConfig.RAW_MESSAGE_COLLAPSED_LINES,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { layout -> isClipped = layout.hasVisualOverflow },
            )
        }
        // a short message needs no toggle, so the control appears only once text is actually hidden
        if (isClipped || isExpanded) {
            TextButton(onClick = { isExpanded = !isExpanded }) {
                Text(if (isExpanded) "Show less" else "Show more")
            }
        }
    }
}
