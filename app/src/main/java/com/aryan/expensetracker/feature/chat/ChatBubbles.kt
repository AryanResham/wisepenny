package com.aryan.expensetracker.feature.chat

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

private val USER_BUBBLE_SHAPE = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 6.dp, bottomStart = 18.dp)
private val BOT_BUBBLE_SHAPE = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp)

// a day label centred between messages
@Composable
fun DaySeparatorPill(label: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = LocalExtraColors.current.greenText,
            modifier = Modifier
                .padding(vertical = 6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

// the user's own words on the green bubble; swiping a logged note right starts a reply
@Composable
fun UserNoteBubble(line: ChatLine.UserNote, onReply: (Long) -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val bubbleMaxWidth = maxWidth * AppConfig.BUBBLE_MAX_WIDTH_FRACTION
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .semantics {
                    if (line.canReply) {
                        customActions = listOf(CustomAccessibilityAction("Reply") { onReply(line.messageId); true })
                    }
                },
        ) {
            SwipeToReply(isEnabled = line.canReply, onReply = { onReply(line.messageId) }) {
                Column(
                    modifier = Modifier
                        .widthIn(max = bubbleMaxWidth)
                        .clip(USER_BUBBLE_SHAPE)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (line.quote != null) QuoteBlock(line.quote)
                    Text(
                        text = line.text,
                        style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 22.sp),
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Text(
                        text = line.timeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        color = LocalExtraColors.current.onBubbleSecondary,
                        modifier = Modifier.align(Alignment.End),
                    )
                }
            }
        }
    }
}

// the replied-to note inside the bubble: an accent bar on the start edge over a faint white fill
@Composable
private fun QuoteBlock(quote: String) {
    val barColor = LocalExtraColors.current.accentLine
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(LocalExtraColors.current.overlay.copy(alpha = AppConfig.QUOTE_FILL_ALPHA))
            .drawBehind { drawRect(color = barColor, size = Size(3.dp.toPx(), size.height)) }
            .padding(start = 13.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = "Replying to your note",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = LocalExtraColors.current.onBubbleSecondary,
        )
        Text(
            text = quote,
            style = MaterialTheme.typography.bodySmall,
            color = LocalExtraColors.current.onBubbleSecondary,
        )
    }
}

// the bot's short confirmation after a date move or a dropped line, with a check mark
@Composable
fun BotNoteBubble(text: String) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .widthIn(max = maxWidth * AppConfig.BUBBLE_MAX_WIDTH_FRACTION)
                .clip(BOT_BUBBLE_SHAPE)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, BOT_BUBBLE_SHAPE)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = LineIcons.Check,
                contentDescription = null,
                tint = LocalExtraColors.current.accentStrong,
                modifier = Modifier.padding(top = 1.dp).size(18.dp),
            )
            Text(text = text, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp))
        }
    }
}

// what a reply did, in the bot bubble shape; a question or refusal has no check mark and no Undo
@Composable
fun ReplyResultBubble(line: ChatLine.ReplyResult, onUndo: (Long) -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .widthIn(max = maxWidth * AppConfig.BUBBLE_MAX_WIDTH_FRACTION)
                .clip(BOT_BUBBLE_SHAPE)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, BOT_BUBBLE_SHAPE)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!line.isQuestion) {
                Icon(
                    imageVector = LineIcons.Check,
                    contentDescription = null,
                    tint = LocalExtraColors.current.accentStrong,
                    modifier = Modifier.padding(top = 1.dp).size(18.dp),
                )
            }
            Column {
                val fade = if (line.isUndone) AppConfig.UNDONE_CONTENT_ALPHA else 1f
                Text(
                    text = line.text,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                    modifier = Modifier.alpha(fade),
                )
                if (line.isUndone) {
                    Text(
                        text = "Undone.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (line.canUndo) ReplyUndoButton { onUndo(line.editId) }
            }
        }
    }
}

@Composable
private fun ReplyUndoButton(onClick: () -> Unit) {
    Row(
        modifier = Modifier.heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(LineIcons.Undo, contentDescription = null, tint = LocalExtraColors.current.greenText, modifier = Modifier.size(15.dp))
        Text(text = "Undo", style = MaterialTheme.typography.labelMedium, color = LocalExtraColors.current.greenText)
    }
}

// an answer to a question sits on the background, no bubble, as task 08 had it
@Composable
fun AnswerText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
    )
}

// a tool run reads as a quiet italic note; an error takes the warning colour
@Composable
fun QuietLine(text: String, isError: Boolean) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        fontStyle = if (isError) FontStyle.Normal else FontStyle.Italic,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 4.dp),
    )
}

// the quiet reading line breathes while the model works, so a 30 second wait does not look frozen
@Composable
fun PulsingLine(text: String) {
    val transition = rememberInfiniteTransition(label = "reading")
    val pulse by transition.animateFloat(
        initialValue = 1f,
        targetValue = AppConfig.READING_PULSE_MIN_ALPHA,
        animationSpec = infiniteRepeatable(tween(AppConfig.READING_PULSE_MILLIS), RepeatMode.Reverse),
        label = "readingAlpha",
    )
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        fontStyle = FontStyle.Italic,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 4.dp).graphicsLayer { alpha = pulse },
    )
}
