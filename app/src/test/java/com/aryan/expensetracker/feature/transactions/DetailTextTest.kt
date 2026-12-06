package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.feature.chat.TEST_ZONE
import com.aryan.expensetracker.feature.chat.testRow
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DetailTextTest {

    private val moment: Long =
        LocalDateTime.of(2026, 12, 1, 9, 14, 37).atZone(TEST_ZONE).toInstant().toEpochMilli()

    private fun smsRow(): TransactionEntity = testRow(1, 129_900, "SWIGGY", "2026-12-01").copy(
        occurredAt = moment,
        method = AppConfig.METHOD_UPI,
        referenceNumber = "634211878921",
    )

    private fun lineValue(row: TransactionEntity, label: String): String? =
        detailLinesOf(row, TEST_ZONE).firstOrNull { it.label == label }?.value

    @Test
    fun `an sms spent row lists its details in order`() {
        val lines = detailLinesOf(smsRow(), TEST_ZONE)

        val expected = listOf(
            DetailLine("Type", "Spent"),
            DetailLine("Date", "1 Dec 2026"),
            DetailLine("Time", "9:14 AM"),
            DetailLine("Paid via", "UPI"),
            DetailLine("Source", "Bank SMS"),
            DetailLine("Ref no.", "6342 1187 8921"),
        )
        assertEquals(expected, lines)
    }

    @Test
    fun `a transfer shows its direction and no payment method`() {
        val transfer = smsRow().copy(type = AppConfig.TYPE_TRANSFER, transferDirection = AppConfig.TRANSFER_BANK_TO_CASH)

        assertEquals("Transfer · Bank → Cash", lineValue(transfer, "Type"))
        assertEquals("None", lineValue(transfer, "Paid via"))
    }

    @Test
    fun `a transfer without a stored direction reads as bank to cash`() {
        val transfer = smsRow().copy(type = AppConfig.TYPE_TRANSFER, transferDirection = null)

        assertEquals("Transfer · Bank → Cash", typeLabelOf(transfer))
    }

    @Test
    fun `a cash to bank transfer reads in that direction`() {
        val transfer = smsRow().copy(type = AppConfig.TYPE_TRANSFER, transferDirection = AppConfig.TRANSFER_CASH_TO_BANK)

        assertEquals("Transfer · Cash → Bank", typeLabelOf(transfer))
    }

    @Test
    fun `a missing method or reference leaves its line out`() {
        val bare = smsRow().copy(method = null, referenceNumber = null)
        val blank = smsRow().copy(referenceNumber = "  ")

        assertEquals(null, lineValue(bare, "Paid via"))
        assertEquals(null, lineValue(bare, "Ref no."))
        assertEquals(null, lineValue(blank, "Ref no."))
    }

    @Test
    fun `a share and an approximate amount each add a line`() {
        val row = smsRow().copy(yourSharePaise = 50_000, isApprox = true)

        assertEquals("₹500", lineValue(row, "Your share"))
        assertEquals("Approximate", lineValue(row, "Amount"))
    }

    @Test
    fun `source label names cash and manual rows`() {
        assertEquals("Cash", sourceLabelOf(smsRow().copy(entrySource = AppConfig.ENTRY_CASH)))
        assertEquals("Bank · added by you", sourceLabelOf(smsRow().copy(isManual = true)))
    }

    @Test
    fun `references group in fours and other text is untouched`() {
        assertEquals("1234 5", formatReference("12345"))
        assertEquals("AXIS12", formatReference("AXIS12"))
    }

    @Test
    fun `only cash and manual rows can be deleted`() {
        assertFalse(canDelete(smsRow()))
        assertTrue(canDelete(smsRow().copy(entrySource = AppConfig.ENTRY_CASH)))
        assertTrue(canDelete(smsRow().copy(isManual = true)))
    }
}
