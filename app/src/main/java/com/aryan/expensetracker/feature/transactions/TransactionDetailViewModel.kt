package com.aryan.expensetracker.feature.transactions

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import com.aryan.expensetracker.core.db.entity.PayeeRuleEntity
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.feature.chat.ChatDao
import com.aryan.expensetracker.pipeline.tagging.PayeeRuleDao
import java.time.ZoneId
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "TransactionDetailVM"

@OptIn(ExperimentalCoroutinesApi::class)
class TransactionDetailViewModel(
    private val transactionId: Long,
    private val transactionDao: TransactionDao,
    private val payeeRuleDao: PayeeRuleDao,
    private val chatDao: ChatDao,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {

    val row: StateFlow<TransactionEntity?> = transactionDao.observeById(transactionId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // the chat note a row was matched from or added by; null for rows chat never touched
    val note: StateFlow<ChatMessageEntity?> = row
        .flatMapLatest { current ->
            val messageId = current?.chatMessageId
            if (messageId == null) flowOf(null) else chatDao.observeMessage(messageId)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // null is view mode; a form is edit mode
    private val formState = MutableStateFlow<EditForm?>(null)
    val form: StateFlow<EditForm?> = formState.asStateFlow()

    private val errorState = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = errorState.asStateFlow()

    // set after a delete so the screen pops back instead of showing an empty page
    private val isDeletedState = MutableStateFlow(false)
    val isDeleted: StateFlow<Boolean> = isDeletedState.asStateFlow()

    fun startEdit() {
        val current = row.value ?: return
        errorState.value = null
        formState.value = formFromRow(current, zone)
    }

    fun updateForm(form: EditForm) {
        formState.value = form
    }

    fun cancelEdit() {
        errorState.value = null
        formState.value = null
    }

    // Step 1: validate into a row, Step 2: write it, Step 3: keep the payee rule in step with the tag
    fun save() {
        val before = row.value ?: return
        val form = formState.value ?: return
        val result = applyForm(before, form, zone)
        if (result is AppResult.Failure) {
            errorState.value = result.reason
            return
        }
        val after = (result as AppResult.Success).data
        viewModelScope.launch {
            try {
                transactionDao.update(after)
                updateRule(ruleChangeFor(before, after), after)
                errorState.value = null
                formState.value = null
            } catch (error: Exception) {
                Log.e(TAG, "save failed for transaction $transactionId: ${error.javaClass.simpleName}")
                errorState.value = "Could not save. Try again."
            }
        }
    }

    // only cash and manual rows; an sms row is the bank's record
    fun delete() {
        val current = row.value ?: return
        if (!canDelete(current)) return
        viewModelScope.launch {
            try {
                transactionDao.delete(current)
                isDeletedState.value = true
            } catch (error: Exception) {
                Log.e(TAG, "delete failed for transaction $transactionId: ${error.javaClass.simpleName}")
            }
        }
    }

    private suspend fun updateRule(change: RuleChange, after: TransactionEntity) {
        if (change == RuleChange.NONE) return
        if (after.payeeNormalized.isBlank()) return // chat, cash and no-payee rows never own a rule
        val tag = after.tag
        if (change == RuleChange.FORGET || tag == null) {
            payeeRuleDao.deleteByPayee(after.payeeNormalized)
            return
        }
        payeeRuleDao.upsert(PayeeRuleEntity(after.payeeNormalized, tag, System.currentTimeMillis()))
    }
}
