package com.aryan.expensetracker.pipeline

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.PayeeRuleEntity
import com.aryan.expensetracker.core.db.entity.PendingMessageEntity
import com.aryan.expensetracker.core.db.entity.ProcessedMessageEntity
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.feature.transactions.LogQuery
import com.aryan.expensetracker.feature.transactions.TransactionDao
import com.aryan.expensetracker.feature.transactions.paidViaOf
import com.aryan.expensetracker.pipeline.capture.PendingMessageDao
import com.aryan.expensetracker.pipeline.capture.ProcessedMessageDao
import com.aryan.expensetracker.pipeline.tagging.PayeeRuleDao
import com.aryan.expensetracker.core.llm.LlmClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

// in-memory stand-ins so the pipeline can be driven end to end without Room, a network or a phone

// counts its calls, so a test can prove a template match never reached the model
class FakeLlmClient(private val extraction: AppResult<String>) : LlmClient {
    var extractionCalls: Int = 0

    override suspend fun generateJson(
        systemInstruction: String,
        userText: String,
        responseSchema: String,
    ): AppResult<String> {
        extractionCalls++
        return extraction
    }

    // the pipeline never calls tools; chat has its own fake for that
    override suspend fun generateWithTools(
        systemInstruction: String,
        contentsJson: String,
        toolsJson: String,
    ): AppResult<String> = AppResult.Failure("not used")
}

class FakeTransactionDao : TransactionDao {
    val rows: MutableList<TransactionEntity> = mutableListOf()
    private var nextId = 1L

    override fun observeBetween(from: Long, to: Long): Flow<List<TransactionEntity>> =
        flowOf(rows.filter { it.occurredAt >= from && it.occurredAt < to })

    // mirrors observeLog clause by clause; tests prove these semantics, the build proves the SQL compiles
    override fun observeLog(
        fromMillis: Long?,
        toMillis: Long?,
        search: String?,
        type: String?,
        tags: List<String>,
        isTagFilterOff: Boolean,
        includeUntagged: Boolean,
        minPaise: Long?,
        maxPaise: Long?,
        methods: List<String>,
        isMethodFilterOff: Boolean,
    ): Flow<List<TransactionEntity>> {
        val query = LogQuery(
            fromMillis, toMillis, search, type, tags, isTagFilterOff,
            includeUntagged, minPaise, maxPaise, methods, isMethodFilterOff,
        )
        return flowOf(rows.filter { keepsForLog(it, query) }.sortedByDescending { it.occurredAt })
    }

    // locals, not query.x, because a smart cast on another compilation's public property is refused
    private fun keepsForLog(row: TransactionEntity, query: LogQuery): Boolean {
        val from = query.fromMillis
        val to = query.toMillis
        val search = query.search
        val min = query.minPaise
        val max = query.maxPaise
        val method = paidViaOf(row)
        if (from != null && row.occurredAt < from) return false
        if (to != null && row.occurredAt >= to) return false
        if (search != null && !likeMatches(row, search)) return false
        if (query.type != null && row.type != query.type) return false
        if (!query.isTagFilterOff && !matchesTags(row, query)) return false
        if (min != null && row.amountPaise < min) return false
        if (max != null && row.amountPaise > max) return false
        if (!query.isMethodFilterOff && (method == null || !query.methods.contains(method))) return false
        return true
    }

    private fun matchesTags(row: TransactionEntity, query: LogQuery): Boolean {
        val tag = row.tag
        if (tag != null) return query.tags.contains(tag)
        return query.includeUntagged && row.type != AppConfig.TYPE_TRANSFER
    }

    override fun observeById(id: Long): Flow<TransactionEntity?> = flowOf(rows.firstOrNull { it.id == id })

    // mirrors findForAgent: an inclusive window, an optional exact tag, newest first, then the cap
    override suspend fun findForAgent(
        from: Long,
        to: Long,
        tag: String?,
        limit: Int,
    ): List<TransactionEntity> = rows
        .filter { it.occurredAt in from..to && it.type != AppConfig.TYPE_TRANSFER && (tag == null || tag == it.tag) }
        .sortedByDescending { it.occurredAt }
        .take(limit)

    override suspend fun searchForAgent(
        query: String,
        from: Long,
        to: Long,
        limit: Int,
    ): List<TransactionEntity> = rows
        .filter { likeMatches(it, query) && it.occurredAt in from..to && it.type != AppConfig.TYPE_TRANSFER }
        .sortedByDescending { it.occurredAt }
        .take(limit)

