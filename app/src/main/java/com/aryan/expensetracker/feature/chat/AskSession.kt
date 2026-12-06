package com.aryan.expensetracker.feature.chat

import android.util.Log
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import com.aryan.expensetracker.core.llm.AgentStep
import com.aryan.expensetracker.core.llm.AgentTools
import com.aryan.expensetracker.core.llm.AgentTurn
import com.aryan.expensetracker.core.llm.GeminiAgent
import com.aryan.expensetracker.core.llm.TOOL_FIND_TRANSACTIONS
import com.aryan.expensetracker.core.llm.TOOL_PROPOSE_TAGS
import com.aryan.expensetracker.core.llm.readText
import com.aryan.expensetracker.core.money.formatTypedRupees
import com.aryan.expensetracker.core.result.AppResult
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.JsonObject

private const val TAG = "AskSession"
private const val GAVE_UP_LINE = "Sorry, I could not work that one out. Try asking it more simply."
private const val ROWS_GONE_LINE = "I could not find those transactions any more."
private const val NOTHING_TAGGED_LINE = "Nothing tagged."
private const val CANCELLED_LINE = "Cancelled. Nothing was tagged."
private const val SAVE_FAILED_LINE = "Could not save that. Nothing was changed."

// what the proposeTags call reports back; v1beta rejects a request whose call has no response
private const val STATUS_AWAITING = """{"status":"awaiting_confirmation"}"""
private const val STATUS_CANCELLED = """{"status":"cancelled"}"""
private const val STATUS_ROWS_GONE = """{"status":"rows_not_found"}"""

