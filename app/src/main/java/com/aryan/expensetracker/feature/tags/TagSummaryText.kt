package com.aryan.expensetracker.feature.tags

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.money.formatRupees
import com.aryan.expensetracker.core.money.formatTypedRupees
import com.aryan.expensetracker.feature.common.formatMonthName
import com.aryan.expensetracker.feature.common.formatShortDate
import com.aryan.expensetracker.feature.common.spentPaiseOf
import java.time.YearMonth
import java.time.ZoneId

private const val SEPARATOR: String = " · "
private const val SOURCE_SMS: String = "SMS"
private const val SOURCE_MANUAL_BANK: String = "Bank · added by you"
private const val FLAG_APPROX: String = "approx"
private const val FLAG_SHARE: String = "your share"

// "1 entry", "4 entries"
fun entryCountLabel(count: Int): String = if (count == 1) "1 entry" else "$count entries"

// "4 entries · 41% of tagged"
fun tagMetaLine(row: TagRow): String = "${entryCountLabel(row.entryCount)}$SEPARATOR${row.percentOfTagged}% of tagged"

fun overviewLabel(mode: TagMode): String = if (mode == TagMode.MONEY_IN) "Tagged money in" else "Tagged spend"

// "₹2,439 still untagged (2 entries)"
fun untaggedLine(summary: TagSummary): String =
    "${formatRupees(summary.untaggedPaise)} still untagged (${entryCountLabel(summary.untaggedCount)})"

// the overview bar's spoken label, since the bar itself is only a shape
fun taggedBarDescription(percent: Int, mode: TagMode): String =
    if (mode == TagMode.MONEY_IN) "$percent% of money in is tagged" else "$percent% of spend is tagged"

// money in carries a plus, spend is a bare magnitude as in the design; zero is just zero
fun formatModeAmount(paise: Long, mode: TagMode): String {
    if (mode == TagMode.SPENT || paise <= 0L) return formatRupees(paise)
    return formatTypedRupees(paise, AppConfig.TYPE_RECEIVED)
}

// what one entry adds to its tag: the user's share of a spend, the full amount of money in
fun entryPaiseOf(row: TransactionEntity): Long {
    if (row.type == AppConfig.TYPE_RECEIVED) return row.amountPaise
    return spentPaiseOf(row)
}

fun formatEntryAmount(row: TransactionEntity): String {
    val mode = if (row.type == AppConfig.TYPE_RECEIVED) TagMode.MONEY_IN else TagMode.SPENT
    return formatModeAmount(entryPaiseOf(row), mode)
}

// "3 Dec · UPI", "3 Dec · Cash · approx", "4 Dec · Bank · added by you", "3 Dec · UPI · your share"
fun entryMetaOf(row: TransactionEntity, zone: ZoneId): String {
    val parts = mutableListOf(formatShortDate(row.occurredAt, zone), sourceLabelOf(row))
    if (row.isApprox) parts.add(FLAG_APPROX)
    if (row.yourSharePaise != null) parts.add(FLAG_SHARE)
    return parts.joinToString(SEPARATOR)
}

// a month with nothing of this kind says so plainly instead of showing an empty card
fun emptyLine(mode: TagMode, month: YearMonth): String {
    val monthName = formatMonthName(month)
    if (mode == TagMode.MONEY_IN) return "No money in for $monthName."
    return "Nothing spent in $monthName."
}

// cash and hand-added bank rows say so; an sms row names its method, or just "SMS" when nothing says how
private fun sourceLabelOf(row: TransactionEntity): String {
    if (row.entrySource == AppConfig.ENTRY_CASH) return AppConfig.METHOD_CASH
    if (row.isManual) return SOURCE_MANUAL_BANK
    return row.method ?: SOURCE_SMS
}
