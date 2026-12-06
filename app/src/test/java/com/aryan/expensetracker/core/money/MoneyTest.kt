package com.aryan.expensetracker.core.money

import com.aryan.expensetracker.core.config.AppConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {

    @Test
    fun parsesGroupedAmount() {
        assertEquals(123450L, parseAmountToPaise("1,234.50"))
    }

    @Test
    fun parsesWholeRupees() {
        assertEquals(45000L, parseAmountToPaise("450"))
    }

    @Test
    fun parsesSingleRupee() {
        assertEquals(100L, parseAmountToPaise("1.00"))
    }

    @Test
    fun rejectsGarbage() {
        assertNull(parseAmountToPaise("not a number"))
    }

    @Test
    fun formatsDebitWithMinus() {
        assertEquals("-₹450.00", formatPaise(45000L, AppConfig.DIRECTION_DEBIT))
    }

    @Test
    fun formatsCreditWithPlus() {
        assertEquals("+₹1234.50", formatPaise(123450L, AppConfig.DIRECTION_CREDIT))
    }

    @Test
    fun formatsRupeesWithIndianGrouping() {
        assertEquals("₹0", formatRupees(0L))
        assertEquals("₹1,299", formatRupees(129_900L))
        assertEquals("₹33,600", formatRupees(3_360_000L))
        assertEquals("₹1,00,000", formatRupees(10_000_000L))
        assertEquals("₹12,34,56,789", formatRupees(12_345_678_900L))
    }

    @Test
    fun showsPaiseOnlyWhenPresent() {
        assertEquals("₹139.50", formatRupees(13_950L))
        assertEquals("₹0.05", formatRupees(5L))
    }

    @Test
    fun signsRupeesByDirection() {
        assertEquals("−₹1,299", formatSignedRupees(129_900L, AppConfig.DIRECTION_DEBIT))
        assertEquals("+₹600", formatSignedRupees(60_000L, AppConfig.DIRECTION_CREDIT))
    }

    @Test
    fun signsRupeesByType() {
        assertEquals("−₹86", formatTypedRupees(8_600L, AppConfig.TYPE_SPENT))
        assertEquals("+₹600", formatTypedRupees(60_000L, AppConfig.TYPE_RECEIVED))
        assertEquals("₹500", formatTypedRupees(50_000L, AppConfig.TYPE_TRANSFER))
    }
}
