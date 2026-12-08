package com.aryan.expensetracker.pipeline

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.PendingMessageEntity
import com.aryan.expensetracker.core.net.NetworkChecker
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.pipeline.extraction.FallbackCounter
import com.aryan.expensetracker.pipeline.extraction.LlmFallbackExtractor
import com.aryan.expensetracker.pipeline.extraction.NonTransactionFilter
import com.aryan.expensetracker.pipeline.extraction.RegexExtractor
import com.aryan.expensetracker.pipeline.extraction.realTemplates
import com.aryan.expensetracker.pipeline.tagging.AutoTagger
import com.aryan.expensetracker.pipeline.tagging.PayeeNormalizer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val NO_TEMPLATE_FITS = "An unreadable bank update in a shape we have never seen"

private const val A_CARD_MESSAGE = "Spent Rs.250.00 From HDFC Bank Card x1234 At Some Shop On 2026-12-05:10:30:00"

private const val A_MODEL_TRANSACTION = """
{"isTransaction":true,"amount":"250.00","direction":"DEBIT","merchant":"Some Shop","referenceNumber":"REF1"}
"""

class MessageProcessingWorkerTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val transactionDao = FakeTransactionDao()
    private val processedMessageDao = FakeProcessedMessageDao()

    private fun pipelineWith(client: FakeLlmClient, isOnline: Boolean): MessagePipeline =
        MessagePipeline(
            transactionDao,
            processedMessageDao,
            NetworkChecker { isOnline },
            NonTransactionFilter(),
            RegexExtractor(realTemplates()),
            LlmFallbackExtractor(client, json, FallbackCounter {}),
            PayeeNormalizer(),
            AutoTagger(FakePayeeRuleDao(), transactionDao),
            DatabaseWriter { block -> block() },
        )

    private fun queued(attemptCount: Int): PendingMessageEntity = PendingMessageEntity(
        id = 1L,
        sender = "HDFCBK",
        body = NO_TEMPLATE_FITS,
        receivedAt = System.currentTimeMillis(),
        attemptCount = attemptCount,
        messageHash = "hash-one",
        latitude = null,
        longitude = null,
    )

    @Test
    fun offlineLeavesTheMessageAndItsAttemptCountAlone() = runTest {
        val pendingMessageDao = FakePendingMessageDao(listOf(queued(attemptCount = 3)))
        val pipeline = pipelineWith(FakeLlmClient(AppResult.Success(A_MODEL_TRANSACTION)), isOnline = false)

        val report = drainQueue(pendingMessageDao, transactionDao, processedMessageDao, pipeline)

        assertEquals(1, report.stillWaiting)
        assertEquals(3, pendingMessageDao.queue.single().attemptCount)
    }

    // one rate limit means every later model call would get the same answer, so the model is asked only once
    @Test
    fun aRateLimitAsksTheModelOnceAndBurnsNoAttempts() = runTest {
        val first = queued(attemptCount = 2)
        val second = queued(attemptCount = 0).copy(id = 2L, messageHash = "hash-two", receivedAt = first.receivedAt + 1)
        val pendingMessageDao = FakePendingMessageDao(listOf(first, second))
        val client = FakeLlmClient(AppResult.Failure(AppConfig.LLM_REASON_RATE_LIMITED))

        val report = drainQueue(pendingMessageDao, transactionDao, processedMessageDao, pipelineWith(client, isOnline = true))

        assertEquals(2, report.waiting)
        assertEquals(1, client.extractionCalls)
        assertEquals(2, pendingMessageDao.queue.first { it.id == 1L }.attemptCount)
        assertEquals(0, pendingMessageDao.queue.first { it.id == 2L }.attemptCount)
        assertTrue(transactionDao.rows.isEmpty())
    }

    // the backfill bug: a rate-limited head of the queue must not block what the templates read for free
    @Test
    fun aRateLimitedFirstMessageDoesNotBlockTemplateReadableOnes() = runTest {
        val first = queued(attemptCount = 1)
        val readable = queued(attemptCount = 0)
            .copy(id = 2L, body = A_CARD_MESSAGE, messageHash = "hash-two", receivedAt = first.receivedAt + 1)
        val unreadable = queued(attemptCount = 0)
            .copy(id = 3L, messageHash = "hash-three", receivedAt = first.receivedAt + 2)
        val pendingMessageDao = FakePendingMessageDao(listOf(first, readable, unreadable))
        val client = FakeLlmClient(AppResult.Failure(AppConfig.LLM_REASON_RATE_LIMITED))

        val report = drainQueue(pendingMessageDao, transactionDao, processedMessageDao, pipelineWith(client, isOnline = true))

        assertEquals(1, report.saved)
        assertEquals(2, report.waiting)
        assertEquals(1, client.extractionCalls)
        assertEquals(AppConfig.SOURCE_REGEX, transactionDao.rows.single().source)
        assertEquals(listOf(1L, 3L), pendingMessageDao.queue.map { it.id }.sorted())
        assertEquals(1, pendingMessageDao.queue.first { it.id == 1L }.attemptCount)
        assertEquals(0, pendingMessageDao.queue.first { it.id == 3L }.attemptCount)
    }

    @Test
    fun aFailureUnderTheCapCountsOneAttemptAndStaysQueued() = runTest {
        val pendingMessageDao = FakePendingMessageDao(listOf(queued(attemptCount = 0)))
        val pipeline = pipelineWith(FakeLlmClient(AppResult.Failure("http 503")), isOnline = true)

        val report = drainQueue(pendingMessageDao, transactionDao, processedMessageDao, pipeline)

        assertEquals(1, report.stillWaiting)
        assertEquals(1, pendingMessageDao.queue.single().attemptCount)
        assertTrue(transactionDao.rows.isEmpty())
    }

    // the rule that keeps the app honest: nothing leaves the queue without becoming visible somewhere
    @Test
    fun aMessageOutOfAttemptsBecomesAStubRowInsteadOfVanishing() = runTest {
        val pendingMessageDao =
            FakePendingMessageDao(listOf(queued(attemptCount = AppConfig.MAX_PROCESSING_ATTEMPTS)))
        val pipeline = pipelineWith(FakeLlmClient(AppResult.Failure("http 503")), isOnline = true)

        val report = drainQueue(pendingMessageDao, transactionDao, processedMessageDao, pipeline)

        assertEquals(0, report.stillWaiting)
        assertTrue(pendingMessageDao.queue.isEmpty())
        val stub = transactionDao.rows.single()
        assertEquals(0L, stub.amountPaise)
        assertEquals(AppConfig.STUB_PAYEE, stub.payeeRaw)
        assertEquals(NO_TEMPLATE_FITS, stub.rawMessage)
    }

    // the phone bug: a stub already written for this sms, and the same sms back in the queue out of attempts
    @Test
    fun aMessageThatAlreadyHasAStubRetiresWithoutBlockingTheOnesBehindIt() = runTest {
        val stuck = queued(attemptCount = AppConfig.MAX_PROCESSING_ATTEMPTS)
        val readable = queued(attemptCount = 0)
            .copy(id = 2L, body = A_CARD_MESSAGE, messageHash = "hash-two", receivedAt = stuck.receivedAt + 1)
        val pendingMessageDao = FakePendingMessageDao(listOf(stuck))
        val pipeline = pipelineWith(FakeLlmClient(AppResult.Failure("http 503")), isOnline = true)
        drainQueue(pendingMessageDao, transactionDao, processedMessageDao, pipeline)
        assertTrue(pendingMessageDao.queue.isEmpty())
        processedMessageDao.records.remove("hash-one") // an older build wrote the stub with no mark
        pendingMessageDao.queue.addAll(listOf(stuck, readable))

        val report = drainQueue(pendingMessageDao, transactionDao, processedMessageDao, pipeline)

        assertEquals(1, report.gaveUp)
        assertEquals(1, report.saved)
        assertTrue(pendingMessageDao.queue.isEmpty())
        assertEquals(1, transactionDao.rows.count { it.messageHash == "hash-one" })
    }

    // the mark is what keeps the inbox reader from queueing a given-up sms again
    @Test
    fun aGivenUpMessageIsMarkedSoItIsNeverQueuedAgain() = runTest {
        val pendingMessageDao =
            FakePendingMessageDao(listOf(queued(attemptCount = AppConfig.MAX_PROCESSING_ATTEMPTS)))
        val pipeline = pipelineWith(FakeLlmClient(AppResult.Failure("http 503")), isOnline = true)

        drainQueue(pendingMessageDao, transactionDao, processedMessageDao, pipeline)

        val mark = processedMessageDao.records.getValue("hash-one")
        assertEquals(AppConfig.PROCESSED_GAVE_UP, mark.outcome)
        assertEquals(transactionDao.rows.single().id, mark.transactionId)
    }

    @Test
    fun aSavedMessageLeavesTheQueue() = runTest {
        val pendingMessageDao = FakePendingMessageDao(listOf(queued(attemptCount = 0)))
        val client = FakeLlmClient(AppResult.Success(A_MODEL_TRANSACTION))

        val report = drainQueue(pendingMessageDao, transactionDao, processedMessageDao, pipelineWith(client, isOnline = true))

        assertEquals(0, report.stillWaiting)
        assertEquals(1, report.handled)
        assertTrue(pendingMessageDao.queue.isEmpty())
        assertEquals(AppConfig.SOURCE_LLM, transactionDao.rows.single().source)
    }
}
