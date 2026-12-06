package com.aryan.expensetracker.feature.balances

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.BalanceSnapshotEntity
import com.aryan.expensetracker.core.db.entity.MonthBalanceEntity
import com.aryan.expensetracker.core.money.formatGroupedAmount
import com.aryan.expensetracker.core.money.parseAmountToPaise
import com.aryan.expensetracker.core.result.AppResult
import java.time.YearMonth

const val INVALID_AMOUNT: String = "Enter amounts like 24,500"

// where a field's text came from; sms text is refreshed by newer sms, the user's own text never is
enum class FieldOrigin { EMPTY, SMS, SAVED, TYPED }

enum class BalanceSlot { BANK_START, BANK_NOW, CASH_START, CASH_NOW }

// observedAt is set only for SMS fields: the moment the bank reported that balance
data class BalanceField(
    val text: String = "",
    val origin: FieldOrigin = FieldOrigin.EMPTY,
    val observedAt: Long? = null,
)

data class BalanceForm(
    val bankStart: BalanceField = BalanceField(),
    val bankNow: BalanceField = BalanceField(),
    val cashStart: BalanceField = BalanceField(),
    val cashNow: BalanceField = BalanceField(),
)

// the newest balance before the 1st, and the newest at or before the month's end
data class SnapshotPair(val beforeMonth: BalanceSnapshotEntity?, val latestByMonthEnd: BalanceSnapshotEntity?)

fun formFromSaved(saved: MonthBalanceEntity?): BalanceForm {
    if (saved == null) return BalanceForm()
    return BalanceForm(
        bankStart = savedField(saved.bankStartPaise),
        bankNow = savedField(saved.bankNowPaise),
        cashStart = savedField(saved.cashStartPaise),
        cashNow = savedField(saved.cashNowPaise),
    )
}

// typing makes a field the user's own, so no later sms overwrites it
fun withTyped(form: BalanceForm, slot: BalanceSlot, text: String): BalanceForm {
    val typed = BalanceField(text, FieldOrigin.TYPED, null)
    return when (slot) {
        BalanceSlot.BANK_START -> form.copy(bankStart = typed)
        BalanceSlot.BANK_NOW -> form.copy(bankNow = typed)
        BalanceSlot.CASH_START -> form.copy(cashStart = typed)
        BalanceSlot.CASH_NOW -> form.copy(cashNow = typed)
    }
}

// a start balance must be close to the 1st and a now balance must be inside the month, or the field stays blank
fun applySnapshots(form: BalanceForm, snapshots: SnapshotPair, bounds: MonthBounds): BalanceForm {
    var start = snapshots.beforeMonth
    if (start != null && start.observedAt < bounds.startMillis - AppConfig.BALANCE_START_MAX_AGE_MS) start = null
    var now = snapshots.latestByMonthEnd
    if (now != null && now.observedAt < bounds.startMillis) now = null
    return form.copy(bankStart = fillFromSms(form.bankStart, start), bankNow = fillFromSms(form.bankNow, now))
}

// the figures a comparison runs on; unreadable or negative text counts as not filled in
fun figuresOf(start: BalanceField, now: BalanceField): AccountFigures =
    AccountFigures(amountOrNull(start), amountOrNull(now))

fun amountOrNull(field: BalanceField): Long? {
    val paise = parseAmountToPaise(field.text) ?: return null
    if (paise < 0) return null
    return paise
}

// sms figures are stored as null so the next visit refills them from the newest sms
fun entityFromForm(form: BalanceForm, month: YearMonth, nowMillis: Long): AppResult<MonthBalanceEntity> {
    val fields = listOf(form.bankStart, form.bankNow, form.cashStart, form.cashNow)
    for (field in fields) {
        if (!isStorable(field)) return AppResult.Failure(INVALID_AMOUNT)
    }
    return AppResult.Success(
        MonthBalanceEntity(
            month = month.toString(),
            bankStartPaise = storedPaise(form.bankStart),
            bankNowPaise = storedPaise(form.bankNow),
            cashStartPaise = storedPaise(form.cashStart),
            cashNowPaise = storedPaise(form.cashNow),
            updatedAt = nowMillis,
        )
    )
}

private fun savedField(paise: Long?): BalanceField {
    if (paise == null) return BalanceField()
    return BalanceField(formatGroupedAmount(paise), FieldOrigin.SAVED, null)
}

// sms only fills a blank field or refreshes its own earlier fill; saved and typed figures always win
private fun fillFromSms(field: BalanceField, snapshot: BalanceSnapshotEntity?): BalanceField {
    if (field.origin == FieldOrigin.SAVED || field.origin == FieldOrigin.TYPED) return field
    if (snapshot == null) return field
    return BalanceField(formatGroupedAmount(snapshot.balancePaise), FieldOrigin.SMS, snapshot.observedAt)
}

private fun isUserFigure(field: BalanceField): Boolean =
    field.origin == FieldOrigin.SAVED || field.origin == FieldOrigin.TYPED

private fun isStorable(field: BalanceField): Boolean {
    if (!isUserFigure(field) || field.text.isBlank()) return true
    return amountOrNull(field) != null
}

private fun storedPaise(field: BalanceField): Long? {
    if (!isUserFigure(field)) return null
    return amountOrNull(field)
}
