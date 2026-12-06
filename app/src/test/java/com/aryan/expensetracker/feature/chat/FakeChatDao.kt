package com.aryan.expensetracker.feature.chat

import com.aryan.expensetracker.core.config.AppConfig
import com.aryan.expensetracker.core.db.entity.ChatItemEntity
import com.aryan.expensetracker.core.db.entity.ChatMessageEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

// in-memory chat tables; the flows are StateFlows so a ViewModel sees every write, unlike flowOf fakes
class FakeChatDao : ChatDao {
    val messages = MutableStateFlow<List<ChatMessageEntity>>(emptyList())
    val items = MutableStateFlow<List<ChatItemEntity>>(emptyList())
    private var nextMessageId = 1L
    private var nextItemId = 1L

    override suspend fun insertMessage(message: ChatMessageEntity): Long {
        val id = nextMessageId++
        messages.value = messages.value + message.copy(id = id)
        return id
    }

    override suspend fun updateMessage(message: ChatMessageEntity) {
        messages.value = messages.value.map { if (it.id == message.id) message else it }
    }

    override suspend fun messageById(id: Long): ChatMessageEntity? = messages.value.firstOrNull { it.id == id }

    override fun observeMessage(id: Long): Flow<ChatMessageEntity?> =
        messages.map { list -> list.firstOrNull { it.id == id } }

    override fun observeRecentMessages(limit: Int): Flow<List<ChatMessageEntity>> =
        messages.map { it.takeLast(limit) }

    override suspend fun insertItems(items: List<ChatItemEntity>) {
        val stored = items.map { it.copy(id = nextItemId++) }
        this.items.value = this.items.value + stored
    }

    override suspend fun insertItem(item: ChatItemEntity): Long {
        val id = nextItemId++
        items.value = items.value + item.copy(id = id)
        return id
    }

    override suspend fun deleteItem(item: ChatItemEntity) {
        items.value = items.value.filter { it.id != item.id }
    }

    override suspend fun repliesTo(targetId: Long): List<ChatMessageEntity> =
        messages.value.filter { it.replyToId == targetId && it.role == AppConfig.CHAT_ROLE_USER }.sortedBy { it.id }

    override suspend fun updateItem(item: ChatItemEntity) {
        items.value = items.value.map { if (it.id == item.id) item else it }
    }

    override suspend fun itemById(id: Long): ChatItemEntity? = items.value.firstOrNull { it.id == id }

    override suspend fun itemsFor(messageId: Long): List<ChatItemEntity> =
        items.value.filter { it.messageId == messageId }.sortedBy { it.position }

    override fun observeItemsFrom(fromMessageId: Long): Flow<List<ChatItemEntity>> =
        items.map { list ->
            list.filter { it.messageId >= fromMessageId }.sortedWith(compareBy({ it.messageId }, { it.position }))
        }
}
