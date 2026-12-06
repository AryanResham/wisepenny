package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.feature.chat.TEST_ZONE
import com.aryan.expensetracker.feature.chat.testRow
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditFormTest {

    private val moment: Long =
        LocalDateTime.of(2026, 12, 1, 9, 14, 37).atZone(TEST_ZONE).toInstant().toEpochMilli()

    private fun baseRow(): TransactionEntity =
        testRow(1, 129_950, "SWIGGY", "2026-12-01").copy(occurredAt = moment)

    private fun applied(form: EditForm, row: TransactionEntity = baseRow()): TransactionEntity {
        val result = applyForm(row, form, TEST_ZONE)
        assertTrue("expected success but got $result", result is AppResult.Success)
        return (result as AppResult.Success).data
    }

    private fun isFailure(form: EditForm): Boolean = applyForm(baseRow(), form, TEST_ZONE) is AppResult.Failure

    private fun untouched(): EditForm = formFromRow(baseRow(), TEST_ZONE)

    @Test
    fun `a row fills the form as plain editable text`() {
        val form = formFromRow(baseRow(), TEST_ZONE)

        assertEquals("1299.5", form.amountText)
        assertEquals("1 Dec 2026", form.dateText)
        assertEquals("9:14 AM", form.timeText)
        assertEquals(AppConfig.TRANSFER_BANK_TO_CASH, form.transferDirection)
        assertEquals("", form.shareText)
        assertEquals("86", formFromRow(baseRow().copy(amountPaise = 8_600), TEST_ZONE).amountText)
    }

    @Test
    fun `saving an untouched form changes nothing, seconds included`() {
        assertEquals(baseRow(), applied(untouched()))
    }

    @Test
    fun `the amount accepts grouping and refuses zero, blanks and words`() {
        assertEquals(129_950L, applied(untouched().copy(amountText = "1,299.50")).amountPaise)
        assertTrue(isFailure(untouched().copy(amountText = "0")))
        assertTrue(isFailure(untouched().copy(amountText = "")))
        assertTrue(isFailure(untouched().copy(amountText = "abc")))
    }

    @Test
    fun `a typed date and time resolve in the bank zone, any letter case`() {
        val result = applied(untouched().copy(dateText = "2 dec 2026", timeText = "9:14 am"))

        val expected = LocalDateTime.of(2026, 12, 2, 9, 14).atZone(TEST_ZONE).toInstant().toEpochMilli()
        assertEquals(expected, result.occurredAt)
    }

    @Test
    fun `an impossible or unreadable date is refused`() {
        assertTrue(isFailure(untouched().copy(dateText = "31 Feb 2026")))
        assertTrue(isFailure(untouched().copy(dateText = "tomorrow")))
    }

    @Test
    fun `a share must be positive and no more than the amount`() {
        assertEquals(50_000L, applied(untouched().copy(amountText = "1000", shareText = "500")).yourSharePaise)
        assertTrue(isFailure(untouched().copy(amountText = "1000", shareText = "2000")))
        assertNull(applied(untouched().copy(shareText = "")).yourSharePaise)
    }

    @Test
    fun `a transfer drops its tag and keeps a direction, other types drop the direction`() {
        val transfer = applied(
            untouched().copy(
                type = AppConfig.TYPE_TRANSFER,
                transferDirection = AppConfig.TRANSFER_CASH_TO_BANK,
                tag = "Food",
            )
        )
        val spent = applied(untouched().copy(type = AppConfig.TYPE_SPENT, transferDirection = AppConfig.TRANSFER_CASH_TO_BANK))

        assertNull(transfer.tag)
        assertEquals(AppConfig.TRANSFER_CASH_TO_BANK, transfer.transferDirection)
        assertNull(spent.transferDirection)
    }

    @Test
    fun `a blank description is stored as null`() {
        assertNull(applied(untouched().copy(description = "   ")).description)
    }

    @Test
    fun `the bank's own facts are never changed by a save`() {
        val before = baseRow()
        val after = applied(
            untouched().copy(type = AppConfig.TYPE_RECEIVED, amountText = "10", tag = "Food", description = "x")
        )

        assertEquals(before.direction, after.direction)
        assertEquals(before.rawMessage, after.rawMessage)
        assertEquals(before.messageHash, after.messageHash)
        assertEquals(before.entrySource, after.entrySource)
        assertEquals(before.referenceNumber, after.referenceNumber)
    }

    @Test
    fun `rule change follows the tag, and ignores blank payees and transfers`() {
        val untagged = baseRow()
        val tagged = untagged.copy(tag = "Food")

        assertEquals(RuleChange.LEARN, ruleChangeFor(untagged, tagged))
        assertEquals(RuleChange.FORGET, ruleChangeFor(tagged, untagged))
        assertEquals(RuleChange.NONE, ruleChangeFor(tagged, tagged))
        assertEquals(RuleChange.NONE, ruleChangeFor(untagged, tagged.copy(payeeNormalized = "")))
        assertEquals(RuleChange.NONE, ruleChangeFor(untagged, tagged.copy(type = AppConfig.TYPE_TRANSFER)))
    }
}
