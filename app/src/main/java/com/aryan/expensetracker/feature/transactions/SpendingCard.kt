package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.money.formatRupees
import com.aryan.expensetracker.core.money.formatTypedRupees
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import com.aryan.expensetracker.feature.common.MonthSummary
import com.aryan.expensetracker.feature.common.formatMonthName
import com.aryan.expensetracker.feature.common.tabularStyle

// which chip is active and whether cash exists, so the card can name its scope and show the cash column
data class CardScope(val filter: LogFilter, val hasCash: Boolean)

// everything the card draws; rangeLabel is set only while a custom date range replaces the month
data class SpendingCardContent(val summary: MonthSummary, val scope: CardScope, val rangeLabel: String?)

// the window's spend at a glance: the month or a custom range, whatever chip, search or sheet filter is on
@Composable
fun SpendingCard(content: SpendingCardContent, onCompare: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val summary = content.summary
    val scope = content.scope
    val rangeLabel = content.rangeLabel
    val title = if (rangeLabel != null) "Spent $rangeLabel" else "Spent in ${formatMonthName(summary.month)}"
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(LocalExtraColors.current.heroFill)
            .padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = if (rangeLabel == null) 6.dp else 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = LocalExtraColors.current.onHeroSecondary,
            )
            if (scope.hasCash) ScopePill(scopeLabelOf(scope.filter))
        }
        Text(
            text = formatRupees(scopedSpentPaise(summary, scope.filter)),
            style = tabularStyle(MaterialTheme.typography.displaySmall),
            color = LocalExtraColors.current.onHero,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CardFigure("Bank", formatRupees(summary.bankSpentPaise), Modifier.weight(1f))
            if (scope.hasCash) CardFigure("Cash", formatRupees(summary.cashSpentPaise), Modifier.weight(1f))
            CardFigure("Received", receivedText(summary.receivedPaise), Modifier.weight(1f))
            // without cash the third slot stays empty, so columns keep the design's widths
            if (!scope.hasCash) Spacer(modifier = Modifier.weight(1f))
        }
        // balances are per month, so a custom range has no compare row
        if (rangeLabel == null) CompareRow(onCompare)
    }
}

// markup lines 79-82: a hairline, then a 44dp row; the only door to the balances screen
@Composable
private fun CompareRow(onCompare: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column {
        HorizontalDivider(thickness = 1.dp, color = LocalExtraColors.current.overlay.copy(alpha = AppConfig.CARD_DIVIDER_ALPHA))
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(onClick = onCompare),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = compareLabel(LocalExtraColors.current.onHeroSecondary),
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = LocalExtraColors.current.onHero,
            )
            Icon(LineIcons.ChevronRight, contentDescription = null, tint = LocalExtraColors.current.onHero, modifier = Modifier.size(16.dp))
        }
    }
}

// the "optional" tail is lighter and softer than the label it follows
private fun compareLabel(softColor: Color): AnnotatedString = buildAnnotatedString {
    append("Compare with balances ")
    withStyle(SpanStyle(color = softColor, fontWeight = FontWeight.Normal)) { append("· optional") }
}

// names what the big number covers; white on a faint white fill, from the markup's rgba overlay
@Composable
private fun ScopePill(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        color = LocalExtraColors.current.onHero,
        modifier = Modifier
            .clip(CircleShape)
            .background(LocalExtraColors.current.overlay.copy(alpha = AppConfig.SCOPE_PILL_ALPHA))
            .padding(horizontal = 9.dp, vertical = 3.dp),
    )
}

@Composable
private fun CardFigure(label: String, value: String, modifier: Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = LocalExtraColors.current.onHeroSecondary)
        Text(value, style = tabularStyle(MaterialTheme.typography.titleSmall), color = LocalExtraColors.current.onHero, maxLines = 1)
    }
}

// a plus only on money that actually came in; zero is just zero
private fun receivedText(receivedPaise: Long): String {
    if (receivedPaise <= 0L) return formatRupees(0L)
    return formatTypedRupees(receivedPaise, AppConfig.TYPE_RECEIVED)
}
