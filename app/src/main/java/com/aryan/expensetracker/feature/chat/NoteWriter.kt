package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.feature.transactions.TransactionDao
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

// writes one note item's effect on the transactions table; the caller holds the database transaction
class NoteWriter(
    private val transactionDao: TransactionDao,
    private val clock: ChatClock = ChatClock.SYSTEM,
    private val newHash: () -> String = { AppConfig.MANUAL_HASH_PREFIX + UUID.randomUUID() },
) {

    // the sms rows this item could be, run through the pure matcher; a day range passes its whole span as the window
    suspend fun findOutcome(
        item: ChatItemEntity,
        note: NoteRef,
        alreadyMatchedIds: Set<Long>,
        spanWindow: MatchWindow? = null,
    ): MatchOutcome {
        val noteItem = noteItemOf(item, note.noteDay)
        val window = spanWindow ?: matchWindowFor(noteItem.day, clock.zone)
        val band = amountBandFor(item.amountPaise, item.isApprox)
        val candidates = transactionDao.findMatchCandidates(
            band.minPaise, band.maxPaise, item.direction, window.fromMillis, window.untilMillis,
        )
        return matchItem(MatchRequest(noteItem, candidates, alreadyMatchedIds, clock.zone, spanWindow))
    }

    // a new item from a note or a reply's ADD: a single day matches as it always has, a day range goes through the day picker
    suspend fun placeNew(
        fresh: ChatItemEntity,
        candidateDays: List<LocalDate>,
        note: NoteRef,
        matchedIds: Set<Long>,
    ): ChatItemEntity {
        if (candidateDays.size > 1) return placeOnDays(fresh, candidateDays, note, matchedIds)
        return applyOutcome(fresh, findOutcome(fresh, note, matchedIds), note)
    }

    // several possible days: the one day with the exact sms links, a tie asks, none gives pills from the whole span
    suspend fun placeOnDays(
        item: ChatItemEntity,
        days: List<LocalDate>,
        note: NoteRef,
        matchedIds: Set<Long>,
    ): ChatItemEntity {
        val pick = pickDay(DayChoice(days, exactRowsAcross(item, days)), matchedIds)
        val placed = item.copy(itemDate = if (pick.day == note.noteDay) null else pick.day.toString())
        val rowId = pick.rowId
        if (rowId != null) return matchTo(placed, rowId) ?: asking(placed, emptyList())
        if (pick.tiedRowIds.isNotEmpty()) return asking(placed, pick.tiedRowIds)
        val outcome = findOutcome(placed, note, matchedIds, spanWindowOf(days, clock.zone))
        return applyOutcome(placed, pillsOnly(outcome), note)
    }

    // one query over the span, each row tagged with its local day; cash never looks, and a guess is never linked
    private suspend fun exactRowsAcross(item: ChatItemEntity, days: List<LocalDate>): List<DayRow> {
        if (item.methodHint == AppConfig.METHOD_HINT_CASH || item.isApprox) return emptyList()
        val window = spanWindowOf(days, clock.zone)
        val rows = transactionDao.findMatchCandidates(
            item.amountPaise, item.amountPaise, item.direction, window.fromMillis, window.untilMillis,
        )
        return rows.map { DayRow(it.id, clock.dayOf(it.occurredAt)) }
    }

    // no candidate day held the sms, so a row the span still finds is offered as a pill, never linked
    private fun pillsOnly(outcome: MatchOutcome): MatchOutcome {
        if (outcome is MatchOutcome.Matched) return MatchOutcome.Ambiguous(listOf(outcome.transactionId))
        return outcome
    }

    // lets go of the row and clears the item, so it can be looked at afresh on a new day
    suspend fun releasedForLookup(item: ChatItemEntity): ChatItemEntity {
        release(item)
        return item.copy(
            resolution = AppConfig.RESOLUTION_ASKING,
            transactionId = null,
            candidateIdsJson = null,
            previousTag = null,
            previousDescription = null,
        )
    }

    // Matched writes the sms row, Cash creates a cash row, the others leave the item asking
    suspend fun applyOutcome(item: ChatItemEntity, outcome: MatchOutcome, note: NoteRef): ChatItemEntity {
        if (outcome is MatchOutcome.Matched) return matchTo(item, outcome.transactionId) ?: asking(item, emptyList())
        if (outcome is MatchOutcome.Cash) return addEntry(item, AppConfig.RESOLUTION_CASH, note)
        if (outcome is MatchOutcome.Ambiguous) return asking(item, outcome.candidateIds)
        if (outcome is MatchOutcome.Near) return asking(item, outcome.candidateIds)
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

    // redate or a reply's move: the existing row moves to the item's day with the user's edits kept; a deleted row is not recreated
    suspend fun moveEntry(item: ChatItemEntity, note: NoteRef, time: LocalTime? = null): ChatItemEntity {
        val id = item.transactionId
        val row = if (id == null) null else transactionDao.byIds(listOf(id)).firstOrNull()
        if (row == null || row.chatMessageId != item.messageId) return skipped(item)
        val movedAt = entryMillisAt(itemDayOf(item, note.noteDay), time, note.sentAt, clock.zone)
        transactionDao.update(row.copy(occurredAt = movedAt))
        return item
    }

    // writes the item's amount and share onto the row it owns; a matched sms keeps its own amount
    suspend fun syncEntry(item: ChatItemEntity): ChatItemEntity {
        val id = item.transactionId ?: return item
        val row = transactionDao.byIds(listOf(id)).firstOrNull()
        if (row == null || row.chatMessageId != item.messageId) return skipped(item)
        val isMatched = item.resolution == AppConfig.RESOLUTION_MATCHED
        val amountPaise = if (isMatched) row.amountPaise else item.amountPaise
        transactionDao.update(row.copy(amountPaise = amountPaise, yourSharePaise = item.yourSharePaise))
        return item
    }

    // the row an item still owns, or null when it is gone or another note holds it
    suspend fun ownedRow(item: ChatItemEntity): TransactionEntity? {
        val id = item.transactionId ?: return null
        val row = transactionDao.byIds(listOf(id)).firstOrNull() ?: return null
        return if (row.chatMessageId == item.messageId) row else null
    }

    // puts a reply's row fields back on a row the note still owns
    suspend fun putRowBack(before: RowBefore, rowId: Long, noteMessageId: Long) {
        val row = transactionDao.byIds(listOf(rowId)).firstOrNull() ?: return
        if (row.chatMessageId != noteMessageId) return
        val restored = row.copy(
            occurredAt = before.occurredAt,
            amountPaise = before.amountPaise,
            yourSharePaise = before.yourSharePaise,
            description = if (before.hasDescription) before.description else row.description,
        )
        transactionDao.update(restored)
    }

    // a reply's new words go onto the row the item owns; a row another note holds is left alone
    suspend fun setRowDescription(item: ChatItemEntity) {
        val row = ownedRow(item) ?: return
        transactionDao.update(row.copy(description = item.description))
    }

    // the item looked at afresh on its day (the caller has set itemDate); a skip stays a skip, a cash or bank choice stands
    suspend fun relocate(item: ChatItemEntity, note: NoteRef, matchedIds: Set<Long>, time: LocalTime?): ChatItemEntity {
        if (item.resolution == AppConfig.RESOLUTION_SKIPPED) return item
        val isEntry = item.resolution == AppConfig.RESOLUTION_CASH || item.resolution == AppConfig.RESOLUTION_BANK
        if (isEntry && isEntryKept(item, note, matchedIds)) return moveEntry(item, note, time)
        val cleared = releasedForLookup(item)
        val outcome = findOutcome(cleared, note, matchedIds)
        val kept = resolutionAfterRedate(item.resolution, outcome)
        if (kept != null) return addEntry(cleared, kept, note)
        return applyOutcome(cleared, outcome, note)
    }

    // a cash or bank item stays put when nothing on its new day would match it
    private suspend fun isEntryKept(item: ChatItemEntity, note: NoteRef, matchedIds: Set<Long>): Boolean {
        val looked = item.copy(resolution = AppConfig.RESOLUTION_ASKING, transactionId = null)
        val outcome = findOutcome(looked, note, matchedIds)
        return outcome == MatchOutcome.NoMatch || isNearOnly(outcome)
    }

    // undo of a note or of a reply: a matched item takes its sms again, a cash or bank row comes back, or the item asks
    suspend fun reinstate(item: ChatItemEntity, note: NoteRef, matchedIds: Set<Long>): ChatItemEntity {
        if (item.resolution == AppConfig.RESOLUTION_CASH || item.resolution == AppConfig.RESOLUTION_BANK) {
            return restoreEntry(item, note)
        }
        if (item.resolution != AppConfig.RESOLUTION_MATCHED) return item
        val rowId = item.transactionId
        val rematched = if (rowId == null) null else matchTo(item, rowId)
        if (rematched != null) return rematched
        val asking = item.copy(resolution = AppConfig.RESOLUTION_ASKING, transactionId = null, candidateIdsJson = null)
        return applyOutcome(asking, findOutcome(asking, note, matchedIds), note)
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
