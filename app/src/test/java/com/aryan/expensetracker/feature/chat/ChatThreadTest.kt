package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private val NOW: Long = epochOf("2026-12-05") + 18 * 3_600_000L

class ChatThreadTest {

    private val clock = ChatClock(TEST_ZONE) { NOW }

    private fun user(id: Long, mode: String, text: String, day: String = "2026-12-05", parsed: Boolean = true) =
        ChatMessageEntity(
            id = id,
            role = AppConfig.CHAT_ROLE_USER,
            mode = mode,
            text = text,
            createdAt = epochOf(day) + 3_600_000L,
            parseJson = if (parsed) "{}" else null,
            noteDate = day,
        )

    private fun bot(id: Long, replyTo: Long, text: String = "reply") = ChatMessageEntity(
        id = id,
        role = AppConfig.CHAT_ROLE_BOT,
        text = text,
        createdAt = epochOf("2026-12-05") + 7_200_000L,
        replyToId = replyTo,
    )

    private fun item(messageId: Long, isUndone: Boolean = false, candidates: String? = null) = ChatItemEntity(
        id = messageId * 10,
        messageId = messageId,
        position = 0,
        resolution = AppConfig.RESOLUTION_ASKING,
        amountPaise = 12_000,
        direction = AppConfig.DIRECTION_DEBIT,
        description = "Chai",
        isUndone = isUndone,
        candidateIdsJson = candidates,
    )

    private fun thread(
        messages: List<ChatMessageEntity>,
        items: List<ChatItemEntity> = emptyList(),
        sessionLines: Map<Long, List<ChatMessage>> = emptyMap(),
        session: NoteSession = NoteSession(),
    ) = buildThread(ThreadInput(messages, items, emptyMap(), sessionLines, session, clock))

    @Test
    fun `messages on two days get two separators and today reads Today`() {
        val lines = thread(listOf(user(1, AppConfig.CHAT_MODE_ASK, "how much?", "2026-12-04"), user(2, AppConfig.CHAT_MODE_ASK, "and?")))
        val labels = lines.filterIsInstance<ChatLine.DaySeparator>().map { it.label }
        assertEquals(listOf("Yesterday", "Today"), labels)
    }

    @Test
    fun `a log note gets a card, a reading line while it works, or a failed card`() {
        val note = user(1, AppConfig.CHAT_MODE_LOG, "120 chai")
        val card = thread(listOf(note), listOf(item(1)))
        assertTrue(card[1] is ChatLine.UserNote)
        assertTrue(card[2] is ChatLine.Card)

        val reading = thread(listOf(note), listOf(item(1)), session = NoteSession(workingMessageId = 1))
        assertTrue(reading[2] is ChatLine.Reading)

        val unread = user(1, AppConfig.CHAT_MODE_LOG, "120 chai", parsed = false)
        val withReason = thread(listOf(unread), session = NoteSession(failures = mapOf(1L to "Gemini is busy.")))
        assertEquals("Gemini is busy.", (withReason[2] as ChatLine.Card).card.failure)
        val generic = thread(listOf(unread))
        assertEquals("Gemini could not be reached when you sent this.", (generic[2] as ChatLine.Card).card.failure)
    }

    @Test
    fun `a log note that parsed to nothing gets the hint bubble`() {
        val lines = thread(listOf(user(1, AppConfig.CHAT_MODE_LOG, "chai")))
        val hint = lines[2] as ChatLine.BotNote
        assertTrue(hint.text.startsWith("Could not find an amount there."))
    }

    @Test
    fun `a reply to a date move is a check-mark note and a reply to a question is plain text`() {
        val redate = user(2, AppConfig.CHAT_MODE_REDATE, "1st dec").copy(replyToId = 1)
        val messages = listOf(
            user(1, AppConfig.CHAT_MODE_LOG, "120 chai"),
            redate,
            bot(3, replyTo = 2),
            user(4, AppConfig.CHAT_MODE_ASK, "how much?"),
            bot(5, replyTo = 4),
        )
        val lines = thread(messages, listOf(item(1)))
        assertTrue(lines.filterIsInstance<ChatLine.BotNote>().any { it.key == "m-3" })
        assertTrue(lines.filterIsInstance<ChatLine.Answer>().any { it.key == "m-5" })
    }

    @Test
    fun `a date move quotes the first two lines of its note`() {
        val note = user(1, AppConfig.CHAT_MODE_LOG, "86\n80\n\nTo and from powai")
        val redate = user(2, AppConfig.CHAT_MODE_REDATE, "1st dec").copy(replyToId = 1)
        val lines = thread(listOf(note, redate), listOf(item(1)))
        val quoted = lines.filterIsInstance<ChatLine.UserNote>().single { it.messageId == 2L }
        assertEquals("86\n80…", quoted.quote)
        assertEquals("a b", quoteOf("a b"))
    }

    @Test
    fun `session lines follow their question and come before its saved answer`() {
        val question = user(1, AppConfig.CHAT_MODE_ASK, "how much in october")
        val answer = bot(2, replyTo = 1, text = "570")
        val tool = ChatMessage.ToolRun(1, "Looking through October 2026...")
        val lines = thread(listOf(question, answer), sessionLines = mapOf(1L to listOf(tool)))
        assertTrue(lines[1] is ChatLine.UserNote)
        assertEquals("s-1", lines[2].key)
        assertTrue(lines[3] is ChatLine.Answer)
    }

    @Test
    fun `only a read and untouched log note can be replied to`() {
        val note = user(1, AppConfig.CHAT_MODE_LOG, "120 chai")
        val ask = user(2, AppConfig.CHAT_MODE_ASK, "how much?")
        val canReply = { items: List<ChatItemEntity> ->
            thread(listOf(note, ask), items).filterIsInstance<ChatLine.UserNote>().associate { it.messageId to it.canReply }
        }
        assertEquals(mapOf(1L to true, 2L to false), canReply(listOf(item(1))))
        assertFalse(canReply(listOf(item(1, isUndone = true)))[1L]!!)
    }

    @Test
    fun `linked ids include matched rows and every candidate`() {
        val matched = item(1).copy(transactionId = 5)
        val asking = item(2, candidates = "[12,15]")
        assertEquals(listOf(5L, 12L, 15L), linkedTransactionIds(listOf(matched, asking)))
        assertNull(thread(emptyList()).firstOrNull())
    }
}
