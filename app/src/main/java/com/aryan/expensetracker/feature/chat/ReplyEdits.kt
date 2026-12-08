package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

private const val ACTION_MOVE = "MOVE"
private const val ACTION_MOVE_ANY = "MOVE_ANY"
private const val ACTION_SET_AMOUNT = "SET_AMOUNT"
private const val ACTION_REMOVE = "REMOVE"
private const val ACTION_ADD = "ADD"
private const val ACTION_SET_SHARE = "SET_SHARE"
private const val ACTION_SET_DESCRIPTION = "SET_DESCRIPTION"

const val REPLY_UNREADABLE_LINE: String = "Could not read that reply. Nothing was changed."

// what the reply call returns; every field defaults because Gemini often omits nullable keys
@Serializable
data class ReplyAnswer(
    @SerialName("ask_user") val askUser: String? = null,
    val edits: List<RawEdit> = emptyList(),
)

@Serializable
data class RawEdit(
    val action: String = "",
    val index: Int? = null,
    val date: String? = null,
    val time: String? = null,
    val amount: String? = null,
    val share: String? = null,
    val item: ParsedItem? = null,
    val dates: List<String>? = null,
    val description: String? = null,
)

// one checked edit; index is the item's place in the summary list the model was shown
sealed interface ItemEdit {
    data class Move(val index: Int, val day: LocalDate, val time: LocalTime?) : ItemEdit
    data class MoveAny(val index: Int, val days: List<LocalDate>) : ItemEdit   // the day picker chooses among these
    data class SetAmount(val index: Int, val amountPaise: Long) : ItemEdit
    data class Remove(val index: Int) : ItemEdit
    data class Add(val item: NoteItem) : ItemEdit
    data class SetShare(val index: Int, val sharePaise: Long?) : ItemEdit
    data class SetDescription(val index: Int, val description: String) : ItemEdit
}

sealed interface ReplyPlan {
    data class Edits(val edits: List<ItemEdit>) : ReplyPlan
    data class Question(val text: String) : ReplyPlan
    data object Unreadable : ReplyPlan
}

// what planReply checks against: how many items the model saw, their amounts, the note's day, today
data class ReplyCheck(val itemAmounts: List<Long>, val noteDay: LocalDate, val today: LocalDate)

// Step 1: a question counts only when there are no edits, since the user can undo a guess;
// Step 2: every edit must check out, or none is applied
fun planReply(answer: ReplyAnswer, check: ReplyCheck): ReplyPlan {
    val question = answer.askUser?.trim().orEmpty()
    if (answer.edits.isEmpty() && question.isNotEmpty()) {
        return ReplyPlan.Question(question.take(AppConfig.REPLY_QUESTION_MAX_CHARS))
    }
    if (answer.edits.isEmpty() || answer.edits.size > AppConfig.REPLY_MAX_EDITS) return ReplyPlan.Unreadable
    val edits = mutableListOf<ItemEdit>()
    for (raw in answer.edits) {
        val edit = checkEdit(raw, check) ?: return ReplyPlan.Unreadable
        edits.add(edit)
    }
    if (hasRemoveClash(edits)) return ReplyPlan.Unreadable
    return ReplyPlan.Edits(edits)
}

// null when the edit names an unknown action, a missing item, or a value that does not read
private fun checkEdit(raw: RawEdit, check: ReplyCheck): ItemEdit? {
    if (raw.action == ACTION_ADD) return checkAdd(raw, check)
    val index = raw.index ?: return null
    if (index !in check.itemAmounts.indices) return null
    if (raw.action == ACTION_MOVE) return checkMove(raw, index, check)
    if (raw.action == ACTION_MOVE_ANY) return checkMoveAny(raw, index, check)
    if (raw.action == ACTION_SET_AMOUNT) return checkSetAmount(raw, index)
    if (raw.action == ACTION_REMOVE) return ItemEdit.Remove(index)
    if (raw.action == ACTION_SET_SHARE) return checkSetShare(raw, index, check)
    if (raw.action == ACTION_SET_DESCRIPTION) return checkSetDescription(raw, index)
    return null
}

