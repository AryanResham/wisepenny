package com.aryan.expensetracker.feature.balances

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import com.aryan.expensetracker.feature.common.tabularStyle

// the green section: what the balances say was spent against what the log says, per account
@Composable
fun ResultBoxes(results: BalanceResults) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ResultBox("Bank", results.bank, Modifier.weight(1f))
        ResultBox("Cash", results.cash, Modifier.weight(1f))
    }
}

@Composable
private fun ResultBox(name: String, result: AccountResult?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.surface)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(name, style = MaterialTheme.typography.labelMedium, color = colors.onSurface)
        if (result == null) {
            Text(MISSING_FIGURES, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            return@Column
        }
        val text = resultTextOf(result)
        FigureLine("Spent", text.actual)
        FigureLine("Logged", text.logged)
        HorizontalDivider(thickness = 1.dp, color = LocalExtraColors.current.divider)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(text.gapLabel, style = MaterialTheme.typography.labelSmall, color = colors.onSurface)
            Text(text.gap, style = tabularStyle(MaterialTheme.typography.titleSmall), color = colors.onSurface)
        }
    }
}

@Composable
private fun FigureLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = tabularStyle(MaterialTheme.typography.labelSmall), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
