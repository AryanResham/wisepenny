package com.aryan.expensetracker.feature.tags

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aryan.expensetracker.core.ExpenseTrackerApp
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import java.time.YearMonth

// what the list under the header needs, gathered so SummaryList stays at two parameters
private data class SummaryListContent(
    val month: YearMonth,
    val mode: TagMode,
    val summary: TagSummary,
    val expandedTag: String?,
    val entries: List<TransactionEntity>,
)

private data class SummaryListActions(
    val onTagThem: () -> Unit,
    val onToggle: (String) -> Unit,
    val onOpenEntry: (Long) -> Unit,
)

@Composable
fun TagSummaryScreen(onBack: () -> Unit, onOpenTransaction: (Long) -> Unit, onOpenLog: () -> Unit) {
    val viewModel = rememberTagSummaryViewModel()
    val month by viewModel.month.collectAsState()
    val mode by viewModel.mode.collectAsState()
    val summary by viewModel.summary.collectAsState()
    val expandedTag by viewModel.expandedTag.collectAsState()
    val entries by viewModel.entries.collectAsState()

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TagSummaryHeader(month, onBack, viewModel::changeMonth)
        ModeToggle(mode, viewModel::setMode)
        SummaryList(
            content = SummaryListContent(month, mode, summary, expandedTag, entries),
            actions = SummaryListActions(
                onTagThem = {
                    viewModel.tagThem()
                    onOpenLog()
                },
                onToggle = viewModel::toggleTag,
                onOpenEntry = onOpenTransaction,
            ),
        )
    }
}

@Composable
private fun SummaryList(content: SummaryListContent, actions: SummaryListActions) {
    val isEmpty = content.summary.rows.isEmpty() && content.summary.untaggedCount == 0
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "overview") { OverviewCard(content.summary, content.mode, actions.onTagThem) }
        if (isEmpty) {
            item(key = "empty") {
                Text(
                    text = emptyLine(content.mode, content.month),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                )
            }
        }
        if (content.summary.rows.isNotEmpty()) {
            item(key = "tags") {
                val listContent = TagListContent(content.summary.rows, content.mode, content.expandedTag, content.entries)
                TagListCard(listContent, TagListCallbacks(actions.onToggle, actions.onOpenEntry))
            }
        }
    }
}

@Composable
private fun rememberTagSummaryViewModel(): TagSummaryViewModel {
    val container = (LocalContext.current.applicationContext as ExpenseTrackerApp).container
    return viewModel(
        factory = viewModelFactory {
            initializer { TagSummaryViewModel(container.tagSummaryDao, container.logLink, YearMonth.now()) }
        }
    )
}
