package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.feature.common.formatTimeOfDay
import java.time.ZoneId

private const val SOURCE_SMS: String = "SMS"
private const val APPROX_MARK: String = "approx"
private const val SOURCE_MANUAL: String = "Bank · added by you"
private const val TRANSFER_PILL: String = "Transfer"
private const val META_SEPARATOR: String = " · "
private val NON_LETTERS = Regex("[^\\p{L}]+")

// a description the user wrote beats a bank payee like AARYAN JAIDEEP KANERIA, so it leads
fun displayNameOf(row: TransactionEntity): String {
    val description = row.description
    if (description.isNullOrBlank()) return row.payeeRaw
    return description
}

// handles, qr ids and the could-not-process stub get the generic icon, never junk initials
fun isOpaquePayee(payee: String): Boolean {
    if (payee.isBlank() || payee == AppConfig.STUB_PAYEE) return true
    if (payee.contains('@')) return true
    var digitCount = 0
    var letterCount = 0
    for (char in payee) {
        if (char.isDigit()) digitCount++
        if (char.isLetter()) letterCount++
    }
    if (digitCount >= AppConfig.OPAQUE_PAYEE_MIN_DIGITS) return true
    return letterCount < AppConfig.MIN_NAME_LETTERS
}

// first letters of the first two words, or the first two letters of a single word; null when there are no letters
fun initialsOf(text: String): String? {
    val words = text.split(NON_LETTERS).filter { it.isNotEmpty() }
    if (words.isEmpty()) return null
    if (words.size == 1) return words[0].take(AppConfig.INITIALS_FROM_ONE_WORD).uppercase()
    val first = words[0].take(AppConfig.INITIALS_FROM_EACH_WORD)
    val second = words[1].take(AppConfig.INITIALS_FROM_EACH_WORD)
    return (first + second).uppercase()
}

// null means draw the generic payee icon; a user description always earns initials
fun avatarInitialsOf(row: TransactionEntity): String? {
    val description = row.description
    if (!description.isNullOrBlank()) return initialsOf(description)
    if (isOpaquePayee(row.payeeRaw)) return null
    return initialsOf(row.payeeRaw)
}

fun methodLabelOf(templateId: String?): String? {
    if (templateId == null) return null
    if (templateId in AppConfig.UPI_TEMPLATE_IDS) return AppConfig.METHOD_UPI
    if (templateId in AppConfig.CARD_TEMPLATE_IDS) return AppConfig.METHOD_CARD
    if (templateId in AppConfig.BANK_TRANSFER_TEMPLATE_IDS) return AppConfig.METHOD_BANK_TRANSFER
    return null
}

// "2:15 PM · UPI · SMS", "7:12 PM · Cash · approx", "2:15 PM · Bank · added by you"
fun metaLineOf(row: TransactionEntity, zone: ZoneId): String {
    val parts = mutableListOf(formatTimeOfDay(row.occurredAt, zone))
    if (row.entrySource == AppConfig.ENTRY_CASH) parts.add(AppConfig.METHOD_CASH)
    else if (row.isManual) parts.add(SOURCE_MANUAL)
    else {
        val method = row.method
        if (method != null) parts.add(method)
        parts.add(SOURCE_SMS)
    }
    if (row.isApprox) parts.add(APPROX_MARK)
    return parts.joinToString(META_SEPARATOR)
}

// the pill a row shows: "Transfer" for a transfer, else its tag; null means the dashed Untagged pill
fun pillTagOf(row: TransactionEntity): String? {
    if (row.type == AppConfig.TYPE_TRANSFER) return TRANSFER_PILL
    return row.tag
}
