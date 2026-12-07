package com.aryan.expensetracker.feature.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

private const val HAIRLINE_FADE_START = 0.18f
private const val HAIRLINE_FADE_END = 0.82f

// the words of a page header; pill is the small "N to review" tag beside the title, null for none
data class HeaderText(val title: String, val note: String, val pill: String? = null)

// HANDOFF "Page header": the one header Log, Chat and Settings share, on the page colour, with its hairline under it
@Composable
fun PageHeader(text: HeaderText, actions: (@Composable RowScope.() -> Unit)? = null) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().background(colors.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = AppConfig.PAGE_HEADER_TOP_DP.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            // the weight lets a long note ellipsize instead of pushing the buttons off the edge
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                TitleLine(text)
                Text(
                    text = text.note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (actions != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), content = actions)
            }
        }
        Hairline()
    }
}

// a 20dp page-colour-to-clear strip laid over the top of a scroller, so content dissolves under the header
@Composable
fun TopFade(modifier: Modifier = Modifier) {
    val page = MaterialTheme.colorScheme.background
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(20.dp)
            .background(Brush.verticalGradient(listOf(page, page.copy(alpha = 0f)))),
    )
}

@Composable
private fun TitleLine(text: HeaderText) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = text.title,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        val pill = text.pill
        if (pill != null) ReviewPill(pill)
    }
}

// Chat.dc.html line 31: 11/600 on a soft green tint
@Composable
private fun ReviewPill(label: String) {
    val extra = LocalExtraColors.current
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
        color = extra.reviewPillText,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(extra.reviewPillFill)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

// 1dp inset 20dp each side, fading to clear at both ends
@Composable
private fun Hairline() {
    val line = MaterialTheme.colorScheme.outline
    val clear = line.copy(alpha = 0f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .height(1.dp)
            .background(
                Brush.horizontalGradient(
                    0f to clear,
                    HAIRLINE_FADE_START to line,
                    HAIRLINE_FADE_END to line,
                    1f to clear,
                ),
            ),
    )
}
