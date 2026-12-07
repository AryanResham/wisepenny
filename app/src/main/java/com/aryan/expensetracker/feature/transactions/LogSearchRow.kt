package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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

data class SearchRowActions(val onQueryChange: (String) -> Unit, val onOpenFilters: () -> Unit)

// Main.dc.html lines 40-49: search takes the width, the 48dp filter button sits at its end
@Composable
fun LogSearchRow(query: String, isFiltered: Boolean, actions: SearchRowActions) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchField(query, actions.onQueryChange, Modifier.weight(1f))
        FilterButton(isFiltered, actions.onOpenFilters)
    }
}

// off is outlined like the search box; on is PillChip's selected look, so no new colour is needed
@Composable
private fun FilterButton(isFiltered: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    val fill = if (isFiltered) colors.primary else colors.surface
    val borderColor = if (isFiltered) colors.primary else colors.outline
    val iconColor = if (isFiltered) colors.onPrimary else LocalExtraColors.current.greenText
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(shape)
            .background(fill)
            .border(1.dp, borderColor, shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = "More filters"
                if (isFiltered) stateDescription = "Filters on"
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(LineIcons.Sliders, contentDescription = null, tint = iconColor, modifier = Modifier.size(20.dp))
    }
}
