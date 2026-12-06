package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.money.parseAmountToPaise
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// what the single LOG call returns; every field defaults because Gemini often omits nullable keys
@Serializable
data class ParsedNote(
    val date: String? = null,
    val items: List<ParsedItem> = emptyList(),
    @SerialName("date_to") val dateTo: String? = null,   // the last day of a range ("2nd-5th dec"); date is the first
)

// amount is a string so money never passes through a Double
@Serializable
data class ParsedItem(
    val amount: String = "",
    val description: String = "",
    val category: String? = null,
    @SerialName("method_hint") val methodHint: String? = null,
    val approx: Boolean = false,
    @SerialName("your_share") val yourShare: String? = null,
    val direction: String = "debit",
    val date: String? = null,
    @SerialName("date_to") val dateTo: String? = null,
)

// one item after validation: real paise, a known tag or none, a resolved day
data class NoteItem(
    val amountPaise: Long,
    val description: String,
    val tag: String?,
    val isCash: Boolean,
    val isApprox: Boolean,
    val yourSharePaise: Long?,
    val direction: String,
    val day: LocalDate,
    val ownDate: String?,       // yyyy-MM-dd when the item overrides the note's day
    val parsed: ParsedItem,
    val candidateDays: List<LocalDate> = emptyList(),   // a day range, two or more days; empty for a single day
)

data class NoteItems(val noteDay: LocalDate, val items: List<NoteItem>, val droppedCount: Int)

// an item whose amount does not read is dropped and counted, so the card can say a line was left out
fun toNoteItems(note: ParsedNote, today: LocalDate, noteText: String): NoteItems {
    val noteDay = readNoteDay(note.date, today, today)
    val approxAmounts = approxAmountsIn(noteText)
    val items = mutableListOf<NoteItem>()
    var droppedCount = 0
    for (parsed in note.items) {
        val item = toNoteItem(parsed, noteDay, today, isApproxByText = parseNoteAmount(parsed.amount) in approxAmounts)
        if (item == null) {
            droppedCount++
            continue
        }
        // a range the whole note names covers every item that names no day of its own
        val hasOwnDay = parsed.date != null || parsed.dateTo != null
        items.add(if (hasOwnDay) item else item.copy(candidateDays = rangeDaysOf(noteDay, note.dateTo, today)))
    }
    return NoteItems(noteDay, items, droppedCount)
}

// validates one parsed item; null when its amount is not a positive sum of money
fun toNoteItem(parsed: ParsedItem, noteDay: LocalDate, today: LocalDate, isApproxByText: Boolean = false): NoteItem? {
    val amountPaise = parseNoteAmount(parsed.amount) ?: return null
    if (amountPaise <= 0) return null
    val description = parsed.description.trim().take(AppConfig.NOTE_DESCRIPTION_MAX_CHARS)
    val isCredit = parsed.direction.equals(AppConfig.NOTE_DIRECTION_CREDIT, ignoreCase = true)
    val direction = if (isCredit) AppConfig.DIRECTION_CREDIT else AppConfig.DIRECTION_DEBIT
    val day = readNoteDay(parsed.date, noteDay, today)
    return NoteItem(
        amountPaise = amountPaise,
        description = description.ifBlank { AppConfig.NOTE_NO_DESCRIPTION },
        tag = canonicalTagOf(parsed.category),
        isCash = parsed.methodHint.equals(AppConfig.METHOD_HINT_CASH, ignoreCase = true),
        isApprox = parsed.approx || isApproxByText,
        yourSharePaise = shareOf(parsed.yourShare, amountPaise, direction),
        direction = direction,
        day = day,
        ownDate = if (day != noteDay) day.toString() else null,
        parsed = parsed,
        candidateDays = rangeDaysOf(day, parsed.dateTo, today),
    )
}

// start to end, cut at today; empty (start day alone) when the end is unreadable, not later, or past DAY_RANGE_MAX_DAYS
fun rangeDaysOf(start: LocalDate, endText: String?, today: LocalDate): List<LocalDate> {
    if (endText == null) return emptyList()
    val end = try {
        LocalDate.parse(endText.trim())
    } catch (error: DateTimeParseException) {
        return emptyList()
    }
    val lastDay = if (end.isAfter(today)) today else end
    if (!lastDay.isAfter(start)) return emptyList()
    if (ChronoUnit.DAYS.between(start, lastDay) + 1 > AppConfig.DAY_RANGE_MAX_DAYS) return emptyList()
    val days = mutableListOf<LocalDate>()
    var day = start
    while (!day.isAfter(lastDay)) {
        days.add(day)
        day = day.plusDays(1)
    }
    return days
}

// paise amounts the note marks as a guess: "~500", "around 1.5k", "about 300"; the model's flag still wins when true
fun approxAmountsIn(noteText: String): Set<Long> {
    val tokens = noteText.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val amounts = mutableSetOf<Long>()
    for ((index, token) in tokens.withIndex()) {
        val amountText = when {
            token in AppConfig.APPROX_KEYWORDS -> tokens.getOrNull(index + 1)
            token.startsWith("~") -> token.drop(1)
            else -> null
        } ?: continue
        val paise = parseNoteAmount(amountText.trimEnd(',', ';')) ?: continue
        amounts.add(paise)
    }
    return amounts
}

// "25k" is 25000 rupees; Money.kt stays the only parser, and nothing but a positive amount reads
fun parseNoteAmount(text: String): Long? {
    val trimmed = text.trim()
    val isThousands = trimmed.endsWith("k", ignoreCase = true)
    val paise = if (isThousands) {
        parseAmountToPaise(trimmed.dropLast(1))?.times(AppConfig.THOUSAND_MULTIPLIER)
    } else {
        parseAmountToPaise(trimmed)
    }
    if (paise == null || paise <= 0) return null
    return paise
}

// null, unreadable or in the future falls back, because a note describes what already happened
fun readNoteDay(text: String?, fallback: LocalDate, today: LocalDate): LocalDate {
    if (text == null) return fallback
    val day = try {
        LocalDate.parse(text.trim())
    } catch (error: DateTimeParseException) {
        return fallback
    }
    return if (day.isAfter(today)) fallback else day
}

// the model may only pick a known tag; anything else is no tag
fun canonicalTagOf(category: String?): String? {
    if (category == null) return null
    return AppConfig.TAGS.firstOrNull { it.equals(category, ignoreCase = true) }
}

// the user's own part of a split debit; null means the whole amount
private fun shareOf(text: String?, amountPaise: Long, direction: String): Long? {
    if (direction == AppConfig.DIRECTION_CREDIT) return null
    if (text == null) return null
    val sharePaise = parseNoteAmount(text) ?: return null
    if (sharePaise >= amountPaise) return null
    return sharePaise
}
