package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import java.math.BigDecimal
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException

// where an item sits: which note, which place in it, and the note's day for items without their own
data class NoteRef(val messageId: Long, val noteDay: LocalDate, val sentAt: Long)

// what a new cash or bank row needs besides the item: the note, the clock, a fresh unique hash
data class NoteRowContext(val note: NoteRef, val zone: ZoneId, val now: Long, val manualHash: String)

fun itemEntityOf(item: NoteItem, messageId: Long, position: Int, itemJson: String): ChatItemEntity =
    ChatItemEntity(
        messageId = messageId,
        position = position,
        resolution = AppConfig.RESOLUTION_ASKING,
        amountPaise = item.amountPaise,
        direction = item.direction,
        description = item.description,
        tag = item.tag,
        methodHint = if (item.isCash) AppConfig.METHOD_HINT_CASH else null,
        isApprox = item.isApprox,
        yourSharePaise = item.yourSharePaise,
        itemDate = item.ownDate,
        itemJson = itemJson,
    )

// the stored item back as a matcher input, dated to its own day or the note's
fun noteItemOf(entity: ChatItemEntity, noteDay: LocalDate): NoteItem {
    val parsed = ParsedItem(
        amount = BigDecimal(entity.amountPaise).movePointLeft(AppConfig.MONEY_DECIMAL_PLACES).toPlainString(),
        description = entity.description,
        category = entity.tag,
        methodHint = entity.methodHint,
        approx = entity.isApprox,
        direction = entity.direction.lowercase(),
        date = entity.itemDate,
    )
    return NoteItem(
        amountPaise = entity.amountPaise,
        description = entity.description,
        tag = entity.tag,
        isCash = entity.methodHint.equals(AppConfig.METHOD_HINT_CASH, ignoreCase = true),
        isApprox = entity.isApprox,
        yourSharePaise = entity.yourSharePaise,
        direction = entity.direction,
        day = itemDayOf(entity, noteDay),
        ownDate = entity.itemDate,
        parsed = parsed,
    )
}

// the item's own date when it has a readable one, else the note's
fun itemDayOf(entity: ChatItemEntity, noteDay: LocalDate): LocalDate {
    val ownDate = entity.itemDate ?: return noteDay
    return try {
        LocalDate.parse(ownDate)
    } catch (error: DateTimeParseException) {
        noteDay
    }
}

// a cash entry or a bank entry with no sms behind it; never teaches a payee rule (blank payeeNormalized)
fun newNoteRow(item: ChatItemEntity, resolution: String, context: NoteRowContext): TransactionEntity {
    val note = context.note
    val isCash = resolution == AppConfig.RESOLUTION_CASH
    return TransactionEntity(
        amountPaise = item.amountPaise,
        direction = item.direction,
        payeeRaw = item.description,
        payeeNormalized = "",
        tag = item.tag,
        description = item.description,
        occurredAt = entryMillisFor(itemDayOf(item, note.noteDay), note.sentAt, context.zone),
        capturedAt = context.now,
        referenceNumber = null,
        accountTail = null,
        source = AppConfig.SOURCE_CHAT,
        templateId = null,
        placeFromMessage = null,
        latitude = null,
        longitude = null,
        rawMessage = "",
        messageHash = context.manualHash,
        type = typeForDirection(item.direction),
        entrySource = if (isCash) AppConfig.ENTRY_CASH else AppConfig.ENTRY_SMS,
        isManual = !isCash,
        method = if (isCash) AppConfig.METHOD_CASH else null,
        isApprox = item.isApprox,
        yourSharePaise = item.yourSharePaise,
        chatMessageId = note.messageId,
    )
}

// what a match writes onto the sms row: the note's words and tag, the user's share (capped at the sms amount), and the claim
fun applyMatch(row: TransactionEntity, item: ChatItemEntity): TransactionEntity =
    row.copy(
        description = item.description,
        tag = item.tag ?: row.tag,
        yourSharePaise = item.yourSharePaise?.coerceAtMost(row.amountPaise) ?: row.yourSharePaise,
        chatMessageId = item.messageId,
    )

// the item after a match: the sms amount and a share capped to it, remembering what it overwrote so Undo works after a restart
fun matchedItem(item: ChatItemEntity, row: TransactionEntity): ChatItemEntity =
    item.copy(
        resolution = AppConfig.RESOLUTION_MATCHED,
        amountPaise = row.amountPaise,
        yourSharePaise = item.yourSharePaise?.coerceAtMost(row.amountPaise),
        transactionId = row.id,
        candidateIdsJson = null,
        previousTag = row.tag,
        previousDescription = row.description,
    )

// only what the note itself wrote is put back; a later edit in the Transaction view is kept
fun undoMatch(row: TransactionEntity, item: ChatItemEntity): TransactionEntity =
    row.copy(
        tag = if (item.tag != null && row.tag == item.tag) item.previousTag else row.tag,
        description = if (row.description == item.description) item.previousDescription else row.description,
        yourSharePaise = if (item.yourSharePaise != null && row.yourSharePaise == item.yourSharePaise) null else row.yourSharePaise,
        chatMessageId = null,
    )

fun candidateIdsJsonOf(ids: List<Long>): String = ids.joinToString(",", "[", "]")

// "[12,15]" back to ids; anything unreadable is dropped rather than guessed
fun readCandidateIds(json: String?): List<Long> {
    if (json == null) return emptyList()
    val ids = mutableListOf<Long>()
    for (part in json.trim().removePrefix("[").removeSuffix("]").split(",")) {
        val id = part.trim().toLongOrNull()
        if (id != null) ids.add(id)
    }
    return ids
}

fun typeForDirection(direction: String): String =
    if (direction == AppConfig.DIRECTION_CREDIT) AppConfig.TYPE_RECEIVED else AppConfig.TYPE_SPENT

// a note with items always has a date; without one there is nothing to date a new row by
internal fun noteRefOf(message: ChatMessageEntity): NoteRef? {
    val noteDate = message.noteDate ?: return null
    return NoteRef(message.id, LocalDate.parse(noteDate), message.createdAt)
}
