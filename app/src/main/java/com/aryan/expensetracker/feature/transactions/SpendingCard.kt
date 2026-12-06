package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.money.formatRupees
import com.aryan.expensetracker.core.money.formatTypedRupees
import com.aryan.expensetracker.feature.common.MonthSummary
import com.aryan.expensetracker.feature.common.formatMonthName
import com.aryan.expensetracker.feature.common.tabularStyle

// which chip is active and whether cash exists, so the card can name its scope and show the cash column
data class CardScope(val filter: LogFilter, val hasCash: Boolean)

// the month's spend at a glance; it always covers the whole month, whatever chip or search is active
@Composable
fun SpendingCard(summary: MonthSummary, scope: CardScope) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(colors.primary)
            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Spent in ${formatMonthName(summary.month)}",
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = colors.primaryContainer,
            )
            if (scope.hasCash) ScopePill(scopeLabelOf(scope.filter))
        }
        Text(
            text = formatRupees(scopedSpentPaise(summary, scope.filter)),
            style = tabularStyle(MaterialTheme.typography.displaySmall),
            color = colors.onPrimary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CardFigure("Bank", formatRupees(summary.bankSpentPaise), Modifier.weight(1f))
            if (scope.hasCash) CardFigure("Cash", formatRupees(summary.cashSpentPaise), Modifier.weight(1f))
            CardFigure("Received", receivedText(summary.receivedPaise), Modifier.weight(1f))
            // without cash the third slot stays empty, so columns keep the design's widths
            if (!scope.hasCash) Spacer(modifier = Modifier.weight(1f))
        }
    }
}

// names what the big number covers; white on a faint white fill, from the markup's rgba overlay
@Composable
private fun ScopePill(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.onPrimary.copy(alpha = AppConfig.SCOPE_PILL_ALPHA))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

@Composable
private fun CardFigure(label: String, value: String, modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primaryContainer)
        Text(value, style = tabularStyle(MaterialTheme.typography.titleSmall), color = MaterialTheme.colorScheme.onPrimary, maxLines = 1)
    }
}

// a plus only on money that actually came in; zero is just zero
private fun receivedText(receivedPaise: Long): String {
    if (receivedPaise <= 0L) return formatRupees(0L)
    return formatTypedRupees(receivedPaise, AppConfig.TYPE_RECEIVED)
}
