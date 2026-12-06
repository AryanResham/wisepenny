package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.money.formatTypedRupees
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import com.aryan.expensetracker.feature.common.TagPill
import com.aryan.expensetracker.feature.common.UntaggedPill
import com.aryan.expensetracker.feature.common.amountColorForType
import com.aryan.expensetracker.feature.common.tabularStyle
import java.time.ZoneId

data class RowSelection(val isActive: Boolean, val isSelected: Boolean)

data class RowActions(val onTap: () -> Unit, val onLongPress: () -> Unit)

// avatar, name over pill and meta, then the signed amount and a chevron; tap opens, long-press selects
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TransactionRow(row: TransactionEntity, selection: RowSelection, actions: RowActions) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selection.isSelected) colors.primaryContainer else colors.surface)
            .combinedClickable(onClick = actions.onTap, onLongClick = actions.onLongPress)
            .heightIn(min = 68.dp)
            .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RowAvatar(avatarInitialsOf(row), row.entrySource == AppConfig.ENTRY_CASH, selection)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = displayNameOf(row),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                val pill = pillTagOf(row)
                if (pill != null) TagPill(pill) else UntaggedPill()
                Text(
                    text = metaLineOf(row, ZoneId.systemDefault()),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = formatTypedRupees(row.amountPaise, row.type),
                style = tabularStyle(MaterialTheme.typography.titleSmall),
                color = amountColorForType(row.type),
                maxLines = 1,
                softWrap = false,
            )
            Icon(
                imageVector = LineIcons.ChevronRight,
                contentDescription = null,
                tint = LocalExtraColors.current.accentLine,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
