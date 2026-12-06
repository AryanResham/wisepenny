package com.aryan.expensetracker.feature.balances

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.feature.common.monthStartMillis
import java.time.YearMonth

// the month as epoch millis: start inclusive, end exclusive, in the phone's zone like the Log
data class MonthBounds(val startMillis: Long, val endMillis: Long)

// rows count when afterMillis < time <= untilMillis; an observed bound is an exact snapshot moment
data class BalanceWindow(
    val afterMillis: Long,
    val untilMillis: Long,
    val isAfterObserved: Boolean = false,
    val isUntilObserved: Boolean = false,
)

enum class Account { BANK, CASH }

data class AccountFlows(
    val receivedPaise: Long,
    val transferInPaise: Long,
    val transferOutPaise: Long,
    val loggedSpentPaise: Long,
)

data class AccountFigures(val startPaise: Long?, val nowPaise: Long?)

data class AccountResult(val actuallySpentPaise: Long, val loggedPaise: Long, val gapPaise: Long)

data class BalanceResults(val bank: AccountResult?, val cash: AccountResult?)

data class CompareInput(
    val form: BalanceForm,
    val rows: List<TransactionEntity>,
    val bounds: MonthBounds,
    val nowMillis: Long,
)

fun monthBoundsOf(month: YearMonth): MonthBounds =
    MonthBounds(monthStartMillis(month), monthStartMillis(month.plusMonths(1)))

// the whole month so far: everything from the 1st up to now, or to the last instant of a past month
fun defaultWindowOf(bounds: MonthBounds, nowMillis: Long): BalanceWindow =
    BalanceWindow(bounds.startMillis - 1, minOf(nowMillis, bounds.endMillis - 1))

// a bank figure read from sms is exact at its own moment, so the rows are trimmed to that moment
fun bankWindowOf(form: BalanceForm, bounds: MonthBounds, nowMillis: Long): BalanceWindow {
    val default = defaultWindowOf(bounds, nowMillis)
    val after = form.bankStart.observedAt ?: default.afterMillis
    val until = form.bankNow.observedAt ?: default.untilMillis
    return BalanceWindow(after, until, form.bankStart.observedAt != null, form.bankNow.observedAt != null)
}

// an sms row sits at its bank date's midnight, so against an exact snapshot moment it counts from when it arrived
private fun timeAgainst(row: TransactionEntity, isObserved: Boolean): Long {
    val isSms = row.entrySource == AppConfig.ENTRY_SMS && !row.isManual
    return if (isObserved && isSms) row.capturedAt else row.occurredAt
}

// cash rows are cash, everything else (sms and manual bank entries) is the bank account
fun accountOf(row: TransactionEntity): Account =
    if (row.entrySource == AppConfig.ENTRY_CASH) Account.CASH else Account.BANK

// Step 1: skip rows outside the window, Step 2: transfers move money between accounts, Step 3: full amounts
fun flowsOf(rows: List<TransactionEntity>, account: Account, window: BalanceWindow): AccountFlows {
    var received = 0L
    var transferIn = 0L
    var transferOut = 0L
    var logged = 0L
    for (row in rows) {
        if (timeAgainst(row, window.isAfterObserved) <= window.afterMillis) continue
        if (timeAgainst(row, window.isUntilObserved) > window.untilMillis) continue
        if (row.type == AppConfig.TYPE_TRANSFER) {
            if (transferTargetOf(row) == account) transferIn += row.amountPaise else transferOut += row.amountPaise
            continue
        }
        if (accountOf(row) != account) continue
        if (row.type == AppConfig.TYPE_RECEIVED) received += row.amountPaise
        if (row.type == AppConfig.TYPE_SPENT) logged += row.amountPaise // the balance moved by all of it, share or not
    }
    return AccountFlows(received, transferIn, transferOut, logged)
}

// what the balances say was spent, against what the log says; null until both figures exist
fun compareAccount(figures: AccountFigures, flows: AccountFlows): AccountResult? {
    val start = figures.startPaise ?: return null
    val now = figures.nowPaise ?: return null
    val actuallySpent = start + flows.receivedPaise + flows.transferInPaise - flows.transferOutPaise - now
    return AccountResult(actuallySpent, flows.loggedSpentPaise, actuallySpent - flows.loggedSpentPaise)
}

fun compareBalances(input: CompareInput): BalanceResults {
    val bankFlows = flowsOf(input.rows, Account.BANK, bankWindowOf(input.form, input.bounds, input.nowMillis))
    val cashFlows = flowsOf(input.rows, Account.CASH, defaultWindowOf(input.bounds, input.nowMillis))
    return BalanceResults(
        bank = compareAccount(figuresOf(input.form.bankStart, input.form.bankNow), bankFlows),
        cash = compareAccount(figuresOf(input.form.cashStart, input.form.cashNow), cashFlows),
    )
}

// a null transfer direction reads as bank to cash, as the transaction screen shows it
private fun transferTargetOf(row: TransactionEntity): Account =
    if ((row.transferDirection ?: AppConfig.TRANSFER_BANK_TO_CASH) == AppConfig.TRANSFER_BANK_TO_CASH) Account.CASH
    else Account.BANK
