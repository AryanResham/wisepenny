package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import com.aryan.expensetracker.core.llm.AgentTools
import com.aryan.expensetracker.core.llm.GeminiAgent
import com.aryan.expensetracker.core.llm.LlmClient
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
        val logger = QuickLogger(chatDao, writer, DatabaseWriter { block -> block() }, json, clock)
        val deps = ChatDeps(AskSession(agent, tools, chatDao, clock), NoteParser(client), logger, chatDao, transactionDao)
        return ChatViewModel(deps, hasApiKey, clock)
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
}
