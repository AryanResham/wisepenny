package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

data class MatchRequest(
    val item: NoteItem,
    val candidates: List<TransactionEntity>,   // what findMatchCandidates returned; re-checked here anyway
    val alreadyMatchedIds: Set<Long>,
    val zone: ZoneId,
    val window: MatchWindow? = null,           // a day range's whole span; null is the item's day plus or minus one
)

data class AmountBand(val minPaise: Long, val maxPaise: Long)

sealed interface MatchOutcome {
    data class Matched(val transactionId: Long) : MatchOutcome
    data class Ambiguous(val candidateIds: List<Long>) : MatchOutcome
    data object NoMatch : MatchOutcome
    data object Cash : MatchOutcome
    data class Near(val candidateIds: List<Long>) : MatchOutcome   // close rows, the user must pick
}

// 5% around a stated amount, 20% around a guess; integer paise only
fun amountBandFor(amountPaise: Long, isApprox: Boolean): AmountBand {
    val percent = if (isApprox) AppConfig.APPROX_MATCH_PERCENT else AppConfig.NEAR_MATCH_PERCENT
    val delta = amountPaise * percent / 100
    return AmountBand(amountPaise - delta, amountPaise + delta)
}

fun isNearOnly(outcome: MatchOutcome): Boolean = outcome is MatchOutcome.Near

// Step 1: cash never touches an sms; Step 2: rows inside the amount band; Step 3: an exact amount on a stated item
// links or asks; Step 4: otherwise the closest rows are offered, never linked
fun matchItem(request: MatchRequest): MatchOutcome {
    val item = request.item
    if (item.isCash) return MatchOutcome.Cash
    val open = openCandidates(request)
    if (!item.isApprox) {
        val exact = open.filter { it.amountPaise == item.amountPaise }
        if (exact.isNotEmpty()) return pickExact(exact, request)
    }
    val ranked = rankNear(open, item, request.zone).take(AppConfig.NEAR_MATCH_MAX_PILLS)
    if (ranked.isEmpty()) return MatchOutcome.NoMatch
    return MatchOutcome.Near(ranked.map { it.id })
}

// one exact row wins, then a payee word from the description, then the item's own day, else ask
private fun pickExact(open: List<TransactionEntity>, request: MatchRequest): MatchOutcome {
    val item = request.item
    if (open.size == 1) return MatchOutcome.Matched(open[0].id)
    val byPayee = byPayeeHint(open, item.description)
    if (byPayee.size == 1) return MatchOutcome.Matched(byPayee[0].id)
    val pool = if (byPayee.isEmpty()) open else byPayee
    val sameDay = onDay(pool, item.day, request.zone)
    if (sameDay.size == 1) return MatchOutcome.Matched(sameDay[0].id)
    return MatchOutcome.Ambiguous(pool.sortedBy { it.occurredAt }.map { it.id })
}

// after a redate, a cash or bank choice the user made stands unless an sms now matches or several do
fun resolutionAfterRedate(previousResolution: String, outcome: MatchOutcome): String? {
    if (outcome != MatchOutcome.NoMatch && !isNearOnly(outcome)) return null
    if (previousResolution == AppConfig.RESOLUTION_CASH) return AppConfig.RESOLUTION_CASH
    if (previousResolution == AppConfig.RESOLUTION_BANK) return AppConfig.RESOLUTION_BANK
    return null
}

// the candidates that really fit this item, so the matcher is correct even if the query was loose
private fun openCandidates(request: MatchRequest): List<TransactionEntity> {
    val item = request.item
    val window = request.window ?: matchWindowFor(item.day, request.zone)
    val band = amountBandFor(item.amountPaise, item.isApprox)
    return request.candidates.filter {
        it.amountPaise in band.minPaise..band.maxPaise &&
            it.direction == item.direction &&
            it.chatMessageId == null &&
            it.id !in request.alreadyMatchedIds &&
            it.occurredAt >= window.fromMillis &&
            it.occurredAt < window.untilMillis
    }
}

// the words of a description that could name who was paid ("Dinner · Arpit" gives DINNER, ARPIT)
private fun payeeHintWords(description: String): List<String> {
    val words = description.split(Regex("[^A-Za-z]+"))
    return words
        .map { it.uppercase() }
        .filter { it.length >= AppConfig.PAYEE_HINT_MIN_LETTERS && it !in AppConfig.PAYEE_HINT_STOP_WORDS }
}

private fun byPayeeHint(rows: List<TransactionEntity>, description: String): List<TransactionEntity> {
    val hintWords = payeeHintWords(description)
    return rows.filter { row -> hintWords.any { row.payeeNormalized.contains(it) } }
}

private fun onDay(rows: List<TransactionEntity>, day: LocalDate, zone: ZoneId): List<TransactionEntity> =
    rows.filter { Instant.ofEpochMilli(it.occurredAt).atZone(zone).toLocalDate() == day }

// closest amount first, then the nearer day, then a payee word hit, then the earlier sms
private fun rankNear(rows: List<TransactionEntity>, item: NoteItem, zone: ZoneId): List<TransactionEntity> {
    val hintWords = payeeHintWords(item.description)
    return rows.sortedWith(
        compareBy<TransactionEntity>(
            { abs(it.amountPaise - item.amountPaise) },
            { abs(ChronoUnit.DAYS.between(item.day, Instant.ofEpochMilli(it.occurredAt).atZone(zone).toLocalDate())) },
            { row -> if (hintWords.any { row.payeeNormalized.contains(it) }) 0 else 1 },
            { it.occurredAt },
        )
    )
}
