package com.aryan.expensetracker.feature.chat

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import com.aryan.expensetracker.core.db.entity.TransactionEntity
import com.aryan.expensetracker.core.result.AppResult
import com.aryan.expensetracker.feature.transactions.LogWindow
import com.aryan.expensetracker.feature.transactions.TransactionDao
import com.aryan.expensetracker.feature.transactions.countUntaggedThisMonth
import com.aryan.expensetracker.feature.transactions.windowBounds
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "ChatViewModel"
private const val SAVED_NOTE_SUFFIX = " Your note is saved."

data class ReplyTarget(val messageId: Long, val quote: String)

// the collaborators, gathered so the ViewModel keeps to three parameters (RULEBOOK section 4)
data class ChatDeps(
    val askSession: AskSession,
    val noteParser: NoteParser,
    val quickLogger: QuickLogger,
    val chatDao: ChatDao,
    val transactionDao: TransactionDao,
    val replyEditor: ReplyEditor,
)

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModel(
    private val deps: ChatDeps,
    private val keyCheck: () -> Boolean,
    private val clock: ChatClock = ChatClock.SYSTEM,
) : ViewModel() {
    // asked each time, so a key saved in Settings counts without a restart
    val hasApiKey: Boolean get() = keyCheck()
    private val chatDao = deps.chatDao
    private val askSession = deps.askSession
    private val replyEditor = deps.replyEditor

    private val messages: StateFlow<List<ChatMessageEntity>> =
        chatDao.observeRecentMessages(AppConfig.CHAT_LOAD_LIMIT)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val items: StateFlow<List<ChatItemEntity>> = messages
        .flatMapLatest { loaded ->
            if (loaded.isEmpty()) flowOf(emptyList()) else chatDao.observeItemsFrom(loaded[0].id)
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // only the rows the cards point at; an edit or delete in the transaction view redraws the card
    private val rowsById: StateFlow<Map<Long, TransactionEntity>> = items
        .flatMapLatest { loaded ->
            val ids = linkedTransactionIds(loaded)
            if (ids.isEmpty()) flowOf(emptyList()) else deps.transactionDao.observeByIds(ids)
        }
        .map { rows -> rows.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val sessionState = MutableStateFlow(NoteSession())

    private val sessions: Flow<Pair<NoteSession, ReplyState>> =
        combine(sessionState, replyEditor.state) { notes, replies -> notes to replies }

    val thread: StateFlow<List<ChatLine>> = combine(
        messages, items, rowsById, askSession.sessionLines, sessions,
    ) { loadedMessages, loadedItems, rows, lines, session ->
        buildThread(ThreadInput(loadedMessages, loadedItems, rows, lines, session.first, session.second, clock))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // the header's "N to review": this month's untagged rows, by the same rule as the Log's Untagged chip
    val untaggedCount: StateFlow<Int> = observeUntaggedCount()
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private val isWorkingState = MutableStateFlow(false)
    val isWorking: StateFlow<Boolean> = isWorkingState.asStateFlow()

    private val replyTargetState = MutableStateFlow<ReplyTarget?>(null)
    val replyTarget: StateFlow<ReplyTarget?> = replyTargetState.asStateFlow()

    private val hintState = MutableStateFlow<String?>(null)
    val hint: StateFlow<String?> = hintState.asStateFlow()

    // onSaved runs once the message is stored, so the screen clears the box only then; a failure keeps the draft
    fun onSend(text: String, onSaved: () -> Unit) {
        val route = takeRoute(text) ?: return
        viewModelScope.launch { runRoute(text.trim(), route, onSaved) }
    }

    // the same, run inline; tests call this so the whole turn finishes before they assert
    suspend fun send(text: String): Boolean {
        val route = takeRoute(text) ?: return false
        return runRoute(text.trim(), route) {}
    }

    fun startReply(messageId: Long) {
        val notes = thread.value.filterIsInstance<ChatLine.UserNote>()
        val note = notes.firstOrNull { it.messageId == messageId && it.canReply } ?: return
        replyTargetState.value = ReplyTarget(messageId, oneLineQuoteOf(note.text))
    }

    fun cancelReply() {
        replyTargetState.value = null
    }

    fun clearHint() {
        hintState.value = null
    }

    fun onRetry(messageId: Long) {
        viewModelScope.launch { retryMessage(messageId) }
    }

    fun onChoice(itemId: Long, choice: AskChoice) {
        viewModelScope.launch {
            guarded("choice") { deps.quickLogger.resolve(itemId, choice.resolution, choice.candidateId) }
        }
    }

    fun onUndo(messageId: Long) {
        viewModelScope.launch { guarded("undo") { deps.quickLogger.undo(messageId) } }
    }

    fun onUndoReply(editId: Long) {
        viewModelScope.launch { replyEditor.undo(editId) }
    }

    fun onRestore(messageId: Long) {
        viewModelScope.launch { guarded("restore") { deps.quickLogger.restore(messageId) } }
    }

    fun onConfirm(proposalId: Long) {
        viewModelScope.launch { askSession.confirm(proposalId) }
    }

    fun toggleRow(proposalId: Long, transactionId: Long) {
        askSession.toggleRow(proposalId, transactionId)
    }

    fun cancel(proposalId: Long) {
        viewModelScope.launch { askSession.cancel(proposalId) }
    }

    // Step 1: refuse what cannot be sent; Step 2: route it before any model call; a date reply needs no key
    private fun observeUntaggedCount(): Flow<Int> {
        val month = YearMonth.from(clock.today())
        val bounds = windowBounds(LogWindow(month, null), clock.zone)
        return deps.transactionDao.observeBetween(bounds.fromMillis, bounds.toMillis)
            .map { rows -> countUntaggedThisMonth(rows, month, month) ?: 0 }
    }

    private fun takeRoute(text: String): ChatRoute? {
        val question = text.trim()
        if (question.isEmpty() || isWorkingState.value) return null
        val route = routeMessage(question, replyTargetState.value != null, clock.today())
        if (!hasApiKey && (route.mode == ChatMode.LOG || route.mode == ChatMode.ASK)) return null
        hintState.value = route.refusal ?: editRefusalOf(route)
        if (hintState.value != null) return null
        return route
    }

    // a reply needs the model, and one note reads one reply at a time
    private fun editRefusalOf(route: ChatRoute): String? {
        if (route.mode != ChatMode.EDIT) return null
        if (!hasApiKey) return REFUSAL_EDIT_NEEDS_KEY
        val target = replyTargetState.value ?: return null
        return if (replyEditor.isReadingFor(target.messageId)) REFUSAL_REPLY_BUSY else null
    }

    // Step 3: run the chosen mode; the working flag keeps a second send out until it ends
    private suspend fun runRoute(text: String, route: ChatRoute, onSaved: () -> Unit): Boolean {
        if (route.mode == ChatMode.EDIT) {
            val target = replyTargetState.value ?: return false
            return runEdit(text, target, onSaved)
        }
        val isSaved = whileWorking { runWorkingRoute(text, route) }
        if (isSaved) onSaved()
        return isSaved
    }

    private suspend fun runWorkingRoute(text: String, route: ChatRoute): Boolean {
        if (route.mode == ChatMode.ASK) return runAsk(text)
        if (route.mode == ChatMode.LOG) return runLog(text)
        val target = replyTargetState.value
        val day = route.redateDay
        if (target == null || day == null) return false
        return runRedate(text, target, day)
    }

    // a reply is saved, the box clears, then the slow read runs without blocking the input
    private suspend fun runEdit(text: String, target: ReplyTarget, onSaved: () -> Unit): Boolean {
        val edit = userMessage(AppConfig.CHAT_MODE_EDIT, text).copy(replyToId = target.messageId)
        val editId = saveMessage(edit) ?: return false
        replyTargetState.value = null
        onSaved()
        replyEditor.read(editId)
        scheduleHighlightClear()
        return true
    }

    // the entries a reply just changed flash, then the flag clears so a later redraw does not repeat it
    private fun scheduleHighlightClear() {
        val changedIds = replyEditor.state.value.highlightedItemIds
        if (changedIds.isEmpty()) return
        viewModelScope.launch {
            delay(AppConfig.REPLY_HIGHLIGHT_MILLIS)
            replyEditor.clearHighlight(changedIds)
        }
    }

    private suspend fun runAsk(text: String): Boolean {
        val questionId = saveMessage(userMessage(AppConfig.CHAT_MODE_ASK, text)) ?: return false
        askSession.ask(questionId, text)
        return true
    }

    // Step 1: save the note before any network call, so a failed call never loses the text;
    // Step 2: one model call; Step 3: match and write in one transaction
    private suspend fun runLog(text: String): Boolean {
        val note = userMessage(AppConfig.CHAT_MODE_LOG, text)
        val messageId = saveMessage(note) ?: return false
        readNote(note.copy(id = messageId))
        return true
    }

    private suspend fun readNote(message: ChatMessageEntity) {
        sessionState.update { it.copy(workingMessageId = message.id, failures = it.failures - message.id) }
        try {
            val parsed = deps.noteParser.parse(message.text, clock.dayOf(message.createdAt))
            if (parsed is AppResult.Failure) {
                Log.e(TAG, "note ${message.id} not read: ${parsed.reason}")
                recordFailure(message.id, describeLlmFailure(parsed.reason) + SAVED_NOTE_SUFFIX)
                return
            }
            storeNote(message.id, (parsed as AppResult.Success).data)
        } finally {
            sessionState.update { it.copy(workingMessageId = null) }
        }
    }

    // a failed write leaves everything as it was, and the card keeps offering Retry
    private suspend fun storeNote(messageId: Long, note: ParsedNote) {
        try {
            deps.quickLogger.logNote(messageId, note)
        } catch (error: Exception) {
            Log.e(TAG, "note $messageId not stored: ${error.javaClass.simpleName}")
            recordFailure(messageId, NOTE_SAVE_FAILED_LINE)
        }
    }

    private fun recordFailure(messageId: Long, text: String) {
        sessionState.update { it.copy(failures = it.failures + (messageId to text)) }
    }

    // logNote's own guard makes a double Retry harmless; this one stops a second model call
    private suspend fun retryMessage(messageId: Long) {
        val message = try {
            chatDao.messageById(messageId)
        } catch (error: Exception) {
            Log.e(TAG, "retry lookup failed: ${error.javaClass.simpleName}")
            null
        }
        if (message == null || message.parseJson != null) return
        if (message.mode == AppConfig.CHAT_MODE_EDIT) {
            replyEditor.read(messageId)
            scheduleHighlightClear()
            return
        }
        if (message.mode != AppConfig.CHAT_MODE_LOG || isWorkingState.value) return
        whileWorking { readNote(message) }
    }

    // the date move: no model call, so it works without a key and offline
    private suspend fun runRedate(text: String, target: ReplyTarget, day: LocalDate): Boolean {
        val redate = userMessage(AppConfig.CHAT_MODE_REDATE, text).copy(replyToId = target.messageId)
        val messageId = saveMessage(redate) ?: return false
        replyTargetState.value = null
        val reply = try {
            redateLine(deps.quickLogger.redate(target.messageId, day), day)
        } catch (error: Exception) {
            Log.e(TAG, "redate failed: ${error.javaClass.simpleName}")
            NOTE_SAVE_FAILED_LINE
        }
        saveMessage(botMessage(messageId, reply))
        return true
    }

    // null when the save failed; the hint then says so and the draft stays in the box
    private suspend fun saveMessage(message: ChatMessageEntity): Long? = try {
        chatDao.insertMessage(message)
    } catch (error: Exception) {
        Log.e(TAG, "message save failed: ${error.javaClass.simpleName}")
        hintState.value = NOTE_SAVE_FAILED_LINE
        null
    }

    private fun userMessage(mode: String, text: String) = ChatMessageEntity(
        role = AppConfig.CHAT_ROLE_USER, mode = mode, text = text, createdAt = clock.now(),
    )

    private fun botMessage(replyToId: Long, text: String) = ChatMessageEntity(
        role = AppConfig.CHAT_ROLE_BOT, text = text, createdAt = clock.now(), replyToId = replyToId,
    )

    private suspend fun <T> whileWorking(block: suspend () -> T): T {
        isWorkingState.value = true
        try {
            return block()
        } finally {
            isWorkingState.value = false
        }
    }

    // wraps a chat write at the boundary; the flows redraw the card, so nothing else is updated by hand
    private suspend fun guarded(name: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (error: Exception) {
            Log.e(TAG, "$name failed: ${error.javaClass.simpleName}")
        }
    }
}
