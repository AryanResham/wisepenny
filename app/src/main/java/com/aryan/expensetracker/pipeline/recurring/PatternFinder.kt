package com.aryan.expensetracker.pipeline.recurring

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.RecurringChargeEntity
import com.aryan.expensetracker.feature.recurring.PatternHit
import java.util.concurrent.TimeUnit

// a payee+amount that repeats monthly; lastAt is the newest debit, the base for the next date
data class PatternCharge(
    val payeeNormalized: String,
    val payeeRaw: String,
    val amountPaise: Long,
    val lastAt: Long,
)

// walks the query's runs (sorted by payee, amount, date) and keeps each run that looks monthly
fun findMonthlyPatterns(hits: List<PatternHit>, now: Long): List<PatternCharge> {
    val found = ArrayList<PatternCharge>()
    var runStart = 0
    for (index in 1..hits.size) {
        val isRunEnd = index == hits.size || !isSameCharge(hits[index], hits[runStart])
        if (!isRunEnd) continue
        val pattern = monthlyPatternOf(hits.subList(runStart, index), now)
        if (pattern != null) found.add(pattern)
        runStart = index
    }
    return found
}

private fun isSameCharge(first: PatternHit, second: PatternHit): Boolean =
    first.payeeNormalized == second.payeeNormalized && first.amountPaise == second.amountPaise

// a run is monthly when it is recent, has enough hits and its latest gap is a month long
private fun monthlyPatternOf(run: List<PatternHit>, now: Long): PatternCharge? {
    if (run.size < AppConfig.PATTERN_MIN_HITS) return null
    val last = run[run.size - 1]
    if (last.occurredAt < now - TimeUnit.DAYS.toMillis(AppConfig.PATTERN_ACTIVE_DAYS)) return null

    var monthlyGaps = 0
    for (index in 1 until run.size) {
        if (isMonthlyGap(run[index - 1].occurredAt, run[index].occurredAt)) monthlyGaps++
    }
    if (monthlyGaps < AppConfig.PATTERN_MIN_HITS - 1) return null
    if (!isMonthlyGap(run[run.size - 2].occurredAt, last.occurredAt)) return null
    return PatternCharge(last.payeeNormalized, last.payeeRaw, last.amountPaise, last.occurredAt)
}

private fun isMonthlyGap(earlier: Long, later: Long): Boolean {
    val days = TimeUnit.MILLISECONDS.toDays(later - earlier)
    return days >= AppConfig.PATTERN_MIN_GAP_DAYS && days <= AppConfig.PATTERN_MAX_GAP_DAYS
}

// a pattern adds a charge for an unknown payee or moves a pattern row forward; it never re-prices or touches a notice row
fun mergePattern(existing: List<RecurringChargeEntity>, pattern: PatternCharge, now: Long): ChargeChange {
    for (charge in existing) {
        if (charge.amountPaise != pattern.amountPaise) continue
        if (charge.source != AppConfig.CHARGE_SOURCE_PATTERN) return ChargeChange.NoChange
        if (pattern.lastAt <= charge.lastSeenAt) return ChargeChange.NoChange
        return ChargeChange.Update(charge.copy(lastSeenAt = pattern.lastAt))
    }
    if (existing.isNotEmpty()) return ChargeChange.NoChange
    return ChargeChange.Insert(
        RecurringChargeEntity(
            payeeNormalized = pattern.payeeNormalized,
            label = pattern.payeeRaw,
            amountPaise = pattern.amountPaise,
            cadence = AppConfig.CADENCE_MONTHLY,
            lastSeenAt = pattern.lastAt,
            source = AppConfig.CHARGE_SOURCE_PATTERN,
            createdAt = now,
        )
    )
}
