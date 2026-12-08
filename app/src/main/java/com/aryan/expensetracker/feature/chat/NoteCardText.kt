package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.money.formatRupees
import com.aryan.expensetracker.feature.common.formatTimeOfDay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

const val NO_KEY_LINE: String = "Add a Gemini key to use chat."
private const val TITLE_REMOVED = "Removed from log"
private const val TITLE_WHICH = "Which SMS?"
private const val TITLE_NO_MATCH = "No SMS match"
private const val TITLE_UNREAD = "Not read yet"
private const val UNREAD_DATE_LINE = "Your note is saved."
private const val UNREAD_REASON = "Gemini could not be reached when you sent this."
private const val UNTAGGED = "Untagged"
private const val SKIP_LABEL = "Skip"
private const val DOT = " · "

private val NOTE_DAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
private val SHORT_DAY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)

enum class ItemStatus { MATCHED, CASH, BANK, ASKING, SKIPPED }

// one line of a card: everything already worded, so the composable only lays it out
data class NoteItemLine(
    val itemId: Long,
    val tagLabel: String,         // the tag, or "Untagged"
    val description: String,
    val amountText: String,       // "+₹25,000", "~₹500", "₹86"
    val isCredit: Boolean,
    val meta: String,
    val status: ItemStatus,
    val isWarning: Boolean,       // drawn in the warning colour, semibold
    val openTransactionId: Long?, // tap target; null when nothing live to open
    val isHighlighted: Boolean,   // a reply just changed this entry, so the card flashes it
)

data class AskChoice(val label: String, val resolution: String, val candidateId: Long?, val isPrimary: Boolean)

data class NoteAsk(val itemId: Long, val text: String, val choices: List<AskChoice>)

data class NoteCard(
    val messageId: Long,
    val title: String,
    val dateLine: String,
    val totalText: String,
    val isUndone: Boolean,
    val items: List<NoteItemLine>,
    val ask: NoteAsk?,            // the first asking item only; the next one shows once it is answered
    val failure: String?,         // set on a note the model never read; the card then offers Retry
)

// the inputs of one card, gathered so the builders stay at one parameter
data class CardInput(
    val message: ChatMessageEntity,
    val items: List<ChatItemEntity>,
    val rowsById: Map<Long, TransactionEntity>,
    val zone: ZoneId,
    val highlightedItemIds: Set<Long> = emptySet(),
)

fun noteCardOf(input: CardInput): NoteCard = NoteCard(
    messageId = input.message.id,
    title = cardTitleOf(input.items),
    dateLine = cardDateLineOf(input.message, input.items),
    totalText = cardTotalOf(input.items),
    isUndone = isAllUndone(input.items),
    items = input.items.map { itemLineOf(it, input) },
    ask = askOf(input),
    failure = null,
)

fun failedCardOf(message: ChatMessageEntity, reason: String?): NoteCard = NoteCard(
    messageId = message.id,
    title = TITLE_UNREAD,
    dateLine = UNREAD_DATE_LINE,
    totalText = "",
    isUndone = false,
    items = emptyList(),
    ask = null,
    failure = reason ?: UNREAD_REASON,
)

fun cardTitleOf(items: List<ChatItemEntity>): String {
    if (isAllUndone(items)) return TITLE_REMOVED
    val asking = items.filter { statusOf(it) == ItemStatus.ASKING }
    if (asking.isNotEmpty()) {
        val matchedCount = items.count { statusOf(it) == ItemStatus.MATCHED }
        if (matchedCount > 0) return "Matched $matchedCount of ${items.size}"
        if (asking.any { readCandidateIds(it.candidateIdsJson).isNotEmpty() }) return TITLE_WHICH
        return TITLE_NO_MATCH
    }
    val keptCount = keptItems(items).size
    return if (keptCount == 1) "Logged 1 entry" else "Logged $keptCount entries"
}

fun cardDateLineOf(message: ChatMessageEntity, items: List<ChatItemEntity>): String {
    val noteDay = readDay(message.noteDate) ?: return ""
    val builder = StringBuilder(formatNoteDay(noteDay))
    val previousDay = readDay(message.previousNoteDate)
    if (previousDay != null) builder.append("${DOT}moved from ${previousDay.format(SHORT_DAY_FORMATTER)}")
    val kept = keptItems(items)
    if (isAllCredit(kept)) builder.append("${DOT}money in")
    if (kept.any { isShownApprox(it) }) builder.append("${DOT}approx amount")
    return builder.toString()
}

