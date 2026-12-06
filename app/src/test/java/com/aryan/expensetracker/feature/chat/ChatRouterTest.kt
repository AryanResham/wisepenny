package com.aryan.expensetracker.feature.chat

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChatRouterTest {

    private val today = LocalDate.of(2026, 12, 5)

    private fun modeOf(text: String): ChatMode? = routeMessage(text, false, today).mode

    @Test
    fun questionsAsk() {
        assertEquals(ChatMode.ASK, modeOf("how much on food last month"))
        assertEquals(ChatMode.ASK, modeOf("what did I spend on 5 dec"))
        assertEquals(ChatMode.ASK, modeOf("total for uber?"))
    }

    @Test
    fun narrationWithNoDigitAsks() {
        assertEquals(ChatMode.ASK, modeOf("dinner with indra yesterday"))
    }

    @Test
    fun notesWithAmountsLog() {
        assertEquals(ChatMode.LOG, modeOf("120 chai"))
        assertEquals(ChatMode.LOG, modeOf("86\n80\n\nTo and from powai"))
        assertEquals(ChatMode.LOG, modeOf("2md dec\n234 travel to bandra"))
        assertEquals(ChatMode.LOG, modeOf("25k received as stipend"))
    }

    @Test
    fun dateReplyRedates() {
        val first = routeMessage("1st dec", true, today)
        assertEquals(ChatMode.REDATE, first.mode)
        assertEquals(LocalDate.of(2026, 12, 1), first.redateDay)
        assertEquals(LocalDate.of(2026, 12, 2), routeMessage("2md dec", true, today).redateDay)
    }

    @Test
    fun dateWithoutReplyIsRefused() {
        val route = routeMessage("1st dec", false, today)
        assertNull(route.mode)
        assertEquals(REFUSAL_NEEDS_REPLY, route.refusal)
    }

    @Test
    fun replyThatIsNotADateIsRefused() {
        val route = routeMessage("that was cash", true, today)
        assertNull(route.mode)
        assertEquals(REFUSAL_REPLY_ONLY_DATES, route.refusal)
    }

    @Test
    fun overlongNoteIsRefused() {
        val route = routeMessage("1".repeat(1001), false, today)
        assertNull(route.mode)
        assertEquals(REFUSAL_TOO_LONG, route.refusal)
    }
}
