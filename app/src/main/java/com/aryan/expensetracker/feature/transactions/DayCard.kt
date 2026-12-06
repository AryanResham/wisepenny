package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.money.formatRupees
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import com.aryan.expensetracker.feature.common.dayHeaderText
import com.aryan.expensetracker.feature.common.tabularStyle
import java.time.LocalDate

data class DayCardCallbacks(
    val onOpen: (TransactionEntity) -> Unit,
    val onToggleSelection: (Long) -> Unit,
    val onLongPress: (Long) -> Unit,
)

// one day: a quiet header with the day's spend, then its rows in a single white card
@Composable
fun DayCard(group: DayRows, selectedIds: Set<Long>, callbacks: DayCardCallbacks) {
    val shape = RoundedCornerShape(18.dp)
    val isSelecting = selectedIds.isNotEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DayHeader(group)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        ) {
            for ((index, row) in group.rows.withIndex()) {
                if (index > 0) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = LocalExtraColors.current.divider,
                        modifier = Modifier.padding(start = 72.dp),
                    )
                }
                TransactionRow(
                    row = row,
                    selection = RowSelection(isSelecting, selectedIds.contains(row.id)),
                    actions = RowActions(
                        onTap = { if (isSelecting) callbacks.onToggleSelection(row.id) else callbacks.onOpen(row) },
                        onLongPress = { callbacks.onLongPress(row.id) },
                    ),
                )
            }
        }
    }
}

@Composable
private fun DayHeader(group: DayRows) {
    val header = dayHeaderText(group.epochDay, LocalDate.now())
    val daySpend = daySpendPaise(group.rows)
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(header.day, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            text = " · ${header.date}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (daySpend > 0L) {
            Text(
                text = "${formatRupees(daySpend)} spent",
                style = tabularStyle(MaterialTheme.typography.bodySmall),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