fun cardTotalOf(items: List<ChatItemEntity>): String {
    val kept = keptItems(items)
    var totalPaise = 0L
    for (item in kept) totalPaise += item.amountPaise
    val credit = if (isAllCredit(kept)) "+" else ""
    val approx = if (kept.any { isShownApprox(it) }) "~" else ""
    return "$credit$approx${formatRupees(totalPaise)}"
}

fun itemLineOf(item: ChatItemEntity, input: CardInput): NoteItemLine {
    val status = statusOf(item)
    val row = item.transactionId?.let { input.rowsById[it] }
    val isOpenable = !item.isUndone && row != null && status != ItemStatus.ASKING && status != ItemStatus.SKIPPED
    return NoteItemLine(
        itemId = item.id,
        tagLabel = item.tag ?: UNTAGGED,
        description = item.description,
        amountText = amountTextOf(item),
        isCredit = item.direction == AppConfig.DIRECTION_CREDIT,
        meta = metaOf(item, status, row, input),
        status = status,
        isWarning = status == ItemStatus.ASKING,
        openTransactionId = if (isOpenable) item.transactionId else null,
        isHighlighted = item.id in input.highlightedItemIds,
    )
}

// the first item still waiting for a decision, worded for the card's ask block
fun askOf(input: CardInput): NoteAsk? {
    if (isAllUndone(input.items)) return null
    val item = input.items.filter { statusOf(it) == ItemStatus.ASKING }.minByOrNull { it.position } ?: return null
    val loadedIds = readCandidateIds(item.candidateIdsJson).filter { input.rowsById[it]?.chatMessageId == null && it in input.rowsById }
    if (loadedIds.isNotEmpty()) return pickAsk(item, loadedIds, input)
    return addAsk(item, input)
}

// "Tue, 1 Dec"
fun formatNoteDay(day: LocalDate): String = day.format(NOTE_DAY_FORMATTER)

// "ARPIT KUMAR · ₹162 · 7:05 PM"; name and amount tell close ones apart, the method never did
// the payee stays on the phone, this is UI text and never a model input
fun candidateLabelOf(row: TransactionEntity, zone: ZoneId): String {
    val payee = row.payeeRaw.take(AppConfig.CANDIDATE_PAYEE_MAX_CHARS)
    return listOf(payee, formatRupees(row.amountPaise), formatTimeOfDay(row.occurredAt, zone)).joinToString(DOT)
}

// every model failure becomes one plain line; the rest of the app is unaffected either way
fun describeLlmFailure(reason: String): String {
    if (reason == AppConfig.LLM_REASON_NO_KEY) return NO_KEY_LINE
    if (reason == AppConfig.LLM_REASON_RATE_LIMITED) return "Gemini is busy right now. Try again in a minute."
    if (reason == AppConfig.LLM_REASON_DAILY_CAP) return "Today's Gemini allowance is used up. Chat works again tomorrow."
    if (reason.contains("SocketTimeoutException") || reason.contains("InterruptedIOException")) return "Gemini is slow right now. Try again in a minute."
    if (reason.startsWith("network")) return "No connection, so chat cannot answer right now."
    return "Chat could not reach Gemini. Try again."
}

private fun statusOf(item: ChatItemEntity): ItemStatus = when (item.resolution) {
    AppConfig.RESOLUTION_MATCHED -> ItemStatus.MATCHED
    AppConfig.RESOLUTION_CASH -> ItemStatus.CASH
    AppConfig.RESOLUTION_BANK -> ItemStatus.BANK
    AppConfig.RESOLUTION_SKIPPED -> ItemStatus.SKIPPED
    else -> ItemStatus.ASKING
}

private fun isAllUndone(items: List<ChatItemEntity>): Boolean = items.isNotEmpty() && items.all { it.isUndone }

private fun keptItems(items: List<ChatItemEntity>): List<ChatItemEntity> =
    items.filter { statusOf(it) != ItemStatus.SKIPPED }

private fun isAllCredit(items: List<ChatItemEntity>): Boolean =
    items.isNotEmpty() && items.all { it.direction == AppConfig.DIRECTION_CREDIT }

private fun readDay(text: String?): LocalDate? {
    if (text == null) return null
    return try {
        LocalDate.parse(text)
    } catch (error: DateTimeParseException) {
        null
    }
}

private fun amountTextOf(item: ChatItemEntity): String {
    val credit = if (item.direction == AppConfig.DIRECTION_CREDIT) "+" else ""
    val approx = if (isShownApprox(item)) "~" else ""
    return "$credit$approx${formatRupees(item.amountPaise)}"
}

