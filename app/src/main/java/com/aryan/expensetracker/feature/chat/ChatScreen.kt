package com.aryan.expensetracker.feature.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.aryan.expensetracker.core.ExpenseTrackerApp
import com.aryan.expensetracker.core.ui.theme.LineIcons
import com.aryan.expensetracker.core.ui.theme.LocalExtraColors

private const val EMPTY_PROMPT =
    "Drop a note like \"120 chai, 80 auto\". It gets matched to your bank SMS.\n" +
        "Ask a question and end it with ?"
private const val EMPTY_FOOTNOTE = "Notes are saved on this phone."

// the quick log: notes become matched entries, questions go to the tool loop, history is kept
@Composable
fun ChatScreen(onOpenTransaction: (Long) -> Unit, menuItems: List<ChatMenuItem>) {
    val viewModel = rememberChatViewModel()
    val thread by viewModel.thread.collectAsState()
    val isWorking by viewModel.isWorking.collectAsState()
    val replyTarget by viewModel.replyTarget.collectAsState()
    val hint by viewModel.hint.collectAsState()
    var draft by rememberSaveable { mutableStateOf("") }
    val cardActions = remember(viewModel, onOpenTransaction) {
        NoteCardActions(
            onChoice = viewModel::onChoice,
            onUndo = viewModel::onUndo,
            onRestore = viewModel::onRestore,
            onRetry = viewModel::onRetry,
            onOpen = onOpenTransaction,
        )
    }
    val inputState = InputState(
        draft, !isWorking && (viewModel.hasApiKey || replyTarget != null), replyTarget?.quote, hint,
    )
    val inputActions = InputActions(
        onDraftChange = {
            draft = it
            viewModel.clearHint()
        },
        onSend = {
            val sent = draft
            viewModel.onSend(sent) { if (draft == sent) draft = "" }
        },
        onCancelReply = viewModel::cancelReply,
    )

    Column(modifier = Modifier.fillMaxSize().imePadding()) {
        ChatHeader(menuItems)
        Box(modifier = Modifier.weight(1f)) {
            if (thread.isEmpty()) {
                EmptyState(viewModel.hasApiKey)
            } else {
                ThreadList(thread, viewModel, cardActions, isReplying = replyTarget != null)
            }
        }
        ChatInputBar(inputState, inputActions)
    }
}

@Composable
private fun rememberChatViewModel(): ChatViewModel {
    val container = (LocalContext.current.applicationContext as ExpenseTrackerApp).container
    return viewModel(
        factory = viewModelFactory {
            initializer {
                val askSession = AskSession(container.geminiAgent, container.agentTools, container.chatDao)
                val replyEditor = ReplyEditor(container.replyParser, container.replyApplier, container.chatDao)
                val deps = ChatDeps(
                    askSession, container.noteParser, container.quickLogger, container.chatDao,
                    container.transactionDao, replyEditor,
                )
                ChatViewModel(deps, { container.hasGeminiKey() })
            }
        }
    )
}

// one 56dp row: a small sparkle, the title, the three-dots menu; the empty state carries the how-to text
@Composable
private fun ChatHeader(menuItems: List<ChatMenuItem>) {
    Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(LineIcons.Sparkle, contentDescription = null, tint = LocalExtraColors.current.greenText, modifier = Modifier.size(20.dp))
            Text(text = "Quick log", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            ChatMenu(menuItems)
        }
        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun ThreadList(
    thread: List<ChatLine>,
    viewModel: ChatViewModel,
    cardActions: NoteCardActions,
    isReplying: Boolean,
) {
    val listState = rememberLazyListState()

    // a new line should be the one you can see, so the list follows the end of the conversation
    LaunchedEffect(thread.size) {
        if (thread.isNotEmpty()) listState.animateScrollToItem(thread.size - 1)
    }

    // the quote chip pushes the list up; a reader at the bottom keeps the last card in view
    LaunchedEffect(isReplying) {
        val isLastVisible = listState.layoutInfo.visibleItemsInfo.any { it.index == thread.size - 1 }
        if (isReplying && thread.isNotEmpty() && isLastVisible) listState.animateScrollToItem(thread.size - 1)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(thread, key = { it.key }) { line ->
            ThreadLine(line, viewModel, cardActions)
        }
    }
}

// one dispatch for the line kinds; each one owns its alignment and width
@Composable
private fun ThreadLine(line: ChatLine, viewModel: ChatViewModel, cardActions: NoteCardActions) {
    when (line) {
        is ChatLine.DaySeparator -> DaySeparatorPill(line.label)
        is ChatLine.UserNote -> UserNoteBubble(line, viewModel::startReply)
        is ChatLine.BotNote -> BotNoteBubble(line.text)
        is ChatLine.Answer -> AnswerText(line.text)
        is ChatLine.Reading -> PulsingLine(line.text)
        is ChatLine.ReplyResult -> ReplyResultBubble(line, viewModel::onUndoReply)
        is ChatLine.Card -> NoteCardView(line.card, cardActions)
        is ChatLine.Session -> SessionLine(line.message, viewModel)
    }
}

@Composable
private fun SessionLine(message: ChatMessage, viewModel: ChatViewModel) {
    when (message) {
        is ChatMessage.ToolRun -> QuietLine(message.label, isError = false)
        is ChatMessage.Error -> QuietLine(message.text, isError = true)
        is ChatMessage.Proposal -> ProposalCard(
            proposal = message,
            onToggleRow = { rowId -> viewModel.toggleRow(message.id, rowId) },
            onConfirm = { viewModel.onConfirm(message.id) },
            onCancel = { viewModel.cancel(message.id) },
        )
    }
}

@Composable
private fun EmptyState(hasApiKey: Boolean) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (hasApiKey) EMPTY_PROMPT else NO_KEY_LINE,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = EMPTY_FOOTNOTE,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 16.dp),
        )
    }
}
