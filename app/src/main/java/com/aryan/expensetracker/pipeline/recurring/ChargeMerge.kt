package com.aryan.expensetracker.pipeline.recurring

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.RecurringChargeEntity
import com.aryan.expensetracker.pipeline.extraction.ChargeNotice

// what one signal does to the stored charges; the recorder applies it, so the rules stay pure
sealed interface ChargeChange {
    data class Insert(val charge: RecurringChargeEntity) : ChargeChange
    data class Update(val charge: RecurringChargeEntity) : ChargeChange
    data object NoChange : ChargeChange
}

data class NoticeInput(val notice: ChargeNotice, val payeeNormalized: String, val now: Long)

// decides insert / update / nothing for one notice against the payee's charges (dismissed included)
fun mergeNotice(existing: List<RecurringChargeEntity>, input: NoticeInput): ChargeChange {
    val notice = input.notice
    val match = pickChargeFor(existing, notice.amountPaise)
        ?: return ChargeChange.Insert(newNoticeCharge(input))
    if (notice.noticeAt == match.lastSeenAt) return ChargeChange.NoChange
    if (notice.noticeAt < match.lastSeenAt) return mergeOlderNotice(match, notice)
    return ChargeChange.Update(mergeNewerNotice(match, notice))
}

// exact amount first; with none, a payee's only charge is the same charge at a new price
fun pickChargeFor(existing: List<RecurringChargeEntity>, amountPaise: Long): RecurringChargeEntity? {
    for (charge in existing) {
        if (charge.amountPaise == amountPaise) return charge
    }
    if (existing.size == 1) return existing[0]
    return null
}

private fun newNoticeCharge(input: NoticeInput): RecurringChargeEntity {
    val notice = input.notice
    return RecurringChargeEntity(
        payeeNormalized = input.payeeNormalized,
        label = notice.payeeRaw,
        amountPaise = notice.amountPaise,
        cadence = notice.cadence,
        nextDueAt = notice.dueAt,
        lastSeenAt = notice.noticeAt,
        source = AppConfig.CHARGE_SOURCE_NOTICE,
        createdAt = input.now,
    )
}

// an older notice remembers a past price and marks a pattern row as notice-backed; amount and lastSeenAt stay
private fun mergeOlderNotice(match: RecurringChargeEntity, notice: ChargeNotice): ChargeChange {
    val isPastPrice = notice.amountPaise != match.amountPaise
    val merged = match.copy(
        previousAmountPaise = if (isPastPrice) notice.amountPaise else match.previousAmountPaise,
        nextDueAt = laterOf(match.nextDueAt, notice.dueAt),
        source = AppConfig.CHARGE_SOURCE_NOTICE,
    )
    if (merged == match) return ChargeChange.NoChange
    return ChargeChange.Update(merged)
}

private fun laterOf(first: Long?, second: Long?): Long? {
    if (first == null) return second
    if (second == null) return first
    return maxOf(first, second)
}

// a newer notice moves the dates on; a new amount keeps the old one so the list can show "₹59 → ₹139"
private fun mergeNewerNotice(match: RecurringChargeEntity, notice: ChargeNotice): RecurringChargeEntity {
    val isNewPrice = notice.amountPaise != match.amountPaise
    return match.copy(
        amountPaise = notice.amountPaise,
        previousAmountPaise = if (isNewPrice) match.amountPaise else match.previousAmountPaise,
        amountChangedAt = if (isNewPrice) notice.noticeAt else match.amountChangedAt,
        nextDueAt = notice.dueAt,
        lastSeenAt = notice.noticeAt,
        source = AppConfig.CHARGE_SOURCE_NOTICE,
    )
}
