package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoteMatcherTest {

    private val noteDay = LocalDate.of(2026, 12, 2)

    private fun item(
        isCash: Boolean = false,
        isApprox: Boolean = false,
        direction: String = AppConfig.DIRECTION_DEBIT,
        description: String = "Chai",
    ): NoteItem = NoteItem(
        amountPaise = 10_000L,
        description = description,
        tag = null,
        isCash = isCash,
        isApprox = isApprox,
        yourSharePaise = null,
        direction = direction,
        day = noteDay,
        ownDate = null,
        parsed = ParsedItem(),
    )

    private fun row(id: Long, payee: String = "SHOP", day: String = "2026-12-02"): TransactionEntity =
        testRow(id, 10_000L, payee, day).copy(occurredAt = epochOf(day) + 3_600_000L)

    private fun match(
        item: NoteItem,
        candidates: List<TransactionEntity>,
        alreadyMatched: Set<Long> = emptySet(),
    ): MatchOutcome = matchItem(MatchRequest(item, candidates, alreadyMatched, TEST_ZONE))

    @Test
    fun cashNeverTouchesAnSms() {
        assertEquals(MatchOutcome.Cash, match(item(isCash = true), listOf(row(1))))
    }

    @Test
    fun approximateOffersPillsNeverLinks() {
        assertEquals(MatchOutcome.Near(listOf(1)), match(item(isApprox = true), listOf(row(1))))
    }

    private fun rowOf(id: Long, amountPaise: Long, day: String = "2026-12-02", payee: String = "SHOP"): TransactionEntity =
        row(id, payee, day).copy(amountPaise = amountPaise)

    @Test
    fun bandIsTenPercentForAStatedAmountAndTwentyForAGuess() {
        assertEquals(AmountBand(9_000L, 11_000L), amountBandFor(10_000L, false))
        assertEquals(AmountBand(8_000L, 12_000L), amountBandFor(10_000L, true))
    }

    @Test
    fun theBandEdgeIsInclusive() {
        assertEquals(MatchOutcome.NoMatch, match(item(), listOf(rowOf(1, 11_001L))))
        assertEquals(MatchOutcome.Near(listOf(1)), match(item(), listOf(rowOf(1, 11_000L))))
    }

    @Test
    fun oneNearRowIsOfferedNeverMatched() {
        assertEquals(MatchOutcome.Near(listOf(1)), match(item(), listOf(rowOf(1, 10_200L))))
    }

    @Test
    fun anExactRowBeatsANearRow() {
        assertEquals(MatchOutcome.Matched(2), match(item(), listOf(rowOf(1, 10_200L), row(2))))
    }

    @Test
    fun aGuessOffersTheExactRowAndTheNearOneClosestFirst() {
        val outcome = match(item(isApprox = true), listOf(rowOf(1, 10_300L), row(2)))
        assertEquals(MatchOutcome.Near(listOf(2, 1)), outcome)
    }

    @Test
    fun closestAmountThenNearerDayThenPayeeHitComesFirst() {
        val byAmount = match(item(), listOf(rowOf(1, 10_400L), rowOf(2, 10_100L)))
        assertEquals(MatchOutcome.Near(listOf(2, 1)), byAmount)
        val byDay = match(item(), listOf(rowOf(1, 10_100L, day = "2026-12-01"), rowOf(2, 10_100L)))
        assertEquals(MatchOutcome.Near(listOf(2, 1)), byDay)
        val byPayee = match(
            item(description = "Dinner · Arpit"),
            listOf(rowOf(1, 10_100L, payee = "SWIGGY"), rowOf(2, 10_100L, payee = "ARPIT KUMAR")),
        )
        assertEquals(MatchOutcome.Near(listOf(2, 1)), byPayee)
    }

    @Test
    fun sixNearRowsAreCappedAtThePillLimit() {
        val rows = (1L..6L).map { rowOf(it, 10_000L + it) }
        val outcome = match(item(), rows) as MatchOutcome.Near
        assertEquals(AppConfig.NEAR_MATCH_MAX_PILLS, outcome.candidateIds.size)
    }

    @Test
    fun noCandidateIsNoMatchAndOneIsMatched() {
        assertEquals(MatchOutcome.NoMatch, match(item(), emptyList()))
        assertEquals(MatchOutcome.Matched(1), match(item(), listOf(row(1))))
    }

    @Test
    fun unfitCandidatesAreIgnored() {
        val wrongAmount = row(1).copy(amountPaise = 20_000L)
        val wrongDirection = row(2).copy(direction = AppConfig.DIRECTION_CREDIT)
        val claimed = row(3).copy(chatMessageId = 9L)
        val taken = row(4)
        val twoDaysOff = row(5, day = "2026-12-04")
        val candidates = listOf(wrongAmount, wrongDirection, claimed, taken, twoDaysOff)
        assertEquals(MatchOutcome.NoMatch, match(item(), candidates, setOf(4L)))
    }

    @Test
    fun payeeWordNarrowsTwoCandidates() {
        val outcome = match(item(description = "Dinner · Arpit"), listOf(row(1, "SWIGGY"), row(2, "ARPIT KUMAR")))
        assertEquals(MatchOutcome.Matched(2), outcome)
    }

    @Test
    fun sameDayNarrowsWhenNoPayeeHint() {
        val outcome = match(item(), listOf(row(1, day = "2026-12-01"), row(2, day = "2026-12-02")))
        assertEquals(MatchOutcome.Matched(2), outcome)
    }

    @Test
    fun twoSameDayCandidatesAreAmbiguousInTimeOrder() {
        val later = row(1).copy(occurredAt = epochOf("2026-12-02") + 7_200_000L)
        val earlier = row(2)
        assertEquals(MatchOutcome.Ambiguous(listOf(2L, 1L)), match(item(), listOf(later, earlier)))
    }

    @Test
    fun creditItemMatchesCreditOnly() {
        val credit = row(1).copy(direction = AppConfig.DIRECTION_CREDIT)
        val debit = row(2)
        val outcome = match(item(direction = AppConfig.DIRECTION_CREDIT), listOf(credit, debit))
        assertEquals(MatchOutcome.Matched(1), outcome)
    }

    @Test
    fun redateKeepsACashOrBankChoiceOnlyWhenNothingMatches() {
        assertEquals("CASH", resolutionAfterRedate(AppConfig.RESOLUTION_CASH, MatchOutcome.NoMatch))
        assertEquals("BANK", resolutionAfterRedate(AppConfig.RESOLUTION_BANK, MatchOutcome.NoMatch))
        assertEquals("CASH", resolutionAfterRedate(AppConfig.RESOLUTION_CASH, MatchOutcome.Near(listOf(1))))
        assertEquals("BANK", resolutionAfterRedate(AppConfig.RESOLUTION_BANK, MatchOutcome.Near(listOf(1))))
        assertNull(resolutionAfterRedate(AppConfig.RESOLUTION_CASH, MatchOutcome.Matched(1)))
        assertNull(resolutionAfterRedate(AppConfig.RESOLUTION_ASKING, MatchOutcome.NoMatch))
    }

    @Test
    fun aRangeSpanReplacesTheOneDayWindow() {
        val farRow = rowOf(1, 10_500L, day = "2026-12-05")
        assertEquals(MatchOutcome.NoMatch, match(item(), listOf(farRow)))
        val span = spanWindowOf(listOf(noteDay, LocalDate.of(2026, 12, 5)), TEST_ZONE)
        val outcome = matchItem(MatchRequest(item(), listOf(farRow), emptySet(), TEST_ZONE, span))
        assertEquals(MatchOutcome.Near(listOf(1)), outcome)
        val dayBefore = rowOf(2, 10_500L, day = "2026-12-01")
        assertEquals(MatchOutcome.NoMatch, matchItem(MatchRequest(item(), listOf(dayBefore), emptySet(), TEST_ZONE, span)))
    }
}
