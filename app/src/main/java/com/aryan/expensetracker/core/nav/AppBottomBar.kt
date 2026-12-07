package com.aryan.expensetracker.core.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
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
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

private val BAR_HEIGHT = 64.dp

private data class TabItem(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    TabItem(Routes.TRANSACTIONS, "Log", LineIcons.ListBullets),
    TabItem(Routes.CHAT, "Chat", LineIcons.Chat),
    TabItem(Routes.SETTINGS, "Settings", LineIcons.Gear),
)

// three tabs, a soft pill behind the active icon; 64dp not 80, with the gesture inset padded below the bar, not inside it
@Composable
fun AppBottomBar(currentRoute: String, onSelect: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.background(colors.surface).navigationBarsPadding()) {
        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)
        NavigationBar(
            modifier = Modifier.height(BAR_HEIGHT),
            containerColor = colors.surface,
            tonalElevation = 0.dp,
            windowInsets = WindowInsets(0, 0, 0, 0),
        ) {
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
                        selectedIconColor = LocalExtraColors.current.greenText,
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
