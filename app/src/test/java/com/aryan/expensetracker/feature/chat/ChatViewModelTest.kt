package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import com.aryan.expensetracker.core.llm.AgentTools
import com.aryan.expensetracker.core.llm.GeminiAgent
import com.aryan.expensetracker.core.llm.LlmClient
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.pipeline.DatabaseWriter
import com.aryan.expensetracker.pipeline.FakePayeeRuleDao
import com.aryan.expensetracker.pipeline.FakeTransactionDao
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val FIND_ARGS = """{"from":"2026-10-01","to":"2026-10-31"}"""
private const val PROPOSE_ARGS = """{"ids":[1,2],"tag":"Food","description":"dinner with indra"}"""
private val NOW: Long = epochOf("2026-12-05") + (18 * 60 + 30) * 60_000L

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val transactionDao = FakeTransactionDao()
    private val payeeRuleDao = FakePayeeRuleDao()
    private val chatDao = FakeChatDao()
    private var hashCount = 0

    // the view model builds its flows on Main, so a test dispatcher stands in and runs them eagerly
    @Before
    fun useTestDispatcher() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun releaseDispatcher() {
        Dispatchers.resetMain()
    }

    private fun buildViewModel(client: LlmClient, hasApiKey: Boolean = true): ChatViewModel {
        val clock = ChatClock(TEST_ZONE) { NOW }
        val tools = AgentTools(transactionDao, payeeRuleDao, json, TEST_ZONE)
        val agent = GeminiAgent(client, json, TEST_ZONE) { LocalDate.of(2026, 12, 5) }
        val writer = NoteWriter(transactionDao, clock) { "manual-${++hashCount}" }
        val databaseWriter = DatabaseWriter { block -> block() }
        val logger = QuickLogger(chatDao, writer, databaseWriter, json, clock)
        val applier = ReplyApplier(chatDao, writer, databaseWriter, json, clock)
        val editor = ReplyEditor(ReplyParser(client), applier, chatDao, clock)
        val deps = ChatDeps(
            AskSession(agent, tools, chatDao, clock), NoteParser(client), logger, chatDao, transactionDao, editor,
        )
        return ChatViewModel(deps, { hasApiKey }, clock)
    }

    private fun seedTwoRows() {
        transactionDao.rows.add(testRow(1, 45000, "SWIGGY", "2026-10-17"))
        transactionDao.rows.add(testRow(2, 12000, "UBER", "2026-10-17"))
    }

    private fun linesOf(viewModel: ChatViewModel): List<ChatLine> =
        viewModel.thread.value.filter { it !is ChatLine.DaySeparator }

    private fun proposalOf(viewModel: ChatViewModel): ChatMessage.Proposal =
        linesOf(viewModel).filterIsInstance<ChatLine.Session>().map { it.message }
            .filterIsInstance<ChatMessage.Proposal>().last()

    private fun savedBotTexts(): List<String> =
        chatDao.messages.value.filter { it.role == AppConfig.CHAT_ROLE_BOT }.map { it.text }

    @Test
    fun `find call is dispatched locally and the rows are fed back`() = runTest {
        seedTwoRows()
        val client = ReplayingLlmClient(
            listOf(
                functionCallBody("findTransactions", FIND_ARGS),
                textBody("You spent 570 rupees over 2 transactions."),
            )
        )
        val viewModel = buildViewModel(client)

        viewModel.send("how much in october")

        val lines = linesOf(viewModel)
        assertTrue(lines[0] is ChatLine.UserNote)
        val toolRun = (lines[1] as ChatLine.Session).message as ChatMessage.ToolRun
        assertTrue(toolRun.label.startsWith("Looking through"))
        assertEquals("You spent 570 rupees over 2 transactions.", (lines[2] as ChatLine.Answer).text)

        // the second request must carry the tool result back, with the rows and nothing private
        val secondRequest = client.sentContents[1]
        assertTrue(secondRequest.contains("functionResponse"))
        assertTrue(secondRequest.contains("SWIGGY"))
        assertFalse(secondRequest.contains("4321"))
        assertFalse(secondRequest.contains("992211"))
        assertFalse(secondRequest.contains("19.1234"))
        assertFalse(secondRequest.contains("debited from"))
    }

    @Test
    fun `a proposal writes nothing until confirm`() = runTest {
        seedTwoRows()
        val viewModel = buildViewModel(
            ReplayingLlmClient(listOf(functionCallBody("proposeTags", PROPOSE_ARGS)))
        )

        viewModel.send("dinner with indra yesterday")

        val proposal = proposalOf(viewModel)
        assertEquals("Food", proposal.tag)
        assertEquals(2, proposal.rows.size)
        assertNull(transactionDao.rows[0].tag)
        assertNull(payeeRuleDao.findByPayee("SWIGGY"))
    }

    @Test
    fun `confirm writes the tags and the payee rules and saves a record`() = runTest {
        seedTwoRows()
        val viewModel = buildViewModel(
            ReplayingLlmClient(listOf(functionCallBody("proposeTags", PROPOSE_ARGS)))
        )
        viewModel.send("dinner with indra yesterday")

        viewModel.onConfirm(proposalOf(viewModel).id)

        assertEquals("Food", transactionDao.rows[0].tag)
        assertEquals("dinner with indra", transactionDao.rows[0].description)
        assertEquals("Food", transactionDao.rows[1].tag)
        assertEquals("Food", payeeRuleDao.findByPayee("SWIGGY")?.tag)
        assertEquals("Food", payeeRuleDao.findByPayee("UBER")?.tag)
        assertEquals("Tagged 2 as Food", savedBotTexts().last())
        assertTrue(linesOf(viewModel).none { it is ChatLine.Session })
    }

    @Test
    fun `cancel writes nothing and saves a record`() = runTest {
        seedTwoRows()
        val viewModel = buildViewModel(
            ReplayingLlmClient(listOf(functionCallBody("proposeTags", PROPOSE_ARGS)))
        )
        viewModel.send("dinner with indra yesterday")

        viewModel.cancel(proposalOf(viewModel).id)

        assertNull(transactionDao.rows[0].tag)
        assertNull(payeeRuleDao.findByPayee("SWIGGY"))
        assertEquals("Cancelled. Nothing was tagged.", savedBotTexts().last())
        assertTrue(linesOf(viewModel).none { it is ChatLine.Session })
    }

    @Test
    fun `an unticked row is left out of the write`() = runTest {
        seedTwoRows()
        val viewModel = buildViewModel(
            ReplayingLlmClient(listOf(functionCallBody("proposeTags", PROPOSE_ARGS)))
        )
        viewModel.send("dinner with indra yesterday")
        val proposalId = proposalOf(viewModel).id

        viewModel.toggleRow(proposalId, 2)
        viewModel.onConfirm(proposalId)

        assertEquals("Food", transactionDao.rows[0].tag)
        assertNull(transactionDao.rows[1].tag)
        assertNull(payeeRuleDao.findByPayee("UBER"))
        assertEquals("Tagged 1 as Food", savedBotTexts().last())
    }

    @Test
    fun `the step cap stops a model that only calls tools`() = runTest {
        seedTwoRows()
        val client = ReplayingLlmClient(listOf(functionCallBody("findTransactions", FIND_ARGS)))
        val viewModel = buildViewModel(client)

        viewModel.send("how much in october")

        assertEquals(AppConfig.MAX_AGENT_STEPS, client.sentContents.size)
        assertTrue(savedBotTexts().last().startsWith("Sorry"))
        assertTrue(linesOf(viewModel).last() is ChatLine.Answer)
    }

    @Test
    fun `a missing key sends nothing, so the empty state is all the user sees`() = runTest {
        val client = ReplayingLlmClient(listOf(textBody("never sent")))
        val viewModel = buildViewModel(client, hasApiKey = false)

        viewModel.send("how much in october")

        assertEquals(0, client.sentContents.size)
        assertTrue(viewModel.thread.value.isEmpty())
    }

    // the bug this pins: a proposal left its functionCall unanswered and the next request 400'd
    @Test
    fun `every functionCall in a request has a matching functionResponse`() = runTest {
        seedTwoRows()
        val client = ReplayingLlmClient(
            listOf(functionCallBody("proposeTags", PROPOSE_ARGS), textBody("Done."))
        )
        val viewModel = buildViewModel(client)
        viewModel.send("dinner with indra yesterday")

        viewModel.send("and how much in october")

        val request = client.sentContents[1]
        assertEquals(count(request, "functionCall"), count(request, "functionResponse"))
        assertTrue(request.contains("awaiting_confirmation"))
    }

    @Test
    fun `a confirmed proposal reports its outcome in the next request`() = runTest {
        seedTwoRows()
        val client = ReplayingLlmClient(
            listOf(functionCallBody("proposeTags", PROPOSE_ARGS), textBody("Done."))
        )
        val viewModel = buildViewModel(client)
        viewModel.send("dinner with indra yesterday")
        viewModel.onConfirm(proposalOf(viewModel).id)

        viewModel.send("and how much in october")

        val request = client.sentContents[1]
        assertTrue(request.contains("confirmed"))
        assertFalse(request.contains("awaiting_confirmation"))
    }

    // the bug this pins: replies never reached the transcript, so "what about travel?" had no subject
    @Test
    fun `a second question carries the first answer as a model turn`() = runTest {
        seedTwoRows()
        val client = ReplayingLlmClient(
            listOf(textBody("You spent 570 rupees on food."), textBody("And 120 on travel."))
        )
        val viewModel = buildViewModel(client)
        viewModel.send("how much on food last month")

        viewModel.send("what about travel")

        val request = client.sentContents[1]
        assertTrue(request.contains("You spent 570 rupees on food."))
        assertEquals(1, count(request, "\"role\":\"model\""))
    }

    private fun count(text: String, part: String): Int = text.split(part).size - 1

    @Test
    fun `being offline or rate limited shows one plain line`() = runTest {
        val offline = buildViewModel(FailingLlmClient("network error: UnknownHostException"))
        offline.send("how much in october")
        val offlineLine = (linesOf(offline).last() as ChatLine.Session).message as ChatMessage.Error
        assertTrue(offlineLine.text.startsWith("No connection"))

        val throttled = buildViewModel(FailingLlmClient(AppConfig.LLM_REASON_RATE_LIMITED))
        throttled.send("how much in october")
        val throttledLine = (linesOf(throttled).last() as ChatLine.Session).message as ChatMessage.Error
        assertTrue(throttledLine.text.contains("busy"))
    }

    @Test
    fun `the system prompt carries no row text`() = runTest {
        seedTwoRows()
        val client = ReplayingLlmClient(
            listOf(functionCallBody("findTransactions", FIND_ARGS), textBody("Nothing much."))
        )
        val viewModel = buildViewModel(client)

        viewModel.send("how much in october")

        for (prompt in client.sentPrompts) {
            assertFalse(prompt.contains("SWIGGY"))
            assertFalse(prompt.contains("450"))
        }
    }

    @Test
    fun `a date with no reply target is refused and nothing is saved`() = runTest {
        val client = ReplayingLlmClient(listOf(textBody("never sent")))
        val viewModel = buildViewModel(client)

        assertFalse(viewModel.send("1st dec"))

        assertEquals(REFUSAL_NEEDS_REPLY, viewModel.hint.value)
        assertTrue(chatDao.messages.value.isEmpty())
        assertEquals(0, client.sentContents.size)
    }

    @Test
    fun `a note over the length limit is refused`() = runTest {
        val viewModel = buildViewModel(ReplayingLlmClient(listOf(textBody("never sent"))))

        assertFalse(viewModel.send("1".repeat(AppConfig.MAX_NOTE_CHARS + 1)))

        assertEquals(REFUSAL_TOO_LONG, viewModel.hint.value)
        assertTrue(chatDao.messages.value.isEmpty())
    }

    @Test
    fun `narration with no number runs the tool loop and never the log call`() = runTest {
        val client = ReplayingLlmClient(listOf(textBody("Noted.")))

        val viewModel = buildViewModel(client)
        assertTrue(viewModel.send("went for dinner with indra"))

        assertEquals(1, client.sentContents.size)
        assertEquals(0, client.sentJsonTexts.size)
    }

    @Test
    fun `the question and the reply are saved and survive a new view model`() = runTest {
        val viewModel = buildViewModel(ReplayingLlmClient(listOf(textBody("You spent 570."))))

        viewModel.send("how much in october")

        val saved: List<ChatMessageEntity> = chatDao.messages.value
        assertEquals(AppConfig.CHAT_MODE_ASK, saved[0].mode)
        assertEquals(AppConfig.CHAT_ROLE_BOT, saved[1].role)
        assertEquals(saved[0].id, saved[1].replyToId)

        val reopened = buildViewModel(ReplayingLlmClient(listOf(textBody("unused"))))
        val lines = linesOf(reopened)
        assertEquals("how much in october", (lines[0] as ChatLine.UserNote).text)
        assertEquals("You spent 570.", (lines[1] as ChatLine.Answer).text)
    }

    // ---- replies to a note (task 17) ----

    private val twoCashNote = """{"date":"2026-12-03","items":[
        {"amount":"86","description":"To Powai","direction":"debit","method_hint":"cash"},
        {"amount":"80","description":"From Powai","direction":"debit","method_hint":"cash"}]}"""

    private fun ok(body: String): AppResult<String> = AppResult.Success(body)

    private fun reply(vararg edits: String, ask: String? = null): AppResult<String> {
        val question = if (ask == null) "" else """"ask_user":"$ask","""
        return ok("""{$question"edits":[${edits.joinToString(",")}]}""")
    }

    private fun clientOf(vararg answers: AppResult<String>) = ReplayingLlmClient(emptyList(), answers.toList())

    // logs the note (message 1), swipes it, and sends the reply (message 2)
    private suspend fun logThenReply(viewModel: ChatViewModel, note: String, text: String): Boolean {
        viewModel.send(note)
        viewModel.startReply(1)
        return viewModel.send(text)
    }

    private fun replyLineOf(viewModel: ChatViewModel): ChatLine.ReplyResult =
        linesOf(viewModel).filterIsInstance<ChatLine.ReplyResult>().last()

    private fun editMessage(): ChatMessageEntity = chatDao.messages.value.first { it.mode == AppConfig.CHAT_MODE_EDIT }

    @Test
    fun `a reply makes one model call with only the note, the reply and item lines`() = runTest {
        val client = clientOf(
            ok(twoCashNote),
            reply("""{"action":"MOVE","index":0,"date":"2026-12-02","time":"00:00"}"""),
        )
        val viewModel = buildViewModel(client)

        logThenReply(viewModel, "86 and 80 to and from powai", "this is tuesday actually")

        assertEquals(2, client.sentJsonTexts.size)
        val text = client.sentJsonTexts[1]
        assertTrue(text.contains("NOTE:\n86 and 80 to and from powai"))
        assertTrue(text.contains("REPLY:\nthis is tuesday actually"))
        assertTrue(text.contains("0 | 86 | debit | 2026-12-03 (Thu) | cash"))
        assertTrue(text.contains("1 | 80 | debit | 2026-12-03 (Thu) | cash"))
        assertFalse(text.contains("To Powai"))
        val moved = transactionDao.rows.first { it.amountPaise == 8_600L }
        assertEquals(epochOf("2026-12-02"), moved.occurredAt)
        assertEquals("2026-12-02", chatDao.items.value[0].itemDate)
        assertNull(chatDao.items.value[1].itemDate)
        assertTrue(replyLineOf(viewModel).canUndo)
        assertTrue(viewModel.replyTarget.value == null)
    }

    @Test
    fun `moving a matched item re-matches on the new day and frees the old sms`() = runTest {
        transactionDao.rows.add(testRow(1, 8_600, "POWAI CAFE", "2026-12-03"))
        transactionDao.rows.add(testRow(2, 8_600, "UBER", "2026-11-20"))
        val note = """{"date":"2026-12-03","items":[{"amount":"86","description":"Powai","category":"Food","direction":"debit"}]}"""
        val client = clientOf(ok(note), reply("""{"action":"MOVE","index":0,"date":"2026-11-20"}"""))
        val viewModel = buildViewModel(client)

        logThenReply(viewModel, "86 powai", "no it was nov 20th actually")

        val old = transactionDao.rows.first { it.id == 1L }
        assertNull(old.chatMessageId)
        assertNull(old.tag)
        assertNull(old.description)
        assertEquals(1L, transactionDao.rows.first { it.id == 2L }.chatMessageId)
        val item = chatDao.items.value.single()
        assertEquals(AppConfig.RESOLUTION_MATCHED, item.resolution)
        assertEquals(2L, item.transactionId)
    }

    @Test
    fun `a note over a day range links the one day with the sms and asks on a tie`() = runTest {
        transactionDao.rows.add(testRow(1, 8_600, "UBER", "2026-12-04"))
        transactionDao.rows.add(testRow(2, 10_600, "CAFE", "2026-12-02"))
        transactionDao.rows.add(testRow(3, 10_600, "CAFE", "2026-12-03"))
        transactionDao.rows.add(testRow(4, 14_000, "VADA", "2026-11-28"))
        transactionDao.rows.add(testRow(5, 50_000, "MALL", "2026-12-03"))
        val note = """{"date":"2026-12-02","date_to":"2026-12-05","items":[
            {"amount":"86","description":"Travel","direction":"debit"},
            {"amount":"106","description":"Food","direction":"debit"},
            {"amount":"140","description":"Vadapav","direction":"debit"},
            {"amount":"500","description":"Samaan","direction":"debit","approx":true}]}"""
        val viewModel = buildViewModel(clientOf(ok(note)))

        viewModel.send("86 travel / 106 food / 140 vadapav, hangout on 2nd-5th dec")

        val items = chatDao.items.value
        assertEquals(AppConfig.RESOLUTION_MATCHED, items[0].resolution)
        assertEquals(1L, items[0].transactionId)
        assertEquals("2026-12-04", items[0].itemDate)
        assertEquals(AppConfig.RESOLUTION_ASKING, items[1].resolution)
        assertEquals(candidateIdsJsonOf(listOf(2L, 3L)), items[1].candidateIdsJson)
        assertNull(items[1].itemDate)
        assertEquals(AppConfig.RESOLUTION_ASKING, items[2].resolution)
        assertNull(items[2].candidateIdsJson)
        assertNull(transactionDao.rows.first { it.id == 4L }.chatMessageId)
        assertEquals(AppConfig.RESOLUTION_ASKING, items[3].resolution)
        assertEquals(candidateIdsJsonOf(listOf(5L)), items[3].candidateIdsJson)
    }

    @Test
    fun `a reply naming days without saying which places each item by its sms and Undo frees them`() = runTest {
        transactionDao.rows.add(testRow(1, 8_600, "UBER", "2026-12-01"))
        transactionDao.rows.add(testRow(2, 8_000, "UBER", "2026-12-02"))
        val note = """{"date":"2026-12-05","items":[
            {"amount":"86","description":"To Powai","direction":"debit"},
            {"amount":"80","description":"From Powai","direction":"debit"}]}"""
        val days = """"dates":["2026-12-01","2026-12-02"]"""
        val client = clientOf(
            ok(note),
            reply("""{"action":"MOVE_ANY","index":0,$days}""", """{"action":"MOVE_ANY","index":1,$days}"""),
        )
        val viewModel = buildViewModel(client)
        logThenReply(viewModel, "86 and 80 to and from powai", "1st and 2nd dec")

        val items = chatDao.items.value
        assertTrue(items.all { it.resolution == AppConfig.RESOLUTION_MATCHED })
        assertEquals(1L, items[0].transactionId)
        assertEquals("2026-12-01", items[0].itemDate)
        assertEquals(2L, items[1].transactionId)
        assertEquals("2026-12-02", items[1].itemDate)
        assertTrue(replyLineOf(viewModel).canUndo)

        viewModel.onUndoReply(editMessage().id)

        assertTrue(chatDao.items.value.all { it.resolution == AppConfig.RESOLUTION_ASKING && it.itemDate == null })
        assertTrue(transactionDao.rows.all { it.chatMessageId == null })
    }

    @Test
    fun `removing a cash item deletes its row and Undo brings it back`() = runTest {
        val client = clientOf(ok(twoCashNote), reply("""{"action":"REMOVE","index":0}"""))
        val viewModel = buildViewModel(client)
        viewModel.send("86 and 80 to and from powai")
        val originalTime = transactionDao.rows[0].occurredAt
        viewModel.startReply(1)

        viewModel.send("remove the 86")

        assertEquals(1, transactionDao.rows.size)
        assertEquals(AppConfig.RESOLUTION_SKIPPED, chatDao.items.value[0].resolution)

        viewModel.onUndoReply(editMessage().id)

        assertEquals(2, transactionDao.rows.size)
        val back = transactionDao.rows.first { it.amountPaise == 8_600L }
        assertEquals(originalTime, back.occurredAt)
        val item = chatDao.items.value[0]
        assertEquals(AppConfig.RESOLUTION_CASH, item.resolution)
        assertEquals(back.id, item.transactionId)
        assertTrue(replyLineOf(viewModel).isUndone)
    }

    @Test
    fun `adding an item makes a cash row at the next position and Undo removes both`() = runTest {
        val add = """{"action":"ADD","item":{"amount":"40","description":"Chai","direction":"debit","method_hint":"cash"}}"""
        val viewModel = buildViewModel(clientOf(ok(twoCashNote), reply(add)))

        logThenReply(viewModel, "86 and 80 to and from powai", "also 40 for chai")

        assertEquals(3, chatDao.items.value.size)
        val added = chatDao.items.value.last()
        assertEquals(2, added.position)
        assertEquals(AppConfig.RESOLUTION_CASH, added.resolution)
        assertEquals(3, transactionDao.rows.size)

        viewModel.onUndoReply(editMessage().id)

        assertEquals(2, chatDao.items.value.size)
        assertEquals(2, transactionDao.rows.size)
    }

    @Test
    fun `changing the amount of a cash item updates its row and Undo puts it back`() = runTest {
        val change = """{"action":"SET_AMOUNT","index":0,"amount":"90"}"""
        val viewModel = buildViewModel(clientOf(ok(twoCashNote), reply(change)))

        logThenReply(viewModel, "86 and 80 to and from powai", "the 86 was 90")

        assertEquals(9_000L, transactionDao.rows[0].amountPaise)
        assertEquals(9_000L, chatDao.items.value[0].amountPaise)

        viewModel.onUndoReply(editMessage().id)

        assertEquals(8_600L, transactionDao.rows[0].amountPaise)
        assertEquals(8_600L, chatDao.items.value[0].amountPaise)
    }

    @Test
    fun `a question from the model changes nothing and shows with no Undo`() = runTest {
        val viewModel = buildViewModel(clientOf(ok(twoCashNote), reply(ask = "Which day do you mean?")))
        viewModel.send("86 and 80 to and from powai")
        val rowsBefore = transactionDao.rows.toList()
        val itemsBefore = chatDao.items.value
        viewModel.startReply(1)

        viewModel.send("this is tuesday and the other one was")

        assertEquals(rowsBefore, transactionDao.rows.toList())
        assertEquals(itemsBefore, chatDao.items.value)
        val line = replyLineOf(viewModel)
        assertTrue(line.isQuestion)
        assertFalse(line.canUndo)
        assertEquals("Which day do you mean?", line.text)
    }

    @Test
    fun `an answer with a bad index changes nothing and says so`() = runTest {
        val bad = reply("""{"action":"MOVE","index":9,"date":"2026-12-02"}""")
        val viewModel = buildViewModel(clientOf(ok(twoCashNote), bad))
        viewModel.send("86 and 80 to and from powai")
        val rowsBefore = transactionDao.rows.toList()
        viewModel.startReply(1)

        viewModel.send("this is tuesday actually")

        assertEquals(rowsBefore, transactionDao.rows.toList())
        assertEquals(REPLY_UNREADABLE_LINE, replyLineOf(viewModel).text)
    }

    @Test
    fun `a model failure keeps the reply, shows Retry, and Retry applies it`() = runTest {
        val move = reply("""{"action":"MOVE","index":0,"date":"2026-12-02"}""")
        val client = clientOf(ok(twoCashNote), AppResult.Failure(AppConfig.LLM_REASON_RATE_LIMITED), move)
        val viewModel = buildViewModel(client)
        viewModel.send("86 and 80 to and from powai")
        viewModel.startReply(1)
        var isCleared = false

        viewModel.onSend("this is tuesday actually") { isCleared = true }

        assertTrue(isCleared)
        assertNull(editMessage().parseJson)
        val failed = linesOf(viewModel).filterIsInstance<ChatLine.Card>().last().card.failure
        assertTrue(failed!!.startsWith(describeLlmFailure(AppConfig.LLM_REASON_RATE_LIMITED)))

        viewModel.onRetry(editMessage().id)

        val retried = transactionDao.rows.first { it.amountPaise == 8_600L }
        assertEquals(epochOf("2026-12-02") + 12 * 3_600_000L, retried.occurredAt)
        assertTrue(replyLineOf(viewModel).canUndo)
    }

    @Test
    fun `without a key a reply is refused but a date reply still moves the note`() = runTest {
        chatDao.insertMessage(
            ChatMessageEntity(
                role = AppConfig.CHAT_ROLE_USER, mode = AppConfig.CHAT_MODE_LOG, text = "86 powai", createdAt = NOW,
                parseJson = "{}", noteDate = "2026-12-03",
            )
        )
        chatDao.insertItems(
            listOf(
                ChatItemEntity(
                    messageId = 1, position = 0, resolution = AppConfig.RESOLUTION_ASKING, amountPaise = 8_600,
                    direction = AppConfig.DIRECTION_DEBIT, description = "Powai",
                )
            )
        )
        val client = clientOf(ok("{}"))
        val viewModel = buildViewModel(client, hasApiKey = false)
        viewModel.startReply(1)

        assertFalse(viewModel.send("80 was cash"))
        assertEquals(REFUSAL_EDIT_NEEDS_KEY, viewModel.hint.value)
        assertEquals(1, chatDao.messages.value.size)

        assertTrue(viewModel.send("1st dec"))
        assertEquals("2026-12-01", chatDao.messages.value[0].noteDate)
        assertEquals(0, client.sentJsonTexts.size)
    }

    @Test
    fun `undo twice changes nothing the second time`() = runTest {
        val change = """{"action":"SET_AMOUNT","index":0,"amount":"90"}"""
        val viewModel = buildViewModel(clientOf(ok(twoCashNote), reply(change)))
        logThenReply(viewModel, "86 and 80 to and from powai", "the 86 was 90")
        val editId = editMessage().id
        viewModel.onUndoReply(editId)
        transactionDao.rows[0] = transactionDao.rows[0].copy(amountPaise = 7_777)

        viewModel.onUndoReply(editId)

        assertEquals(7_777L, transactionDao.rows[0].amountPaise)
    }

    @Test
    fun `an older reply cannot be undone once a newer one exists`() = runTest {
        val first = reply("""{"action":"SET_AMOUNT","index":0,"amount":"90"}""")
        val second = reply("""{"action":"SET_AMOUNT","index":1,"amount":"70"}""")
        val viewModel = buildViewModel(clientOf(ok(twoCashNote), first, second))
        logThenReply(viewModel, "86 and 80 to and from powai", "the 86 was 90")
        viewModel.startReply(1)
        viewModel.send("and the 80 was 70")
        val olderId = chatDao.messages.value.first { it.mode == AppConfig.CHAT_MODE_EDIT }.id
        val lines = linesOf(viewModel).filterIsInstance<ChatLine.ReplyResult>()
        assertEquals(listOf(false, true), lines.map { it.canUndo })

        viewModel.onUndoReply(olderId)

        assertEquals(9_000L, transactionDao.rows[0].amountPaise)
        assertEquals(7_000L, transactionDao.rows[1].amountPaise)
    }

    @Test
    fun `a reply being read leaves the input free`() = runTest {
        var workingDuringRead: Boolean? = null
        lateinit var viewModel: ChatViewModel
        val inner = clientOf(ok(twoCashNote), reply("""{"action":"REMOVE","index":1}"""))
        val probe = object : LlmClient by inner {
            override suspend fun generateJson(systemInstruction: String, userText: String, responseSchema: String): AppResult<String> {
                if (userText.contains("REPLY:")) workingDuringRead = viewModel.isWorking.value
                return inner.generateJson(systemInstruction, userText, responseSchema)
            }
        }
        viewModel = buildViewModel(probe)

        logThenReply(viewModel, "86 and 80 to and from powai", "remove the 80")

        assertEquals(false, workingDuringRead)
        assertFalse(viewModel.isWorking.value)
    }

    @Test
    fun `untagged count covers this month and skips tagged rows`() = runTest {
        transactionDao.rows.add(testRow(1, 45000, "SWIGGY", "2026-12-03"))
        transactionDao.rows.add(testRow(2, 12000, "UBER", "2026-12-04", tag = "Travel"))
        transactionDao.rows.add(testRow(3, 9000, "ZOMATO", "2026-10-17"))
        val viewModel = buildViewModel(FailingLlmClient("unused"))

        assertEquals(1, viewModel.untaggedCount.value)
    }
}
