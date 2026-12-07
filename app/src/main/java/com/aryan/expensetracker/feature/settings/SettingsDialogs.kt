package com.aryan.expensetracker.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

private const val REREAD_BODY =
    "This scans your whole SMS inbox again in the background. Messages already saved are skipped, so nothing " +
        "is duplicated."
private const val DELETE_BODY =
    "This deletes every transaction, tag, note, chat message, cash entry, balance and recurring charge on this " +
        "phone. Your theme and API key are kept. Bank SMS are then read again from your inbox."

// what the key dialog can do; remove is offered only when a key is saved
data class KeyDialogActions(
    val onSave: (String) -> Unit,
    val onRemove: (() -> Unit)?,
    val onCancel: () -> Unit,
)

@Composable
fun NameDialog(storedName: String, onSave: (String) -> Unit, onCancel: () -> Unit) {
    var text by remember { mutableStateOf(storedName) }
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Your name") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(AppConfig.PROFILE_NAME_MAX_CHARS) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = { DialogButton("Save") { onSave(text) } },
        dismissButton = { DialogButton("Cancel", onCancel) },
    )
}

// the field starts empty and hides what is typed, so a saved key is never shown here
@Composable
fun ApiKeyDialog(actions: KeyDialogActions) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = actions.onCancel,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Gemini API key") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                val onRemove = actions.onRemove
                if (onRemove != null) {
                    TextButton(onClick = onRemove) {
                        Text("Remove saved key", color = LocalExtraColors.current.danger)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { actions.onSave(text) }, enabled = text.isNotBlank()) {
                Text("Save", color = LocalExtraColors.current.greenText)
            }
        },
        dismissButton = { DialogButton("Cancel", actions.onCancel) },
    )
}

// both data actions ask first; a re-read is safe but runs long, so it is never a stray tap
@Composable
fun ReReadDialog(onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Re-read SMS inbox?") },
        text = { Text(REREAD_BODY) },
        confirmButton = { DialogButton("Re-read", onConfirm) },
        dismissButton = { DialogButton("Cancel", onCancel) },
    )
}

@Composable
fun DeleteAllDialog(onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Delete all data?") },
        text = { Text(DELETE_BODY) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("Delete", color = LocalExtraColors.current.danger) }
        },
        dismissButton = { DialogButton("Cancel", onCancel) },
    )
}

@Composable
private fun DialogButton(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick) { Text(label, color = LocalExtraColors.current.greenText) }
}
