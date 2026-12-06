package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import com.aryan.expensetracker.pipeline.DatabaseWriter
import java.time.LocalDate
import kotlinx.serialization.json.Json

enum class RedateResult { MOVED, NOTHING_TO_MOVE, UNDONE }

// every chat write that touches more than one row; each runs in one transaction and is safe to repeat
class QuickLogger(
    private val chatDao: ChatDao,
    private val noteWriter: NoteWriter,
    private val databaseWriter: DatabaseWriter,
    private val json: Json,
    private val clock: ChatClock = ChatClock.SYSTEM,
) {
    // false when the note was already read; true once its items and parse are stored
    suspend fun logNote(messageId: Long, note: ParsedNote): Boolean {
        var isLogged = false
        databaseWriter.inTransaction {
            val message = chatDao.messageById(messageId) ?: return@inTransaction
            if (message.parseJson != null) return@inTransaction
            if (chatDao.itemsFor(messageId).isNotEmpty()) return@inTransaction
            val parsed = toNoteItems(note, clock.dayOf(message.createdAt))
            val ref = NoteRef(messageId, parsed.noteDay, message.createdAt)
            val matchedIds = mutableSetOf<Long>()
            val placedItems = mutableListOf<ChatItemEntity>()
            for ((position, item) in parsed.items.withIndex()) {
                val fresh = itemEntityOf(item, messageId, position, json.encodeToString(item.parsed))
                val outcome = noteWriter.findOutcome(fresh, ref, matchedIds)
                val placed = noteWriter.applyOutcome(fresh, outcome, ref)
                trackMatch(placed, matchedIds)
                placedItems.add(placed)
            }
            chatDao.insertItems(placedItems)
            val noteDate = parsed.noteDay.toString()
            chatDao.updateMessage(message.copy(parseJson = json.encodeToString(note), noteDate = noteDate))
            if (parsed.droppedCount > 0) chatDao.insertMessage(droppedLinesReply(messageId, parsed.droppedCount))
            isLogged = true
        }
        return isLogged
    }

    // Add as cash / Add as bank / Skip / pick one sms; ignored unless the item is still asking
    suspend fun resolve(itemId: Long, resolution: String, candidateId: Long?) {
        databaseWriter.inTransaction {
            val item = chatDao.itemById(itemId) ?: return@inTransaction
            if (item.resolution != AppConfig.RESOLUTION_ASKING || item.isUndone) return@inTransaction
            val message = chatDao.messageById(item.messageId) ?: return@inTransaction
            val ref = refOf(message) ?: return@inTransaction
            val updated = resolvedItem(item, resolution, candidateId, ref) ?: return@inTransaction
            chatDao.updateItem(updated)
            if (resolution == AppConfig.RESOLUTION_MATCHED) settleOtherItems(updated, ref)
        }
    }

    suspend fun undo(messageId: Long) {
        databaseWriter.inTransaction {
            val items = chatDao.itemsFor(messageId)
            if (items.isEmpty() || items.all { it.isUndone }) return@inTransaction
            for (item in items) {
                if (item.isUndone) continue
                val isGone = noteWriter.isEntryGone(item)
                noteWriter.release(item)
                val undone = if (isGone) noteWriter.skipped(item) else item
                chatDao.updateItem(undone.copy(isUndone = true))
            }
        }
    }

    suspend fun restore(messageId: Long) {
        databaseWriter.inTransaction {
            val items = chatDao.itemsFor(messageId)
            if (items.none { it.isUndone }) return@inTransaction
            val message = chatDao.messageById(messageId) ?: return@inTransaction
            val ref = refOf(message) ?: return@inTransaction
            val matchedIds = mutableSetOf<Long>()
            for (item in items) {
                if (!item.isUndone) continue
                val restored = restoredItem(item, ref, matchedIds)
                trackMatch(restored, matchedIds)
                chatDao.updateItem(restored.copy(isUndone = false))
            }
        }
    }

    suspend fun redate(targetId: Long, day: LocalDate): RedateResult {
        var result = RedateResult.NOTHING_TO_MOVE
        databaseWriter.inTransaction {
            val message = chatDao.messageById(targetId) ?: return@inTransaction
            if (message.parseJson == null) return@inTransaction
            val items = chatDao.itemsFor(targetId)
            if (items.isEmpty()) return@inTransaction
            if (items.any { it.isUndone }) {
                result = RedateResult.UNDONE
                return@inTransaction
            }
            val previousDate = message.previousNoteDate ?: message.noteDate
            chatDao.updateMessage(message.copy(noteDate = day.toString(), previousNoteDate = previousDate))
            val ref = NoteRef(targetId, day, message.createdAt)
            val matchedIds = mutableSetOf<Long>()
            for (item in items) {
                val moved = redatedItem(item, ref, matchedIds)
                trackMatch(moved, matchedIds)
                chatDao.updateItem(moved)
            }
            result = RedateResult.MOVED
        }
        return result
    }

    // the item as the user chose it; null when the choice is not one this item can take
    private suspend fun resolvedItem(
        item: ChatItemEntity,
        resolution: String,
        candidateId: Long?,
        ref: NoteRef,
    ): ChatItemEntity? {
        if (resolution == AppConfig.RESOLUTION_SKIPPED) {
            return item.copy(resolution = AppConfig.RESOLUTION_SKIPPED, candidateIdsJson = null)
        }
        if (resolution == AppConfig.RESOLUTION_CASH || resolution == AppConfig.RESOLUTION_BANK) {
            return noteWriter.addEntry(item, resolution, ref)
        }
        if (resolution == AppConfig.RESOLUTION_MATCHED) {
            val pickedId = candidateId ?: return null
            return noteWriter.matchTo(item, pickedId)
        }
        return null
    }

    // two "100" items with two 100 sms settle after one pick, so the others look again
    private suspend fun settleOtherItems(picked: ChatItemEntity, ref: NoteRef) {
        val matchedIds = mutableSetOf<Long>()
        trackMatch(picked, matchedIds)
        for (other in chatDao.itemsFor(picked.messageId)) {
            if (other.id == picked.id || other.isUndone) continue
            if (other.resolution != AppConfig.RESOLUTION_ASKING || other.candidateIdsJson == null) continue
            val outcome = noteWriter.findOutcome(other, ref, matchedIds)
            val settled = noteWriter.applyOutcome(other, outcome, ref)
            trackMatch(settled, matchedIds)
            chatDao.updateItem(settled)
        }
    }

    // remembers the sms row a matched item took, so no later item in the same pass takes it too
    private fun trackMatch(item: ChatItemEntity, matchedIds: MutableSet<Long>) {
        val id = item.transactionId ?: return
        if (item.resolution == AppConfig.RESOLUTION_MATCHED) matchedIds.add(id)
    }

    private suspend fun restoredItem(item: ChatItemEntity, ref: NoteRef, matchedIds: Set<Long>): ChatItemEntity {
        if (item.resolution == AppConfig.RESOLUTION_CASH || item.resolution == AppConfig.RESOLUTION_BANK) {
            return noteWriter.restoreEntry(item, ref)
        }
        if (item.resolution != AppConfig.RESOLUTION_MATCHED) return item
        val rowId = item.transactionId
        val rematched = if (rowId == null) null else noteWriter.matchTo(item, rowId)
        if (rematched != null) return rematched
        val asking = item.copy(resolution = AppConfig.RESOLUTION_ASKING, transactionId = null, candidateIdsJson = null)
        return noteWriter.applyOutcome(asking, noteWriter.findOutcome(asking, ref, matchedIds), ref)
    }

    // the item looked at afresh on its new day; a skip stays a skip, a cash or bank choice stands
    private suspend fun redatedItem(item: ChatItemEntity, ref: NoteRef, matchedIds: Set<Long>): ChatItemEntity {
        if (item.resolution == AppConfig.RESOLUTION_SKIPPED) return item.copy(itemDate = null)
        val isEntry = item.resolution == AppConfig.RESOLUTION_CASH || item.resolution == AppConfig.RESOLUTION_BANK
        if (isEntry && isEntryKept(item, ref, matchedIds)) return noteWriter.moveEntry(item.copy(itemDate = null), ref)
        noteWriter.release(item)
        val cleared = item.copy(
            itemDate = null,
            resolution = AppConfig.RESOLUTION_ASKING,
            transactionId = null,
            candidateIdsJson = null,
            previousTag = null,
            previousDescription = null,
        )
        val outcome = noteWriter.findOutcome(cleared, ref, matchedIds)
        val kept = resolutionAfterRedate(item.resolution, outcome)
        if (kept != null) return noteWriter.addEntry(cleared, kept, ref)
        return noteWriter.applyOutcome(cleared, outcome, ref)
    }

    // a cash or bank item stays put when nothing on its new day would match it
    private suspend fun isEntryKept(item: ChatItemEntity, ref: NoteRef, matchedIds: Set<Long>): Boolean {
        val looked = item.copy(itemDate = null, resolution = AppConfig.RESOLUTION_ASKING, transactionId = null)
        return noteWriter.findOutcome(looked, ref, matchedIds) == MatchOutcome.NoMatch
    }

    // a note with items always has a date; without one there is nothing to date a new row by
    private fun refOf(message: ChatMessageEntity): NoteRef? {
        val noteDate = message.noteDate ?: return null
        return NoteRef(message.id, LocalDate.parse(noteDate), message.createdAt)
    }

    private fun droppedLinesReply(messageId: Long, droppedCount: Int): ChatMessageEntity {
        val text = if (droppedCount == 1) {
            "1 line of that note had no amount I could read, so it was left out."
        } else {
            "$droppedCount lines of that note had no amount I could read, so they were left out."
        }
        return ChatMessageEntity(
            role = AppConfig.CHAT_ROLE_BOT, text = text, createdAt = clock.now(), replyToId = messageId,
        )
    }
}
