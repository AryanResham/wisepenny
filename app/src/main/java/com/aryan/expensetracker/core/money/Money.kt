package com.aryan.expensetracker.core.money

import com.aryan.expensetracker.core.config.AppConfig
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs

private val PAISE_PER_RUPEE = BigDecimal(AppConfig.PAISE_PER_RUPEE)

// U+2212, the typographic minus the design uses; a hyphen looks too short beside the digits
private const val MINUS_SIGN: String = "−"

// turns a bank-style amount into paise via BigDecimal; null when the text is not an amount
fun parseAmountToPaise(text: String): Long? {
    val cleaned = text.replace(",", "").replace(AppConfig.CURRENCY_SYMBOL, "").trim()
    if (cleaned.isEmpty()) return null
    return try {
        BigDecimal(cleaned)
            .multiply(PAISE_PER_RUPEE)
            .setScale(0, RoundingMode.HALF_UP)
            .longValueExact()
    } catch (error: ArithmeticException) {
        null
    } catch (error: NumberFormatException) {
        null
    }
}

// renders paise for display; the sign says which way the money moved
fun formatPaise(paise: Long, direction: String): String {
    val sign = if (direction == AppConfig.DIRECTION_CREDIT) "+" else "-"
    return "$sign${formatPaisePlain(paise)}"
}

// the same amount with no sign at all, for a total that is a magnitude rather than a balance
fun formatPaisePlain(paise: Long): String {
    val rupees = BigDecimal(paise).abs()
        .divide(PAISE_PER_RUPEE)
        .setScale(AppConfig.MONEY_DECIMAL_PLACES, RoundingMode.HALF_UP)
    return "${AppConfig.CURRENCY_SYMBOL}${rupees.toPlainString()}"
}

// rupees with indian grouping (1,23,456); paise appear only when there are some, so 1,299 not 1,299.00
fun formatRupees(paise: Long): String {
    val magnitude = abs(paise)
    val rupees = magnitude / AppConfig.PAISE_PER_RUPEE
    val remainder = magnitude % AppConfig.PAISE_PER_RUPEE
    val grouped = groupIndian(rupees.toString())
    if (remainder == 0L) return "${AppConfig.CURRENCY_SYMBOL}$grouped"
    val paiseText = remainder.toString().padStart(AppConfig.MONEY_DECIMAL_PLACES, '0')
    return "${AppConfig.CURRENCY_SYMBOL}$grouped.$paiseText"
}

// a row amount: minus for money out, plus for money in
fun formatSignedRupees(paise: Long, direction: String): String {
    val sign = if (direction == AppConfig.DIRECTION_CREDIT) "+" else MINUS_SIGN
    return "$sign${formatRupees(paise)}"
}

// a row amount by the user's type: minus for spent, plus for received, bare for a transfer
fun formatTypedRupees(paise: Long, type: String): String {
    if (type == AppConfig.TYPE_RECEIVED) return "+${formatRupees(paise)}"
    if (type == AppConfig.TYPE_TRANSFER) return formatRupees(paise)
    return "$MINUS_SIGN${formatRupees(paise)}"
}

// "24,500" or "24,500.50": a figure for a text field whose label already says ₹
fun formatGroupedAmount(paise: Long): String = formatRupees(paise).removePrefix(AppConfig.CURRENCY_SYMBOL)

// a figure that can honestly be negative, such as money that grew with no logged reason
fun formatRupeesWithMinus(paise: Long): String {
    if (paise < 0) return "$MINUS_SIGN${formatRupees(paise)}"
    return formatRupees(paise)
}

// last three digits, then pairs: 1234567 -> 12,34,567; a plain loop because jvm and android icu disagree on en-IN
private fun groupIndian(digits: String): String {
    if (digits.length <= AppConfig.INDIAN_FIRST_GROUP_DIGITS) return digits
    val head = digits.substring(0, digits.length - AppConfig.INDIAN_FIRST_GROUP_DIGITS)
    val tail = digits.substring(digits.length - AppConfig.INDIAN_FIRST_GROUP_DIGITS)
    val builder = StringBuilder()
    for (index in head.indices) {
        if (index > 0 && (head.length - index) % AppConfig.INDIAN_OTHER_GROUP_DIGITS == 0) builder.append(',')
        builder.append(head[index])
    }
    return "$builder,$tail"
}