// one conversation's tool loop: the model-facing transcript and the open proposal cards live here
class AskSession(
    private val agent: GeminiAgent,
    private val tools: AgentTools,
    private val chatDao: ChatDao,
    private val clock: ChatClock = ChatClock.SYSTEM,
) {
    private val linesState = MutableStateFlow<Map<Long, List<ChatMessage>>>(emptyMap())
    val sessionLines: StateFlow<Map<Long, List<ChatMessage>>> = linesState.asStateFlow()

    // the model-facing transcript, separate from the visible one: it also carries the tool steps
    private val turns = mutableListOf<AgentTurn>()

    // the waiting functionResponse behind each card, so the user's answer can be written into it
    private val proposalResponses = mutableMapOf<Long, AgentTurn>()
    private val proposalQuestions = mutableMapOf<Long, Long>()
    private var nextLineId = 1L

    // the question is already saved by the caller; the loop runs exactly as task 08 built it
    suspend fun ask(questionId: Long, question: String) {
        trimTurns()
        turns.add(agent.userTurn(question))
        runLoop(questionId)
    }

    // the loop: model turn, local tool, model turn again, capped so a looping model always stops
    private suspend fun runLoop(questionId: Long) {
        var step = 0
        while (step < AppConfig.MAX_AGENT_STEPS) {
            step++
            val next = agent.nextStep(turns)
            if (next is AppResult.Failure) {
                Log.e(TAG, "chat turn failed: ${next.reason}")
                append(questionId, ChatMessage.Error(nextLineId(), describeLlmFailure(next.reason)))
                return
            }
            when (val action = (next as AppResult.Success).data) {
                is AgentStep.Reply -> {
                    turns.add(agent.modelReplyTurn(action.text))
                    saveReply(questionId, action.text)
                    return
                }
                is AgentStep.Find -> runFind(questionId, action.arguments)
                is AgentStep.Propose -> {
                    showProposal(questionId, action)
                    return
                }
            }
        }
        saveReply(questionId, GAVE_UP_LINE)
    }

    // the search runs here on the device; only the rows it returns go back to the model
    private suspend fun runFind(questionId: Long, arguments: JsonObject) {
        append(questionId, ChatMessage.ToolRun(nextLineId(), describeFind(arguments)))
        turns.add(agent.modelCallTurn(TOOL_FIND_TRANSACTIONS, arguments))
        val result = try {
            tools.findTransactions(arguments)
        } catch (error: Exception) {
            Log.e(TAG, "find tool failed: ${error.javaClass.simpleName}")
            """{"error":"the search could not run"}"""
        }
        turns.add(agent.toolResultTurn(TOOL_FIND_TRANSACTIONS, result))
    }

    // proposeTags writes nothing: it becomes a card, and only the confirm tap reaches the database
    private suspend fun showProposal(questionId: Long, action: AgentStep.Propose) {
        turns.add(agent.modelCallTurn(TOOL_PROPOSE_TAGS, action.arguments))
        val rows = try {
            tools.rowsFor(action.ids)
        } catch (error: Exception) {
            Log.e(TAG, "proposal lookup failed: ${error.javaClass.simpleName}")
            emptyList()
        }
        if (rows.isEmpty()) {
            answerProposalCall(STATUS_ROWS_GONE)
            saveReply(questionId, ROWS_GONE_LINE)
            return
        }
        val cardRows = rows.map { ProposalRow(it.id, it.payeeRaw, formatTypedRupees(it.amountPaise, it.type)) }
        val proposalId = nextLineId()
        proposalResponses[proposalId] = answerProposalCall(STATUS_AWAITING)
        proposalQuestions[proposalId] = questionId
        val ticked = cardRows.map { it.transactionId }.toSet()
        append(questionId, ChatMessage.Proposal(proposalId, action.tag, action.description, cardRows, ticked))
    }

    // the call is answered the moment the card appears; waiting for the tap would send a bare call
    private fun answerProposalCall(statusJson: String): AgentTurn {
        val turn = agent.toolResultTurn(TOOL_PROPOSE_TAGS, statusJson)
        turns.add(turn)
        return turn
    }

    // the answer replaces the waiting response in place, found by identity so a trim cannot misfire
    private fun settleProposalCall(proposalId: Long, statusJson: String) {
        val waiting = proposalResponses.remove(proposalId) ?: return
        val index = turns.indexOfFirst { it === waiting }
        if (index < 0) return
        turns[index] = agent.toolResultTurn(TOOL_PROPOSE_TAGS, statusJson)
    }

    fun toggleRow(proposalId: Long, transactionId: Long) {
        val proposal = findProposal(proposalId) ?: return
        val ticked = proposal.ticked.toMutableSet()
        if (!ticked.remove(transactionId)) ticked.add(transactionId)
        changeLines { lines -> lines.map { if (it.id == proposalId) proposal.copy(ticked = ticked) else it } }
    }

    // the one write in chat; the card then leaves and a saved line keeps the record
    suspend fun confirm(proposalId: Long) {
        val proposal = findProposal(proposalId) ?: return
        val questionId = proposalQuestions[proposalId] ?: return
        val ids = proposal.rows.map { it.transactionId }.filter { proposal.ticked.contains(it) }
        if (ids.isEmpty()) {
            finishProposal(proposalId, questionId, STATUS_CANCELLED, NOTHING_TAGGED_LINE)
            return
        }
        val written = try {
            tools.applyTags(ids, proposal.tag, proposal.description)
        } catch (error: Exception) {
            Log.e(TAG, "tag write failed: ${error.javaClass.simpleName}")
            append(questionId, ChatMessage.Error(nextLineId(), SAVE_FAILED_LINE))
            return
        }
        finishProposal(proposalId, questionId, """{"status":"confirmed","tagged":$written}""", "Tagged $written as ${proposal.tag}")
    }

    suspend fun cancel(proposalId: Long) {
        if (findProposal(proposalId) == null) return
        val questionId = proposalQuestions[proposalId] ?: return
        finishProposal(proposalId, questionId, STATUS_CANCELLED, CANCELLED_LINE)
    }

    // the card is answered: tell the model, take the card away, and keep one saved line as the record
    private suspend fun finishProposal(proposalId: Long, questionId: Long, statusJson: String, recordLine: String) {
        settleProposalCall(proposalId, statusJson)
        proposalQuestions.remove(proposalId)
        changeLines { lines -> lines.filter { it.id != proposalId } }
        saveReply(questionId, recordLine)
    }

    // the answer is saved, so it is still there after a restart; a failed save is logged and the loop carries on
    private suspend fun saveReply(questionId: Long, text: String) {
        val reply = ChatMessageEntity(
            role = AppConfig.CHAT_ROLE_BOT, text = text, createdAt = clock.now(), replyToId = questionId,
        )
        try {
            chatDao.insertMessage(reply)
        } catch (error: Exception) {
            Log.e(TAG, "reply save failed: ${error.javaClass.simpleName}")
        }
    }

    private fun findProposal(proposalId: Long): ChatMessage.Proposal? {
        for (lines in linesState.value.values) {
            for (line in lines) if (line is ChatMessage.Proposal && line.id == proposalId) return line
        }
        return null
    }

    private fun append(questionId: Long, line: ChatMessage) {
        linesState.update { all -> all + (questionId to (all[questionId].orEmpty() + line)) }
    }

    private fun changeLines(change: (List<ChatMessage>) -> List<ChatMessage>) {
        linesState.update { all -> all.mapValues { entry -> change(entry.value) } }
    }

    private fun nextLineId(): Long = nextLineId++

    // a request has to start on a question, or trimming could leave a tool result without its call
    private fun trimTurns() {
        while (turns.size > AppConfig.CHAT_HISTORY_TURNS) turns.removeAt(0)
        while (turns.isNotEmpty() && !turns[0].isQuestion) turns.removeAt(0)
    }
}

// the quiet waiting line, built from the arguments so it says what is being looked through
private fun describeFind(arguments: JsonObject): String {
    val from = readText(arguments, "from")
    val to = readText(arguments, "to")
    if (from != null && to != null) return "Looking through ${monthLabel(from, to) ?: "$from to $to"}..."
    val search = readText(arguments, "search")
    if (search != null) return "Looking for $search..."
    val tag = readText(arguments, "tag")
    if (tag != null) return "Looking through $tag..."
    return "Looking through your transactions..."
}

// a range inside one month reads as "October 2026", which is how the question was asked
private fun monthLabel(from: String, to: String): String? {
    val start = parseDay(from) ?: return null
    val end = parseDay(to) ?: return null
    if (start.year != end.year || start.month != end.month) return null
    return "${start.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${start.year}"
}

private fun parseDay(date: String): LocalDate? = try {
    LocalDate.parse(date)
} catch (error: DateTimeParseException) {
    null
}
