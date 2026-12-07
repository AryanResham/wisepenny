package com.aryan.expensetracker.feature.balances

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aryan.expensetracker.core.ExpenseTrackerApp
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import java.time.YearMonth
import java.time.ZoneId

private const val TITLE = "Compare with balances"
private const val INTRO =
    "Optional. Fill these in only if you want to catch spends you forgot to log. Skip it and nothing else in the app changes."

// the optional month check; back without saving discards the typing, as the design's back arrow does
@Composable
fun BalancesScreen(month: YearMonth, onBack: () -> Unit) {
    val viewModel = rememberBalancesViewModel(month)
    val form by viewModel.form.collectAsState()
    val results by viewModel.results.collectAsState()
    val error by viewModel.error.collectAsState()
    val isSaved by viewModel.isSaved.collectAsState()
    val isReminderOn by viewModel.isReminderOn.collectAsState()

    LaunchedEffect(isSaved) { if (isSaved) onBack() }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        BalancesHeader(onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val shownForm = form
            if (shownForm != null) {
                Text(
                    INTRO,
                    style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 21.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AccountCard(bankCardOf(month, shownForm), actionsOf(viewModel, BalanceSlot.BANK_START, BalanceSlot.BANK_NOW))
                AccountCard(cashCardOf(month, shownForm), actionsOf(viewModel, BalanceSlot.CASH_START, BalanceSlot.CASH_NOW))
                results?.let { ResultBoxes(it) }
                ReminderToggle(isReminderOn, viewModel)
            }
        }
        SaveBar(error, viewModel::save)
    }
}

// turning it on asks for notifications on android 13+; either answer leaves the reminder on
@Composable
private fun ReminderToggle(isOn: Boolean, viewModel: BalancesViewModel) {
    val context = LocalContext.current
    // the answer does not matter: the worker stays silent if notifications are refused
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    ReminderRow(isOn) { isNowOn ->
        viewModel.setReminder(isNowOn)
        if (isNowOn && !canPostNotifications(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun rememberBalancesViewModel(month: YearMonth): BalancesViewModel {
    val container = (LocalContext.current.applicationContext as ExpenseTrackerApp).container
    return viewModel(
        key = month.toString(),
        factory = viewModelFactory {
            initializer {
                BalancesViewModel(
                    month,
                    container.transactionDao,
                    container.monthBalanceDao,
                    container.balanceSnapshotDao,
                    container.balanceScan,
                    container.balanceReminder,
                )
            }
        },
    )
}

private fun actionsOf(viewModel: BalancesViewModel, start: BalanceSlot, now: BalanceSlot): AccountCardActions =
    AccountCardActions({ viewModel.type(start, it) }, { viewModel.type(now, it) })

private fun bankCardOf(month: YearMonth, form: BalanceForm): AccountCardState = AccountCardState(
    title = "Bank",
    icon = LineIcons.Bank,
    startLabel = startLabelOf(month),
    nowLabel = nowLabelOf(month, YearMonth.now(), Account.BANK),
    start = form.bankStart,
    now = form.bankNow,
    hint = bankHintOf(form, ZoneId.systemDefault()),
    hasHintIcon = true,
)

private fun cashCardOf(month: YearMonth, form: BalanceForm): AccountCardState = AccountCardState(
    title = "Cash",
    icon = LineIcons.Wallet,
    startLabel = startLabelOf(month),
    nowLabel = nowLabelOf(month, YearMonth.now(), Account.CASH),
    start = form.cashStart,
    now = form.cashNow,
    hint = CASH_HINT,
    hasHintIcon = false,
)

@Composable
private fun BalancesHeader(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack)
                .semantics { contentDescription = "Back" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(LineIcons.ChevronLeft, contentDescription = null, tint = LocalExtraColors.current.greenText, modifier = Modifier.size(22.dp))
        }
        Text(TITLE, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}

// the validation error sits right above the button it belongs to
@Composable
private fun SaveBar(error: String?, onSave: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth().background(colors.surface)) {
        HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)
        Column(
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (error != null) Text(error, style = MaterialTheme.typography.labelSmall, color = colors.error)
            Button(
                onClick = onSave,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(26.dp),
            ) {
                Text("Save balances", style = MaterialTheme.typography.labelLarge.copy(fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
            }
        }
    }
}
