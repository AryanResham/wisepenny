package com.aryan.expensetracker.pipeline.capture

import com.aryan.expensetracker.core.config.AppConfig
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InboxTimeFixTest {

    private val zone = ZoneId.of(AppConfig.BANK_TIME_ZONE)

    private fun at(day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun midnightIsStartOfDay() {
        assertTrue(isStartOfDay(at(5, 0, 0), zone))
        assertFalse(isStartOfDay(at(5, 0, 1), zone))
    }

    @Test
    fun sameDayInboxTimeReplacesMidnight() {
        assertEquals(at(5, 19, 5), fixedOccurredAt(at(5, 0, 0), at(5, 19, 5), zone))
    }

    @Test
    fun otherDayInboxTimeLeavesRowAlone() {
        assertNull(fixedOccurredAt(at(5, 0, 0), at(6, 0, 30), zone))
    }

    @Test
    fun rowWithARealTimeLeavesRowAlone() {
        assertNull(fixedOccurredAt(at(5, 14, 15), at(5, 14, 16), zone))
    }
}
