package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.money.formatRupees
import com.aryan.expensetracker.feature.chat.formatNoteDay
import com.aryan.expensetracker.feature.common.formatFullDate
import com.aryan.expensetracker.feature.common.formatTimeOfDay
import java.time.Instant
import java.time.ZoneId

private const val NO_METHOD: String = "None"
private const val SOURCE_BANK_SMS: String = "Bank SMS"
private const val SOURCE_MANUAL_BANK: String = "Bank · added by you"
private const val APPROXIMATE: String = "Approximate"
private const val NOTE_MATCHED_TITLE: String = "Matched from your note"
private const val NOTE_ADDED_TITLE: String = "Added from your note"

data class DetailLine(val label: String, val value: String)

// the chat note behind a row: its words and when it was sent
data class NoteQuote(val title: String, val text: String, val sentLabel: String)

// one option of a segmented control or pill row: what is stored, and what is shown
data class Choice(val value: String, val label: String)

val TYPE_CHOICES: List<Choice> = listOf(
    Choice(AppConfig.TYPE_SPENT, "Spent"),
    Choice(AppConfig.TYPE_RECEIVED, "Received"),
    Choice(AppConfig.TYPE_TRANSFER, "Transfer"),
)

val TRANSFER_CHOICES: List<Choice> = listOf(
    Choice(AppConfig.TRANSFER_BANK_TO_CASH, "Bank → Cash"),
    Choice(AppConfig.TRANSFER_CASH_TO_BANK, "Cash → Bank"),
)

// "Spent", "Received", "Transfer · Bank → Cash"
fun typeLabelOf(row: TransactionEntity): String {
    val typeLabel = labelFor(TYPE_CHOICES, row.type)
    if (row.type != AppConfig.TYPE_TRANSFER) return typeLabel
    val direction = row.transferDirection ?: AppConfig.TRANSFER_BANK_TO_CASH
    return "$typeLabel · ${labelFor(TRANSFER_CHOICES, direction)}"
}

fun sourceLabelOf(row: TransactionEntity): String {
    if (row.entrySource == AppConfig.ENTRY_CASH) return AppConfig.METHOD_CASH
    if (row.isManual) return SOURCE_MANUAL_BANK
    return SOURCE_BANK_SMS
}

// the details card, top to bottom; a line with nothing to say is left out rather than shown blank
fun detailLinesOf(row: TransactionEntity, zone: ZoneId): List<DetailLine> {
    val lines = mutableListOf(
        DetailLine("Type", typeLabelOf(row)),
        DetailLine("Date", formatFullDate(row.occurredAt, zone)),
        DetailLine("Time", formatTimeOfDay(row.occurredAt, zone)),
    )
    val method = row.method
    if (row.type == AppConfig.TYPE_TRANSFER) lines.add(DetailLine("Paid via", NO_METHOD))
    else if (method != null) lines.add(DetailLine("Paid via", method))
    val share = row.yourSharePaise
    if (share != null) lines.add(DetailLine("Your share", formatRupees(share)))
    if (row.isApprox) lines.add(DetailLine("Amount", APPROXIMATE))
    lines.add(DetailLine("Source", sourceLabelOf(row)))
    val reference = row.referenceNumber
    if (!reference.isNullOrBlank()) lines.add(DetailLine("Ref no.", formatReference(reference)))
    return lines
}

// an sms row is the bank's record and is only ever re-typed; cash and manual rows are the user's own
fun canDelete(row: TransactionEntity): Boolean =
    row.entrySource == AppConfig.ENTRY_CASH || row.isManual

// all-digit references read in groups of four from the left; anything else is shown as the bank wrote it
fun formatReference(reference: String): String {
    if (!reference.all { it.isDigit() }) return reference
    val builder = StringBuilder()
    for (index in reference.indices) {
        if (index > 0 && index % AppConfig.REFERENCE_GROUP_DIGITS == 0) builder.append(' ')
        builder.append(reference[index])
    }
    return builder.toString()
}

// an unknown stored value is shown raw rather than hidden, so bad data stays visible
private fun labelFor(choices: List<Choice>, value: String): String {
    for (choice in choices) {
        if (choice.value == value) return choice.label
    }
    return value
}

// a cash or bank entry was created by the note, an sms row was only matched to it
fun noteCardTitleOf(row: TransactionEntity): String {
    if (row.entrySource == AppConfig.ENTRY_CASH || row.isManual) return NOTE_ADDED_TITLE
    return NOTE_MATCHED_TITLE
}

// "Wed, 2 Dec · 5:46 PM"
fun noteQuoteOf(row: TransactionEntity, message: ChatMessageEntity, zone: ZoneId): NoteQuote {
    val sentDay = Instant.ofEpochMilli(message.createdAt).atZone(zone).toLocalDate()
    val sentLabel = "${formatNoteDay(sentDay)} · ${formatTimeOfDay(message.createdAt, zone)}"
    return NoteQuote(noteCardTitleOf(row), message.text, sentLabel)
}
