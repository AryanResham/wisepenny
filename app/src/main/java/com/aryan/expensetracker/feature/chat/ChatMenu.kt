package com.aryan.expensetracker.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

// one entry in the chat header's three-dots menu; a screen reachable from chat is one of these
data class ChatMenuItem(val label: String, val onClick: () -> Unit)

// Chat.dc.html line 35: a 44dp outlined round button with the three dots; no items means no button at all
@Composable
fun ChatMenu(items: List<ChatMenuItem>) {
    if (items.isEmpty()) return
    var isOpen by remember { mutableStateOf(false) }
    Box {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                .clickable(role = Role.Button) { isOpen = true }
                .semantics { contentDescription = "More" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(LineIcons.MoreDots, contentDescription = null, tint = LocalExtraColors.current.greenText, modifier = Modifier.size(22.dp))
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            for (item in items) {
                DropdownMenuItem(
                    text = { Text(item.label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface) },
                    onClick = {
                        isOpen = false
                        item.onClick()
                    },
                )
            }
        }
    }
}
