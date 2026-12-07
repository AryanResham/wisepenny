package com.aryan.expensetracker.pipeline

import android.util.Log
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.PendingMessageEntity
import com.aryan.expensetracker.core.db.entity.ProcessedMessageEntity
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.net.NetworkChecker
import com.aryan.expensetracker.feature.transactions.TransactionDao
import com.aryan.expensetracker.feature.transactions.methodLabelOf
import com.aryan.expensetracker.pipeline.capture.ProcessedMessageDao
import com.aryan.expensetracker.pipeline.extraction.ExtractionOutcome
import com.aryan.expensetracker.pipeline.extraction.LlmFallbackExtractor
import com.aryan.expensetracker.pipeline.extraction.NonTransactionFilter
import com.aryan.expensetracker.pipeline.extraction.RegexExtractor
import com.aryan.expensetracker.pipeline.extraction.TransactionDraft
import com.aryan.expensetracker.pipeline.recurring.ChargeRecorder
import com.aryan.expensetracker.pipeline.recurring.NoticeResult
import com.aryan.expensetracker.pipeline.tagging.AutoTagger
import com.aryan.expensetracker.pipeline.tagging.PayeeNormalizer

private const val TAG = "MessagePipeline"

// groups the row write and its processed_messages mark; an interface so tests need no Room
fun interface DatabaseWriter {
    suspend fun inTransaction(block: suspend () -> Unit)
}

// the payee key plus what it earned, carried together so the row builder takes one argument
private data class Tagging(val payeeNormalized: String, val tag: String?)

