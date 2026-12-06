package com.aryan.expensetracker.feature.common

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.feature.chat.testRow
import org.junit.Assert.assertEquals
import org.junit.Test

class SpendingTest {

    private fun row(paise: Long, type: String, share: Long? = null): TransactionEntity =
        testRow(1, paise, "SHOP", "2026-12-05").copy(type = type, yourSharePaise = share)

    @Test
    fun spentIsTheShareWhenSplitElseTheFullAmount() {
        assertEquals(129_900L, spentPaiseOf(row(129_900, AppConfig.TYPE_SPENT)))
        assertEquals(50_000L, spentPaiseOf(row(100_000, AppConfig.TYPE_SPENT, share = 50_000)))
    }

    @Test
    fun receivedAndTransferAddNothingToSpent() {
        assertEquals(0L, spentPaiseOf(row(60_000, AppConfig.TYPE_RECEIVED)))
        assertEquals(0L, spentPaiseOf(row(60_000, AppConfig.TYPE_TRANSFER)))
    }

    @Test
    fun receivedIsAlwaysTheFullAmount() {
        assertEquals(60_000L, receivedPaiseOf(row(60_000, AppConfig.TYPE_RECEIVED)))
        assertEquals(60_000L, receivedPaiseOf(row(60_000, AppConfig.TYPE_RECEIVED, share = 10_000)))
        assertEquals(0L, receivedPaiseOf(row(60_000, AppConfig.TYPE_SPENT)))
    }

    @Test
    fun sumsHonourTypeAndShare() {
        val rows = listOf(
            row(1_000, AppConfig.TYPE_SPENT),
            row(2_000, AppConfig.TYPE_SPENT, share = 500),
            row(9_000, AppConfig.TYPE_RECEIVED),
            row(4_000, AppConfig.TYPE_TRANSFER),
        )
        assertEquals(1_500L, sumSpentPaise(rows))
        assertEquals(9_000L, sumReceivedPaise(rows))
    }
}
