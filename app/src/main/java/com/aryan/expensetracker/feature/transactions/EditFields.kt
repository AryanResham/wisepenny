package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import com.aryan.expensetracker.feature.common.PillChip
import com.aryan.expensetracker.feature.common.tabularStyle

// the look of one text box: the two fields differ only in these numbers
private data class BoxLook(
    val height: Dp,
    val shape: Shape,
    val border: Dp,
    val borderColor: Color,
    val horizontalPadding: Dp,
    val textStyle: TextStyle,
    val keyboardOptions: KeyboardOptions,
)

// a 13/600 label sits over every field and group on the edit screen
@Composable
fun FieldLabel(text: String) {
    Text(text = text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
}

// "Amount (₹)" over a 56dp field with the accent border; digits keyboard, money stays text until Save
@Composable
fun AmountField(label: String, value: String, onChange: (String) -> Unit) {
    val look = BoxLook(
        height = 56.dp,
        shape = RoundedCornerShape(14.dp),
        border = 1.5.dp,
        borderColor = LocalExtraColors.current.accentStrong,
        horizontalPadding = 16.dp,
        textStyle = tabularStyle(MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold)),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(label)
        BoxField(value, onChange, look)
    }
}

// a 13/600 label over a 48dp outlined text box, as in the markup's Description / Date / Time
@Composable
fun LabeledField(label: String, value: String, onChange: (String) -> Unit) {
    val look = BoxLook(
        height = 48.dp,
        shape = RoundedCornerShape(12.dp),
        border = 1.dp,
        borderColor = MaterialTheme.colorScheme.outline,
        horizontalPadding = 14.dp,
        textStyle = MaterialTheme.typography.bodyLarge,
        keyboardOptions = KeyboardOptions.Default,
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FieldLabel(label)
        BoxField(value, onChange, look)
    }
}

// BasicTextField with a decoration box, built like SearchField; single line
@Composable
private fun BoxField(value: String, onChange: (String) -> Unit, look: BoxLook) {
    val colors = MaterialTheme.colorScheme
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = look.textStyle.copy(color = colors.onSurface),
        cursorBrush = SolidColor(LocalExtraColors.current.greenText),
        keyboardOptions = look.keyboardOptions,
        modifier = Modifier.fillMaxWidth(),
        decorationBox = { innerField ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(look.height)
                    .clip(look.shape)
                    .background(colors.surface)
                    .border(look.border, look.borderColor, look.shape)
                    .padding(horizontal = look.horizontalPadding),
                contentAlignment = Alignment.CenterStart,
            ) { innerField() }
        },
    )
}

// Spent / Received / Transfer: a soft track with the picked option lifted onto white
@Composable
fun TypeSegments(selected: String, onPick: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for (choice in TYPE_CHOICES) {
            Segment(choice.label, choice.value == selected) { onPick(choice.value) }
        }
    }
}

@Composable
private fun RowScope.Segment(label: String, isSelected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    val base = Modifier.weight(1f).heightIn(min = 40.dp)
    val look = if (isSelected) base.shadow(1.dp, shape).background(LocalExtraColors.current.selectedSegment, shape) else base.clip(shape)
    val style = MaterialTheme.typography.labelLarge
    Box(
        modifier = look.selectable(selected = isSelected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = if (isSelected) style.copy(fontWeight = FontWeight.SemiBold) else style,
            color = if (isSelected) colors.onSurface else LocalExtraColors.current.greenText,
        )
    }
}

// Bank → Cash / Cash → Bank, shown only while Transfer is picked
@Composable
fun TransferButtons(selected: String, onPick: (String) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (choice in TRANSFER_CHOICES) {
            TransferButton(choice.label, choice.value == selected) { onPick(choice.value) }
        }
    }
}

@Composable
private fun RowScope.TransferButton(label: String, isSelected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val borderColor = if (isSelected) LocalExtraColors.current.accentStrong else colors.outline
    val fill = if (isSelected) colors.primaryContainer else colors.surface
    Box(
        modifier = Modifier
            .weight(1f)
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(fill)
            .border(1.dp, borderColor, shape)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = colors.onSurface)
    }
}

// a wrapping row of PillChips; tapping the picked one again clears it
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChoicePills(options: List<String>, selected: String?, onPick: (String?) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        for (option in options) {
            PillChip(option, option == selected) { onPick(if (option == selected) null else option) }
        }
    }
}
