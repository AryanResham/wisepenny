package com.aryan.expensetracker.feature.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

private const val INPUT_PLACEHOLDER = "Amount, date and description"

data class InputState(
    val draft: String,
    val isEnabled: Boolean,
    val replyQuote: String?,   // non-null while replying to a note
    val hint: String?,         // a router refusal, shown until the next send or edit
)

data class InputActions(
    val onDraftChange: (String) -> Unit,
    val onSend: () -> Unit,
    val onCancelReply: () -> Unit,
)

// the quote chip above the box while replying, the router's hint line, then the box and the send button
@Composable
fun ChatInputBar(state: InputState, actions: InputActions) {
    // the last quote is kept so the text does not vanish while the chip slides out
    var lastQuote by remember { mutableStateOf("") }
    if (state.replyQuote != null) lastQuote = state.replyQuote
    Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        AnimatedVisibility(
            visible = state.replyQuote != null,
            enter = slideInVertically { it / 2 } + fadeIn(tween(AppConfig.REPLY_CHIP_ANIM_MILLIS)),
            exit = slideOutVertically { it / 2 } + fadeOut(tween(AppConfig.REPLY_CHIP_ANIM_MILLIS)),
        ) {
            ReplyChip(lastQuote, actions.onCancelReply)
        }
        if (state.hint != null) {
            Text(
                text = state.hint,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 20.dp, top = 6.dp),
            )
        }
        InputRow(state, actions)
    }
}

// one slim line: a thin accent bar, the quoted note, a small X; part of the column, so it never covers the list
@Composable
private fun ReplyChip(quote: String, onCancel: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val barColor = LocalExtraColors.current.accentLine
    val chipShape = RoundedCornerShape(10.dp)
    Row(modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(chipShape)
                .background(scheme.surface)
                .border(1.dp, scheme.outlineVariant, chipShape)
                .drawBehind { drawRect(color = barColor, size = Size(3.dp.toPx(), size.height)) }
                .padding(start = 11.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = quote,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier.size(36.dp).clickable(role = Role.Button, onClick = onCancel),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = LineIcons.Close,
                    contentDescription = "Cancel reply",
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

// Enter is a newline here; only the send button sends, because real notes run over several lines
@Composable
private fun InputRow(state: InputState, actions: InputActions) {
    val scheme = MaterialTheme.colorScheme
    val boxShape = RoundedCornerShape(24.dp)
    val canSend = state.isEnabled && state.draft.isNotBlank()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        BasicTextField(
            value = state.draft,
            onValueChange = actions.onDraftChange,
            enabled = state.isEnabled,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(LocalExtraColors.current.greenText),
            maxLines = AppConfig.CHAT_INPUT_MAX_LINES,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .background(scheme.surface, boxShape)
                .border(1.dp, scheme.outline, boxShape)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            decorationBox = { innerField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (state.draft.isEmpty()) {
                        Text(
                            text = INPUT_PLACEHOLDER,
                            style = MaterialTheme.typography.bodyLarge,
                            color = LocalExtraColors.current.placeholder,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerField()
                }
            },
        )
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(if (canSend) scheme.primary else scheme.primary.copy(alpha = AppConfig.DISABLED_CONTENT_ALPHA))
                .clickable(enabled = canSend, role = Role.Button, onClick = actions.onSend),
            contentAlignment = Alignment.Center,
        ) {
            Icon(LineIcons.Send, contentDescription = "Send", tint = scheme.onPrimary, modifier = Modifier.size(20.dp))
        }
    }
}
