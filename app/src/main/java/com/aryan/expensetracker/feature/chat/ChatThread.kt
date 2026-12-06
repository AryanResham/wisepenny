package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.feature.common.dayHeaderText
import com.aryan.expensetracker.feature.common.formatTimeOfDay
import java.time.LocalDate

private const val EMPTY_NOTE_LINE =
    "Could not find an amount there. Try something like \"120 chai\". Questions work too: end them with ?"

// one row of the visible conversation, already worded; keys stay stable across rebuilds
sealed interface ChatLine {
    val key: String
    data class DaySeparator(override val key: String, val label: String) : ChatLine
    data class UserNote(
        override val key: String,
        val messageId: Long,
        val text: String,
        val timeLabel: String,
        val quote: String?,      // the note a REDATE replied to, first lines only
        val canReply: Boolean,   // long-press offers "reply with a date"
    ) : ChatLine
    data class BotNote(override val key: String, val text: String) : ChatLine  // check-mark bubble
    data class Answer(override val key: String, val text: String) : ChatLine   // plain ASK reply
    data class Reading(override val key: String) : ChatLine                    // "Reading your note..."
    data class Card(override val key: String, val card: NoteCard) : ChatLine
    data class Session(override val key: String, val message: ChatMessage) : ChatLine // tool run, error, proposal
}

// session-only state the database does not hold: what is being read now, and why a read failed
data class NoteSession(val workingMessageId: Long? = null, val failures: Map<Long, String> = emptyMap())

data class ThreadInput(
    val messages: List<ChatMessageEntity>,
    val items: List<ChatItemEntity>,
    val rowsById: Map<Long, TransactionEntity>,
    val sessionLines: Map<Long, List<ChatMessage>>,  // keyed by the ASK question they belong to
    val session: NoteSession,
    val clock: ChatClock,
)

// Step 1: index items and messages; Step 2: walk the messages once, adding a day label when the day changes
fun buildThread(input: ThreadInput): List<ChatLine> {
    val itemsByMessage = LinkedHashMap<Long, MutableList<ChatItemEntity>>()
    for (item in input.items) itemsByMessage.getOrPut(item.messageId) { mutableListOf() }.add(item)
    val messagesById = input.messages.associateBy { it.id }
    val today = input.clock.today()
    val lines = mutableListOf<ChatLine>()
    var previousDay: LocalDate? = null
    for (message in input.messages) {
        val day = input.clock.dayOf(message.createdAt)
        if (day != previousDay) {
            lines.add(ChatLine.DaySeparator("day-$day-${message.id}", dayHeaderText(day.toEpochDay(), today).day))
        }
        previousDay = day
        if (message.role == AppConfig.CHAT_ROLE_BOT) {
            lines.add(botLineOf(message, messagesById))
            continue
        }
        lines.add(userLineOf(message, itemsByMessage[message.id].orEmpty(), messagesById, input.clock))
        val noteLine = noteReplyOf(message, itemsByMessage[message.id].orEmpty(), input)
        if (noteLine != null) lines.add(noteLine)
        for (line in input.sessionLines[message.id].orEmpty()) lines.add(ChatLine.Session("s-${line.id}", line))
    }
    return lines
}

// the first lines of a note, for the quote inside a reply bubble and above the input
fun quoteOf(text: String): String {
    val noteLines = text.trim().lines()
    val kept = noteLines.take(AppConfig.NOTE_QUOTE_MAX_LINES).joinToString("\n")
    return if (noteLines.size > AppConfig.NOTE_QUOTE_MAX_LINES) "$kept…" else kept
}

// every row a card points at, as a match or as a candidate, so the ViewModel observes exactly those
fun linkedTransactionIds(items: List<ChatItemEntity>): List<Long> {
    val ids = LinkedHashSet<Long>()
    for (item in items) {
        val matchedId = item.transactionId
        if (matchedId != null) ids.add(matchedId)
        ids.addAll(readCandidateIds(item.candidateIdsJson))
    }
    return ids.toList()
}

// a reply to a note (REDATE or LOG) is the check-mark bubble; a reply to a question is plain text
private fun botLineOf(message: ChatMessageEntity, messagesById: Map<Long, ChatMessageEntity>): ChatLine {
    val key = "m-${message.id}"
    val targetMode = messagesById[message.replyToId]?.mode
    if (targetMode == AppConfig.CHAT_MODE_REDATE || targetMode == AppConfig.CHAT_MODE_LOG) {
        return ChatLine.BotNote(key, message.text)
    }
    return ChatLine.Answer(key, message.text)
}

private fun userLineOf(
    message: ChatMessageEntity,
    items: List<ChatItemEntity>,
    messagesById: Map<Long, ChatMessageEntity>,
    clock: ChatClock,
): ChatLine.UserNote {
    val target = messagesById[message.replyToId]
    val quote = if (message.mode == AppConfig.CHAT_MODE_REDATE && target != null) quoteOf(target.text) else null
    val canReply = message.mode == AppConfig.CHAT_MODE_LOG && message.parseJson != null &&
        items.isNotEmpty() && items.none { it.isUndone }
    return ChatLine.UserNote(
        key = "m-${message.id}",
        messageId = message.id,
        text = message.text,
        timeLabel = formatTimeOfDay(message.createdAt, clock.zone),
        quote = quote,
        canReply = canReply,
    )
}

// what the bot shows under a LOG note: a reading line, a failed card, a hint, or the matched card
private fun noteReplyOf(message: ChatMessageEntity, items: List<ChatItemEntity>, input: ThreadInput): ChatLine? {
    if (message.mode != AppConfig.CHAT_MODE_LOG) return null
    if (input.session.workingMessageId == message.id) return ChatLine.Reading("read-${message.id}")
    val cardKey = "card-${message.id}"
    if (message.parseJson == null) {
        return ChatLine.Card(cardKey, failedCardOf(message, input.session.failures[message.id]))
    }
    if (items.isEmpty()) return ChatLine.BotNote("empty-${message.id}", EMPTY_NOTE_LINE)
    return ChatLine.Card(cardKey, noteCardOf(CardInput(message, items, input.rowsById, input.clock.zone)))
}
