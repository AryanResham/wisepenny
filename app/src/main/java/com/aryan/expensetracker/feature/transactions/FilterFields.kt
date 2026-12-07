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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

// opening the sheet on an older month highlights no date segment
const val NO_SEGMENT_PICKED: Int = -1

data class FieldSpec(val label: String, val placeholder: String, val keyboardType: KeyboardType)

// a 14/600 heading over each section
@Composable
fun FilterSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
        color = MaterialTheme.colorScheme.onSurface,
    )
}

// a soft track with the picked option lifted onto white; NO_SEGMENT_PICKED leaves every option unlifted
@Composable
fun FilterSegments(labels: List<String>, selectedIndex: Int, onPick: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for ((index, label) in labels.withIndex()) {
            FilterSegment(label, index == selectedIndex) { onPick(index) }
        }
    }
}

@Composable
private fun RowScope.FilterSegment(label: String, isSelected: Boolean, onClick: () -> Unit) {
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

// a wrapping row of toggle pills with a check on each picked one; multi-select, unlike PillChip
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilterCheckPills(options: List<String>, picked: Set<String>, onToggle: (String) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        for (option in options) {
            FilterCheckPill(option, picked.contains(option)) { onToggle(option) }
        }
    }
}

@Composable
private fun FilterCheckPill(label: String, isPicked: Boolean, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val fill = if (isPicked) colors.primary else colors.surface
    val borderColor = if (isPicked) colors.primary else colors.outline
    val contentColor = if (isPicked) colors.onPrimary else LocalExtraColors.current.greenText
    Row(
        modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, borderColor, CircleShape)
            .toggleable(value = isPicked, role = Role.Checkbox) { onToggle() }
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isPicked) {
            Icon(LineIcons.Check, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.dp))
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = contentColor, maxLines = 1)
    }
}

@Composable
fun FilterSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FilterSectionTitle(title)
        content()
    }
}

// two side-by-side fields that report both values on any edit
@Composable
fun FieldPair(
    first: FieldSpec,
    firstValue: String,
    second: FieldSpec,
    secondValue: String,
    onChange: (String, String) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.weight(1f)) { FilterTextField(first, firstValue) { onChange(it, secondValue) } }
        Box(Modifier.weight(1f)) { FilterTextField(second, secondValue) { onChange(firstValue, it) } }
    }
}

// a 12 secondary label over a 48dp outlined box, as the markup's From / To / Min / Max
@Composable
fun FilterTextField(spec: FieldSpec, value: String, onChange: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(spec.label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(LocalExtraColors.current.greenText),
            keyboardOptions = KeyboardOptions(keyboardType = spec.keyboardType),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { innerField ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(shape)
                        .background(colors.surface)
                        .border(1.dp, colors.outline, shape)
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) {
                        Text(spec.placeholder, style = MaterialTheme.typography.bodyLarge, color = LocalExtraColors.current.placeholder)
                    }
                    innerField()
                }
            },
        )
    }
}
