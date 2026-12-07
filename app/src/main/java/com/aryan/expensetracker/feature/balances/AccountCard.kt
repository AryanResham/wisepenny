package com.aryan.expensetracker.feature.balances

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

// what one account card shows, gathered so the card stays at two parameters
data class AccountCardState(
    val title: String,
    val icon: ImageVector,
    val startLabel: String,
    val nowLabel: String,
    val start: BalanceField,
    val now: BalanceField,
    val hint: String,
    val hasHintIcon: Boolean,
)

data class AccountCardActions(val onStartChange: (String) -> Unit, val onNowChange: (String) -> Unit)

// the Bank and Cash cards: a title, the start and now figures side by side, and one hint line
@Composable
fun AccountCard(state: AccountCardState, actions: AccountCardActions) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CardHead(state.title, state.icon)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f)) { BalanceInput(state.startLabel, state.start, actions.onStartChange) }
            Box(Modifier.weight(1f)) { BalanceInput(state.nowLabel, state.now, actions.onNowChange) }
        }
        HintLine(state.hint, state.hasHintIcon)
    }
}

@Composable
private fun CardHead(title: String, icon: ImageVector) {
    val colors = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(colors.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = LocalExtraColors.current.greenText, modifier = Modifier.size(18.dp))
        }
        Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
    }
}

@Composable
private fun HintLine(hint: String, hasIcon: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (hasIcon) {
            Icon(LineIcons.Chat, contentDescription = null, tint = LocalExtraColors.current.accentStrong, modifier = Modifier.size(14.dp))
        }
        Text(hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
