package com.aryan.expensetracker.feature.chat

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoteDatesTest {

    private val today = LocalDate.of(2026, 12, 5)
    private val firstOfDecember = LocalDate.of(2026, 12, 1)

    @Test
    fun readsDayAndMonthInManyShapes() {
        val shapes = listOf("1st dec", "1 dec", "dec 1", "1 December", "1/12", "01-12-2026")
        for (shape in shapes) assertEquals(shape, firstOfDecember, parseDateOnly(shape, today))
    }

    @Test
    fun readsTypoedOrdinal() {
        assertEquals(LocalDate.of(2026, 12, 2), parseDateOnly("2md dec", today))
    }

    @Test
    fun readsTwoDigitYear() {
        assertEquals(firstOfDecember, parseDateOnly("1/12/26", today))
    }

    @Test
    fun readsTodayAndYesterday() {
        assertEquals(today, parseDateOnly("today", today))
        assertEquals(LocalDate.of(2026, 12, 4), parseDateOnly("yesterday", today))
    }

    @Test
    fun aDateAfterTodayBelongsToLastYear() {
        assertEquals(LocalDate.of(2025, 12, 25), parseDateOnly("25 dec", today))
    }

    @Test
    fun rejectsAnythingElse() {
        val notDates = listOf("31 feb", "120 chai", "dec", "500 600", "1st dec 120", "")
        for (text in notDates) assertNull(text, parseDateOnly(text, today))
    }

    @Test
    fun windowSpansOneDayEitherSide() {
        val window = matchWindowFor(LocalDate.of(2026, 12, 2), TEST_ZONE)
        assertEquals(epochOf("2026-12-01"), window.fromMillis)
        assertEquals(epochOf("2026-12-04"), window.untilMillis)
    }

    @Test
    fun sendDayKeepsTheSendMoment() {
        val sentAt = epochOf("2026-12-05") + 3_600_000L
        assertEquals(sentAt, entryMillisFor(today, sentAt, TEST_ZONE))
    }

    @Test
    fun anotherDaySitsAtMidday() {
        val sentAt = epochOf("2026-12-05") + 3_600_000L
        val expected = epochOf("2026-12-01") + 12 * 3_600_000L
        assertEquals(expected, entryMillisFor(firstOfDecember, sentAt, TEST_ZONE))
    }

    @Test
    fun namedTimeWinsAndNoTimeKeepsTheNoteRule() {
        val day = LocalDate.of(2026, 12, 2)
        val sentAt = epochOf("2026-12-05") + 3_600_000L
        assertEquals(epochOf("2026-12-02"), entryMillisAt(day, LocalTime.MIDNIGHT, sentAt, TEST_ZONE))
        assertEquals(entryMillisFor(day, sentAt, TEST_ZONE), entryMillisAt(day, null, sentAt, TEST_ZONE))
    }

    @Test
    fun todayLineNamesTheWeekdayThenTheDate() {
        assertEquals("Today is Monday, 2026-12-07.", todayLine(LocalDate.of(2026, 12, 7)))
        assertEquals("Today is Saturday, 2026-12-05.", todayLine(today))
    }

    @Test
    fun aBareWeekdayIsNotADateOnlyText() {
        for (text in listOf("tuesday", "tues", "sat")) assertNull(text, parseDateOnly(text, today))
    }
}
