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

    private fun itemOf(parsed: ParsedItem): NoteItem? = toNoteItem(parsed, today, today, false)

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
        val result = toNoteItems(note, today, "note")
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
            assertEquals(today, toNoteItems(ParsedNote(text, emptyList()), today, "note").noteDay)
        }
        assertEquals(LocalDate.of(2026, 12, 1), toNoteItems(ParsedNote("2026-12-01"), today, "note").noteDay)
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
    fun readsTheAmountsTheNoteCallsAGuess() {
        assertEquals(setOf(50_000L), approxAmountsIn("~500\n86"))
        assertEquals(setOf(150_000L), approxAmountsIn("around 1.5k"))
        assertTrue(approxAmountsIn("dinner 500").isEmpty())
    }

    @Test
    fun theNoteTextMarksAnItemApproxEvenWhenTheModelDidNot() {
        val note = ParsedNote(items = listOf(ParsedItem("500", "Dinner", approx = false)))
        assertTrue(toNoteItems(note, today, "around 500").items[0].isApprox)
        assertFalse(toNoteItems(note, today, "dinner 500").items[0].isApprox)
    }

    @Test
    fun decodesWithDefaultsForMissingKeys() {
        val note = Json.decodeFromString<ParsedNote>("""{"items":[{"amount":"86","description":"Auto"}]}""")
        assertEquals("86", note.items[0].amount)
        assertFalse(note.items[0].approx)
        assertEquals("debit", note.items[0].direction)
        assertNull(note.date)
    }

    private fun days(from: Int, to: Int): List<LocalDate> = (from..to).map { LocalDate.of(2026, 12, it) }

    @Test
    fun aRangeIsEveryDayFromStartToEnd() {
        assertEquals(days(2, 5), rangeDaysOf(LocalDate.of(2026, 12, 2), "2026-12-05", today))
    }

    @Test
    fun aRangeEndIsCutAtToday() {
        assertEquals(days(3, 5), rangeDaysOf(LocalDate.of(2026, 12, 3), "2026-12-09", today))
    }

    @Test
    fun aMissingBackwardsOrUnreadableEndIsNoRange() {
        val start = LocalDate.of(2026, 12, 3)
        assertTrue(rangeDaysOf(start, null, today).isEmpty())
        assertTrue(rangeDaysOf(start, "2026-12-01", today).isEmpty())
        assertTrue(rangeDaysOf(start, "2026-12-03", today).isEmpty())
        assertTrue(rangeDaysOf(start, "soon", today).isEmpty())
    }

    @Test
    fun aRangeLongerThanTheCapKeepsTheStartDayAlone() {
        val start = today.minusDays(AppConfig.DAY_RANGE_MAX_DAYS.toLong())
        assertTrue(rangeDaysOf(start, today.toString(), today).isEmpty())
        val item = itemOf(ParsedItem("86", "Travel", date = start.toString(), dateTo = today.toString()))!!
        assertEquals(start, item.day)
        assertTrue(item.candidateDays.isEmpty())
        val capped = today.minusDays(AppConfig.DAY_RANGE_MAX_DAYS.toLong() - 1)
        assertEquals(AppConfig.DAY_RANGE_MAX_DAYS, rangeDaysOf(capped, today.toString(), today).size)
    }

    @Test
    fun aNoteRangeCoversItemsWithNoDayOfTheirOwn() {
        val note = ParsedNote(
            date = "2026-12-02",
            dateTo = "2026-12-05",
            items = listOf(
                ParsedItem("86", "Travel"),
                ParsedItem("140", "Vadapav", date = "2026-12-01"),
                ParsedItem("160", "Xyz", date = "2026-12-03", dateTo = "2026-12-04"),
            ),
        )
        val result = toNoteItems(note, today, "86 travel, 140 vadapav, 160 xyz on 2nd-5th dec")
        assertEquals(LocalDate.of(2026, 12, 2), result.noteDay)
        assertEquals(days(2, 5), result.items[0].candidateDays)
        assertTrue(result.items[1].candidateDays.isEmpty())
        assertEquals(days(3, 4), result.items[2].candidateDays)
    }

    @Test
    fun aSingleDayNoteHasNoCandidateDays() {
        val result = toNoteItems(ParsedNote(date = "2026-12-02", items = listOf(ParsedItem("86", "Travel"))), today, "86")
        assertTrue(result.items[0].candidateDays.isEmpty())
    }

    @Test
    fun theRangeEndDecodes() {
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        val text = """{"date":"2026-12-02","date_to":"2026-12-05","items":[{"amount":"86","description":"A","direction":"debit","date_to":null}]}"""
        val note = json.decodeFromString<ParsedNote>(text)
        assertEquals("2026-12-05", note.dateTo)
        assertNull(note.items[0].dateTo)
    }
}
