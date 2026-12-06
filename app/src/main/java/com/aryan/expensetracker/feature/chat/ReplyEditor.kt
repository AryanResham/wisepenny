package com.aryan.expensetracker.feature.chat

import android.util.Log
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import com.aryan.expensetracker.core.result.AppResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.Json

private const val TAG = "ReplyEditor"
private const val REPLY_SAVED_SUFFIX = " Your reply is saved."
private const val REPLY_NOTE_CHANGED_LINE = "That note changed while I was reading. Nothing was changed."

// session-only state of replies: which are being read, why a read failed, which entries just changed
data class ReplyState(
    val readingIds: Set<Long> = emptySet(),
    val failures: Map<Long, String> = emptyMap(),
    val highlightedItemIds: Set<Long> = emptySet(),
)

// runs one reply end to end: the model reads it, plain code checks it, the applier writes it
class ReplyEditor(
    private val replyParser: ReplyParser,
    private val replyApplier: ReplyApplier,
    private val chatDao: ChatDao,
    private val clock: ChatClock = ChatClock.SYSTEM,
) {
    private val json: Json = Json { ignoreUnknownKeys = true }
    private val targetByEdit: MutableMap<Long, Long> = mutableMapOf()
    private val stateFlow = MutableStateFlow(ReplyState())
    val state: StateFlow<ReplyState> = stateFlow.asStateFlow()

    // a reply aimed at this note is in flight
    fun isReadingFor(targetId: Long): Boolean = targetByEdit.containsValue(targetId)

    // never throws: a failure becomes a line on the reply's card, and the reply text stays saved
    suspend fun read(editId: Long) {
        if (targetByEdit.containsKey(editId)) return
        try {
            val edit = chatDao.messageById(editId)
            val targetId = edit?.replyToId
            if (edit == null || targetId == null || edit.parseJson != null) return
            val target = chatDao.messageById(targetId) ?: return
            markReading(editId, targetId)
            readReply(edit, target)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.e(TAG, "reply $editId failed: ${error.javaClass.simpleName}")
            recordFailure(editId, NOTE_SAVE_FAILED_LINE)
        } finally {
            unmarkReading(editId)
        }
    }

    suspend fun undo(editId: Long) {
        try {
            val result = replyApplier.undo(editId)
            Log.i(TAG, "reply $editId undo: $result")
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.e(TAG, "reply $editId undo failed: ${error.javaClass.simpleName}")
        }
    }

    fun clearHighlight(ids: Set<Long>) {
        stateFlow.update { it.copy(highlightedItemIds = it.highlightedItemIds - ids) }
    }

    // Step 1: ask the model; Step 2: check its answer; Step 3: store a question or apply the edits
    private suspend fun readReply(edit: ChatMessageEntity, target: ChatMessageEntity) {
        val editId = edit.id
        val items = chatDao.itemsFor(target.id)
        val noteDay = noteRefOf(target)?.noteDay ?: clock.dayOf(target.createdAt)
        val sentOn = clock.dayOf(edit.createdAt)
        val answer = replyParser.read(ReplyRequest(target.text, edit.text, items, noteDay, sentOn))
        if (answer is AppResult.Failure) {
            handleFailure(editId, answer.reason)
            return
        }
        val check = ReplyCheck(items.map { it.amountPaise }, noteDay, sentOn)
        val plan = planReply((answer as AppResult.Success).data, check)
        if (plan is ReplyPlan.Question) {
            Log.i(TAG, "reply $editId: question")
            replyApplier.saveOutcome(editId, questionRecord(plan.text))
            return
        }
        if (plan is ReplyPlan.Edits) {
            applyPlan(editId, items.map { it.id }, plan)
            return
        }
        Log.i(TAG, "reply $editId: unreadable")
        replyApplier.saveOutcome(editId, questionRecord(REPLY_UNREADABLE_LINE))
    }

    // a model that answered with something that is not json is an unreadable reply, not a network failure
    private suspend fun handleFailure(editId: Long, reason: String) {
        if (reason.startsWith(REPLY_DECODE_REASON)) {
            Log.i(TAG, "reply $editId: unreadable")
            replyApplier.saveOutcome(editId, questionRecord(REPLY_UNREADABLE_LINE))
            return
        }
        Log.e(TAG, "reply $editId not read: $reason")
        recordFailure(editId, describeLlmFailure(reason) + REPLY_SAVED_SUFFIX)
    }

    private suspend fun applyPlan(editId: Long, itemIds: List<Long>, plan: ReplyPlan.Edits) {
        val result = replyApplier.apply(editId, itemIds, plan.edits)
        Log.i(TAG, "reply $editId: ${plan.edits.size} edits, $result")
        if (result == ReplyApplyResult.APPLIED) {
            val record = decodeReplyRecord(chatDao.messageById(editId)?.parseJson, json)
            val changedIds = record?.changedItemIds.orEmpty().toSet()
            stateFlow.update { it.copy(highlightedItemIds = it.highlightedItemIds + changedIds) }
        }
        if (result == ReplyApplyResult.NOTE_CHANGED) {
            replyApplier.saveOutcome(editId, questionRecord(REPLY_NOTE_CHANGED_LINE))
        }
        if (result == ReplyApplyResult.NOTE_UNDONE) replyApplier.saveOutcome(editId, questionRecord(UNDONE_LINE))
    }

    private fun markReading(editId: Long, targetId: Long) {
        targetByEdit[editId] = targetId
        stateFlow.update { it.copy(readingIds = it.readingIds + editId, failures = it.failures - editId) }
    }

    private fun unmarkReading(editId: Long) {
        targetByEdit.remove(editId)
        stateFlow.update { it.copy(readingIds = it.readingIds - editId) }
    }

    private fun recordFailure(editId: Long, text: String) {
        stateFlow.update { it.copy(failures = it.failures + (editId to text)) }
    }
}
