package com.aryan.expensetracker.feature.transactions

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aryan.expensetracker.core.ExpenseTrackerApp
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.feature.common.TopFade
import com.aryan.expensetracker.feature.common.formatMonthName
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

// what the list needs, gathered so LogList stays at two parameters
private data class LogListContent(
    val rows: List<TransactionEntity>,
    val selectedIds: Set<Long>,
    val emptyMessage: String?,
)

// the taps the log can send out of itself, gathered so LogContent stays at three parameters
private data class LogCallbacks(
    val onOpen: (TransactionEntity) -> Unit,
    val onCompareBalances: (YearMonth) -> Unit,
    val onOpenFilters: () -> Unit,
)

@Composable
fun TransactionsScreen(onOpenTransaction: (Long) -> Unit, onOpenBalances: (YearMonth) -> Unit) {
    val viewModel = rememberTransactionsViewModel()
    val selectedIds by viewModel.selectedIds.collectAsState()
    val tagEvent by viewModel.tagEvent.collectAsState()

    var isBulkSheetOpen by remember { mutableStateOf(false) }
    var isFilterSheetOpen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // the capture mark lives in prefs, so it is re-read each time this screen comes forward
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshStatus()
        onPauseOrDispose {}
    }

    BackHandler(enabled = selectedIds.isNotEmpty()) { viewModel.clearSelection() }
    TagEventEffect(snackbarHostState, tagEvent, viewModel)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0), // the app scaffold already applied the system bars
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (selectedIds.isNotEmpty()) {
                SelectionBar(selectedIds.size, { isBulkSheetOpen = true }, { viewModel.clearSelection() })
            }
        },
    ) { insets ->
        val callbacks = LogCallbacks({ row -> onOpenTransaction(row.id) }, onOpenBalances, { isFilterSheetOpen = true })
        LogContent(viewModel, Modifier.padding(insets), callbacks)
    }

    if (isBulkSheetOpen) {
        BulkSheet(selectedIds.size, viewModel) { isBulkSheetOpen = false }
    }
    if (isFilterSheetOpen) FilterSheetHost(viewModel) { isFilterSheetOpen = false }
}

@Composable
private fun rememberTransactionsViewModel(): TransactionsViewModel {
    val container = (LocalContext.current.applicationContext as ExpenseTrackerApp).container
    return viewModel(
        factory = viewModelFactory {
            initializer {
                TransactionsViewModel(
                    container.transactionDao,
                    container.payeeRuleDao,
                    container.pendingMessageDao,
                    container.captureMark,
                    container.logLink,
                )
            }
        }
    )
}

// the fixed top (header, pinned spending card, chips) over the scrolling days
@Composable
private fun LogContent(viewModel: TransactionsViewModel, modifier: Modifier, callbacks: LogCallbacks) {
    val summary by viewModel.summary.collectAsState()
    val query by viewModel.query.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val hasCash by viewModel.hasCash.collectAsState()
    val untaggedCount by viewModel.untaggedCount.collectAsState()
    val rows by viewModel.rows.collectAsState()
    val visibleRows by viewModel.visibleRows.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()
    val isDatabaseEmpty by viewModel.isDatabaseEmpty.collectAsState()
    val window by viewModel.window.collectAsState()
    val sheetFilters by viewModel.sheetFilters.collectAsState()
    val rangeLabel = window.customRange?.let { formatRangeLabel(it) }
    val isFiltered = hasSheetFilters(sheetFilters, window)
    // search lives in the sheet now, so an active one lights the button too
    val chipState = ChipRowState(filter, untaggedCount, hasCash, isFiltered || query.isNotBlank())
    val emptyContext = EmptyContext(
        query,
        rangeLabel ?: formatMonthName(summary.month),
        isDatabaseEmpty,
        rows.isNotEmpty() || (isFiltered && rangeLabel == null),
    )
    val emptyMessage = if (visibleRows.isEmpty()) describeEmptyLog(emptyContext) else null

    Column(modifier = modifier.fillMaxSize()) {
        LogHeader(summary, rangeLabel, viewModel::changeMonth)
        Box(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp)) {
            SpendingCard(SpendingCardContent(summary, CardScope(filter, hasCash), rangeLabel)) {
                callbacks.onCompareBalances(summary.month)
            }
        }
        QuickFilterChips(chipState, ChipRowActions(viewModel::setFilter, callbacks.onOpenFilters))
        // the fade sits over the top of the list, under the chips, so days dissolve instead of being cut
        Box(modifier = Modifier.weight(1f)) {
            LogList(
                content = LogListContent(visibleRows, selectedIds, emptyMessage),
                callbacks = DayCardCallbacks(callbacks.onOpen, viewModel::toggleSelection, viewModel::startSelection),
            )
            TopFade()
        }
    }
}

// seeds the draft, search included, from what is applied now; a fresh draft each time the sheet opens
@Composable
private fun FilterSheetHost(viewModel: TransactionsViewModel, onClose: () -> Unit) {
    val window by viewModel.window.collectAsState()
    val sheetFilters by viewModel.sheetFilters.collectAsState()
    val query by viewModel.query.collectAsState()
    FiltersSheet(
        initial = formFromState(window, sheetFilters, LocalDate.now()).copy(searchText = query),
        onApply = { applied ->
            viewModel.applyFilters(applied)
            onClose()
        },
        onDismiss = onClose,
    )
}

// every tag write offers its own way back, and the offer expires with the snackbar
@Composable
private fun TagEventEffect(
    hostState: SnackbarHostState,
    event: TagEvent?,
    viewModel: TransactionsViewModel,
) {
    LaunchedEffect(event) {
        if (event == null) return@LaunchedEffect
        val result = hostState.showSnackbar(
            message = event.message,
            actionLabel = "UNDO",
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.undoLastTag()
        viewModel.clearTagEvent()
    }
}

@Composable
private fun BulkSheet(
    selectedCount: Int,
    viewModel: TransactionsViewModel,
    onClose: () -> Unit,
) {
    BulkTagSheet(
        selectedCount = selectedCount,
        onPick = { tag ->
            viewModel.tagSelected(tag)
            onClose()
        },
        onDismiss = onClose,
    )
}

// one lazy item per day keeps thousands of search hits cheap
@Composable
private fun LogList(content: LogListContent, callbacks: DayCardCallbacks) {
    val zone = ZoneId.systemDefault()
    val groups = remember(content.rows) { groupRowsByDay(content.rows, zone) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        val emptyMessage = content.emptyMessage
        if (emptyMessage != null) {
            item(key = "empty") { EmptyMessage(emptyMessage) }
        }
        for (group in groups) {
            item(key = "day-${group.epochDay}") { DayCard(group, content.selectedIds, callbacks) }
        }
    }
}

// markup line 128: centred 14 secondary text, 24 above and below
@Composable
private fun EmptyMessage(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
    )
}
