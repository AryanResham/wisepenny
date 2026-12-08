package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val NINE_FOURTEEN_MILLIS = (9 * 60 + 14) * 60_000L

class NoteCardTextTest {

    private fun item(
        id: Long,
        resolution: String,
        position: Int = id.toInt(),
        amountPaise: Long = 16_000,
        direction: String = AppConfig.DIRECTION_DEBIT,
    ) = ChatItemEntity(
        id = id,
        messageId = 1,
        position = position,
        resolution = resolution,
        amountPaise = amountPaise,
        direction = direction,
        description = "Paan",
    )

    private fun message(noteDate: String = "2026-12-04", previous: String? = null) = ChatMessageEntity(
        id = 1,
        role = AppConfig.CHAT_ROLE_USER,
        mode = AppConfig.CHAT_MODE_LOG,
        text = "note",
        createdAt = epochOf("2026-12-05"),
        parseJson = "{}",
        noteDate = noteDate,
        previousNoteDate = previous,
    )

    private fun input(items: List<ChatItemEntity>, rows: List<TransactionEntity> = emptyList(), noteDate: String = "2026-12-04") =
        CardInput(message(noteDate), items, rows.associateBy { it.id }, TEST_ZONE)

    private fun cardOf(items: List<ChatItemEntity>, rows: List<TransactionEntity> = emptyList()) =
        noteCardOf(input(items, rows))

    @Test
    fun `titles follow what is matched, asking or undone`() {
        val matched = (1L..4L).map { item(it, AppConfig.RESOLUTION_MATCHED) }
        assertEquals("Matched 4 of 5", cardTitleOf(matched + item(5, AppConfig.RESOLUTION_ASKING)))
        assertEquals("No SMS match", cardTitleOf(listOf(item(1, AppConfig.RESOLUTION_ASKING))))
        val withCandidates = item(1, AppConfig.RESOLUTION_ASKING).copy(candidateIdsJson = "[7,8]")
        assertEquals("Which SMS?", cardTitleOf(listOf(withCandidates)))
        val mixed = listOf(
            item(1, AppConfig.RESOLUTION_MATCHED),
            item(2, AppConfig.RESOLUTION_CASH),
            item(3, AppConfig.RESOLUTION_SKIPPED),
        )
        assertEquals("Logged 2 entries", cardTitleOf(mixed))
        assertEquals("Logged 1 entry", cardTitleOf(listOf(item(1, AppConfig.RESOLUTION_CASH))))
        assertEquals("Removed from log", cardTitleOf(mixed.map { it.copy(isUndone = true) }))
    }

    @Test
    fun `date line shows a move, money in and an approximate amount`() {
        val credit = item(1, AppConfig.RESOLUTION_CASH, direction = AppConfig.DIRECTION_CREDIT)
        assertEquals("Tue, 1 Dec · moved from 2 Dec", cardDateLineOf(message("2026-12-01", "2026-12-02"), listOf(item(1, AppConfig.RESOLUTION_CASH))))
        assertEquals("Fri, 4 Dec · money in", cardDateLineOf(message(), listOf(credit)))
        val approx = item(1, AppConfig.RESOLUTION_CASH).copy(isApprox = true)
        assertEquals("Fri, 4 Dec · approx amount", cardDateLineOf(message(), listOf(approx)))
    }

    @Test
    fun `totals add the kept items and mark credits and approximate sums`() {
        val credit = item(1, AppConfig.RESOLUTION_CASH, amountPaise = 2_500_000, direction = AppConfig.DIRECTION_CREDIT)
        assertEquals("+₹25,000", cardTotalOf(listOf(credit)))
        val approx = item(1, AppConfig.RESOLUTION_CASH, amountPaise = 50_000).copy(isApprox = true)
        assertEquals("~₹500", cardTotalOf(listOf(approx)))
        val skipped = item(2, AppConfig.RESOLUTION_SKIPPED, amountPaise = 99_900)
        assertEquals("₹160", cardTotalOf(listOf(item(1, AppConfig.RESOLUTION_CASH), skipped)))
        assertEquals("₹0", cardTotalOf(emptyList()))
    }

    @Test
    fun `meta lines say how each item was settled`() {
        val upiRow = testRow(7, 16_000, "ARPIT", "2026-12-04").copy(
            method = AppConfig.METHOD_UPI,
            occurredAt = epochOf("2026-12-04") + NINE_FOURTEEN_MILLIS,
        )
        val matched = item(1, AppConfig.RESOLUTION_MATCHED).copy(transactionId = 7)
        assertEquals("Matched · UPI 9:14 AM", cardOf(listOf(matched), listOf(upiRow)).items[0].meta)
        assertEquals("Matched", cardOf(listOf(matched)).items[0].meta)
        val said = item(1, AppConfig.RESOLUTION_CASH).copy(methodHint = AppConfig.METHOD_HINT_CASH)
        assertEquals("Cash · you said cash", cardOf(listOf(said)).items[0].meta)
        assertEquals("Cash · added by you", cardOf(listOf(item(1, AppConfig.RESOLUTION_CASH))).items[0].meta)
        val shared = item(1, AppConfig.RESOLUTION_CASH).copy(yourSharePaise = 30_000)
        assertEquals("Cash · added by you · your share ₹300", cardOf(listOf(shared)).items[0].meta)
        val asking = cardOf(listOf(item(1, AppConfig.RESOLUTION_ASKING))).items[0]
        assertEquals("No SMS match", asking.meta)
        assertTrue(asking.isWarning)
    }

