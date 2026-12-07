package com.aryan.expensetracker.feature.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

// a 44dp outlined circle; the icon carries no label, so the box carries the spoken one
@Composable
fun MonthButton(step: Int, isEnabled: Boolean, onMonthChange: (Int) -> Unit) {
    val isBack = step < 0
    val iconColor = LocalExtraColors.current.greenText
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
            tint = if (isEnabled) iconColor else iconColor.copy(alpha = AppConfig.DISABLED_CONTENT_ALPHA),
            modifier = Modifier.size(18.dp),
        )
    }
}
