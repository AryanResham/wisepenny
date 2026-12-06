package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteRowsTest {

    private val note = NoteRef(7L, LocalDate.of(2026, 12, 2), epochOf("2026-12-02") + 1_000L)

    private fun item(direction: String = AppConfig.DIRECTION_DEBIT, tag: String? = "Food"): ChatItemEntity =
        ChatItemEntity(
            messageId = 7L,
            position = 0,
            resolution = AppConfig.RESOLUTION_ASKING,
            amountPaise = 12_000L,
            direction = direction,
            description = "Chai",
            tag = tag,
            yourSharePaise = 6_000L,
        )

    private fun context(): NoteRowContext = NoteRowContext(note, TEST_ZONE, 5_000L, "manual-abc")

    @Test
    fun cashRowShape() {
        val row = newNoteRow(item(), AppConfig.RESOLUTION_CASH, context())
        assertEquals(AppConfig.ENTRY_CASH, row.entrySource)
        assertEquals(AppConfig.METHOD_CASH, row.method)
        assertFalse(row.isManual)
        assertEquals("", row.rawMessage)
        assertEquals("manual-abc", row.messageHash)
        assertEquals("", row.payeeNormalized)
        assertEquals(AppConfig.TYPE_SPENT, row.type)
        assertEquals(7L, row.chatMessageId)
        assertNull(row.latitude)
        assertNull(row.longitude)
    }

    @Test
    fun bankCreditRowShape() {
        val row = newNoteRow(item(AppConfig.DIRECTION_CREDIT), AppConfig.RESOLUTION_BANK, context())
        assertEquals(AppConfig.ENTRY_SMS, row.entrySource)
        assertTrue(row.isManual)
        assertNull(row.method)
        assertEquals(AppConfig.TYPE_RECEIVED, row.type)
    }

    @Test
    fun matchKeepsTheRowsOwnFacts() {
        val original = testRow(1, 12_000L, "SHOP", "2026-12-02", tag = "Travel", description = "old")
        val untagged = applyMatch(original, item(tag = null))
        assertEquals("Travel", untagged.tag)
        val matched = applyMatch(original, item())
        assertEquals(6_000L, matched.yourSharePaise)
        assertEquals(7L, matched.chatMessageId)
        assertEquals(original.amountPaise, matched.amountPaise)
        assertEquals(original.direction, matched.direction)
        assertEquals(original.rawMessage, matched.rawMessage)
        assertEquals(original.messageHash, matched.messageHash)
        assertEquals(original.referenceNumber, matched.referenceNumber)
    }

    @Test
    fun aNearMatchTakesTheSmsAmountAndCapsTheShare() {
        val smaller = testRow(1, 5_000L, "SHOP", "2026-12-02")
        assertEquals(5_000L, applyMatch(smaller, item()).yourSharePaise)
        val recorded = matchedItem(item(), smaller)
        assertEquals(5_000L, recorded.amountPaise)
        assertEquals(5_000L, recorded.yourSharePaise)
        val larger = matchedItem(item(), testRow(2, 12_500L, "SHOP", "2026-12-02"))
        assertEquals(12_500L, larger.amountPaise)
        assertEquals(6_000L, larger.yourSharePaise)
    }

    @Test
    fun undoGivesBackTheOriginalRow() {
        val original = testRow(1, 12_000L, "SHOP", "2026-12-02", tag = "Travel", description = "old")
        val chatItem = item()
        val matched = applyMatch(original, chatItem)
        val recorded = matchedItem(chatItem, original)
        assertEquals(original, undoMatch(matched, recorded))
    }

    @Test
    fun undoKeepsALaterTagEdit() {
        val original = testRow(1, 12_000L, "SHOP", "2026-12-02", tag = "Travel", description = "old")
        val chatItem = item()
        val edited = applyMatch(original, chatItem).copy(tag = "Health")
        val undone = undoMatch(edited, matchedItem(chatItem, original))
        assertEquals("Health", undone.tag)
        assertNull(undone.chatMessageId)
    }

    @Test
    fun candidateIdsRoundTrip() {
        assertEquals(listOf(12L, 15L), readCandidateIds(candidateIdsJsonOf(listOf(12, 15))))
        assertEquals(emptyList<Long>(), readCandidateIds(null))
        assertEquals(emptyList<Long>(), readCandidateIds("[x]"))
    }
}
