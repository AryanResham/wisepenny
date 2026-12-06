package com.aryan.expensetracker.feature.transactions

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aryan.expensetracker.core.db.entity.PayeeRuleEntity
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.feature.common.MonthSummary
import com.aryan.expensetracker.feature.common.sumBankSpentPaise
import com.aryan.expensetracker.feature.common.sumCashSpentPaise
import com.aryan.expensetracker.feature.common.sumReceivedPaise
import com.aryan.expensetracker.feature.common.sumSpentPaise
import com.aryan.expensetracker.pipeline.capture.PendingMessageDao
import com.aryan.expensetracker.pipeline.tagging.PayeeRuleDao
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "TransactionsViewModel"

// what a tag write replaced, held in memory so undo costs no table and dies with the screen
private data class TagUndo(
    val previousRows: List<TransactionEntity>,
    val previousRules: Map<String, PayeeRuleEntity?>,
)

// the id makes two identical messages distinct, so the second snackbar is never swallowed
data class TagEvent(val id: Long, val message: String)

// where capture got to, read on demand because prefs are not reactive and a fake needs no context
fun interface CaptureMark {
    fun lastSeenSmsAt(): Long
}

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionsViewModel(
    private val transactionDao: TransactionDao,
    private val payeeRuleDao: PayeeRuleDao,
    private val pendingMessageDao: PendingMessageDao,
    private val captureMark: CaptureMark,
    private val logLink: LogLink,
) : ViewModel() {

    private val monthState = MutableStateFlow(YearMonth.now())

    private val customRangeState = MutableStateFlow<DayRange?>(null)

    // the month or the custom range the Log covers; the card, the count and the list all read this
    val window: StateFlow<LogWindow> = combine(monthState, customRangeState) { month, range -> LogWindow(month, range) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, LogWindow(YearMonth.now(), null))

    private val sheetFiltersState = MutableStateFlow(NO_SHEET_FILTERS)
    val sheetFilters: StateFlow<SheetFilters> = sheetFiltersState.asStateFlow()

    private val queryState = MutableStateFlow("")
    val query: StateFlow<String> = queryState.asStateFlow()

    private val selectedIdsState = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = selectedIdsState.asStateFlow()

    private val tagEventState = MutableStateFlow<TagEvent?>(null)
    val tagEvent: StateFlow<TagEvent?> = tagEventState.asStateFlow()

    private val lastSeenSmsAtState = MutableStateFlow(captureMark.lastSeenSmsAt())

    private var pendingUndo: TagUndo? = null
    private var tagEventCount = 0L

    // the card and the untagged count read the whole window, never the filtered list
    private val monthRows: StateFlow<List<TransactionEntity>> = window
        .flatMapLatest { shownWindow ->
            val bounds = windowBounds(shownWindow, ZoneId.systemDefault())
            transactionDao.observeBetween(bounds.fromMillis, bounds.toMillis)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // window, search and sheet go to sqlite as one query; a search still ignores a month window
    val rows: StateFlow<List<TransactionEntity>> = combine(window, queryState, sheetFiltersState) { shownWindow, text, filters ->
        buildLogQuery(LogQueryInput(shownWindow, text, filters), ZoneId.systemDefault())
    }
        .flatMapLatest { query -> observeLog(query) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // flips true the moment chat writes a first cash entry, which unhides the cash scope
    val hasCash: StateFlow<Boolean> = transactionDao.observeHasCash()
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val filterState = MutableStateFlow(LogFilter.ALL)
    val filter: StateFlow<LogFilter> = combine(filterState, hasCash) { chip, cash -> effectiveFilter(chip, cash) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, LogFilter.ALL)

    // the chip narrows whatever list is showing: the month, or search hits across every month
    val visibleRows: StateFlow<List<TransactionEntity>> = combine(rows, filter) { shownRows, chip ->
        filterRows(shownRows, chip)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // counted from the month rows already observed, so it costs no query; null away from the current month
    val untaggedCount: StateFlow<Int?> = combine(window, monthRows) { shownWindow, shownMonthRows ->
        if (shownWindow.customRange != null) null
        else countUntaggedThisMonth(shownMonthRows, shownWindow.month, YearMonth.now())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // the header keeps reporting the month even while the list below shows search hits
    val summary: StateFlow<MonthSummary> = combine(
        window,
        monthRows,
        pendingMessageDao.observeCount(),
        lastSeenSmsAtState,
    ) { shownWindow, rows, pendingCount, lastSeenSmsAt ->
        MonthSummary(
            month = shownWindow.month,
            spentPaise = sumSpentPaise(rows),
            receivedPaise = sumReceivedPaise(rows),
            lastSmsAt = lastSeenSmsAt,
            pendingCount = pendingCount,
            bankSpentPaise = sumBankSpentPaise(rows),
            cashSpentPaise = sumCashSpentPaise(rows),
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, MonthSummary(YearMonth.now(), 0L, 0L, 0L, 0))

    val isDatabaseEmpty: StateFlow<Boolean> = transactionDao.observeTotalCount()
        .map { count -> count == 0 }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    // the tag summary's "Tag them" lands here even while this tab is hidden; applied once, then cleared
    init {
        viewModelScope.launch {
            logLink.untaggedRequest.collect { month ->
                if (month == null) return@collect
                showUntagged(month)
                logLink.clear()
            }
        }
    }

    // prefs are not reactive, so the capture mark is re-read whenever the screen comes forward
    fun refreshStatus() {
        lastSeenSmsAtState.value = captureMark.lastSeenSmsAt()
    }

    fun changeMonth(step: Int) {
        monthState.value = monthState.value.plusMonths(step.toLong())
    }

    // the month's untagged rows and nothing else: range and sheet cleared, search cleared, chip on, selection dropped
    fun showUntagged(month: YearMonth) {
        monthState.value = month
        customRangeState.value = null
        sheetFiltersState.value = NO_SHEET_FILTERS
        queryState.value = ""
        filterState.value = LogFilter.UNTAGGED
        selectedIdsState.value = emptySet()
    }

    fun setQuery(text: String) {
        queryState.value = text
    }

    // a new chip clears the selection, so rows the chip just hid can never be bulk-tagged by accident
    fun setFilter(filter: LogFilter) {
        filterState.value = filter
        selectedIdsState.value = emptySet()
    }

    // Apply moves the window and swaps the narrowing in one step; like a chip, it clears the selection
    fun applyFilters(applied: AppliedFilters) {
        val month = applied.month
        if (month != null) monthState.value = month
        customRangeState.value = applied.customRange
        sheetFiltersState.value = applied.filters
        selectedIdsState.value = emptySet()
    }

    // a long press starts selection mode, and a later one just adds to what is already selected
    fun startSelection(id: Long) {
        selectedIdsState.value = selectedIdsState.value + id
    }

    fun toggleSelection(id: Long) {
        val current = selectedIdsState.value
        selectedIdsState.value = if (current.contains(id)) current - id else current + id
    }

    fun clearSelection() {
        selectedIdsState.value = emptySet()
    }

    fun clearTagEvent() {
        tagEventState.value = null
    }

    fun tagSelected(tag: String) {
        val ids = selectedIdsState.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                val previousRows = captureUndo(ids)
                transactionDao.setTagOnly(ids, tag)
                learnPayees(previousRows.map { it.payeeNormalized }, tag)
                announceTagWrite(ids.size, tag)
                selectedIdsState.value = emptySet()
            } catch (error: Exception) {
                Log.e(TAG, "bulk tag write failed: ${error.javaClass.simpleName}, rows=${ids.size}")
            }
        }
    }

    // puts the rows back as they were and unlearns any rule the write had just created
    fun undoLastTag() {
        val undo = pendingUndo ?: return
        pendingUndo = null
        viewModelScope.launch {
            try {
                for (row in undo.previousRows) transactionDao.update(row)
                for ((payeeNormalized, rule) in undo.previousRules) {
                    if (rule == null) payeeRuleDao.deleteByPayee(payeeNormalized)
                    else payeeRuleDao.upsert(rule)
                }
            } catch (error: Exception) {
                Log.e(TAG, "undo failed: ${error.javaClass.simpleName}")
            }
        }
    }

    private suspend fun captureUndo(ids: List<Long>): List<TransactionEntity> {
        val previousRows = transactionDao.byIds(ids)
        val previousRules = mutableMapOf<String, PayeeRuleEntity?>()
        for (row in previousRows) {
            if (row.payeeNormalized.isBlank()) continue
            previousRules[row.payeeNormalized] = payeeRuleDao.findByPayee(row.payeeNormalized)
        }
        pendingUndo = TagUndo(previousRows, previousRules)
        return previousRows
    }

    // the learning loop: once a payee is tagged by hand, the next message from it arrives pre-tagged
    private suspend fun learnPayees(payees: List<String>, tag: String) {
        val now = System.currentTimeMillis()
        for (payeeNormalized in payees.distinct()) {
            if (payeeNormalized.isBlank()) continue
            payeeRuleDao.upsert(PayeeRuleEntity(payeeNormalized, tag, now))
        }
    }

    private fun announceTagWrite(count: Int, tag: String) {
        tagEventCount++
        val message = if (count == 1) "Tagged as $tag" else "Tagged $count as $tag"
        tagEventState.value = TagEvent(tagEventCount, message)
    }

    // Room cannot take a data class, so the query is spread into observeLog's parameters here and only here
    private fun observeLog(query: LogQuery): Flow<List<TransactionEntity>> = transactionDao.observeLog(
        query.fromMillis, query.toMillis, query.search, query.type,
        query.tags, query.isTagFilterOff, query.includeUntagged,
        query.minPaise, query.maxPaise, query.methods, query.isMethodFilterOff,
    )
}
