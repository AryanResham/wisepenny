package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import com.aryan.expensetracker.feature.transactions.TransactionDao
import java.util.UUID

// writes one note item's effect on the transactions table; the caller holds the database transaction
class NoteWriter(
    private val transactionDao: TransactionDao,
    private val clock: ChatClock = ChatClock.SYSTEM,
    private val newHash: () -> String = { AppConfig.MANUAL_HASH_PREFIX + UUID.randomUUID() },
) {

    // the sms rows this item could be, run through the pure matcher
    suspend fun findOutcome(item: ChatItemEntity, note: NoteRef, alreadyMatchedIds: Set<Long>): MatchOutcome {
        val noteItem = noteItemOf(item, note.noteDay)
        val window = matchWindowFor(noteItem.day, clock.zone)
        val candidates = transactionDao.findMatchCandidates(
            item.amountPaise, item.direction, window.fromMillis, window.untilMillis,
        )
        return matchItem(MatchRequest(noteItem, candidates, alreadyMatchedIds, clock.zone))
    }

    // Matched writes the sms row, Cash creates a cash row, the other two leave the item asking
    suspend fun applyOutcome(item: ChatItemEntity, outcome: MatchOutcome, note: NoteRef): ChatItemEntity {
        if (outcome is MatchOutcome.Matched) return matchTo(item, outcome.transactionId) ?: asking(item, emptyList())
        if (outcome is MatchOutcome.Cash) return addEntry(item, AppConfig.RESOLUTION_CASH, note)
        if (outcome is MatchOutcome.Ambiguous) return asking(item, outcome.candidateIds)
        return asking(item, emptyList())
    }

    // Add as cash / Add as bank: a new row with no sms behind it
    suspend fun addEntry(item: ChatItemEntity, resolution: String, note: NoteRef): ChatItemEntity {
        val context = NoteRowContext(note, clock.zone, clock.now(), newHash())
        val id = transactionDao.insert(newNoteRow(item, resolution, context))
        return item.copy(resolution = resolution, transactionId = id, candidateIdsJson = null)
    }

    // null when the row is gone or another note claimed it first; the caller then asks again
    suspend fun matchTo(item: ChatItemEntity, transactionId: Long): ChatItemEntity? {
        val row = transactionDao.byIds(listOf(transactionId)).firstOrNull() ?: return null
        if (row.chatMessageId != null) return null
        transactionDao.update(applyMatch(row, item))
        return matchedItem(item, row)
    }

    // takes the item's effect back out; only touches a row this note still owns (decision 8)
    suspend fun release(item: ChatItemEntity) {
        val id = item.transactionId ?: return
        val row = transactionDao.byIds(listOf(id)).firstOrNull() ?: return
        if (row.chatMessageId != item.messageId) return
        if (item.resolution == AppConfig.RESOLUTION_MATCHED) transactionDao.update(undoMatch(row, item))
        else transactionDao.delete(row)
    }

    // true when a cash or bank item's row is no longer there, so Restore must not bring it back
    suspend fun isEntryGone(item: ChatItemEntity): Boolean {
        if (item.resolution != AppConfig.RESOLUTION_CASH && item.resolution != AppConfig.RESOLUTION_BANK) return false
        val id = item.transactionId ?: return true
        return transactionDao.byIds(listOf(id)).isEmpty()
    }

    // redate: the existing row moves to the new day with the user's edits kept; a deleted row is not recreated
    suspend fun moveEntry(item: ChatItemEntity, note: NoteRef): ChatItemEntity {
        val id = item.transactionId
        val row = if (id == null) null else transactionDao.byIds(listOf(id)).firstOrNull()
        if (row == null || row.chatMessageId != item.messageId) return skipped(item)
        transactionDao.update(row.copy(occurredAt = entryMillisFor(note.noteDay, note.sentAt, clock.zone)))
        return item
    }

    // restore: a cash or bank row undo deleted comes back; one that is still there is left as it is
    suspend fun restoreEntry(item: ChatItemEntity, note: NoteRef): ChatItemEntity {
        val id = item.transactionId
        if (id != null && transactionDao.byIds(listOf(id)).isNotEmpty()) return item
        return addEntry(item, item.resolution, note)
    }

    fun skipped(item: ChatItemEntity): ChatItemEntity = item.copy(
        resolution = AppConfig.RESOLUTION_SKIPPED,
        transactionId = null,
        candidateIdsJson = null,
    )

    private fun asking(item: ChatItemEntity, candidateIds: List<Long>): ChatItemEntity = item.copy(
        resolution = AppConfig.RESOLUTION_ASKING,
        transactionId = null,
        candidateIdsJson = if (candidateIds.isEmpty()) null else candidateIdsJsonOf(candidateIds),
    )
}
