package com.aryan.expensetracker.feature.tags

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import com.aryan.expensetracker.feature.common.MonthButton
import com.aryan.expensetracker.feature.common.formatMonth
import java.time.YearMonth

// markup lines 22-31: back arrow, "Tag summary" over the month, and (unlike the markup) the Log's month buttons
@Composable
fun TagSummaryHeader(month: YearMonth, onBack: () -> Unit, onMonthChange: (Int) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 20.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onBack)
                .semantics { contentDescription = "Back" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(LineIcons.ChevronLeft, contentDescription = null, tint = LocalExtraColors.current.greenText, modifier = Modifier.size(22.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text("Tag summary", style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text(formatMonth(month), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            MonthButton(step = -1, isEnabled = true, onMonthChange = onMonthChange)
            MonthButton(step = 1, isEnabled = month < YearMonth.now(), onMonthChange = onMonthChange)
        }
    }
}

// markup lines 33-39: a soft-fill track holding one white segment for the picked mode
@Composable
fun ModeToggle(mode: TagMode, onPick: (TagMode) -> Unit) {
    Box(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primaryContainer)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for (option in TagMode.entries) ModeSegment(option, option == mode, onPick)
        }
    }
}

@Composable
private fun RowScope.ModeSegment(option: TagMode, isSelected: Boolean, onPick: (TagMode) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    val base = Modifier.weight(1f).heightIn(min = 40.dp)
    val surfaced = if (isSelected) base.shadow(1.dp, shape).background(LocalExtraColors.current.selectedSegment, shape) else base
    Box(
        modifier = surfaced.clip(shape).selectable(selected = isSelected, role = Role.Tab) { onPick(option) },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = option.label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (isSelected) colors.onSurface else LocalExtraColors.current.greenText,
        )
    }
}
