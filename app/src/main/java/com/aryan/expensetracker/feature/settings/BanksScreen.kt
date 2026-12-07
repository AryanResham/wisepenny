package com.aryan.expensetracker.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aryan.expensetracker.core.ExpenseTrackerApp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

private const val BANKS_HINT =
    "A bank that is off is skipped when SMS arrive. Switching it back on re-reads the inbox."

@Composable
fun BanksScreen(onBack: () -> Unit) {
    val container = (LocalContext.current.applicationContext as ExpenseTrackerApp).container
    val viewModel: BanksViewModel = viewModel(factory = BanksViewModel.factory(container))
    val state by viewModel.state.collectAsState()

    // a recount on every resume, since sms keep arriving and permission can change while away
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose {}
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        BanksTopBar(onBack)
        Spacer(Modifier.height(8.dp))
        SettingsCard {
            for ((index, bank) in AppConfig.BANKS.withIndex()) {
                if (index > 0) SettingsDivider()
                val isOn = bank.id !in state.disabledBankIds
                SwitchRow(RowLabel(bank.displayName, countLineOf(state, bank.id)), isOn) { on ->
                    viewModel.setBankOn(bank.id, on)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            BANKS_HINT,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

private fun countLineOf(state: BanksUiState, bankId: String): String {
    if (!state.hasPermission) return "SMS permission is off"
    val counts = state.counts ?: return "Counting…"
    return messagesFoundText(counts[bankId] ?: 0)
}

// the recurring screen's header: a back arrow, a centred title, and a spacer that keeps it centred
@Composable
private fun BanksTopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack)
                .semantics { contentDescription = "Back" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                LineIcons.ChevronLeft,
                contentDescription = null,
                tint = LocalExtraColors.current.greenText,
                modifier = Modifier.size(22.dp),
            )
        }
        Text("Banks tracked", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.size(44.dp))
    }
}
