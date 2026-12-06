package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import java.time.LocalDate
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParsedNoteTest {

    private val today = LocalDate.of(2026, 12, 5)

    private fun itemOf(parsed: ParsedItem): NoteItem? = toNoteItem(parsed, today, today)

    @Test
    fun readsAmounts() {
        assertEquals(2_500_000L, parseNoteAmount("25k"))
        assertEquals(150_000L, parseNoteAmount("1.5k"))
        assertEquals(8_600L, parseNoteAmount("86"))
    }

    @Test
    fun rejectsUnreadableAmounts() {
        assertNull(parseNoteAmount("abc"))
        assertNull(parseNoteAmount(""))
        assertNull(parseNoteAmount("0"))
    }

    @Test
    fun dropsAnItemWithoutAnAmountAndKeepsOrder() {
        val note = ParsedNote(
            items = listOf(ParsedItem("86", "A"), ParsedItem("abc", "B"), ParsedItem("80", "C")),
        )
        val result = toNoteItems(note, today)
        assertEquals(1, result.droppedCount)
        assertEquals(listOf("A", "C"), result.items.map { it.description })
    }

    @Test
    fun knownTagsOnly() {
        assertEquals("Food", itemOf(ParsedItem("10", "x", category = "food"))?.tag)
        assertNull(itemOf(ParsedItem("10", "x", category = "Leisure"))?.tag)
    }

    @Test
    fun cashHintAndDirection() {
        assertTrue(itemOf(ParsedItem("10", "x", methodHint = "Cash"))!!.isCash)
        assertEquals(AppConfig.DIRECTION_CREDIT, itemOf(ParsedItem("10", "x", direction = "credit"))!!.direction)
        assertEquals(AppConfig.DIRECTION_DEBIT, itemOf(ParsedItem("10", "x"))!!.direction)
    }

    @Test
    fun shareIsOnlyAPartOfADebit() {
        assertEquals(30_000L, itemOf(ParsedItem("600", "x", yourShare = "300"))!!.yourSharePaise)
        assertNull(itemOf(ParsedItem("600", "x", yourShare = "600"))!!.yourSharePaise)
        assertNull(itemOf(ParsedItem("600", "x", yourShare = "900"))!!.yourSharePaise)
        assertNull(itemOf(ParsedItem("600", "x", yourShare = "300", direction = "credit"))!!.yourSharePaise)
    }

    @Test
    fun descriptionIsFilledAndCut() {
        assertEquals("No note", itemOf(ParsedItem("10", "  "))!!.description)
        assertEquals(60, itemOf(ParsedItem("10", "a".repeat(100)))!!.description.length)
    }

    @Test
    fun noteDateFallsBackToToday() {
        for (text in listOf(null, "garbage", "2027-01-01")) {
            assertEquals(today, toNoteItems(ParsedNote(text, emptyList()), today).noteDay)
        }
        assertEquals(LocalDate.of(2026, 12, 1), toNoteItems(ParsedNote("2026-12-01"), today).noteDay)
    }

    @Test
    fun itemDateOnlyCountsWhenItDiffersFromTheNote() {
        val same = itemOf(ParsedItem("10", "x", date = "2026-12-05"))!!
        assertNull(same.ownDate)
        val other = itemOf(ParsedItem("10", "x", date = "2026-12-02"))!!
        assertEquals(LocalDate.of(2026, 12, 2), other.day)
        assertEquals("2026-12-02", other.ownDate)
    }

    @Test
    fun decodesWithDefaultsForMissingKeys() {
        val note = Json.decodeFromString<ParsedNote>("""{"items":[{"amount":"86","description":"Auto"}]}""")
        assertEquals("86", note.items[0].amount)
        assertFalse(note.items[0].approx)
        assertEquals("debit", note.items[0].direction)
        assertNull(note.date)
    }
}
