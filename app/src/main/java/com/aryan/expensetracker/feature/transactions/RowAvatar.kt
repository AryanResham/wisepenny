package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.ui.theme.LineIcons

// initials when the name has some, the generic payee icon when it is a handle, the checkbox while selecting
@Composable
fun RowAvatar(initials: String?, selection: RowSelection) {
    if (selection.isActive) {
        Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            Checkbox(checked = selection.isSelected, onCheckedChange = null)
        }
        return
    }
    Box(
        modifier = Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (initials != null) {
            Text(initials, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        } else {
            Icon(LineIcons.Payee, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
    }
}
