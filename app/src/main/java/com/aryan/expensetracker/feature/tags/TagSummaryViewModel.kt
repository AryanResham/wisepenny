package com.aryan.expensetracker.feature.tags

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.feature.common.monthStartMillis
import com.aryan.expensetracker.feature.transactions.LogLink
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

// what the open tag's entries depend on, so one flatMapLatest covers month, mode and tag together
private data class EntryQuery(val month: YearMonth, val mode: TagMode, val tag: String?)

@OptIn(ExperimentalCoroutinesApi::class)
class TagSummaryViewModel(
    private val tagSummaryDao: TagSummaryDao,
    private val logLink: LogLink,
    startMonth: YearMonth,
) : ViewModel() {

    private val monthState = MutableStateFlow(startMonth)
    val month: StateFlow<YearMonth> = monthState.asStateFlow()

    private val modeState = MutableStateFlow(TagMode.SPENT)
    val mode: StateFlow<TagMode> = modeState.asStateFlow()

    private val expandedTagState = MutableStateFlow<String?>(null)
    val expandedTag: StateFlow<String?> = expandedTagState.asStateFlow()

    // one grouped query per month and mode; Room re-emits it whenever a row is re-tagged elsewhere
    val summary: StateFlow<TagSummary> = combine(monthState, modeState) { month, mode -> Pair(month, mode) }
        .flatMapLatest { (month, mode) -> observeTotals(month, mode) }
        .map { totals -> buildTagSummary(totals) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, EMPTY_TAG_SUMMARY)

    // only the open tag's rows are loaded, and only while it is open
    val entries: StateFlow<List<TransactionEntity>> =
        combine(monthState, modeState, expandedTagState) { month, mode, tag -> EntryQuery(month, mode, tag) }
            .flatMapLatest { query -> observeEntries(query) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // an open tag belongs to the month and mode it was opened in, so switching either closes it
    fun changeMonth(step: Int) {
        monthState.value = monthState.value.plusMonths(step.toLong())
        expandedTagState.value = null
    }

    fun setMode(mode: TagMode) {
        if (mode == modeState.value) return
        modeState.value = mode
        expandedTagState.value = null
    }

    // one tag open at a time; tapping the open one closes it
    fun toggleTag(tag: String) {
        expandedTagState.value = if (expandedTagState.value == tag) null else tag
    }

    // the Log picks this up and shows the same month with the Untagged chip on
    fun tagThem() {
        logLink.requestUntagged(monthState.value)
    }

    private fun observeTotals(month: YearMonth, mode: TagMode): Flow<List<TagTotal>> {
        val from = monthStartMillis(month)
        val to = monthStartMillis(month.plusMonths(1))
        if (mode == TagMode.MONEY_IN) return tagSummaryDao.observeReceivedByTag(from, to)
        return tagSummaryDao.observeSpentByTag(from, to)
    }

    private fun observeEntries(query: EntryQuery): Flow<List<TransactionEntity>> {
        val tag = query.tag ?: return flowOf(emptyList())
        val from = monthStartMillis(query.month)
        val to = monthStartMillis(query.month.plusMonths(1))
        return tagSummaryDao.observeTagEntries(from, to, query.mode.type, tag)
    }
}
