package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReplyRecordTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun item(amountPaise: Long) = ChatItemEntity(
        id = 1, messageId = 1, position = 0, resolution = AppConfig.RESOLUTION_CASH, amountPaise = amountPaise,
        direction = AppConfig.DIRECTION_DEBIT, description = "To Powai",
    )

    @Test
    fun `a description reads as one line under the reply`() {
        val line = replySummaryOf(listOf(ItemEdit.SetDescription(0, "Sandwich, EatClub")), listOf(item(52_200L)))
        assertEquals("₹522 is now Sandwich, EatClub.", line)
    }

    @Test
    fun `a snapshot gives back the same item`() {
        val full = ChatItemEntity(
            id = 7, messageId = 3, position = 2, resolution = AppConfig.RESOLUTION_MATCHED, transactionId = 9,
            amountPaise = 8_600, direction = AppConfig.DIRECTION_CREDIT, description = "Dinner", tag = "Food",
            methodHint = "cash", isApprox = true, yourSharePaise = 4_000, itemDate = "2026-12-02",
            candidateIdsJson = "[1,2]", previousTag = "Travel", previousDescription = "old", isUndone = true,
            itemJson = "{}",
        )
        assertEquals(full, itemOf(snapshotOf(full)))
        assertEquals(item(100), itemOf(snapshotOf(item(100))))
    }

    @Test
    fun `a record round trips and bad text reads as nothing`() {
        val record = ReplyRecord(
            line = "Removed ₹80.", changedItemIds = listOf(2), before = listOf(snapshotOf(item(8_000))),
            rowsBefore = listOf(RowBefore(5, 1_000, 8_000, null)), addedItemIds = listOf(9), isUndone = true,
        )
        assertEquals(record, decodeReplyRecord(json.encodeToString(record), json))
        assertNull(decodeReplyRecord(null, json))
        assertNull(decodeReplyRecord("{x", json))
    }

    @Test
    fun `a question record is marked as a question`() {
        assertEquals(true, questionRecord("Which day?").isQuestion)
    }

    @Test
    fun `summaries word each edit and join with one space`() {
        val items = listOf(item(8_600), item(8_000))
        val day = LocalDate.of(2026, 12, 2)
        val dayText = formatNoteDay(day)
        assertEquals("Moved ₹86 to $dayText.", replySummaryOf(listOf(ItemEdit.Move(0, day, null)), items))
        assertEquals(
            "Moved ₹86 to $dayText, 12:00 AM.",
            replySummaryOf(listOf(ItemEdit.Move(0, day, LocalTime.MIDNIGHT)), items),
        )
        assertEquals("Changed ₹80 to ₹90.", replySummaryOf(listOf(ItemEdit.SetAmount(1, 9_000)), items))
        assertEquals("Removed ₹80.", replySummaryOf(listOf(ItemEdit.Remove(1)), items))
        assertEquals("Your share of ₹86 is now ₹40.", replySummaryOf(listOf(ItemEdit.SetShare(0, 4_000)), items))
        assertEquals("Cleared your share of ₹86.", replySummaryOf(listOf(ItemEdit.SetShare(0, null)), items))
        val added = toNoteItem(ParsedItem(amount = "40", description = "Chai"), day, day)!!
        assertEquals("Added ₹40.", replySummaryOf(listOf(ItemEdit.Add(added)), items))
        assertEquals("Removed ₹86. Removed ₹80.", replySummaryOf(listOf(ItemEdit.Remove(0), ItemEdit.Remove(1)), items))
    }
}
