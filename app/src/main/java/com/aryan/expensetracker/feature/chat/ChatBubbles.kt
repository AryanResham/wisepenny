package com.aryan.expensetracker.feature.chat

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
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
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .padding(vertical = 6.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

// the user's own words on the green bubble; a long-press on a logged note starts a dated reply
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UserNoteBubble(line: ChatLine.UserNote, onReply: (Long) -> Unit) {
    val replyModifier = if (line.canReply) {
        Modifier.combinedClickable(
            onClick = {},
            onLongClick = { onReply(line.messageId) },
            onLongClickLabel = "Reply with a date",
        )
    } else {
        Modifier
    }
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .widthIn(max = maxWidth * AppConfig.BUBBLE_MAX_WIDTH_FRACTION)
                .clip(USER_BUBBLE_SHAPE)
                .background(MaterialTheme.colorScheme.primary)
                .then(replyModifier)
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
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.align(Alignment.End),
            )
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
            .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = AppConfig.QUOTE_FILL_ALPHA))
            .drawBehind { drawRect(color = barColor, size = Size(3.dp.toPx(), size.height)) }
            .padding(start = 13.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = "Replying to your note",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primaryContainer,
        )
        Text(
            text = quote,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.primaryContainer,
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
