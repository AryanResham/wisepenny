package com.aryan.expensetracker.feature.balances

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.feature.transactions.TransactionDao
import com.aryan.expensetracker.pipeline.capture.BalanceScan
import java.time.YearMonth
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "BalancesViewModel"
private const val SAVE_FAILED: String = "Could not save. Try again."

class BalancesViewModel(
    private val month: YearMonth,
    private val transactionDao: TransactionDao,
    private val monthBalanceDao: MonthBalanceDao,
    private val balanceSnapshotDao: BalanceSnapshotDao,
    private val balanceScan: BalanceScan,
    private val balanceReminder: BalanceReminder,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

    private val bounds: MonthBounds = monthBoundsOf(month)

    // null while the saved figures load
    private val formState = MutableStateFlow<BalanceForm?>(null)
    val form: StateFlow<BalanceForm?> = formState.asStateFlow()

    private val errorState = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = errorState.asStateFlow()

    // set after a save so the screen pops back to the log
    private val isSavedState = MutableStateFlow(false)
    val isSaved: StateFlow<Boolean> = isSavedState.asStateFlow()

    // from the earliest start an sms may supply to the month's end; the windows trim the rest
    private val rows: StateFlow<List<TransactionEntity>> = transactionDao
        .observeBetween(bounds.startMillis - AppConfig.BALANCE_START_MAX_AGE_MS, bounds.endMillis)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // recomputed on every keystroke and every new row, as the design's live result boxes are
    val results: StateFlow<BalanceResults?> = combine(formState, rows) { form, windowRows ->
        if (form == null) null else compareBalances(CompareInput(form, windowRows, bounds, nowMillis()))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val isReminderOnState = MutableStateFlow(balanceReminder.isOn())
    val isReminderOn: StateFlow<Boolean> = isReminderOnState.asStateFlow()

    init {
        viewModelScope.launch { loadForm() }
        viewModelScope.launch { balanceScan.scanInbox() } // logs its own counts; the snapshot flow carries any new balance here
    }

    fun type(slot: BalanceSlot, text: String) {
        val current = formState.value ?: return
        errorState.value = null
        formState.value = withTyped(current, slot, text)
    }

    // a setting, not a balance: it applies at once and is not part of Save
    fun setReminder(isOn: Boolean) {
        balanceReminder.setOn(isOn)
        isReminderOnState.value = isOn
    }

    // Step 1: validate into a row, Step 2: write it; sms figures are stored as null on purpose
    fun save() {
        val current = formState.value ?: return
        val result = entityFromForm(current, month, nowMillis())
        if (result is AppResult.Failure) {
            errorState.value = result.reason
            return
        }
        val entity = (result as AppResult.Success).data
        viewModelScope.launch {
            try {
                monthBalanceDao.upsert(entity)
                isSavedState.value = true
            } catch (error: Exception) {
                Log.e(TAG, "save failed for $month: ${error.javaClass.simpleName}")
                errorState.value = SAVE_FAILED
            }
        }
    }

    // Step 1: the saved figures, Step 2: bank sms balances fill what the user has not typed, and keep refreshing
    private suspend fun loadForm() {
        val saved = try {
            monthBalanceDao.findByMonth(month.toString())
        } catch (error: Exception) {
            Log.e(TAG, "load failed for $month: ${error.javaClass.simpleName}")
            null
        }
        formState.value = formFromSaved(saved)
        try {
            combine(
                balanceSnapshotDao.observeLatestBefore(bounds.startMillis),
                balanceSnapshotDao.observeLatestBefore(bounds.endMillis),
            ) { start, latest -> SnapshotPair(start, latest) }
                .collect { pair -> formState.value = applySnapshots(formState.value ?: formFromSaved(saved), pair, bounds) }
        } catch (error: Exception) {
            Log.e(TAG, "snapshot watch stopped for $month: ${error.javaClass.simpleName}")
        }
    }
}
