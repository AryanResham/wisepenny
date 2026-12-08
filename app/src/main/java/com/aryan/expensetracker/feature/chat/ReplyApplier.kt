package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import com.aryan.expensetracker.pipeline.DatabaseWriter
import kotlinx.serialization.json.Json

enum class ReplyApplyResult { APPLIED, ALREADY_READ, NOTE_CHANGED, NOTE_UNDONE }
enum class ReplyUndoResult { UNDONE, NOT_ALLOWED }

// a reply's writes: all edits or none in one transaction, and their undo; the model is never involved here
class ReplyApplier(
    private val chatDao: ChatDao,
    private val noteWriter: NoteWriter,
    private val databaseWriter: DatabaseWriter,
    private val json: Json,
    private val clock: ChatClock = ChatClock.SYSTEM,
) {
    // stores a question or an unreadable line as the reply's record; ignored once the reply was read
    suspend fun saveOutcome(editId: Long, record: ReplyRecord) {
        databaseWriter.inTransaction {
            val edit = chatDao.messageById(editId) ?: return@inTransaction
            if (edit.parseJson != null) return@inTransaction
            chatDao.updateMessage(edit.copy(parseJson = json.encodeToString(record)))
        }
    }

    suspend fun apply(editId: Long, itemIds: List<Long>, edits: List<ItemEdit>): ReplyApplyResult {
        var result = ReplyApplyResult.NOTE_CHANGED
        databaseWriter.inTransaction { result = applyEdits(editId, itemIds, edits) }
        return result
    }

    suspend fun undo(editId: Long): ReplyUndoResult {
        var result = ReplyUndoResult.NOT_ALLOWED
        databaseWriter.inTransaction { result = undoEdits(editId) }
        return result
    }

    // Step 1: re-read the reply and its note; Step 2: remember what the edits touch; Step 3: apply; Step 4: store the record
    private suspend fun applyEdits(editId: Long, itemIds: List<Long>, edits: List<ItemEdit>): ReplyApplyResult {
        val edit = chatDao.messageById(editId) ?: return ReplyApplyResult.NOTE_CHANGED
        if (edit.parseJson != null) return ReplyApplyResult.ALREADY_READ
        val target = chatDao.messageById(edit.replyToId ?: return ReplyApplyResult.NOTE_CHANGED)
            ?: return ReplyApplyResult.NOTE_CHANGED
        val ref = noteRefOf(target) ?: return ReplyApplyResult.NOTE_CHANGED
        val items = chatDao.itemsFor(target.id)
        if (items.any { it.isUndone }) return ReplyApplyResult.NOTE_UNDONE
        val byId = items.associateBy { it.id }
        val shown = itemIds.map { byId[it] ?: return ReplyApplyResult.NOTE_CHANGED }

        val touched = touchedIndexes(edits)
        val snapshots = touched.map { snapshotOf(shown[it]) }
        val rowsBefore = mutableListOf<RowBefore>()
        for (index in touched) {
            val row = noteWriter.ownedRow(shown[index]) ?: continue
            rowsBefore.add(RowBefore(row.id, row.occurredAt, row.amountPaise, row.yourSharePaise, row.description, true))
        }
        val nextPosition = (items.maxOfOrNull { it.position } ?: -1) + 1
        val context = EditContext(target, ref, shown, nextPosition)
        for ((index, item) in shown.withIndex()) {
            if (index !in touched) trackMatch(item, context.matchedIds)
        }
        val addedIds = mutableListOf<Long>()
        for (change in edits) applyEdit(change, context, addedIds)

        val changedIds = touched.map { shown[it].id } + addedIds
        val record = ReplyRecord(
            line = replySummaryOf(edits.map { pickedMoveOf(it, context) }, shown),
            changedItemIds = changedIds,
            before = snapshots,
            rowsBefore = rowsBefore,
            addedItemIds = addedIds,
        )
        chatDao.updateMessage(edit.copy(parseJson = json.encodeToString(record)))
        return ReplyApplyResult.APPLIED
    }

    // the item indexes the edits name, in the order first named; an ADD names none
    private fun touchedIndexes(edits: List<ItemEdit>): List<Int> {
        val indexes = LinkedHashSet<Int>()
        for (edit in edits) {
            if (edit is ItemEdit.Move) indexes.add(edit.index)
            if (edit is ItemEdit.MoveAny) indexes.add(edit.index)
            if (edit is ItemEdit.SetAmount) indexes.add(edit.index)
            if (edit is ItemEdit.SetShare) indexes.add(edit.index)
            if (edit is ItemEdit.SetDescription) indexes.add(edit.index)
            if (edit is ItemEdit.Remove) indexes.add(edit.index)
        }
        return indexes.toList()
    }

    private suspend fun applyEdit(edit: ItemEdit, context: EditContext, addedIds: MutableList<Long>) {
        if (edit is ItemEdit.Add) {
            addedIds.add(addItem(edit.item, context))
            return
        }
        val index = indexOfEdit(edit)
        val item = context.current.getValue(context.shown[index].id)
        val changed = when (edit) {
            is ItemEdit.Move -> moveItem(item, edit, context)
            is ItemEdit.MoveAny -> moveToAnyDay(item, edit, context)
            is ItemEdit.SetAmount -> setAmount(item, edit, context)
            is ItemEdit.SetShare -> setShare(item, edit)
            is ItemEdit.SetDescription -> setDescription(item, edit)
            else -> removeItem(item)
        }
        trackMatch(changed, context.matchedIds)
        context.current[item.id] = changed
        chatDao.updateItem(changed)
    }

    // the item looked at afresh on its new day, at the named time when it is a cash or bank row
    private suspend fun moveItem(item: ChatItemEntity, edit: ItemEdit.Move, context: EditContext): ChatItemEntity {
        val ownDate = if (edit.day == context.ref.noteDay) null else edit.day.toString()
        val relocated = noteWriter.relocate(item.copy(itemDate = ownDate), context.ref, context.matchedIds, edit.time)
        return withNamedTime(relocated, edit, context)
    }

    // a matched or asking item goes through the day picker; a cash, bank or skipped choice stands and moves to the first day
    private suspend fun moveToAnyDay(item: ChatItemEntity, edit: ItemEdit.MoveAny, context: EditContext): ChatItemEntity {
        val isPickable = item.resolution == AppConfig.RESOLUTION_MATCHED || item.resolution == AppConfig.RESOLUTION_ASKING
        if (!isPickable) return moveItem(item, ItemEdit.Move(edit.index, edit.days.first(), null), context)
        val cleared = noteWriter.releasedForLookup(item)
        return noteWriter.placeOnDays(cleared, edit.days, context.ref, context.matchedIds)
    }

    // the summary names the day the picker chose, so a MOVE_ANY reads as the move it became
    private fun pickedMoveOf(edit: ItemEdit, context: EditContext): ItemEdit {
        if (edit !is ItemEdit.MoveAny) return edit
        val item = context.current.getValue(context.shown[edit.index].id)
        return ItemEdit.Move(edit.index, itemDayOf(item, context.ref.noteDay), null)
    }

    // a cash row made again on the new day starts at the default hour, so the named time is set on it here
    private suspend fun withNamedTime(item: ChatItemEntity, edit: ItemEdit.Move, context: EditContext): ChatItemEntity {
        val isEntry = item.resolution == AppConfig.RESOLUTION_CASH || item.resolution == AppConfig.RESOLUTION_BANK
        if (edit.time == null || !isEntry) return item
        return noteWriter.moveEntry(item, context.ref, edit.time)
    }

    // a cash or bank row takes the new amount; an sms match was for the old amount, so it is looked up again
    private suspend fun setAmount(item: ChatItemEntity, edit: ItemEdit.SetAmount, context: EditContext): ChatItemEntity {
        val share = item.yourSharePaise?.takeIf { it < edit.amountPaise }
        val changed = item.copy(amountPaise = edit.amountPaise, yourSharePaise = share)
        if (item.resolution == AppConfig.RESOLUTION_CASH || item.resolution == AppConfig.RESOLUTION_BANK) {
            return noteWriter.syncEntry(changed)
        }
        if (item.resolution == AppConfig.RESOLUTION_SKIPPED) return changed
        noteWriter.release(item)
        return noteWriter.relocate(changed, context.ref, context.matchedIds, null)
    }

    private suspend fun setShare(item: ChatItemEntity, edit: ItemEdit.SetShare): ChatItemEntity {
        val changed = item.copy(yourSharePaise = edit.sharePaise)
        if (item.resolution == AppConfig.RESOLUTION_ASKING || item.resolution == AppConfig.RESOLUTION_SKIPPED) {
            return changed
        }
        return noteWriter.syncEntry(changed)
    }

    // the item and the row it owns (sms, cash or bank) take the new words; nothing is matched again
    private suspend fun setDescription(item: ChatItemEntity, edit: ItemEdit.SetDescription): ChatItemEntity {
        val changed = item.copy(description = edit.description)
        noteWriter.setRowDescription(changed)
        return changed
    }

    private suspend fun removeItem(item: ChatItemEntity): ChatItemEntity {
        noteWriter.release(item)
        return noteWriter.skipped(item)
    }

    // a new entry from the reply: placed like a note item, at the end of the note
    private suspend fun addItem(noteItem: NoteItem, context: EditContext): Long {
        val position = context.nextPosition++
        val fresh = itemEntityOf(noteItem, context.target.id, position, json.encodeToString(noteItem.parsed))
        val placed = noteWriter.placeNew(fresh, noteItem.candidateDays, context.ref, context.matchedIds)
        trackMatch(placed, context.matchedIds)
        return chatDao.insertItem(placed)
    }

    // Step 1: only the newest reply to an untouched note may be undone; Step 2: drop added items;
    // Step 3: release what the reply changed; Step 4: put every touched item and row back
    private suspend fun undoEdits(editId: Long): ReplyUndoResult {
        val edit = chatDao.messageById(editId) ?: return ReplyUndoResult.NOT_ALLOWED
        val record = decodeReplyRecord(edit.parseJson, json) ?: return ReplyUndoResult.NOT_ALLOWED
        if (record.isQuestion || record.isUndone) return ReplyUndoResult.NOT_ALLOWED
        val targetId = edit.replyToId ?: return ReplyUndoResult.NOT_ALLOWED
        val target = chatDao.messageById(targetId) ?: return ReplyUndoResult.NOT_ALLOWED
        val ref = noteRefOf(target) ?: return ReplyUndoResult.NOT_ALLOWED
        if (chatDao.itemsFor(targetId).any { it.isUndone }) return ReplyUndoResult.NOT_ALLOWED
        if (chatDao.repliesTo(targetId).lastOrNull()?.id != editId) return ReplyUndoResult.NOT_ALLOWED

        for (addedId in record.addedItemIds) {
            val added = chatDao.itemById(addedId) ?: continue
            noteWriter.release(added)
            chatDao.deleteItem(added)
        }
        restoreItems(record, ref)
        chatDao.updateMessage(edit.copy(parseJson = json.encodeToString(record.copy(isUndone = true))))
        return ReplyUndoResult.UNDONE
    }

    // a row still owned is written back in place; any other item is released first, then brought back
    private suspend fun restoreItems(record: ReplyRecord, ref: NoteRef) {
        val rowsById = record.rowsBefore.associateBy { it.transactionId }
        val toBring = mutableListOf<ItemSnapshot>()
        for (snapshot in record.before) {
            val before = itemOf(snapshot)
            val current = chatDao.itemById(before.id) ?: continue
            if (isSameRow(current, before)) {
                val rowBefore = rowsById[before.transactionId]
                if (rowBefore != null) noteWriter.putRowBack(rowBefore, rowBefore.transactionId, ref.messageId)
                chatDao.updateItem(before)
                continue
            }
            noteWriter.release(current)
            toBring.add(snapshot)
        }
        val matchedIds = mutableSetOf<Long>()
        val untouched = chatDao.itemsFor(ref.messageId).filter { item -> record.before.none { it.id == item.id } }
        for (item in untouched) trackMatch(item, matchedIds)
        for (snapshot in toBring) {
            val before = itemOf(snapshot)
            val restored = noteWriter.reinstate(before, ref, matchedIds)
            val rowBefore = rowsById[before.transactionId]
            val newRowId = restored.transactionId
            if (rowBefore != null && newRowId != null && isEntry(restored)) {
                noteWriter.putRowBack(rowBefore, newRowId, ref.messageId)
            }
            trackMatch(restored, matchedIds)
            chatDao.updateItem(restored)
        }
    }

    private fun isSameRow(current: ChatItemEntity, before: ChatItemEntity): Boolean =
        before.transactionId != null &&
            current.transactionId == before.transactionId &&
            current.resolution == before.resolution

    private fun isEntry(item: ChatItemEntity): Boolean =
        item.resolution == AppConfig.RESOLUTION_CASH || item.resolution == AppConfig.RESOLUTION_BANK

    // remembers the sms row a matched item took, so no later item in the same pass takes it too
    private fun trackMatch(item: ChatItemEntity, matchedIds: MutableSet<Long>) {
        val id = item.transactionId ?: return
        if (item.resolution == AppConfig.RESOLUTION_MATCHED) matchedIds.add(id)
    }
}

// the state one apply pass shares between its edits: the note, the items as shown, and the newest copy of each
private class EditContext(
    val target: ChatMessageEntity,
    val ref: NoteRef,
    val shown: List<ChatItemEntity>,
    var nextPosition: Int,
) {
    val current: MutableMap<Long, ChatItemEntity> = shown.associateBy { it.id }.toMutableMap()
    val matchedIds: MutableSet<Long> = mutableSetOf()
}
