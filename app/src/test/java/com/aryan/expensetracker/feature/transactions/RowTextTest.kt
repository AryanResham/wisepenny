package com.aryan.expensetracker.feature.transactions

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.feature.chat.TEST_ZONE
import com.aryan.expensetracker.feature.chat.testRow
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RowTextTest {

    private val fixedTime = LocalDateTime.of(2026, 12, 5, 14, 15).atZone(TEST_ZONE).toInstant().toEpochMilli()

    private fun row(payee: String, description: String? = null, method: String? = AppConfig.METHOD_UPI) =
        testRow(1, 129_900, payee, "2026-12-05", description = description)
            .copy(method = method, occurredAt = fixedTime)

    @Test
    fun descriptionBeatsPayee() {
        assertEquals("Dinner", displayNameOf(row("AMAZON", description = "Dinner")))
    }

    @Test
    fun blankDescriptionFallsBackToPayee() {
        assertEquals("AMAZON", displayNameOf(row("AMAZON", description = "  ")))
    }

    @Test
    fun initialsFromWords() {
        assertEquals("RS", initialsOf("Rohan S."))
        assertEquals("AM", initialsOf("Amazon"))
        assertEquals("SE", initialsOf("Samaan: eggs, vanilla"))
        assertNull(initialsOf("1234"))
    }

    @Test
    fun opaquePayeesAreDetected() {
        assertTrue(isOpaquePayee("Q30103640@YBL"))
        assertTrue(isOpaquePayee("PAYTMQR2810050501011"))
        assertTrue(isOpaquePayee(AppConfig.STUB_PAYEE))
        assertTrue(isOpaquePayee("X"))
    }

    @Test
    fun namedPayeesAreNotOpaque() {
        assertFalse(isOpaquePayee("AMAZON PAY INDIA"))
        assertFalse(isOpaquePayee("IRCTC"))
        assertFalse(isOpaquePayee("Rohan S."))
    }

    @Test
    fun opaquePayeeWithoutDescriptionHasNoInitials() {
        assertNull(avatarInitialsOf(row("Q30103640@YBL")))
    }

    @Test
    fun descriptionGivesInitialsEvenForOpaquePayee() {
        assertEquals("DW", avatarInitialsOf(row("Q30103640@YBL", description = "Dinner with Arpit")))
    }

    @Test
    fun longPayeeUsesFirstTwoWords() {
        assertEquals("AJ", avatarInitialsOf(row("AARYAN JAIDEEP KANERIA AND SONS TRADING COMPANY")))
    }

    @Test
    fun methodLabelFollowsTemplate() {
        for (id in AppConfig.UPI_TEMPLATE_IDS) assertEquals("UPI", methodLabelOf(id))
        assertEquals("Card", methodLabelOf("card_spent"))
        assertEquals("Card", methodLabelOf("union_card_swipe"))
        assertEquals("Bank transfer", methodLabelOf("union_neft_credit"))
        assertNull(methodLabelOf(null))
        assertNull(methodLabelOf("upi-debit"))
    }

    @Test
    fun metaLineLeadsWithTimeThenMethodAndSource() {
        assertEquals("2:15 PM · UPI · SMS", metaLineOf(row("AMAZON", method = AppConfig.METHOD_UPI), TEST_ZONE))
        assertEquals("2:15 PM · Card · SMS", metaLineOf(row("AMAZON", method = AppConfig.METHOD_CARD), TEST_ZONE))
        assertEquals("2:15 PM · SMS", metaLineOf(row("AMAZON", method = null), TEST_ZONE))
    }

    @Test
    fun metaLineNamesCashAndManualEntries() {
        val cash = row("AMAZON", method = null).copy(entrySource = AppConfig.ENTRY_CASH)
        val manual = row("AMAZON", method = null).copy(isManual = true)
        assertEquals("2:15 PM · Cash", metaLineOf(cash, TEST_ZONE))
        assertEquals("2:15 PM · Bank · added by you", metaLineOf(manual, TEST_ZONE))
    }

    @Test
    fun pillShowsTransferThenTagThenNothing() {
        val tagged = row("AMAZON").copy(tag = "Food")
        assertEquals("Transfer", pillTagOf(tagged.copy(type = AppConfig.TYPE_TRANSFER)))
        assertEquals("Food", pillTagOf(tagged))
        assertNull(pillTagOf(row("AMAZON")))
    }
}
