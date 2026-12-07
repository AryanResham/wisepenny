package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

private const val TRANSFER_HELP: String =
    "Moves money between bank and cash. Not counted as spending. Use this for an ATM withdrawal."
private const val SMS_HELP: String = "From a bank SMS. Changing the amount here does not change the original message."

data class EditState(val row: TransactionEntity, val form: EditForm, val error: String?)

data class EditActions(
    val onFormChange: (EditForm) -> Unit,
    val onCancel: () -> Unit,
    val onSave: () -> Unit,
    val onDelete: () -> Unit,
)

// edit mode: every field is text until Save, which validates in EditForm and writes once
@Composable
fun DetailEdit(state: EditState, actions: EditActions) {
    val form = state.form
    val onChange = actions.onFormChange
    val isTransfer = form.type == AppConfig.TYPE_TRANSFER
    Column(modifier = Modifier.fillMaxSize()) {
        EditTopBar(actions)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            if (state.error != null) {
                Text(state.error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
            }
            AmountField("Amount (₹)", form.amountText) { onChange(form.copy(amountText = it)) }
            if (state.row.yourSharePaise != null) {
                LabeledField("Your share (₹)", form.shareText) { onChange(form.copy(shareText = it)) }
            }
            TypeSection(form, onChange)
            LabeledField("Description", form.description) { onChange(form.copy(description = it)) }
            if (!isTransfer) {
                PillSection("Category", AppConfig.TAGS, form.tag) { onChange(form.copy(tag = it)) }
                PillSection("Paid via", AppConfig.PAYMENT_METHODS, form.method) { onChange(form.copy(method = it)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(modifier = Modifier.weight(1f)) {
                    LabeledField("Date", form.dateText) { onChange(form.copy(dateText = it)) }
                }
                Box(modifier = Modifier.weight(1f)) {
                    LabeledField("Time", form.timeText) { onChange(form.copy(timeText = it)) }
                }
            }
            if (state.row.entrySource == AppConfig.ENTRY_SMS && !state.row.isManual) HelpLine(SMS_HELP)
            if (canDelete(state.row)) DeleteLink(actions.onDelete)
        }
    }
}

@Composable
private fun EditTopBar(actions: EditActions) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surface)
            .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.heightIn(min = 44.dp).clickable(role = Role.Button, onClick = actions.onCancel).padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Cancel", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = LocalExtraColors.current.greenText)
        }
        Text(
            text = "Edit transaction",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .heightIn(min = 44.dp)
                .clip(CircleShape)
                .background(colors.primary)
                .clickable(role = Role.Button, onClick = actions.onSave)
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Save", style = MaterialTheme.typography.titleSmall, color = colors.onPrimary)
        }
    }
    HorizontalDivider(color = colors.outlineVariant)
}

// the type track, and under it the direction buttons and help line while Transfer is picked
@Composable
private fun TypeSection(form: EditForm, onChange: (EditForm) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel("Type")
        TypeSegments(form.type) { onChange(form.copy(type = it)) }
        if (form.type == AppConfig.TYPE_TRANSFER) {
            TransferButtons(form.transferDirection) { onChange(form.copy(transferDirection = it)) }
            HelpLine(TRANSFER_HELP)
        }
    }
}

@Composable
private fun PillSection(label: String, options: List<String>, selected: String?, onPick: (String?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(label)
        ChoicePills(options, selected, onPick)
    }
}

@Composable
private fun HelpLine(text: String) {
    Text(text = text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun DeleteLink(onDelete: () -> Unit) {
    Box(
        modifier = Modifier.heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onDelete),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text("Delete transaction", style = MaterialTheme.typography.titleSmall, color = LocalExtraColors.current.danger)
    }
}
