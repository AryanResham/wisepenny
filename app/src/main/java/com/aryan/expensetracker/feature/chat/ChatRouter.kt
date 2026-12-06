package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import java.time.LocalDate

enum class ChatMode { LOG, ASK, REDATE, EDIT }

// what to do with one sent text: a mode to run, or a refusal line shown under the input (draft kept)
data class ChatRoute(val mode: ChatMode?, val redateDay: LocalDate? = null, val refusal: String? = null)

const val REFUSAL_TOO_LONG: String = "That note is too long. Split it into a few smaller notes."
const val REFUSAL_NEEDS_REPLY: String =
    "To change a note, swipe it right and send your reply."
const val REFUSAL_EDIT_NEEDS_KEY: String =
    "Without a Gemini key a reply can only move a note to a day, like \"1st dec\"."
const val REFUSAL_BARE_ACK: String = "To change a note, swipe right on it and reply."
const val REFUSAL_REPLY_BUSY: String = "Still reading your last reply to that note. One moment."

// decided before any model call: a dated reply moves a note, any other reply edits it, a question asks
fun routeMessage(text: String, isReply: Boolean, today: LocalDate): ChatRoute {
    val trimmed = text.trim()
    if (trimmed.length > AppConfig.MAX_NOTE_CHARS) return ChatRoute(null, refusal = REFUSAL_TOO_LONG)
    val day = parseDateOnly(trimmed, today)
    if (day != null && isReply) return ChatRoute(ChatMode.REDATE, redateDay = day)
    if (day != null) return ChatRoute(null, refusal = REFUSAL_NEEDS_REPLY)
    if (isReply) return ChatRoute(ChatMode.EDIT)
    if (isBareAck(trimmed)) return ChatRoute(null, refusal = REFUSAL_BARE_ACK)
    if (isQuestion(trimmed)) return ChatRoute(ChatMode.ASK)
    return ChatRoute(ChatMode.LOG)
}

// a question mark, a question word first, or no number at all ("dinner with indra yesterday" is narration)
fun isQuestion(text: String): Boolean {
    if (text.endsWith('?')) return true
    val firstWord = text.substringBefore(' ').substringBefore('\n').lowercase()
    if (firstWord in AppConfig.ASK_START_WORDS) return true
    return text.none { it.isDigit() }
}

// "Yeah." or "OK!" alone: an answer to an earlier note, which only a swipe-reply can carry
fun isBareAck(text: String): Boolean =
    text.lowercase().trimEnd('.', '!', '?', ',').trim() in AppConfig.ACK_WORDS
