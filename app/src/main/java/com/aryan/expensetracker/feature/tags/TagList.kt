package com.aryan.expensetracker.feature.tags

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import com.aryan.expensetracker.feature.common.amountColorForType
import com.aryan.expensetracker.feature.common.tabularStyle
import com.aryan.expensetracker.feature.transactions.displayNameOf
import java.time.ZoneId

// what the tag card shows, gathered so its composables stay at two parameters
data class TagListContent(
    val rows: List<TagRow>,
    val mode: TagMode,
    val expandedTag: String?,
    val entries: List<TransactionEntity>,
)

data class TagListCallbacks(val onToggle: (String) -> Unit, val onOpenEntry: (Long) -> Unit)

// markup lines 62-104: one white card, a divider between tags, the open tag's entries under its row
@Composable
fun TagListCard(content: TagListContent, callbacks: TagListCallbacks) {
    val shape = RoundedCornerShape(18.dp)
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().clip(shape).background(colors.surface).border(1.dp, colors.outlineVariant, shape)) {
        for ((index, row) in content.rows.withIndex()) {
            if (index > 0) HorizontalDivider(thickness = 1.dp, color = LocalExtraColors.current.divider)
            val isExpanded = row.tag == content.expandedTag
            TagRowItem(TagRowView(row, formatModeAmount(row.totalPaise, content.mode), isExpanded), callbacks.onToggle)
            if (isExpanded) EntryList(content.entries, callbacks.onOpenEntry)
        }
    }
}

private data class TagRowView(val row: TagRow, val amountText: String, val isExpanded: Boolean)

@Composable
private fun TagRowItem(view: TagRowView, onToggle: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val row = view.row
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = if (view.isExpanded) "Collapse" else "Expand") { onToggle(row.tag) }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(row.tag, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                Text(tagMetaLine(row), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
            Text(view.amountText, style = tabularStyle(MaterialTheme.typography.titleSmall), color = colors.onSurface)
            Icon(
                imageVector = if (view.isExpanded) LineIcons.ChevronUp else LineIcons.ChevronDown,
                contentDescription = null,
                tint = LocalExtraColors.current.greenText,
                modifier = Modifier.size(18.dp),
            )
        }
        ShareBar(row.barPercent, BarStyle(6.dp, colors.primaryContainer, LocalExtraColors.current.accentStrong))
    }
}

@Composable
private fun EntryList(entries: List<TransactionEntity>, onOpenEntry: (Long) -> Unit) {
    Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp)) {
        for (row in entries) EntryLine(row, onOpenEntry)
    }
}

@Composable
private fun EntryLine(row: TransactionEntity, onOpenEntry: (Long) -> Unit) {
    val colors = MaterialTheme.colorScheme
    HorizontalDivider(thickness = 1.dp, color = LocalExtraColors.current.divider)
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { onOpenEntry(row.id) },
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(displayNameOf(row), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(entryMetaOf(row, ZoneId.systemDefault()), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
        Text(
            text = formatEntryAmount(row),
            style = tabularStyle(MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)),
            color = amountColorForType(row.type),
        )
    }
}