class MessagePipeline(
    private val transactionDao: TransactionDao,
    private val processedMessageDao: ProcessedMessageDao,
    private val networkChecker: NetworkChecker,
    private val nonTransactionFilter: NonTransactionFilter,
    private val regexExtractor: RegexExtractor,
    private val llmFallbackExtractor: LlmFallbackExtractor,
    private val payeeNormalizer: PayeeNormalizer,
    private val autoTagger: AutoTagger,
    private val databaseWriter: DatabaseWriter,
    private val chargeRecorder: ChargeRecorder? = null,
    // balance snapshots are a side record; the default does nothing, so tests that do not care need no change
    private val balanceRecorder: BalanceRecorder = BalanceRecorder {},
) {

    // one message in, one outcome out; nothing below is allowed to throw past this point
    suspend fun process(message: PendingMessageEntity, isModelAllowed: Boolean = true): PipelineOutcome {
        return try {
            runSteps(message, isModelAllowed)
        } catch (error: Exception) {
            Log.e(TAG, "message ${message.id} threw: ${error.javaClass.simpleName}")
            PipelineOutcome.Failed(error.javaClass.simpleName)
        }
    }

    private suspend fun runSteps(message: PendingMessageEntity, isModelAllowed: Boolean): PipelineOutcome {
        // Step 1: a message a past run finished with must never cost a second look
        if (processedMessageDao.exists(message.messageHash)) return PipelineOutcome.Ignored("repost")

        // Step 1b: a balance in the text is stored on the side; this never decides what the message is
        balanceRecorder.record(message)

        // Step 2: alerts and offers are closed out here; an advance notice is read for the recurring list first
        if (nonTransactionFilter.isNonTransaction(message.body)) {
            recordNoticeQuietly(message)
            return ignore(message)
        }

        // Step 3: the templates are the fast path and cost nothing
        val draft = regexExtractor.extract(message.body, message.receivedAt)
            ?: return fallBackToModel(message, isModelAllowed)

        return save(message, draft)
    }

    // a notice that cannot be stored must still end ignored, or it would retry into a stub transaction
    private suspend fun recordNoticeQuietly(message: PendingMessageEntity) {
        val recorder = chargeRecorder ?: return
        try {
            val result = recorder.recordNotice(message.body, message.receivedAt)
            if (result != NoticeResult.NOT_A_NOTICE) Log.i(TAG, "message ${message.id} notice $result")
        } catch (error: Exception) {
            Log.w(TAG, "message ${message.id} notice not stored: ${error.javaClass.simpleName}")
        }
    }

    // Step 4: no template fit, so the model stands in; held back or offline it waits rather than burning an attempt
    private suspend fun fallBackToModel(message: PendingMessageEntity, isModelAllowed: Boolean): PipelineOutcome {
        if (!isModelAllowed) return PipelineOutcome.WaitForQuota // the drain already hit a wall this run; not logged per message
        if (!networkChecker.isOnline()) return PipelineOutcome.WaitForNetwork

        return when (val outcome = llmFallbackExtractor.extract(message.body, message.receivedAt)) {
            is ExtractionOutcome.NotATransaction -> ignore(message)
            is ExtractionOutcome.Failed -> {
                // google asking us to slow down is not this message's fault, so it keeps its attempts
                if (isQuotaReason(outcome.reason)) {
                    Log.i(TAG, "message ${message.id} waiting on quota: ${outcome.reason}")
                    return PipelineOutcome.WaitForQuota
                }
                Log.w(TAG, "message ${message.id} extraction failed: ${outcome.reason}")
                PipelineOutcome.Failed(outcome.reason)
            }
            is ExtractionOutcome.Transaction -> save(message, outcome.draft)
        }
    }

    private fun isQuotaReason(reason: String): Boolean =
        reason == AppConfig.LLM_REASON_RATE_LIMITED || reason == AppConfig.LLM_REASON_DAILY_CAP

    private suspend fun ignore(message: PendingMessageEntity): PipelineOutcome {
        recordProcessed(message.messageHash, AppConfig.PROCESSED_IGNORED, null)
        Log.i(TAG, "message ${message.id} was not a transaction")
        return PipelineOutcome.Ignored("not a transaction")
    }

    // Steps 5-7: key the payee, auto-tag it, then write the row and its mark in one transaction
    private suspend fun save(
        message: PendingMessageEntity,
        draft: TransactionDraft,
    ): PipelineOutcome {
        // a placeholder payee ("Mobile banking") gets the blank key, which never teaches a rule or a recurring charge
        val payeeNormalized = if (draft.isPayeeNamed) payeeNormalizer.normalize(draft.payeeRaw) else ""
        val tagging = Tagging(payeeNormalized, autoTagger.tagFor(payeeNormalized, draft.amountPaise))
        val existing = findSupersededRow(draft)

        var transactionId = 0L
        databaseWriter.inTransaction {
            transactionId = if (existing == null) {
                transactionDao.insert(newRow(message, draft, tagging))
            } else {
                correct(existing, message, draft)
            }
            recordProcessed(message.messageHash, AppConfig.PROCESSED_SAVED, transactionId)
        }
        Log.i(TAG, "message ${message.id} saved as transaction $transactionId from ${draft.source}")
        return PipelineOutcome.Saved(transactionId)
    }

    // two messages sharing a reference describe one purchase; without a reference we cannot tell
    private suspend fun findSupersededRow(draft: TransactionDraft): TransactionEntity? {
        val reference = draft.referenceNumber
        if (reference.isNullOrBlank()) return null

        val since = System.currentTimeMillis() - AppConfig.DEDUP_LOOKBACK_MS
        return transactionDao.findByReference(reference, draft.direction, since)
    }

    // a later bank message about the same purchase fixes the facts and nothing the user decided
    private suspend fun correct(
        existing: TransactionEntity,
        message: PendingMessageEntity,
        draft: TransactionDraft,
    ): Long {
        transactionDao.update(
            existing.copy(
                amountPaise = draft.amountPaise,
                occurredAt = draft.occurredAt,
                rawMessage = message.body,
                messageHash = message.messageHash,
                accountTail = draft.accountTail,
            )
        )
        // the row stopped carrying the old hash, so that message needs its own mark to stay ignored
        recordProcessed(existing.messageHash, AppConfig.PROCESSED_SUPERSEDED, existing.id)
        return existing.id
    }

    private fun newRow(
        message: PendingMessageEntity,
        draft: TransactionDraft,
        tagging: Tagging,
    ): TransactionEntity = TransactionEntity(
        amountPaise = draft.amountPaise,
        direction = draft.direction,
        payeeRaw = draft.payeeRaw,
        payeeNormalized = tagging.payeeNormalized,
        tag = tagging.tag,
        description = null,
        occurredAt = draft.occurredAt,
        capturedAt = System.currentTimeMillis(),
        referenceNumber = draft.referenceNumber,
        accountTail = draft.accountTail,
        source = draft.source,
        templateId = draft.templateId,
        placeFromMessage = draft.placeFromMessage,
        latitude = message.latitude,
        longitude = message.longitude,
        rawMessage = message.body,
        messageHash = message.messageHash,
        type = typeFor(draft.direction),
        method = methodLabelOf(draft.templateId),
        entrySource = AppConfig.ENTRY_SMS,
    )

    // the bank's direction gives the starting type; the user can re-type the row later without touching direction
    private fun typeFor(direction: String): String =
        if (direction == AppConfig.DIRECTION_CREDIT) AppConfig.TYPE_RECEIVED else AppConfig.TYPE_SPENT

    private suspend fun recordProcessed(messageHash: String, outcome: String, transactionId: Long?) {
        processedMessageDao.insert(
            ProcessedMessageEntity(
                messageHash = messageHash,
                outcome = outcome,
                transactionId = transactionId,
                processedAt = System.currentTimeMillis(),
            )
        )
    }
}
