package com.aryan.expensetracker.core.db.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

// one chat bubble, the user's or the bot's; history survives a restart (phase 3)
@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val role: String,              // USER / BOT
    val mode: String? = null,      // LOG / ASK / REDATE for a user message, null for the bot
    val text: String,
    val createdAt: Long,
    val replyToId: Long? = null,
    val parseJson: String? = null, // the LOG call's ParsedNote, verbatim
    val noteDate: String? = null,  // yyyy-MM-dd the note's entries are dated to
    val previousNoteDate: String? = null, // set by REDATE, for "moved from 2 Dec"
)
