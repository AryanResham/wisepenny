package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyParserTest {

    private val noteDay = LocalDate.of(2026, 12, 3)

    private fun item(
        amountPaise: Long = 8_600,
        resolution: String = AppConfig.RESOLUTION_CASH,
        itemDate: String? = null,
        description: String = "To Powai",
    ) = ChatItemEntity(
        messageId = 1, position = 0, resolution = resolution, amountPaise = amountPaise,
        direction = AppConfig.DIRECTION_DEBIT, description = description, itemDate = itemDate,
    )

    @Test
    fun `the user text has note, items and reply blocks in order, one line per item`() {
        val request = ReplyRequest("86 and 80 powai", "this is tuesday", listOf(item(), item(8_000)), noteDay, today())
        val text = buildReplyUserText(request)
        assertTrue(text.startsWith("NOTE:\n86 and 80 powai\n\nITEMS:\n"))
        assertTrue(text.indexOf("ITEMS:") < text.indexOf("REPLY:"))
        assertTrue(text.endsWith("REPLY:\nthis is tuesday"))
        assertEquals(2, text.lines().count { it.contains(" | ") })
    }

    @Test
    fun `an item line shows index, rupees, direction, day and status`() {
        assertEquals("0 | 86 | debit | 2026-12-03 (Thu) | cash", itemSummaryOf(0, item(), noteDay))
        assertTrue(itemSummaryOf(0, item(8_650), noteDay).contains("| 86.5 |"))
        assertTrue(itemSummaryOf(1, item(itemDate = "2026-12-01"), noteDay).contains("2026-12-01 (Tue)"))
        val words = mapOf(
            AppConfig.RESOLUTION_MATCHED to "matched to a bank sms",
            AppConfig.RESOLUTION_CASH to "cash",
            AppConfig.RESOLUTION_BANK to "bank, no sms",
            AppConfig.RESOLUTION_SKIPPED to "skipped",
            AppConfig.RESOLUTION_ASKING to "not matched yet",
        )
        for ((resolution, word) in words) {
            assertTrue(itemSummaryOf(0, item(resolution = resolution), noteDay).endsWith("| $word"))
        }
    }

    @Test
    fun `the request never carries a description or an sms payee`() {
        val matched = item(resolution = AppConfig.RESOLUTION_MATCHED, description = "Dinner · Arpit")
        val request = ReplyRequest("86 for a meal", "it was monday", listOf(matched), noteDay, today())
        val text = buildReplyUserText(request)
        assertFalse(text.contains("Dinner"))
        assertFalse(text.contains("ARPIT KUMAR"))
        assertFalse(buildReplyPrompt(today()).contains("ARPIT"))
    }

    @Test
    fun `the prompt carries today with its weekday and every tag`() {
        val prompt = buildReplyPrompt(LocalDate.of(2026, 12, 6))
        assertTrue(prompt.contains("Today is Sunday, 2026-12-06."))
        assertTrue(prompt.contains(WEEKDAY_RULE))
        for (tag in AppConfig.TAGS) assertTrue(tag, prompt.contains(tag))
    }

    @Test
    fun `the prompt assigns listed days in order, guesses before asking, and never asks to confirm`() {
        val prompt = buildReplyPrompt(today())
        assertTrue(prompt.contains("they go to the items in item order"))
        assertTrue(prompt.contains("\"1st and 2nd dec\" for two items is MOVE index 0 to the 1st and MOVE index 1 to the 2nd"))
        assertTrue(prompt.contains("do not ask: give each item it covers a MOVE_ANY"))
        assertTrue(prompt.contains("Otherwise apply your single most likely reading. The user can undo it."))
        assertTrue(prompt.contains("Use ask_user only when no reasonable reading exists"))
        assertTrue(prompt.contains("Never ask to confirm something you already worked out"))
        assertFalse(prompt.contains("If you cannot tell which item or which day is meant"))
    }

    private fun today(): LocalDate = LocalDate.of(2026, 12, 6)
}
