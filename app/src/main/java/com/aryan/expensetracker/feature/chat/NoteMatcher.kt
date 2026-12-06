package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class MatchRequest(
    val item: NoteItem,
    val candidates: List<TransactionEntity>,   // what findMatchCandidates returned; re-checked here anyway
    val alreadyMatchedIds: Set<Long>,
    val zone: ZoneId,
)

sealed interface MatchOutcome {
    data class Matched(val transactionId: Long) : MatchOutcome
    data class Ambiguous(val candidateIds: List<Long>) : MatchOutcome
    data object NoMatch : MatchOutcome
    data object Cash : MatchOutcome
}

// Step 1: cash and approximate never touch an sms; Step 2: one open candidate wins;
// Step 3: a payee word from the description narrows; Step 4: the item's exact day narrows; else ask
fun matchItem(request: MatchRequest): MatchOutcome {
    val item = request.item
    if (item.isCash) return MatchOutcome.Cash
    if (item.isApprox) return MatchOutcome.NoMatch
    val open = openCandidates(request)
    if (open.isEmpty()) return MatchOutcome.NoMatch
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
    if (outcome != MatchOutcome.NoMatch) return null
    if (previousResolution == AppConfig.RESOLUTION_CASH) return AppConfig.RESOLUTION_CASH
    if (previousResolution == AppConfig.RESOLUTION_BANK) return AppConfig.RESOLUTION_BANK
    return null
}

// the candidates that really fit this item, so the matcher is correct even if the query was loose
private fun openCandidates(request: MatchRequest): List<TransactionEntity> {
    val item = request.item
    val window = matchWindowFor(item.day, request.zone)
    return request.candidates.filter {
        it.amountPaise == item.amountPaise &&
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
