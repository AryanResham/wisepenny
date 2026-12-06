package com.aryan.expensetracker.pipeline.extraction

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.money.parseAmountToPaise

private const val GROUP_AMOUNT = "amount"
private const val GROUP_PAYEE = "payee"
private const val GROUP_DATE = "date"

// what an advance notice promised: who, how much, when, and roughly how often
data class ChargeNotice(
    val payeeRaw: String,
    val amountPaise: Long,
    val dueAt: Long?,
    val cadence: String,
    val noticeAt: Long,     // the sms receivedAt; the idempotency key of the merge rules
    val templateId: String,
)

class NoticeExtractor(private val templates: List<NoticeTemplate>) {

    // first notice template whose match passes the same sanity checks as a transaction wins; pure
    fun extract(body: String, receivedAt: Long): ChargeNotice? {
        val trimmed = body.trim()
        for (template in templates) {
            val matcher = template.pattern.matcher(trimmed)
            if (!matcher.find()) continue
            val amountPaise = parseAmountToPaise(groupOrNull(matcher, GROUP_AMOUNT) ?: continue)
            if (amountPaise == null || amountPaise <= 0) continue
            val payee = groupOrNull(matcher, GROUP_PAYEE)?.trim()
            if (payee.isNullOrBlank() || payee.length > AppConfig.MAX_PAYEE_LENGTH) continue
            return ChargeNotice(
                payeeRaw = payee,
                amountPaise = amountPaise,
                dueAt = dueDateOf(template, trimmed, receivedAt),
                cadence = template.cadence,
                noticeAt = receivedAt,
                templateId = template.id,
            )
        }
        return null
    }

    private fun dueDateOf(template: NoticeTemplate, body: String, receivedAt: Long): Long? {
        val matcher = template.datePattern?.matcher(body) ?: return null
        if (!matcher.find()) return null
        return parseBankDateOrNull(groupOrNull(matcher, GROUP_DATE), receivedAt)
    }
}
