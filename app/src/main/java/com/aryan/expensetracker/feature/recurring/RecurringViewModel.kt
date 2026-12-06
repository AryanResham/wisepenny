package com.aryan.expensetracker.feature.recurring

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.pipeline.recurring.ChargeRecorder
import com.aryan.expensetracker.pipeline.recurring.NoticeRescanFlag
import com.aryan.expensetracker.pipeline.recurring.NoticeRescanner
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "RecurringViewModel"
private const val RESCAN_FAILED_TEXT = "Could not read your messages. Check the SMS permission and try again."

// the rescan card's state; resultText is shown once after a successful run, in this session only
data class RescanUi(
    val isVisible: Boolean,
    val isRunning: Boolean = false,
    val resultText: String? = null,
    val errorText: String? = null,
)

class RecurringViewModel(
    private val recurringChargeDao: RecurringChargeDao,
    private val chargeRecorder: ChargeRecorder,
    private val noticeRescanner: NoticeRescanner,
    private val rescanFlag: NoticeRescanFlag,
) : ViewModel() {

    // due dates are stored as bank-zone midnights, so they are read back in the same zone
    private val zone: ZoneId = ZoneId.of(AppConfig.BANK_TIME_ZONE)

    val list: StateFlow<ChargeListUi> = recurringChargeDao.observeActive()
        .map { charges -> chargeListOf(charges, LocalDate.now(zone), zone) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ChargeListUi(emptyList(), null))

    private val rescanState = MutableStateFlow(RescanUi(isVisible = !rescanFlag.isDone()))
    val rescan: StateFlow<RescanUi> = rescanState.asStateFlow()

    // a failure is already logged by the recorder, and the list simply stays as it was
    init {
        viewModelScope.launch { chargeRecorder.refreshPatterns(System.currentTimeMillis()) }
    }

    fun startRescan() {
        if (rescanState.value.isRunning) return
        rescanState.value = rescanState.value.copy(isRunning = true, errorText = null)
        viewModelScope.launch { finishRescan() }
    }

    // a success marks the card done for this template version; a failure leaves it so the user can retry
    private suspend fun finishRescan() {
        val now = System.currentTimeMillis()
        when (val result = noticeRescanner.rescan(now)) {
            is AppResult.Failure -> {
                rescanState.value = RescanUi(isVisible = true, errorText = RESCAN_FAILED_TEXT)
            }
            is AppResult.Success -> {
                chargeRecorder.refreshPatterns(now)
                rescanFlag.markDone()
                rescanState.value = RescanUi(isVisible = false, resultText = rescanResultText(result.data))
            }
        }
    }

    fun rename(id: Long, label: String) {
        val cleaned = label.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            try {
                recurringChargeDao.setLabel(id, cleaned.take(AppConfig.MAX_CHARGE_LABEL_LENGTH))
            } catch (error: Exception) {
                Log.e(TAG, "rename failed: ${error.javaClass.simpleName}")
            }
        }
    }

    fun dismiss(id: Long) {
        viewModelScope.launch {
            try {
                recurringChargeDao.dismiss(id)
            } catch (error: Exception) {
                Log.e(TAG, "dismiss failed: ${error.javaClass.simpleName}")
            }
        }
    }
}
