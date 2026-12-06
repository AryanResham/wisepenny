package com.aryan.expensetracker.feature.chat

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {

    @Insert
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Update
    suspend fun updateMessage(message: ChatMessageEntity)

    @Query("SELECT * FROM chat_messages WHERE id = :id")
    suspend fun messageById(id: Long): ChatMessageEntity?

    // the transaction view follows the note a row was matched from
    @Query("SELECT * FROM chat_messages WHERE id = :id")
    fun observeMessage(id: Long): Flow<ChatMessageEntity?>

    // the newest page of the conversation, returned oldest first so the list reads top to bottom
    @Query("SELECT * FROM (SELECT * FROM chat_messages ORDER BY id DESC LIMIT :limit) ORDER BY id ASC")
    fun observeRecentMessages(limit: Int): Flow<List<ChatMessageEntity>>

    @Insert
    suspend fun insertItems(items: List<ChatItemEntity>)

    @Update
    suspend fun updateItem(item: ChatItemEntity)

    @Query("SELECT * FROM chat_items WHERE id = :id")
    suspend fun itemById(id: Long): ChatItemEntity?

    @Query("SELECT * FROM chat_items WHERE messageId = :messageId ORDER BY position")
    suspend fun itemsFor(messageId: Long): List<ChatItemEntity>

    // every item of the loaded page; message ids only grow, so the first loaded id bounds the page
    @Query("SELECT * FROM chat_items WHERE messageId >= :fromMessageId ORDER BY messageId, position")
    fun observeItemsFrom(fromMessageId: Long): Flow<List<ChatItemEntity>>
}
