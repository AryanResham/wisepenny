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
    fun replyThatIsNotADateEdits() {
        val route = routeMessage("that was cash", true, today)
        assertEquals(ChatMode.EDIT, route.mode)
        assertNull(route.refusal)
    }

    @Test
    fun editRowsRouteByTheReplyFlag() {
        assertEquals(ChatMode.EDIT, routeMessage("80 was cash", true, today).mode)
        assertEquals(ChatMode.EDIT, routeMessage("why 86?", true, today).mode)
        assertEquals(ChatMode.REDATE, routeMessage("1st dec", true, today).mode)
        assertEquals(ChatMode.LOG, routeMessage("80 was cash", false, today).mode)
    }

    @Test
    fun overlongNoteIsRefused() {
        val route = routeMessage("1".repeat(1001), false, today)
        assertNull(route.mode)
        assertEquals(REFUSAL_TOO_LONG, route.refusal)
    }

    @Test
    fun bareAcknowledgementIsRefused() {
        for (text in listOf("yes", " Yeah. ", "OK!", "nope", "Sure?", "no")) {
            val route = routeMessage(text, false, today)
            assertNull(text, route.mode)
            assertEquals(text, REFUSAL_BARE_ACK, route.refusal)
        }
    }

    @Test
    fun ackWordsOnlyRefuseWhenAloneAndNotAReply() {
        assertEquals(ChatMode.EDIT, routeMessage("yes", true, today).mode)
        assertEquals(ChatMode.ASK, modeOf("okay"))
        assertEquals(ChatMode.LOG, modeOf("yes 120 chai"))
    }
}
