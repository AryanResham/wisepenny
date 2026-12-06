package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.feature.common.MonthSummary
import com.aryan.expensetracker.feature.common.describeLastSeen
import com.aryan.expensetracker.feature.common.formatMonth
import java.time.YearMonth

// the fixed top: title, which month, the month arrows, and under them whether capture is alive
@Composable
fun LogHeader(summary: MonthSummary, onMonthChange: (Int) -> Unit) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Transactions", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(formatMonth(summary.month), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                MonthButton(step = -1, isEnabled = true, onMonthChange = onMonthChange)
                MonthButton(step = 1, isEnabled = summary.month < YearMonth.now(), onMonthChange = onMonthChange)
            }
        }
        Text(
            text = buildHealthLine(summary),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, top = 4.dp),
        )
    }
}

// a 44dp outlined circle; the icon carries no label, so the box carries the spoken one
@Composable
private fun MonthButton(step: Int, isEnabled: Boolean, onMonthChange: (Int) -> Unit) {
    val isBack = step < 0
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            .clickable(enabled = isEnabled, role = Role.Button) { onMonthChange(step) }
            .semantics { contentDescription = if (isBack) "Previous month" else "Next month" },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (isBack) LineIcons.ChevronLeft else LineIcons.ChevronRight,
            contentDescription = null,
            tint = if (isEnabled) primary else primary.copy(alpha = AppConfig.DISABLED_CONTENT_ALPHA),
            modifier = Modifier.size(18.dp),
        )
    }
}

// the silent-failure alarm; the unread half is hidden at zero so a healthy queue says nothing
private fun buildHealthLine(summary: MonthSummary): String {
    val lastSms = "Last SMS: ${describeLastSeen(summary.lastSmsAt)}"
    if (summary.pendingCount <= 0) return lastSms
    return "$lastSms  •  Unread: ${summary.pendingCount}"
}
