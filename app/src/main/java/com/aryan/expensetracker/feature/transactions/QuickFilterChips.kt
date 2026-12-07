package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import com.aryan.expensetracker.feature.common.PillChip

data class ChipRowState(val selected: LogFilter, val untaggedCount: Int?, val hasCash: Boolean, val isFiltered: Boolean)

data class ChipRowActions(val onSelect: (LogFilter) -> Unit, val onOpenFilters: () -> Unit)

// Main.dc.html lines 71-80: the chips scroll sideways, the round filters button stays fixed at the end
@Composable
fun QuickFilterChips(state: ChipRowState, actions: ChipRowActions) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // Cash and Bank appear only once a cash entry exists
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
                .padding(top = 2.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (filter in visibleFilters(state.hasCash)) {
                PillChip(chipLabel(filter, state.untaggedCount), filter == state.selected) { actions.onSelect(filter) }
            }
        }
        FilterButton(state.isFiltered, actions.onOpenFilters)
    }
}

// off is outlined like the month arrows; on is PillChip's selected look, so no new colour is needed
@Composable
private fun FilterButton(isFiltered: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fill = if (isFiltered) colors.primary else colors.surface
    val borderColor = if (isFiltered) colors.primary else colors.outline
    val iconColor = if (isFiltered) colors.onPrimary else LocalExtraColors.current.greenText
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, borderColor, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = "Search and filters"
                if (isFiltered) stateDescription = "Filters on"
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(LineIcons.Sliders, contentDescription = null, tint = iconColor, modifier = Modifier.size(20.dp))
    }
}