private fun checkMove(raw: RawEdit, index: Int, check: ReplyCheck): ItemEdit? {
    val day = readDay(raw.date) ?: return null
    if (day.isAfter(check.today)) return null
    val timeText = raw.time
    if (timeText.isNullOrBlank()) return ItemEdit.Move(index, day, null)
    val time = readTime(timeText) ?: return null
    return ItemEdit.Move(index, day, time)
}

// future days drop (a range may run past today); one day, or too many, is a plain move to the most likely first day
private fun checkMoveAny(raw: RawEdit, index: Int, check: ReplyCheck): ItemEdit? {
    val texts = raw.dates ?: return null
    val days = mutableListOf<LocalDate>()
    for (text in texts) {
        val day = readDay(text) ?: return null
        if (!day.isAfter(check.today) && day !in days) days.add(day)
    }
    if (days.isEmpty()) return null
    if (days.size == 1 || days.size > AppConfig.DAY_RANGE_MAX_DAYS) return ItemEdit.Move(index, days[0], null)
    return ItemEdit.MoveAny(index, days)
}

private fun checkSetAmount(raw: RawEdit, index: Int): ItemEdit? {
    val paise = parseNoteAmount(raw.amount ?: return null) ?: return null
    return ItemEdit.SetAmount(index, paise)
}

// a blank share clears it; a share must be a positive part of the item's amount
private fun checkSetShare(raw: RawEdit, index: Int, check: ReplyCheck): ItemEdit? {
    val shareText = raw.share
    if (shareText.isNullOrBlank()) return ItemEdit.SetShare(index, null)
    val paise = parseNoteAmount(shareText) ?: return null
    if (paise >= check.itemAmounts[index]) return null
    return ItemEdit.SetShare(index, paise)
}

// what the entry was ("sandwich and garlic bread from eatclub"); blank says nothing, so it does not read
private fun checkSetDescription(raw: RawEdit, index: Int): ItemEdit? {
    val text = raw.description?.trim().orEmpty()
    if (text.isEmpty()) return null
    return ItemEdit.SetDescription(index, text.take(AppConfig.NOTE_DESCRIPTION_MAX_CHARS))
}

private fun checkAdd(raw: RawEdit, check: ReplyCheck): ItemEdit? {
    val item = toNoteItem(raw.item ?: return null, check.noteDay, check.today) ?: return null
    return ItemEdit.Add(item)
}

private fun readDay(text: String?): LocalDate? {
    if (text == null) return null
    return try {
        LocalDate.parse(text.trim())
    } catch (error: DateTimeException) {
        null
    }
}

// HH:mm, 24-hour; null for anything else
private fun readTime(text: String): LocalTime? = try {
    LocalTime.parse(text.trim())
} catch (error: DateTimeException) {
    null
}

// an item removed twice, or removed and also changed, cannot be applied in a sensible order
private fun hasRemoveClash(edits: List<ItemEdit>): Boolean {
    val removedIndexes = edits.filterIsInstance<ItemEdit.Remove>().map { it.index }
    if (removedIndexes.size != removedIndexes.toSet().size) return true
    for (edit in edits) {
        if (edit is ItemEdit.Remove || edit is ItemEdit.Add) continue
        if (indexOfEdit(edit) in removedIndexes) return true
    }
    return false
}

// the item an edit names, or -1 for an ADD
internal fun indexOfEdit(edit: ItemEdit): Int = when (edit) {
    is ItemEdit.Move -> edit.index
    is ItemEdit.MoveAny -> edit.index
    is ItemEdit.SetAmount -> edit.index
    is ItemEdit.SetShare -> edit.index
    is ItemEdit.SetDescription -> edit.index
    is ItemEdit.Remove -> edit.index
    is ItemEdit.Add -> -1
}
