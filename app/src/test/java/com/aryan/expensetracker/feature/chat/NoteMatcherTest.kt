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
    fun approximateNeverMatches() {
        assertEquals(MatchOutcome.NoMatch, match(item(isApprox = true), listOf(row(1))))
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
        assertNull(resolutionAfterRedate(AppConfig.RESOLUTION_CASH, MatchOutcome.Matched(1)))
        assertNull(resolutionAfterRedate(AppConfig.RESOLUTION_ASKING, MatchOutcome.NoMatch))
    }
}
