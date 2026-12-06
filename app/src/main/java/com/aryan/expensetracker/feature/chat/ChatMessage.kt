package com.aryan.expensetracker.feature.chat

// session-only lines of an ASK turn; they are not saved, so they end with the process
sealed interface ChatMessage {

    val id: Long

    // the quiet "Looking through October..." line, so the wait always says why it is waiting
    data class ToolRun(override val id: Long, val label: String) : ChatMessage

    data class Error(override val id: Long, val text: String) : ChatMessage

    // the confirmation card; nothing is written until the confirm tap, and an answered card is removed
    data class Proposal(
        override val id: Long,
        val tag: String,
        val description: String?,
        val rows: List<ProposalRow>,
        val ticked: Set<Long>,
    ) : ChatMessage
}

data class ProposalRow(val transactionId: Long, val payee: String, val amountLabel: String)