    @Test
    fun `an item opens its transaction only while it is live and loaded`() {
        val row = testRow(7, 16_000, "ARPIT", "2026-12-04")
        val matched = item(1, AppConfig.RESOLUTION_MATCHED).copy(transactionId = 7)
        assertEquals(7L, cardOf(listOf(matched), listOf(row)).items[0].openTransactionId)
        assertNull(cardOf(listOf(matched.copy(isUndone = true)), listOf(row)).items[0].openTransactionId)
        assertNull(cardOf(listOf(matched)).items[0].openTransactionId)
    }

    @Test
    fun `a debit with no sms asks to add it as cash`() {
        val ask = cardOf(listOf(item(1, AppConfig.RESOLUTION_ASKING))).ask!!
        assertEquals("No bank SMS found for Paan (₹160). Add it anyway?", ask.text)
        assertEquals(listOf("Add as bank", "Add as cash", "Skip"), ask.choices.map { it.label })
        assertEquals("Add as cash", ask.choices.single { it.isPrimary }.label)
    }

    @Test
    fun `a credit with no sms makes add as bank the primary choice`() {
        val credit = item(1, AppConfig.RESOLUTION_ASKING, amountPaise = 2_500_000, direction = AppConfig.DIRECTION_CREDIT)
        val ask = cardOf(listOf(credit)).ask!!
        assertTrue(ask.text.startsWith("No bank SMS for this ₹25,000."))
        assertEquals("Add as bank", ask.choices.single { it.isPrimary }.label)
    }

    @Test
    fun `an approximate item says which day it looked at`() {
        val approx = item(1, AppConfig.RESOLUTION_ASKING, amountPaise = 50_000).copy(isApprox = true, itemDate = "2026-12-03")
        val ask = cardOf(listOf(approx)).ask!!
        assertEquals("No bank SMS near ₹500 on 3 Dec. Add it anyway? You can fix the exact amount later.", ask.text)
    }

    @Test
    fun `an ambiguous item offers each loaded sms and then skip`() {
        val first = testRow(7, 16_000, "ARPIT KUMAR", "2026-12-04").copy(method = AppConfig.METHOD_UPI)
        val second = testRow(8, 16_000, "SHOP TWO", "2026-12-04").copy(method = AppConfig.METHOD_UPI)
        val ambiguous = item(1, AppConfig.RESOLUTION_ASKING).copy(candidateIdsJson = "[7,8]")
        val ask = cardOf(listOf(ambiguous), listOf(first, second)).ask!!
        assertEquals("2 bank SMS match Paan (₹160). Which one was it?", ask.text)
        assertEquals(listOf(7L, 8L, null), ask.choices.map { it.candidateId })
        assertEquals("Skip", ask.choices.last().label)
        assertTrue(ask.choices[0].label.startsWith("ARPIT KUMAR · ₹160 · "))
        assertFalse(ask.choices.any { it.isPrimary })
    }

    @Test
    fun `a near ask lists the sms pills then bank, cash and skip with no primary choice`() {
        val first = testRow(7, 16_200, "ARPIT KUMAR", "2026-12-04").copy(method = AppConfig.METHOD_UPI)
        val second = testRow(8, 16_400, "SHOP TWO", "2026-12-04").copy(method = AppConfig.METHOD_UPI)
        val near = item(1, AppConfig.RESOLUTION_ASKING).copy(candidateIdsJson = "[7,8]")
        val card = cardOf(listOf(near), listOf(first, second))
        val ask = card.ask!!
        assertEquals("No exact SMS for Paan (₹160). Close ones on 4 Dec. Which was it?", ask.text)
        assertEquals(listOf(7L, 8L, null, null, null), ask.choices.map { it.candidateId })
        assertEquals(listOf("Add as bank", "Add as cash", "Skip"), ask.choices.takeLast(3).map { it.label })
        assertFalse(ask.choices.any { it.isPrimary })
        assertEquals("2 close SMS", card.items[0].meta)
    }

    @Test
    fun `a matched approximate item shows no tilde`() {
        val matched = item(1, AppConfig.RESOLUTION_MATCHED, amountPaise = 51_200).copy(isApprox = true)
        assertEquals("₹512", cardOf(listOf(matched)).items[0].amountText)
        assertEquals("₹512", cardTotalOf(listOf(matched)))
        assertEquals("Fri, 4 Dec", cardDateLineOf(message(), listOf(matched)))
    }

    @Test
    fun `an undone card asks nothing and only the first asking item is asked`() {
        val undone = listOf(item(1, AppConfig.RESOLUTION_ASKING).copy(isUndone = true))
        assertNull(cardOf(undone).ask)
        val two = listOf(
            item(2, AppConfig.RESOLUTION_ASKING).copy(description = "Second"),
            item(1, AppConfig.RESOLUTION_ASKING, position = 0).copy(description = "First"),
        )
        assertEquals(1L, cardOf(two).ask!!.itemId)
    }

    @Test
    fun `a failed card keeps the note and offers a retry reason`() {
        val failed = failedCardOf(message(), null)
        assertEquals("Not read yet", failed.title)
        assertEquals("Gemini could not be reached when you sent this.", failed.failure)
        assertEquals("Your note is saved.", failed.dateLine)
        assertTrue(failed.items.isEmpty())
    }

    @Test
    fun `describeLlmFailure keeps its wording`() {
        assertEquals(
            "Gemini is busy right now. Try again in a minute.",
            describeLlmFailure(AppConfig.LLM_REASON_RATE_LIMITED),
        )
        assertEquals(NO_KEY_LINE, describeLlmFailure(AppConfig.LLM_REASON_NO_KEY))
    }
}
