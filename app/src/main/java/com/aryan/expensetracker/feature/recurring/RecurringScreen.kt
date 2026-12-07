package com.aryan.expensetracker.feature.recurring

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aryan.expensetracker.core.ExpenseTrackerApp
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

private const val EMPTY_TEXT = "No recurring charges found yet."
private const val RESCAN_TITLE = "Find past notices"
private const val RESCAN_BODY =
    "E-Mandate and SmartPay notices were skipped before this screen existed. Read your messages once to find them."

@Composable
fun RecurringScreen(onBack: () -> Unit) {
    val viewModel = rememberRecurringViewModel()
    val list by viewModel.list.collectAsState()
    val rescan by viewModel.rescan.collectAsState()
    var editing by remember { mutableStateOf<ChargeRowText?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        RecurringTopBar(onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val totalText = list.monthlyTotalText
            if (totalText != null) {
                item(key = "total") { Text(totalText, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface) }
            }
            if (rescan.isVisible) item(key = "rescan") { RescanCard(rescan, viewModel::startRescan) }
            if (rescan.resultText != null) {
                item(key = "result") {
                    Text(rescan.resultText.orEmpty(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (list.rows.isNotEmpty()) {
                item(key = "list") { ChargeList(list.rows, onOpen = { editing = it }) }
            } else if (!rescan.isVisible) {
                item(key = "empty") { EmptyLine() }
            }
        }
    }

    val target = editing
    if (target != null) {
        LabelDialog(
            row = target,
            actions = LabelDialogActions(
                onSave = { label ->
                    viewModel.rename(target.id, label)
                    editing = null
                },
                onNotRecurring = {
                    viewModel.dismiss(target.id)
                    editing = null
                },
                onCancel = { editing = null },
            ),
        )
    }
}

@Composable
private fun RecurringTopBar(onBack: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack)
                .semantics { contentDescription = "Back" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(LineIcons.ChevronLeft, contentDescription = null, tint = LocalExtraColors.current.greenText, modifier = Modifier.size(22.dp))
        }
        Text("Recurring charges", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.size(44.dp))
    }
}

// the one-off inbox read; it goes away for good once it has succeeded
@Composable
private fun RescanCard(state: RescanUi, onRescan: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.outlineVariant, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(RESCAN_TITLE, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
        Text(RESCAN_BODY, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
        Button(onClick = onRescan, enabled = !state.isRunning, shape = CircleShape, modifier = Modifier.heightIn(min = 44.dp)) {
            Text(if (state.isRunning) "Reading…" else "Read messages")
        }
        if (state.errorText != null) {
            Text(state.errorText, style = MaterialTheme.typography.bodyMedium, color = colors.error)
        }
    }
}

@Composable
private fun EmptyLine() {
    Text(
        text = EMPTY_TEXT,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun rememberRecurringViewModel(): RecurringViewModel {
    val container = (LocalContext.current.applicationContext as ExpenseTrackerApp).container
    return viewModel(
        factory = viewModelFactory {
            initializer {
                RecurringViewModel(
                    container.recurringChargeDao,
                    container.chargeRecorder,
                    container.noticeRescanner,
                    container.noticeRescanFlag,
                )
            }
        }
    )
}