// a matched item carries the real sms amount, so the guess marker goes
private fun isShownApprox(item: ChatItemEntity): Boolean =
    item.isApprox && item.resolution != AppConfig.RESOLUTION_MATCHED

private fun metaOf(item: ChatItemEntity, status: ItemStatus, row: TransactionEntity?, input: CardInput): String {
    if (status == ItemStatus.SKIPPED) return "Skipped"
    if (status == ItemStatus.ASKING) return askingMetaOf(item, input)
    val base = when (status) {
        ItemStatus.MATCHED -> matchedMetaOf(row, input.zone)
        ItemStatus.CASH -> if (item.methodHint.equals(AppConfig.METHOD_HINT_CASH, true)) "Cash · you said cash" else "Cash · added by you"
        else -> "Bank · added by you, no SMS"
    }
    val share = item.yourSharePaise ?: return base
    return "$base${DOT}your share ${formatRupees(share)}"
}

private fun matchedMetaOf(row: TransactionEntity?, zone: ZoneId): String {
    if (row == null) return "Matched"
    return "Matched$DOT${listOfNotNull(row.method, formatTimeOfDay(row.occurredAt, zone)).joinToString(" ")}"
}

private fun askingMetaOf(item: ChatItemEntity, input: CardInput): String {
    val count = readCandidateIds(item.candidateIdsJson).size
    if (count > 0) return if (isNearAsk(item, input)) "$count close SMS" else "$count SMS match"
    if (item.isApprox) return "Approx · not matched to SMS"
    return TITLE_NO_MATCH
}

// near when the note is a guess or any offered row differs from the note's amount
private fun isNearAsk(item: ChatItemEntity, input: CardInput): Boolean {
    if (item.isApprox) return true
    return readCandidateIds(item.candidateIdsJson).any {
        val row = input.rowsById[it]
        row != null && row.amountPaise != item.amountPaise
    }
}

private fun pickAsk(item: ChatItemEntity, ids: List<Long>, input: CardInput): NoteAsk {
    val isNear = isNearAsk(item, input)
    val amount = formatRupees(item.amountPaise)
    val text = if (isNear) {
        "No exact SMS for ${item.description} ($amount). Close ones on ${itemDayText(item, input)}. Which was it?"
    } else {
        "${ids.size} bank SMS match ${item.description} ($amount). Which one was it?"
    }
    val choices = mutableListOf<AskChoice>()
    for (id in ids) {
        val row = input.rowsById[id] ?: continue
        choices.add(AskChoice(candidateLabelOf(row, input.zone), AppConfig.RESOLUTION_MATCHED, id, false))
    }
    if (isNear) {
        choices.add(AskChoice("Add as bank", AppConfig.RESOLUTION_BANK, null, false))
        choices.add(AskChoice("Add as cash", AppConfig.RESOLUTION_CASH, null, false))
    }
    choices.add(AskChoice(SKIP_LABEL, AppConfig.RESOLUTION_SKIPPED, null, false))
    return NoteAsk(item.id, text, choices)
}

private fun addAsk(item: ChatItemEntity, input: CardInput): NoteAsk {
    val amount = formatRupees(item.amountPaise)
    val isCredit = item.direction == AppConfig.DIRECTION_CREDIT
    val text = when {
        item.isApprox -> "No bank SMS near $amount on ${itemDayText(item, input)}. Add it anyway? You can fix the exact amount later."
        isCredit -> "No bank SMS for this $amount. Could be a cheque or something the SMS missed. Where did it come in?"
        else -> "No bank SMS found for ${item.description} ($amount). Add it anyway?"
    }
    val choices = listOf(
        AskChoice("Add as bank", AppConfig.RESOLUTION_BANK, null, isCredit),
        AskChoice("Add as cash", AppConfig.RESOLUTION_CASH, null, !isCredit),
        AskChoice(SKIP_LABEL, AppConfig.RESOLUTION_SKIPPED, null, false),
    )
    return NoteAsk(item.id, text, choices)
}

// the item's own day, or the note's, or the day it was sent when the note date is unreadable
private fun itemDayText(item: ChatItemEntity, input: CardInput): String {
    val sentDay = Instant.ofEpochMilli(input.message.createdAt).atZone(input.zone).toLocalDate()
    val noteDay = readDay(input.message.noteDate) ?: sentDay
    return itemDayOf(item, noteDay).format(SHORT_DAY_FORMATTER)
}
