package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.money.formatTypedRupees
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import com.aryan.expensetracker.feature.common.UntaggedPill
import com.aryan.expensetracker.feature.common.amountColorForType
import com.aryan.expensetracker.feature.common.tabularStyle
import java.time.ZoneId

data class DetailViewActions(val onBack: () -> Unit, val onEdit: () -> Unit)

// an icon in a 44dp circle target, with the words a screen reader says
private data class TopIcon(val icon: ImageVector, val size: Dp, val description: String)

private val BACK_ICON = TopIcon(LineIcons.ChevronLeft, 22.dp, "Back to log")
private val EDIT_ICON = TopIcon(LineIcons.Pencil, 20.dp, "Edit transaction")

// view mode: who and how much at the top, the facts in one card, the bank's own words below
@Composable
fun DetailView(row: TransactionEntity, quote: NoteQuote?, actions: DetailViewActions) {
    val zone = remember { ZoneId.systemDefault() }
    Column(modifier = Modifier.fillMaxSize()) {
        DetailTopBar(actions)
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Hero(row)
            DetailsCard(detailLinesOf(row, zone))
            if (quote != null) NoteFromChatCard(quote)
            if (row.entrySource == AppConfig.ENTRY_SMS && row.rawMessage.isNotBlank()) {
                OriginalSmsCard(row.rawMessage)
            }
        }
        EditBar(actions.onEdit)
    }
}

@Composable
private fun DetailTopBar(actions: DetailViewActions) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TopBarIcon(BACK_ICON, actions.onBack)
        Text("Transaction", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        TopBarIcon(EDIT_ICON, actions.onEdit)
    }
}

@Composable
private fun TopBarIcon(spec: TopIcon, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = spec.description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(spec.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(spec.size))
    }
}

// avatar, signed amount, name and the tag pill, centred
@Composable
private fun Hero(row: TransactionEntity) {
    val colors = MaterialTheme.colorScheme
    val initials = avatarInitialsOf(row)
    val pill = pillTagOf(row)
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier.size(56.dp).clip(CircleShape).background(colors.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (initials != null) {
                Text(initials, style = MaterialTheme.typography.titleSmall.copy(fontSize = 16.sp), color = colors.primary)
            } else {
                Icon(LineIcons.Payee, contentDescription = null, tint = colors.primary, modifier = Modifier.size(24.dp))
            }
        }
        val amountStyle = tabularStyle(MaterialTheme.typography.displaySmall)
        Text(formatTypedRupees(row.amountPaise, row.type), style = amountStyle, color = amountColorForType(row.type))
        Text(
            text = displayNameOf(row),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Medium),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (pill != null) HeroPill(pill) else UntaggedPill()
    }
}

@Composable
private fun HeroPill(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

// one label and value per line, a hairline between lines
@Composable
private fun DetailsCard(lines: List<DetailLine>) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier.fillMaxWidth().clip(shape).background(colors.surface)
            .border(1.dp, colors.outlineVariant, shape).padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        for ((index, line) in lines.withIndex()) {
            if (index > 0) HorizontalDivider(color = LocalExtraColors.current.divider)
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(line.label, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                val valueStyle = tabularStyle(MaterialTheme.typography.labelLarge)
                Text(line.value, Modifier.weight(1f), colors.onSurface, style = valueStyle, textAlign = TextAlign.End)
            }
        }
    }
}

// the one big button; the top bar's pencil does the same thing
@Composable
private fun EditBar(onEdit: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    HorizontalDivider(color = colors.outlineVariant)
    Box(modifier = Modifier.fillMaxWidth().background(colors.surface).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(52.dp).clip(CircleShape).background(colors.primary)
                .clickable(role = Role.Button, onClick = onEdit),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(LineIcons.Pencil, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(18.dp))
            Text("Edit", style = MaterialTheme.typography.titleSmall.copy(fontSize = 16.sp), color = colors.onPrimary)
        }
    }
}
