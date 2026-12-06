package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

// the note a row came from, quoted, so the user can see why the row says what it says
@Composable
fun NoteFromChatCard(quote: NoteQuote) {
    val colors = MaterialTheme.colorScheme
    val extra = LocalExtraColors.current
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(LineIcons.Chat, contentDescription = null, tint = extra.accentStrong, modifier = Modifier.size(16.dp))
            Text(quote.title, style = MaterialTheme.typography.labelMedium)
        }
        Text(
            text = quote.text,
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
            color = colors.onSurface,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(extra.askFill)
                .drawBehind { drawRect(color = extra.accentLine, size = Size(3.dp.toPx(), size.height)) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
        Text(quote.sentLabel, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    }
}
