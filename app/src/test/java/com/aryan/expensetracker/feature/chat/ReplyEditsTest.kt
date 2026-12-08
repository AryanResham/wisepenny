package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.result.AppResult
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyEditsTest {

    private val noteDay = LocalDate.of(2026, 12, 3)
    private val today = LocalDate.of(2026, 12, 6)
    private val check = ReplyCheck(listOf(8_600L, 8_000L), noteDay, today)

    private fun plan(vararg edits: RawEdit, askUser: String? = null): ReplyPlan =
        planReply(ReplyAnswer(askUser, edits.toList()), check)

    private fun move(index: Int?, date: String?, time: String? = null) = RawEdit("MOVE", index, date, time)

    @Test
    fun `a question with no edits is trimmed and cut`() {
        val long = " " + "a".repeat(AppConfig.REPLY_QUESTION_MAX_CHARS + 50) + " "
        val result = plan(askUser = long) as ReplyPlan.Question
        assertEquals(AppConfig.REPLY_QUESTION_MAX_CHARS, result.text.length)
    }

    @Test
    fun `edits win over a question, so a worked-out reply is never asked back`() {
        val result = plan(move(0, "2026-12-01"), move(1, "2026-12-02"), askUser = "Did you mean the 1st and 2nd?")
        val expected = listOf(
            ItemEdit.Move(0, LocalDate.of(2026, 12, 1), null),
            ItemEdit.Move(1, LocalDate.of(2026, 12, 2), null),
        )
        assertEquals(expected, (result as ReplyPlan.Edits).edits)
    }

    private fun moveAny(index: Int, vararg dates: String) = RawEdit("MOVE_ANY", index, dates = dates.toList())

    @Test
    fun `a move-any keeps its days in order, drops future ones, and one day left is a plain move`() {
        val days = plan(moveAny(0, "2026-12-03", "2026-12-01", "2026-12-07")) as ReplyPlan.Edits
        assertEquals(ItemEdit.MoveAny(0, listOf(LocalDate.of(2026, 12, 3), LocalDate.of(2026, 12, 1))), days.edits[0])
        val single = plan(moveAny(0, "2026-12-02", "2026-12-02")) as ReplyPlan.Edits
        assertEquals(ItemEdit.Move(0, LocalDate.of(2026, 12, 2), null), single.edits[0])
        assertEquals(ReplyPlan.Unreadable, plan(moveAny(0, "2026-12-08")))
        assertEquals(ReplyPlan.Unreadable, plan(moveAny(0, "2026-12-01", "garbage")))
        assertEquals(ReplyPlan.Unreadable, plan(RawEdit("MOVE_ANY", 0)))
        val longRange = (AppConfig.DAY_RANGE_MAX_DAYS + 1 downTo 1).map { LocalDate.of(2026, 11, it).toString() }
        val tooLong = plan(moveAny(0, *longRange.toTypedArray())) as ReplyPlan.Edits
        assertEquals(ItemEdit.Move(0, LocalDate.of(2026, 11, AppConfig.DAY_RANGE_MAX_DAYS + 1), null), tooLong.edits[0])
    }

    @Test
    fun `a move-any for every item of an eleven-item note stays readable`() {
        val elevenItems = ReplyCheck(List(11) { 8_600L }, noteDay, today)
        val edits = List(11) { moveAny(it, "2026-12-01", "2026-12-02", "2026-12-03") }
        val result = planReply(ReplyAnswer(null, edits), elevenItems) as ReplyPlan.Edits
        assertEquals(11, result.edits.size)
    }

    @Test
    fun `no edits or too many edits is unreadable`() {
        assertEquals(ReplyPlan.Unreadable, plan())
        val many = Array(AppConfig.REPLY_MAX_EDITS + 1) { move(0, "2026-12-02") }
        assertEquals(ReplyPlan.Unreadable, plan(*many))
    }

    @Test
    fun `a move reads its day and its time`() {
        val withTime = plan(move(0, "2026-12-02", "00:00")) as ReplyPlan.Edits
        assertEquals(ItemEdit.Move(0, LocalDate.of(2026, 12, 2), LocalTime.MIDNIGHT), withTime.edits[0])
        val noTime = plan(move(0, "2026-12-02")) as ReplyPlan.Edits
        assertEquals(ItemEdit.Move(0, LocalDate.of(2026, 12, 2), null), noTime.edits[0])
    }

    @Test
    fun `one bad edit makes the whole answer unreadable`() {
        val fine = move(1, "2026-12-02")
        val bad = listOf(
            move(2, "2026-12-02"), move(-1, "2026-12-02"), move(null, "2026-12-02"),
            move(0, "garbage"), move(0, "2026-12-07"), move(0, "2026-12-02", "25:99"),
        )
        for (edit in bad) assertEquals(ReplyPlan.Unreadable, plan(fine, edit))
    }

    @Test
    fun `an amount must be positive money`() {
        val ok = plan(RawEdit("SET_AMOUNT", 0, amount = "90")) as ReplyPlan.Edits
        assertEquals(ItemEdit.SetAmount(0, 9_000), ok.edits[0])
        assertEquals(ReplyPlan.Unreadable, plan(RawEdit("SET_AMOUNT", 0, amount = "0")))
        assertEquals(ReplyPlan.Unreadable, plan(RawEdit("SET_AMOUNT", 0, amount = "abc")))
    }

    @Test
    fun `a share is part of the amount, or blank to clear`() {
        val set = plan(RawEdit("SET_SHARE", 0, share = "40")) as ReplyPlan.Edits
        assertEquals(ItemEdit.SetShare(0, 4_000), set.edits[0])
        val cleared = plan(RawEdit("SET_SHARE", 1, share = null), RawEdit("SET_SHARE", 0, share = "")) as ReplyPlan.Edits
        assertEquals(listOf(ItemEdit.SetShare(1, null), ItemEdit.SetShare(0, null)), cleared.edits)
        assertEquals(ReplyPlan.Unreadable, plan(RawEdit("SET_SHARE", 0, share = "86")))
        assertEquals(ReplyPlan.Unreadable, plan(RawEdit("SET_SHARE", 0, share = "100")))
    }

    @Test
    fun `a description is trimmed and cut, and a blank one does not read`() {
        val set = plan(RawEdit("SET_DESCRIPTION", 0, description = "  Sandwich, EatClub ")) as ReplyPlan.Edits
        assertEquals(ItemEdit.SetDescription(0, "Sandwich, EatClub"), set.edits[0])
        val long = plan(RawEdit("SET_DESCRIPTION", 0, description = "x".repeat(200))) as ReplyPlan.Edits
        assertEquals(AppConfig.NOTE_DESCRIPTION_MAX_CHARS, (long.edits[0] as ItemEdit.SetDescription).description.length)
        assertEquals(ReplyPlan.Unreadable, plan(RawEdit("SET_DESCRIPTION", 0, description = " ")))
        assertEquals(ReplyPlan.Unreadable, plan(RawEdit("SET_DESCRIPTION", 5, description = "Chai")))
    }

    @Test
    fun `an added item must read`() {
        val item = ParsedItem(amount = "40", description = "Chai", direction = "debit")
        val ok = plan(RawEdit("ADD", item = item)) as ReplyPlan.Edits
        val added = (ok.edits[0] as ItemEdit.Add).item
        assertEquals(4_000L, added.amountPaise)
        assertEquals(noteDay, added.day)
        assertEquals(ReplyPlan.Unreadable, plan(RawEdit("ADD", item = item.copy(amount = "x"))))
        assertEquals(ReplyPlan.Unreadable, plan(RawEdit("ADD")))
    }

    @Test
    fun `a removed item cannot also be changed or removed twice`() {
        assertEquals(ReplyPlan.Unreadable, plan(RawEdit("REMOVE", 1), move(1, "2026-12-02")))
        assertEquals(ReplyPlan.Unreadable, plan(RawEdit("REMOVE", 1), RawEdit("REMOVE", 1)))
        assertTrue(plan(RawEdit("REMOVE", 1), move(0, "2026-12-02")) is ReplyPlan.Edits)
    }

    @Test
    fun `an unknown action is unreadable`() {
        assertEquals(ReplyPlan.Unreadable, plan(RawEdit("MERGE", 0)))
    }

    @Test
    fun `the answer decodes with missing keys and an explicit null`() {
        val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
        val moved = decodeReplyAnswer("""{"edits":[{"action":"MOVE","index":0,"date":"2026-12-02"}]}""", json)
        assertEquals("MOVE", (moved as AppResult.Success).data.edits[0].action)
        val nulled = decodeReplyAnswer("""{"ask_user":null,"edits":[]}""", json)
        assertTrue(nulled is AppResult.Success)
        assertTrue(decodeReplyAnswer("{x", json) is AppResult.Failure)
    }
}
