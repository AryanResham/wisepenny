package com.aryan.expensetracker.feature.chat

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

private const val INPUT_PLACEHOLDER = "120 chai, 80 auto to college"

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

// the strip above the box while replying, the router's hint line, then the box and the send button
@Composable
fun ChatInputBar(state: InputState, actions: InputActions) {
    Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
        if (state.replyQuote != null) ReplyStrip(state.replyQuote, actions.onCancelReply)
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

@Composable
private fun ReplyStrip(quote: String, onCancel: () -> Unit) {
    val barColor = LocalExtraColors.current.accentLine
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(LocalExtraColors.current.askFill)
            .drawBehind { drawRect(color = barColor, size = Size(3.dp.toPx(), size.height)) }
            .padding(start = 16.dp, end = 16.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Replying to your note",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = quote,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier.size(44.dp).clickable(role = Role.Button, onClick = onCancel),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = "Cancel reply",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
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
            .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        BasicTextField(
            value = state.draft,
            onValueChange = actions.onDraftChange,
            enabled = state.isEnabled,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(scheme.primary),
            maxLines = AppConfig.CHAT_INPUT_MAX_LINES,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .background(scheme.surface, boxShape)
                .border(1.dp, scheme.outline, boxShape)
                .padding(horizontal = 18.dp, vertical = 13.dp),
            decorationBox = { innerField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (state.draft.isEmpty()) {
                        Text(
                            text = INPUT_PLACEHOLDER,
                            style = MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                    innerField()
                }
            },
        )
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (canSend) scheme.primary else scheme.primary.copy(alpha = AppConfig.DISABLED_CONTENT_ALPHA))
                .clickable(enabled = canSend, role = Role.Button, onClick = actions.onSend),
            contentAlignment = Alignment.Center,
        ) {
            Icon(LineIcons.Send, contentDescription = "Send", tint = scheme.onPrimary, modifier = Modifier.size(20.dp))
        }
    }
}
