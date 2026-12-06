package com.aryan.expensetracker.feature.recurring

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import com.aryan.expensetracker.feature.common.tabularStyle

// the recurring charges in one white card, like a day in the log; tapping a row opens its label dialog
@Composable
fun ChargeList(rows: List<ChargeRowText>, onOpen: (ChargeRowText) -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
    ) {
        for ((index, row) in rows.withIndex()) {
            if (index > 0) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = LocalExtraColors.current.divider,
                    modifier = Modifier.padding(start = 16.dp),
                )
            }
            ChargeRow(row, onClick = { onOpen(row) })
        }
    }
}

@Composable
private fun ChargeRow(row: ChargeRowText, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = row.label,
                style = MaterialTheme.typography.titleSmall,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(row.metaLine, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = row.amountText,
                style = tabularStyle(MaterialTheme.typography.titleSmall),
                color = colors.onSurface,
            )
            if (row.priceChangeText != null) {
                Text(row.priceChangeText, style = MaterialTheme.typography.labelSmall, color = colors.error)
            }
        }
    }
}
