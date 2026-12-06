package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.feature.chat.TEST_ZONE
import com.aryan.expensetracker.feature.chat.testRow
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class LogFiltersTest {

    private fun debit(id: Long, paise: Long = 100, day: String = "2026-12-05", tag: String? = null) =
        testRow(id, paise, "SHOP", day, tag = tag)

    private fun credit(id: Long, paise: Long = 100, tag: String? = null): TransactionEntity =
        debit(id, paise, tag = tag).copy(direction = AppConfig.DIRECTION_CREDIT, type = AppConfig.TYPE_RECEIVED)

    private fun transfer(id: Long, paise: Long = 100, tag: String? = null): TransactionEntity =
        debit(id, paise, tag = tag).copy(type = AppConfig.TYPE_TRANSFER)

    private val december = YearMonth.of(2026, 12)

    @Test
    fun allReturnsTheSameList() {
        val rows = listOf(debit(1), credit(2))
        assertSame(rows, filterRows(rows, LogFilter.ALL))
    }

    @Test
    fun receivedKeepsOnlyCredits() {
        val credit = credit(2)
        assertEquals(listOf(credit), filterRows(listOf(debit(1), credit), LogFilter.RECEIVED))
    }

    @Test
    fun receivedFollowsTheTypeNotTheDirection() {
        val retypedReceived = debit(1).copy(type = AppConfig.TYPE_RECEIVED)
        val retypedSpent = credit(2).copy(type = AppConfig.TYPE_SPENT)
        assertEquals(listOf(retypedReceived), filterRows(listOf(retypedReceived, retypedSpent), LogFilter.RECEIVED))
    }

    @Test
    fun untaggedDropsAnUntaggedTransfer() {
        val untagged = debit(1)
        assertEquals(listOf(untagged), filterRows(listOf(untagged, transfer(2)), LogFilter.UNTAGGED))
    }

    @Test
    fun untaggedKeepsUntaggedRowsOfBothDirections() {
        val untaggedDebit = debit(1)
        val untaggedCredit = credit(2)
        val rows = listOf(untaggedDebit, untaggedCredit, debit(3, tag = "Food"), credit(4, tag = "Income"))
        assertEquals(listOf(untaggedDebit, untaggedCredit), filterRows(rows, LogFilter.UNTAGGED))
    }

    @Test
    fun untaggedCountInCurrentMonth() {
        val rows = listOf(debit(1), debit(2, tag = "Food"), credit(3))
        assertEquals(2, countUntaggedThisMonth(rows, december, december))
    }

    @Test
    fun untaggedCountIgnoresTransfers() {
        assertEquals(1, countUntaggedThisMonth(listOf(debit(1), transfer(2)), december, december))
    }

    @Test
    fun untaggedCountInPastMonthIsNull() {
        assertNull(countUntaggedThisMonth(listOf(debit(1)), december.minusMonths(1), december))
    }

    @Test
    fun untaggedCountOfEmptyCurrentMonthIsZero() {
        assertEquals(0, countUntaggedThisMonth(emptyList(), december, december))
    }

    @Test
    fun chipLabelShowsCountOnlyForUntaggedAboveZero() {
        assertEquals("Untagged · 3", chipLabel(LogFilter.UNTAGGED, 3))
        assertEquals("Untagged", chipLabel(LogFilter.UNTAGGED, null))
        assertEquals("Untagged", chipLabel(LogFilter.UNTAGGED, 0))
        assertEquals("All", chipLabel(LogFilter.ALL, 3))
    }

    @Test
    fun groupsRowsByDayInOrder() {
        val rows = listOf(debit(1, day = "2026-12-05"), debit(2, day = "2026-12-05"), debit(3, day = "2026-12-04"))
        val groups = groupRowsByDay(rows, TEST_ZONE)
        assertEquals(2, groups.size)
        assertTrue(groups[0].epochDay > groups[1].epochDay)
        assertEquals(2, groups[0].rows.size)
        assertEquals(1, groups[1].rows.size)
    }

    @Test
    fun emptyListGroupsToNothing() {
        assertTrue(groupRowsByDay(emptyList(), TEST_ZONE).isEmpty())
    }

    @Test
    fun daySpendCountsSharesAndSkipsCreditsAndTransfers() {
        val rows = listOf(
            debit(1, 129_900),
            debit(2, 100_000).copy(yourSharePaise = 25_000),
            credit(3, 60_000),
            transfer(4, 50_000),
        )
        assertEquals(154_900L, daySpendPaise(rows))
    }

    @Test
    fun creditsOnlyDaySpendsNothing() {
        assertEquals(0L, daySpendPaise(listOf(credit(1, 60_000))))
    }

    @Test
    fun emptyTextExplainsWhy() {
        val base = EmptyContext(query = "tea", monthLabel = "December 2026", isDatabaseEmpty = true, isFilteredOut = true)
        assertEquals("No transactions match these filters.", describeEmptyLog(base))
        val queried = base.copy(isFilteredOut = false)
        assertEquals("No matches for 'tea'.", describeEmptyLog(queried))
        val empty = queried.copy(query = "")
        assertEquals("Waiting for your first message.", describeEmptyLog(empty))
        assertEquals("Nothing here for December 2026.", describeEmptyLog(empty.copy(isDatabaseEmpty = false)))
    }
}
