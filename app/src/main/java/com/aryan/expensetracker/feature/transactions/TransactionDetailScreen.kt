package com.aryan.expensetracker.feature.transactions

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aryan.expensetracker.core.ExpenseTrackerApp
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import java.time.ZoneId

// view or edit one transaction; back leaves edit mode first, then the screen
@Composable
fun TransactionDetailScreen(transactionId: Long, onBack: () -> Unit) {
    val viewModel = rememberDetailViewModel(transactionId)
    val row by viewModel.row.collectAsState()
    val form by viewModel.form.collectAsState()
    val note by viewModel.note.collectAsState()
    val error by viewModel.error.collectAsState()
    val isDeleted by viewModel.isDeleted.collectAsState()
    var isConfirmingDelete by remember { mutableStateOf(false) }

    LaunchedEffect(isDeleted) { if (isDeleted) onBack() }
    BackHandler(enabled = form != null) { viewModel.cancelEdit() }

    val shownRow = row
    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (shownRow == null) return@Box // still loading, or just deleted; the pop follows
        val editForm = form
        if (editForm == null) {
            val quote = note?.let { noteQuoteOf(shownRow, it, ZoneId.systemDefault()) }
            DetailView(shownRow, quote, DetailViewActions(onBack, viewModel::startEdit))
        } else {
            DetailEdit(
                EditState(shownRow, editForm, error),
                EditActions(viewModel::updateForm, viewModel::cancelEdit, viewModel::save) { isConfirmingDelete = true },
            )
        }
    }
    if (isConfirmingDelete) DeleteDialog({ isConfirmingDelete = false }) {
        isConfirmingDelete = false
        viewModel.delete()
    }
}

// the back stack entry scopes the view model, so each opened row gets its own
@Composable
private fun rememberDetailViewModel(transactionId: Long): TransactionDetailViewModel {
    val container = (LocalContext.current.applicationContext as ExpenseTrackerApp).container
    return viewModel(
        factory = viewModelFactory {
            initializer { TransactionDetailViewModel(transactionId, container.transactionDao, container.payeeRuleDao, container.chatDao) }
        }
    )
}

// not in the design: one stray tap must not lose a cash entry
@Composable
private fun DeleteDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Delete this transaction?") },
        text = { Text("It is removed from your log. This cannot be undone.") },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Delete", color = LocalExtraColors.current.danger) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Keep", color = LocalExtraColors.current.greenText) }
        },
    )
}
