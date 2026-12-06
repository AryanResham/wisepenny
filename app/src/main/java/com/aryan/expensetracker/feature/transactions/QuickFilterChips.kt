package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.feature.common.PillChip

// the quick chips; Cash and Bank appear only once a cash entry exists
@Composable
fun QuickFilterChips(selected: LogFilter, untaggedCount: Int?, hasCash: Boolean, onSelect: (LogFilter) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (filter in visibleFilters(hasCash)) {
            PillChip(chipLabel(filter, untaggedCount), filter == selected) { onSelect(filter) }
        }
    }
}
