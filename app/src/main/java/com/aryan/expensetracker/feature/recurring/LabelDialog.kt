package com.aryan.expensetracker.feature.recurring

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
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

// what the dialog can do to the charge it was opened on
data class LabelDialogActions(
    val onSave: (String) -> Unit,
    val onNotRecurring: () -> Unit,
    val onCancel: () -> Unit,
)

// rename a charge, or throw it out of the list for good with "Not recurring"
@Composable
fun LabelDialog(row: ChargeRowText, actions: LabelDialogActions) {
    var text by remember(row.id) { mutableStateOf(row.label) }
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = actions.onCancel,
        containerColor = colors.surface,
        title = { Text("Name this charge") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = actions.onNotRecurring) { Text("Not recurring", color = colors.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = { actions.onSave(text) }, enabled = text.isNotBlank()) {
                Text("Save", color = LocalExtraColors.current.greenText)
            }
        },
        dismissButton = {
            TextButton(onClick = actions.onCancel) { Text("Cancel", color = LocalExtraColors.current.greenText) }
        },
    )
}
