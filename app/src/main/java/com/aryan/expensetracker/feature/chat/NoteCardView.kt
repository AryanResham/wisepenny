package com.aryan.expensetracker.feature.chat

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import com.aryan.expensetracker.feature.common.tabularStyle

private val CARD_SHAPE = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp)
private val RETRY_CHOICE = AskChoice("Retry", "", null, true)

data class NoteCardActions(
    val onChoice: (Long, AskChoice) -> Unit,  // itemId, choice
    val onUndo: (Long) -> Unit,
    val onRestore: (Long) -> Unit,
    val onRetry: (Long) -> Unit,
    val onOpen: (Long) -> Unit,               // transaction id
)

// the bot's answer to a note: what was matched or added, what still needs a decision, and a way back
@Composable
fun NoteCardView(card: NoteCard, actions: NoteCardActions) {
    Column(
        modifier = Modifier
            .fillMaxWidth(AppConfig.NOTE_CARD_WIDTH_FRACTION)
            .clip(CARD_SHAPE)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CARD_SHAPE),
    ) {
        CardHead(card)
        if (card.items.isNotEmpty()) {
            CardDivider()
            ItemsBlock(card, actions.onOpen)
        }
        if (card.ask != null) {
            ChoiceBlock(card.ask.text, card.ask.choices) { choice -> actions.onChoice(card.ask.itemId, choice) }
        }
        if (card.failure != null) {
            ChoiceBlock(card.failure, listOf(RETRY_CHOICE)) { actions.onRetry(card.messageId) }
        }
        if (card.items.isNotEmpty()) CardFooter(card, actions)
    }
}

@Composable
private fun CardDivider() {
    HorizontalDivider(thickness = 1.dp, color = LocalExtraColors.current.divider)
}

@Composable
private fun CardHead(card: NoteCard) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(LineIcons.Link, contentDescription = null, tint = LocalExtraColors.current.greenText, modifier = Modifier.size(16.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(text = card.title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp))
            if (card.dateLine.isNotBlank()) {
                Text(
                    text = card.dateLine,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (card.totalText.isNotBlank()) {
            Text(
                text = card.totalText,
                style = tabularStyle(MaterialTheme.typography.titleSmall),
                textDecoration = if (card.isUndone) TextDecoration.LineThrough else null,
            )
        }
    }
}

@Composable
private fun ItemsBlock(card: NoteCard, onOpen: (Long) -> Unit) {
    val fade = if (card.isUndone) AppConfig.UNDONE_CONTENT_ALPHA else 1f
    Column(modifier = Modifier.fillMaxWidth().alpha(fade).padding(vertical = 4.dp)) {
        for (line in card.items) ItemRow(line, onOpen)
    }
}

@Composable
private fun ItemRow(line: NoteItemLine, onOpen: (Long) -> Unit) {
    val openId = line.openTransactionId
    val rowClick = if (openId != null) Modifier.clickable { onOpen(openId) } else Modifier
    val strike = if (line.status == ItemStatus.SKIPPED) TextDecoration.LineThrough else null
    // an entry a reply just changed fades its fill in and out; the flag clears itself after a moment
    val flashFill = LocalExtraColors.current.askFill
    val fill by animateColorAsState(
        targetValue = if (line.isHighlighted) flashFill else flashFill.copy(alpha = 0f),
        animationSpec = tween(AppConfig.REPLY_HIGHLIGHT_FADE_MILLIS),
        label = "itemHighlight",
    )
    Row(
        modifier = Modifier.fillMaxWidth().background(fill).then(rowClick).padding(horizontal = 14.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = line.tagLabel,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            color = LocalExtraColors.current.greenText,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .width(72.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(vertical = 3.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = line.description,
                style = MaterialTheme.typography.bodySmall,
                textDecoration = strike,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            MetaRow(line)
        }
        Text(
            text = line.amountText,
            style = tabularStyle(MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)),
            color = if (line.isCredit) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
            textDecoration = strike,
        )
    }
}

@Composable
private fun MetaRow(line: NoteItemLine) {
    val color = if (line.isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    val icon = metaIconOf(line.status)
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(12.dp))
        Text(
            text = line.meta,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (line.isWarning) FontWeight.SemiBold else null,
            ),
            color = color,
        )
    }
}

private fun metaIconOf(status: ItemStatus): ImageVector? = when (status) {
    ItemStatus.MATCHED -> LineIcons.Link
    ItemStatus.CASH -> LineIcons.Wallet
    ItemStatus.BANK -> LineIcons.Bank
    ItemStatus.ASKING -> LineIcons.Alert
    ItemStatus.SKIPPED -> null
}

// the shared block under the items: a question or a failure, and the pills that answer it
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceBlock(text: String, choices: List<AskChoice>, onPick: (AskChoice) -> Unit) {
    CardDivider()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(LocalExtraColors.current.askFill)
            .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (choice in choices) ChoicePill(choice) { onPick(choice) }
        }
    }
}

@Composable
private fun ChoicePill(choice: AskChoice, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(if (choice.isPrimary) scheme.primary else scheme.surface)
            .border(1.dp, if (choice.isPrimary) scheme.primary else scheme.outline, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = choice.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (choice.isPrimary) scheme.onPrimary else LocalExtraColors.current.greenText,
        )
    }
}

// Undo takes the whole width because the design's Edit half is not built yet
@Composable
private fun CardFooter(card: NoteCard, actions: NoteCardActions) {
    CardDivider()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 44.dp)
            .clickable(role = Role.Button) {
                if (card.isUndone) actions.onRestore(card.messageId) else actions.onUndo(card.messageId)
            },
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(LineIcons.Undo, contentDescription = null, tint = LocalExtraColors.current.greenText, modifier = Modifier.size(15.dp))
        Text(
            text = if (card.isUndone) "Restore" else "Undo",
            style = MaterialTheme.typography.labelMedium,
            color = LocalExtraColors.current.greenText,
        )
    }
}
