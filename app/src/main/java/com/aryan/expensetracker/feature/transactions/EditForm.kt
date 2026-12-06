package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.money.parseAmountToPaise
import com.aryan.expensetracker.core.result.AppResult
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale

// case-insensitive so "2 dec 2026" and "9:14 am" are accepted; strict so 31 Feb is refused, not moved to 28 Feb
private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatterBuilder()
    .parseCaseInsensitive().appendPattern(AppConfig.EDIT_DATE_PATTERN).toFormatter(Locale.ENGLISH)
    .withResolverStyle(ResolverStyle.STRICT)
private val TIME_FORMATTER: DateTimeFormatter = DateTimeFormatterBuilder()
    .parseCaseInsensitive().appendPattern(AppConfig.EDIT_TIME_PATTERN).toFormatter(Locale.ENGLISH)
    .withResolverStyle(ResolverStyle.STRICT)

// everything the edit screen holds as text until Save turns it back into a row
data class EditForm(
    val amountText: String,
    val type: String,
    val transferDirection: String,
    val description: String,
    val tag: String?,
    val method: String?,
    val dateText: String,
    val timeText: String,
    val shareText: String,   // blank = the whole amount is the user's; field shown only when a share exists
)

// what a save does to the learned payee rule
enum class RuleChange { NONE, LEARN, FORGET }

fun formFromRow(row: TransactionEntity, zone: ZoneId): EditForm {
    val moment = Instant.ofEpochMilli(row.occurredAt).atZone(zone)
    return EditForm(
        amountText = amountTextOf(row.amountPaise),
        type = row.type,
        transferDirection = row.transferDirection ?: AppConfig.TRANSFER_BANK_TO_CASH,
        description = row.description.orEmpty(),
        tag = row.tag,
        method = row.method,
        dateText = moment.format(DATE_FORMATTER),
        timeText = moment.format(TIME_FORMATTER),
        shareText = row.yourSharePaise?.let { amountTextOf(it) }.orEmpty(),
    )
}

// Step 1: amount, Step 2: share, Step 3: moment, Step 4: type rules; the first problem found is returned
fun applyForm(row: TransactionEntity, form: EditForm, zone: ZoneId): AppResult<TransactionEntity> {
    val amountPaise = parseAmountToPaise(form.amountText)
    if (amountPaise == null || amountPaise <= 0L) return AppResult.Failure("Enter an amount above zero.")
    val shareResult = parseShare(form.shareText, amountPaise)
    if (shareResult is AppResult.Failure) return shareResult
    val share = (shareResult as AppResult.Success).data
    val occurredAt = resolveMoment(row, form, zone)
        ?: return AppResult.Failure("Use a date like 1 Dec 2026 and a time like 9:14 AM.")
    val isTransfer = form.type == AppConfig.TYPE_TRANSFER
    return AppResult.Success(
        row.copy(
            amountPaise = amountPaise,
            type = form.type,
            transferDirection = if (isTransfer) form.transferDirection else null,
            description = form.description.trim().ifEmpty { null },
            tag = if (isTransfer) null else form.tag,
            method = form.method,
            occurredAt = occurredAt,
            yourSharePaise = share,
        )
    )
}

// mirrors what tagOne did: a new tag teaches the payee, a cleared one unteaches it; transfers teach nothing
fun ruleChangeFor(before: TransactionEntity, after: TransactionEntity): RuleChange {
    if (after.payeeNormalized.isBlank()) return RuleChange.NONE
    if (after.type == AppConfig.TYPE_TRANSFER) return RuleChange.NONE
    if (before.tag == after.tag) return RuleChange.NONE
    if (after.tag == null) return RuleChange.FORGET
    return RuleChange.LEARN
}

// untouched date and time keep the stored millis, so opening and saving never drops the seconds
private fun resolveMoment(row: TransactionEntity, form: EditForm, zone: ZoneId): Long? {
    val original = formFromRow(row, zone)
    if (form.dateText.trim() == original.dateText && form.timeText.trim() == original.timeText) return row.occurredAt
    return try {
        val date = LocalDate.parse(form.dateText.trim(), DATE_FORMATTER)
        val time = LocalTime.parse(form.timeText.trim(), TIME_FORMATTER)
        date.atTime(time).atZone(zone).toInstant().toEpochMilli()
    } catch (error: DateTimeParseException) {
        null
    }
}

private fun parseShare(shareText: String, amountPaise: Long): AppResult<Long?> {
    if (shareText.isBlank()) return AppResult.Success(null)
    val share = parseAmountToPaise(shareText)
    if (share == null || share <= 0L) return AppResult.Failure("Enter your share as an amount, or leave it empty.")
    if (share > amountPaise) return AppResult.Failure("Your share cannot be more than the amount.")
    return AppResult.Success(share)
}

// "1299" or "139.5": plain digits for the amount field, no symbol and no grouping
private fun amountTextOf(paise: Long): String =
    BigDecimal(paise).movePointLeft(AppConfig.MONEY_DECIMAL_PLACES).stripTrailingZeros().toPlainString()
