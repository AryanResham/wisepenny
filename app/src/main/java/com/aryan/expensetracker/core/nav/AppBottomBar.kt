package com.aryan.expensetracker.core.nav

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.ui.theme.LineIcons

private data class TabItem(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    TabItem(Routes.TRANSACTIONS, "Log", LineIcons.ListBullets),
    TabItem(Routes.CHAT, "Chat", LineIcons.Chat),
)

// the design's two tabs: a soft pill behind the active icon, and no badge on Chat
@Composable
fun AppBottomBar(currentRoute: String, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column {
        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)
        NavigationBar(containerColor = colors.surface, tonalElevation = 0.dp) {
            for (tab in TABS) {
                val isSelected = tab.route == currentRoute
                NavigationBarItem(
                    selected = isSelected,
                    onClick = { onSelect(tab.route) },
                    icon = { Icon(tab.icon, contentDescription = null, modifier = Modifier.size(22.dp)) },
                    label = {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = colors.primary,
                        selectedTextColor = colors.onSurface,
                        indicatorColor = colors.secondaryContainer,
                        unselectedIconColor = colors.onSurfaceVariant,
                        unselectedTextColor = colors.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}
