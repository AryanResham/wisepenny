package com.aryan.expensetracker.feature.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors
import java.time.LocalDate

private val FROM_FIELD = FieldSpec("From", "1 Dec 2026", KeyboardType.Text)
private val TO_FIELD = FieldSpec("To", "5 Dec 2026", KeyboardType.Text)
private val MIN_FIELD = FieldSpec("Min (₹)", "0", KeyboardType.Decimal)
private val MAX_FIELD = FieldSpec("Max (₹)", "Any", KeyboardType.Decimal)

// the filters sheet over the log: edits a draft, Reset clears the draft, Apply validates then commits
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FiltersSheet(initial: FilterForm, onApply: (AppliedFilters) -> Unit, onDismiss: () -> Unit) {
    var form by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        scrimColor = LocalExtraColors.current.scrim,
        dragHandle = { SheetHandle() },
    ) {
        Column(modifier = Modifier.imePadding()) {
            SheetHeader(onClose = onDismiss, onReset = { form = defaultFilterForm(LocalDate.now()); error = null })
            FilterSections(form, Modifier.weight(1f, fill = false)) { changed -> form = changed; error = null }
            ApplyBar(error) {
                when (val result = applyFilterForm(form, LocalDate.now())) {
                    is AppResult.Failure -> error = result.reason
                    is AppResult.Success -> onApply(result.data)
                }
            }
        }
    }
}

@Composable
private fun SheetHandle() {
    Box(modifier = Modifier.padding(top = 10.dp)) {
        Box(
            modifier = Modifier
                .size(width = 40.dp, height = 4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.outline),
        )
    }
}

@Composable
private fun SheetHeader(onClose: () -> Unit, onReset: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Icon(LineIcons.Close, contentDescription = "Close filters", tint = LocalExtraColors.current.greenText, modifier = Modifier.size(20.dp))
        }
        Text(
            text = "Filters",
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier.heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onReset).padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Reset", style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = LocalExtraColors.current.greenText)
        }
    }
}

@Composable
private fun FilterSections(form: FilterForm, modifier: Modifier, onChange: (FilterForm) -> Unit) {
    val pickedCategories = if (form.includeUntagged) form.tags + UNTAGGED_CHOICE else form.tags
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        SearchField(form.searchText, { text -> onChange(form.copy(searchText = text)) }, Modifier.fillMaxWidth())
        DateSection(form, onChange)
        FilterSection("Type") {
            FilterSegments(TypeChoice.entries.map { it.label }, form.type.ordinal) { index ->
                onChange(form.copy(type = TypeChoice.entries[index]))
            }
        }
        FilterSection("Category") {
            FilterCheckPills(AppConfig.TAGS + UNTAGGED_CHOICE, pickedCategories) { option -> onChange(toggleCategory(form, option)) }
        }
        FilterSection("Amount") {
            FieldPair(MIN_FIELD, form.minText, MAX_FIELD, form.maxText) { min, max -> onChange(form.copy(minText = min, maxText = max)) }
        }
        FilterSection("Paid via") {
            FilterCheckPills(AppConfig.PAYMENT_METHODS, form.methods) { method -> onChange(form.copy(methods = form.methods.toggled(method))) }
        }
    }
}

// the custom range's two text fields open only while Custom is picked
@Composable
private fun DateSection(form: FilterForm, onChange: (FilterForm) -> Unit) {
    FilterSection("Date") {
        val selectedIndex = form.date?.ordinal ?: NO_SEGMENT_PICKED
        FilterSegments(DateChoice.entries.map { it.label }, selectedIndex) { index ->
            onChange(form.copy(date = DateChoice.entries[index]))
        }
        if (form.date == DateChoice.CUSTOM) {
            FieldPair(FROM_FIELD, form.fromText, TO_FIELD, form.toText) { from, to -> onChange(form.copy(fromText = from, toText = to)) }
        }
    }
}

// Untagged is a flag, every other category is a tag name
private fun toggleCategory(form: FilterForm, option: String): FilterForm {
    if (option == UNTAGGED_CHOICE) return form.copy(includeUntagged = !form.includeUntagged)
    return form.copy(tags = form.tags.toggled(option))
}

private fun Set<String>.toggled(value: String): Set<String> = if (contains(value)) this - value else this + value

@Composable
private fun ApplyBar(error: String?, onApply: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    HorizontalDivider(thickness = 1.dp, color = colors.outlineVariant)
    Column(
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (error != null) Text(error, style = MaterialTheme.typography.bodyMedium, color = colors.error)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(CircleShape)
                .background(colors.primary)
                .clickable(role = Role.Button, onClick = onApply),
            contentAlignment = Alignment.Center,
        ) {
            Text("Apply filters", style = MaterialTheme.typography.titleSmall.copy(fontSize = 16.sp), color = colors.onPrimary)
        }
    }
}
