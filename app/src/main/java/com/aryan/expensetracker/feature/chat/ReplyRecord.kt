package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import com.aryan.expensetracker.core.money.formatRupees
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

// a chat item as it was before a reply, kept in the reply's parseJson so Undo works after a restart
@Serializable
data class ItemSnapshot(
    val id: Long,
    val messageId: Long,
    val position: Int,
    val resolution: String,
    val transactionId: Long? = null,
    val amountPaise: Long,
    val direction: String,
    val description: String,
    val tag: String? = null,
    val methodHint: String? = null,
    val isApprox: Boolean = false,
    val yourSharePaise: Long? = null,
    val itemDate: String? = null,
    val candidateIdsJson: String? = null,
    val previousTag: String? = null,
    val previousDescription: String? = null,
    val isUndone: Boolean = false,
    val itemJson: String? = null,
)

fun snapshotOf(item: ChatItemEntity): ItemSnapshot = ItemSnapshot(
    id = item.id,
    messageId = item.messageId,
    position = item.position,
    resolution = item.resolution,
    transactionId = item.transactionId,
    amountPaise = item.amountPaise,
    direction = item.direction,
    description = item.description,
    tag = item.tag,
    methodHint = item.methodHint,
    isApprox = item.isApprox,
    yourSharePaise = item.yourSharePaise,
    itemDate = item.itemDate,
    candidateIdsJson = item.candidateIdsJson,
    previousTag = item.previousTag,
    previousDescription = item.previousDescription,
    isUndone = item.isUndone,
    itemJson = item.itemJson,
)

fun itemOf(snapshot: ItemSnapshot): ChatItemEntity = ChatItemEntity(
    id = snapshot.id,
    messageId = snapshot.messageId,
    position = snapshot.position,
    resolution = snapshot.resolution,
    transactionId = snapshot.transactionId,
    amountPaise = snapshot.amountPaise,
    direction = snapshot.direction,
    description = snapshot.description,
    tag = snapshot.tag,
    methodHint = snapshot.methodHint,
    isApprox = snapshot.isApprox,
    yourSharePaise = snapshot.yourSharePaise,
    itemDate = snapshot.itemDate,
    candidateIdsJson = snapshot.candidateIdsJson,
    previousTag = snapshot.previousTag,
    previousDescription = snapshot.previousDescription,
    isUndone = snapshot.isUndone,
    itemJson = snapshot.itemJson,
)

// the fields a reply may change on a row the note owns, as they were before
@Serializable
data class RowBefore(
    val transactionId: Long,
    val occurredAt: Long,
    val amountPaise: Long,
    val yourSharePaise: Long?,
    val description: String? = null,
    // false on records saved before descriptions were kept, so their Undo leaves the row's words alone
    val hasDescription: Boolean = false,
)

// what a read reply left behind: the line shown under it, and what Undo needs
@Serializable
data class ReplyRecord(
    val line: String,
    val isQuestion: Boolean = false,
    val changedItemIds: List<Long> = emptyList(),   // for the highlight; touched and added items
    val before: List<ItemSnapshot> = emptyList(),
    val rowsBefore: List<RowBefore> = emptyList(),
    val addedItemIds: List<Long> = emptyList(),
    val isUndone: Boolean = false,
)

fun questionRecord(text: String): ReplyRecord = ReplyRecord(line = text, isQuestion = true)

// "Moved ₹86 to Tue, 2 Dec, 12:00 AM. Removed ₹80." built from the edits and the items they started from
fun replySummaryOf(edits: List<ItemEdit>, itemsBefore: List<ChatItemEntity>): String =
    edits.joinToString(" ") { sentenceOf(it, itemsBefore) }

private fun sentenceOf(edit: ItemEdit, itemsBefore: List<ChatItemEntity>): String {
    if (edit is ItemEdit.Add) return "Added ${formatRupees(edit.item.amountPaise)}."
    if (edit is ItemEdit.Move) return "Moved ${amountOf(itemsBefore, edit.index)} to ${moveTargetOf(edit)}."
    if (edit is ItemEdit.MoveAny) return "Moved ${amountOf(itemsBefore, edit.index)} to ${formatNoteDay(edit.days.first())}."
    if (edit is ItemEdit.SetAmount) {
        return "Changed ${amountOf(itemsBefore, edit.index)} to ${formatRupees(edit.amountPaise)}."
    }
    if (edit is ItemEdit.Remove) return "Removed ${amountOf(itemsBefore, edit.index)}."
    if (edit is ItemEdit.SetDescription) return "${amountOf(itemsBefore, edit.index)} is now ${edit.description}."
    val share = edit as ItemEdit.SetShare
    val sharePaise = share.sharePaise ?: return "Cleared your share of ${amountOf(itemsBefore, share.index)}."
    return "Your share of ${amountOf(itemsBefore, share.index)} is now ${formatRupees(sharePaise)}."
}

private fun moveTargetOf(edit: ItemEdit.Move): String {
    val time: LocalTime = edit.time ?: return formatNoteDay(edit.day)
    return "${formatNoteDay(edit.day)}, ${time.format(TIME_FORMATTER)}"
}

private fun amountOf(items: List<ChatItemEntity>, index: Int): String {
    val item = items.getOrNull(index) ?: return ""
    return formatRupees(item.amountPaise)
}

// null for null or unreadable text; the thread then shows the reply as not read yet
fun decodeReplyRecord(text: String?, json: Json): ReplyRecord? {
    if (text == null) return null
    return try {
        json.decodeFromString<ReplyRecord>(text)
    } catch (error: Exception) {
        null
    }
}
