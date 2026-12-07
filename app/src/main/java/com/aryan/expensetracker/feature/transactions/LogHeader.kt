package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.feature.common.HeaderText
import com.aryan.expensetracker.feature.common.MonthButton
import com.aryan.expensetracker.feature.common.MonthSummary
import com.aryan.expensetracker.feature.common.PageHeader
import com.aryan.expensetracker.feature.common.describeLastSeen
import com.aryan.expensetracker.feature.common.formatMonth
import java.time.YearMonth

// the shared page header with the month arrows, then the line that says whether capture is alive
@Composable
fun LogHeader(summary: MonthSummary, rangeLabel: String?, onMonthChange: (Int) -> Unit) {
    val text = HeaderText("Transactions", rangeLabel ?: formatMonth(summary.month))
    Column {
        // a custom range has no previous or next, so its arrows are hidden, not disabled
        if (rangeLabel == null) {
            PageHeader(text) {
                MonthButton(step = -1, isEnabled = true, onMonthChange = onMonthChange)
                MonthButton(step = 1, isEnabled = summary.month < YearMonth.now(), onMonthChange = onMonthChange)
            }
        } else {
            PageHeader(text)
        }
        Text(
            text = buildHealthLine(summary),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp),
        )
    }
}

// the silent-failure alarm; the unread half is hidden at zero so a healthy queue says nothing
private fun buildHealthLine(summary: MonthSummary): String {
    val lastSms = "Last SMS: ${describeLastSeen(summary.lastSmsAt)}"
    if (summary.pendingCount <= 0) return lastSms
    return "$lastSms  •  Unread: ${summary.pendingCount}"
}
