package com.aryan.expensetracker.feature.common

import com.aryan.expensetracker.feature.chat.TEST_ZONE
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class DisplayFormatTest {

    private val today = LocalDate.of(2026, 12, 5)

    @Test
    fun todayLeadsWithWeekdayDate() {
        assertEquals(DayHeaderText("Today", "Sat, 5 Dec"), dayHeaderText(today.toEpochDay(), today))
    }

    @Test
    fun yesterdayLeadsWithWeekdayDate() {
        val yesterday = LocalDate.of(2026, 12, 4).toEpochDay()
        assertEquals(DayHeaderText("Yesterday", "Fri, 4 Dec"), dayHeaderText(yesterday, today))
    }

    @Test
    fun earlierThisYearNamesTheWeekday() {
        val day = LocalDate.of(2026, 12, 3).toEpochDay()
        assertEquals(DayHeaderText("Thursday", "3 Dec"), dayHeaderText(day, today))
    }

    @Test
    fun otherYearAddsTheYear() {
        val day = LocalDate.of(2023, 12, 3).toEpochDay()
        assertEquals(DayHeaderText("Sunday", "3 Dec 2023"), dayHeaderText(day, today))
    }

    @Test
    fun formatsTimeOfDayWithUppercaseMeridiem() {
        val millis = LocalDateTime.of(2026, 12, 5, 14, 15).atZone(TEST_ZONE).toInstant().toEpochMilli()
        assertEquals("2:15 PM", formatTimeOfDay(millis, TEST_ZONE))
    }
}
