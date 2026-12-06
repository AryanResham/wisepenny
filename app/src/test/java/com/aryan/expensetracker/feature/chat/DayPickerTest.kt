package com.aryan.expensetracker.feature.chat

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class DayPickerTest {

    private val first = LocalDate.of(2026, 12, 1)
    private val second = LocalDate.of(2026, 12, 2)
    private val third = LocalDate.of(2026, 12, 3)
    private val days = listOf(first, second, third)

    private fun choice(vararg rows: DayRow) = DayChoice(days, rows.toList())

    // the way the writer runs it: items in order, each claimed row hidden from the ones after
    private fun pickInOrder(choices: List<DayChoice>): List<DayPick> {
        val claimed = mutableSetOf<Long>()
        val picks = mutableListOf<DayPick>()
        for (choice in choices) {
            val pick = pickDay(choice, claimed)
            pick.rowId?.let { claimed.add(it) }
            picks.add(pick)
        }
        return picks
    }

    @Test
    fun oneDayWithOneRowLinksThere() {
        assertEquals(DayPick(second, 7, emptyList()), pickDay(choice(DayRow(7, second)), emptySet()))
    }

    @Test
    fun noRowOnAnyDayFallsBackToTheFirstDay() {
        assertEquals(DayPick(first, null, emptyList()), pickDay(choice(), emptySet()))
    }

    @Test
    fun theFirstDayIsTheOrderGivenNotTheEarliest() {
        val reordered = DayChoice(listOf(third, first), emptyList())
        assertEquals(third, pickDay(reordered, emptySet()).day)
    }

    @Test
    fun rowsOnTwoDaysTieAndAskOnTheFirstDay() {
        val pick = pickDay(choice(DayRow(4, first), DayRow(5, third)), emptySet())
        assertEquals(DayPick(first, null, listOf(4, 5)), pick)
    }

    @Test
    fun twoRowsOnTheOneMatchingDayMoveThereAndAsk() {
        val pick = pickDay(choice(DayRow(4, third), DayRow(5, third)), emptySet())
        assertEquals(DayPick(third, null, listOf(4, 5)), pick)
    }

    @Test
    fun aClaimedRowIsInvisibleSoATieCanBecomeALink() {
        val pick = pickDay(choice(DayRow(4, first), DayRow(5, third)), setOf(4L))
        assertEquals(DayPick(third, 5, emptyList()), pick)
    }

    @Test
    fun aRowOnADayNotOfferedIsIgnored() {
        val gappy = DayChoice(listOf(first, third), listOf(DayRow(4, second)))
        assertEquals(DayPick(first, null, emptyList()), pickDay(gappy, emptySet()))
    }

    @Test
    fun twoItemsOfTheSameAmountNeverClaimTheSameRow() {
        val sameAmount = choice(DayRow(9, second))
        val picks = pickInOrder(listOf(sameAmount, sameAmount))
        assertEquals(DayPick(second, 9, emptyList()), picks[0])
        assertEquals(DayPick(first, null, emptyList()), picks[1])
    }

    @Test
    fun twoItemsOfTheSameAmountWithRowsOnTwoDaysBothAsk() {
        val sameAmount = choice(DayRow(4, first), DayRow(5, second))
        val picks = pickInOrder(listOf(sameAmount, sameAmount))
        assertEquals(DayPick(first, null, listOf(4, 5)), picks[0])
        assertEquals(DayPick(first, null, listOf(4, 5)), picks[1])
    }

    @Test
    fun tenAmountsOverThreeDays() {
        val choices = listOf(
            choice(DayRow(1, first)),                       // links on the 1st
            choice(DayRow(2, second)),                      // links on the 2nd
            choice(DayRow(3, third)),                       // links on the 3rd
            choice(),                                       // cash, no sms: first day
            choice(DayRow(4, first), DayRow(5, third)),     // tie: asks with both
            choice(DayRow(6, second)),                      // links on the 2nd
            choice(DayRow(6, second)),                      // same amount, row already taken: first day
            choice(DayRow(7, third), DayRow(8, third)),     // one day, two rows: moves there and asks
            choice(),                                       // nothing: first day
            choice(DayRow(9, first)),                       // links on the 1st
        )
        val picks = pickInOrder(choices)
        assertEquals(listOf(first, second, third, first, first, second, first, third, first, first), picks.map { it.day })
        assertEquals(listOf(1L, 2L, 3L, null, null, 6L, null, null, null, 9L), picks.map { it.rowId })
        assertEquals(listOf(4L, 5L), picks[4].tiedRowIds)
        assertEquals(listOf(7L, 8L), picks[7].tiedRowIds)
    }
}