    // mirrors the real query: sms rows only, not manual, not a transfer, not claimed by a note
    override suspend fun findMatchCandidates(
        minPaise: Long,
        maxPaise: Long,
        direction: String,
        from: Long,
        until: Long,
    ): List<TransactionEntity> = rows
        .filter {
            it.amountPaise in minPaise..maxPaise && it.direction == direction &&
                it.occurredAt >= from && it.occurredAt < until &&
                it.entrySource == AppConfig.ENTRY_SMS && !it.isManual &&
                it.type != AppConfig.TYPE_TRANSFER && it.chatMessageId == null
        }
        .sortedBy { it.occurredAt }

    override fun observeByIds(ids: List<Long>): Flow<List<TransactionEntity>> =
        flowOf(rows.filter { it.id in ids })

    override fun observeHasCash(): Flow<Boolean> =
        flowOf(rows.any { it.entrySource == AppConfig.ENTRY_CASH })

    override fun observeTotalCount(): Flow<Int> = flowOf(rows.size)

    override suspend fun setTag(ids: List<Long>, tag: String?, description: String?) {
        replaceWhere(ids) { it.copy(tag = tag, description = description) }
    }

    override suspend fun setTagOnly(ids: List<Long>, tag: String) {
        replaceWhere(ids) { it.copy(tag = tag) }
    }

    override suspend fun byIds(ids: List<Long>): List<TransactionEntity> =
        rows.filter { ids.contains(it.id) }

    // stands in for LIKE ... ESCAPE '\': the escape marks are dropped and the rest matched literally
    private fun likeMatches(row: TransactionEntity, query: String): Boolean {
        val text = query.replace("\\", "")
        return row.payeeRaw.contains(text, ignoreCase = true) ||
            row.description.orEmpty().contains(text, ignoreCase = true)
    }

    private fun replaceWhere(ids: List<Long>, change: (TransactionEntity) -> TransactionEntity) {
        for (index in rows.indices) {
            if (ids.contains(rows[index].id)) rows[index] = change(rows[index])
        }
    }

    override suspend fun findByReference(
        reference: String,
        direction: String,
        since: Long,
    ): TransactionEntity? = rows.firstOrNull {
        it.referenceNumber == reference && it.direction == direction && it.occurredAt >= since
    }

    override suspend fun countByPayee(payeeNormalized: String): Int =
        rows.count { it.payeeNormalized == payeeNormalized }

    override suspend fun findSmsRows(): List<TransactionEntity> =
        rows.filter { it.entrySource == AppConfig.ENTRY_SMS && !it.isManual && it.source != AppConfig.SOURCE_CHAT }

    override suspend fun setOccurredAt(id: Long, occurredAt: Long) {
        replaceWhere(listOf(id)) { it.copy(occurredAt = occurredAt) }
    }

    override suspend fun idByHash(messageHash: String): Long? = rows.firstOrNull { it.messageHash == messageHash }?.id

    override suspend fun insert(transaction: TransactionEntity): Long {
        rows.add(transaction.copy(id = nextId))
        nextId++
        return nextId - 1
    }

    override suspend fun update(transaction: TransactionEntity) {
        val index = rows.indexOfFirst { it.id == transaction.id }
        if (index >= 0) rows[index] = transaction
    }

    override suspend fun delete(transaction: TransactionEntity) {
        rows.removeAll { it.id == transaction.id }
    }
}

class FakeProcessedMessageDao : ProcessedMessageDao {
    val records: MutableMap<String, ProcessedMessageEntity> = mutableMapOf()

    override suspend fun exists(messageHash: String): Boolean = records.containsKey(messageHash)

    override suspend fun insert(message: ProcessedMessageEntity) {
        records[message.messageHash] = message
    }
}

class FakePayeeRuleDao(rules: List<PayeeRuleEntity> = emptyList()) : PayeeRuleDao {
    private val stored = rules.associateBy { it.payeeNormalized }.toMutableMap()

    override suspend fun findByPayee(payeeNormalized: String): PayeeRuleEntity? =
        stored[payeeNormalized]

    override suspend fun upsert(rule: PayeeRuleEntity) {
        stored[rule.payeeNormalized] = rule
    }

    override suspend fun deleteByPayee(payeeNormalized: String) {
        stored.remove(payeeNormalized)
    }
}

class FakePendingMessageDao(messages: List<PendingMessageEntity>) : PendingMessageDao {
    val queue: MutableList<PendingMessageEntity> = messages.toMutableList()

    override suspend fun getAll(): List<PendingMessageEntity> = queue.sortedBy { it.receivedAt }
    override fun observeCount(): Flow<Int> = flowOf(queue.size)
    override suspend fun insert(message: PendingMessageEntity) {
        queue.add(message)
    }

    override suspend fun incrementAttempts(id: Long) {
        val index = queue.indexOfFirst { it.id == id }
        if (index >= 0) queue[index] = queue[index].copy(attemptCount = queue[index].attemptCount + 1)
    }

    override suspend fun delete(message: PendingMessageEntity) {
        queue.removeAll { it.id == message.id }
    }
}
