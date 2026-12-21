package com.whitequantex.app.data.repository

import android.util.Log
import com.whitequantex.app.data.config.WqSettings
import com.whitequantex.app.data.model.ConnectionStatus
import com.whitequantex.app.data.model.ConversationItem
import com.whitequantex.app.data.model.EditMessageRequest
import com.whitequantex.app.data.model.MarkReadRequest
import com.whitequantex.app.data.model.MessageItem
import com.whitequantex.app.data.model.MessageReplyQuote
import com.whitequantex.app.data.model.ReactionRequest
import com.whitequantex.app.data.model.ReplyMessageRequest
import com.whitequantex.app.data.model.SendMessageRequest
import com.whitequantex.app.data.model.StartConversationRequest
import com.whitequantex.app.data.model.ThreadData
import com.whitequantex.app.data.model.UserSession
import com.whitequantex.app.data.model.VerifyIntegrityRequest
import com.whitequantex.app.data.model.VerifyIntegrityResponse
import com.whitequantex.app.data.remote.SocketEvent
import com.whitequantex.app.data.remote.WqChatApiService
import com.whitequantex.app.data.remote.WqNetworkClient
import com.whitequantex.app.data.remote.WqSocketManager
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class WqChatRepository(
    private val networkClient: WqNetworkClient,
    private val socketManager: WqSocketManager,
    private val settings: WqSettings,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val connectionStatus: StateFlow<ConnectionStatus> = socketManager.connectionStatus

    private val _conversations = MutableStateFlow<List<ConversationItem>>(emptyList())
    val conversationsFlow: StateFlow<List<ConversationItem>> = _conversations.asStateFlow()

    private val _activeThread = MutableStateFlow<ThreadData?>(null)
    val activeThreadFlow: StateFlow<ThreadData?> = _activeThread.asStateFlow()

    private val _typingPartnerName = MutableStateFlow<String?>(null)
    val typingPartnerName: StateFlow<String?> = _typingPartnerName.asStateFlow()

    private val _isLoadingConversations = MutableStateFlow(false)
    val isLoadingConversations: StateFlow<Boolean> = _isLoadingConversations.asStateFlow()

    private val _isLoadingThread = MutableStateFlow(false)
    val isLoadingThread: StateFlow<Boolean> = _isLoadingThread.asStateFlow()

    init {
        scope.launch {
            socketManager.events.collect { event ->
                handleSocketEvent(event)
            }
        }
    }

    private suspend fun api(): WqChatApiService = networkClient.chatService()

    private suspend fun currentUserId(): String {
        val session = runCatching { settings.sessionFlow.first() }.getOrNull()
        return session?.userId.orEmpty()
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Conversations Management
    // ─────────────────────────────────────────────────────────────────────────

    suspend fun fetchConversations(): List<ConversationItem> {
        _isLoadingConversations.value = true
        val result = try {
            val response = api().getConversations()
            val list = response.data.orEmpty()
            sortConversations(list)
        } catch (e: Exception) {
            Log.e("WqChatRepository", "Failed to fetch conversations", e)
            _conversations.value
        }
        _conversations.value = result
        _isLoadingConversations.value = false
        return result
    }

    suspend fun startConversation(
        targetWqUserId: String,
        targetUsername: String? = null,
        targetName: String? = null,
    ): ConversationItem? {
        val result = try {
            val res = api().startConversation(
                StartConversationRequest(
                    targetWqUserId = targetWqUserId,
                    targetUsername = targetUsername,
                    targetName = targetName,
                )
            )
            res.data
        } catch (e: Exception) {
            Log.e("WqChatRepository", "Failed to start conversation with $targetWqUserId", e)
            null
        }

        if (result != null) {
            val current = _conversations.value.filter { it.conversationId != result.conversationId }
            _conversations.value = sortConversations(listOf(result) + current)
        }
        return result
    }

    suspend fun togglePin(conversationId: String) {
        try {
            val res = api().togglePin(conversationId)
            val updated = res.data
            if (updated != null) {
                updateConversationInList(updated)
            }
        } catch (e: Exception) {
            Log.e("WqChatRepository", "Failed to toggle pin for $conversationId", e)
        }
    }

    suspend fun toggleMute(conversationId: String) {
        try {
            val res = api().toggleMute(conversationId)
            val updated = res.data
            if (updated != null) {
                updateConversationInList(updated)
            }
        } catch (e: Exception) {
            Log.e("WqChatRepository", "Failed to toggle mute for $conversationId", e)
        }
    }

    suspend fun toggleArchive(conversationId: String) {
        try {
            val res = api().toggleArchive(conversationId)
            val updated = res.data
            if (updated != null) {
                updateConversationInList(updated)
            }
        } catch (e: Exception) {
            Log.e("WqChatRepository", "Failed to toggle archive for $conversationId", e)
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Thread Loading & Socket Scoping
    // ─────────────────────────────────────────────────────────────────────────

    suspend fun loadThread(conversationId: String, before: String? = null): ThreadData? {
        if (before == null) {
            _isLoadingThread.value = true
        }

        val previous = if (before != null) _activeThread.value else null
        val result = try {
            val res = api().getThread(conversationId, before = before, limit = 50)
            res.data
        } catch (e: Exception) {
            Log.e("WqChatRepository", "Failed to load thread $conversationId", e)
            null
        }

        if (result != null) {
            val mergedMessages = if (previous != null) {
                deduplicateAndSortMessages(result.messages + previous.messages)
            } else {
                deduplicateAndSortMessages(result.messages)
            }

            val thread = result.copy(messages = mergedMessages)
            _activeThread.value = thread

            if (before == null) {
                socketManager.joinConversation(conversationId)
                markUnreadMessagesAsRead(thread)
            }
        }

        _isLoadingThread.value = false
        return _activeThread.value
    }

    fun leaveActiveThread() {
        val current = _activeThread.value ?: return
        socketManager.leaveConversation(current.conversationId)
        socketManager.sendTypingStop(current.conversationId)
        _activeThread.value = null
        _typingPartnerName.value = null
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Message Operations (Send, Reply, Edit, Delete, Reaction, Verification)
    // ─────────────────────────────────────────────────────────────────────────

    suspend fun sendMessage(
        conversationId: String,
        recipientWqUserId: String,
        content: String,
        contentType: String = "TEXT",
        replyToMessageId: String? = null,
    ): MessageItem? {
        val cleanContent = content.trim()
        if (cleanContent.isBlank()) return null

        val idempotencyKey = UUID.randomUUID().toString()
        val myId = currentUserId()
        val timestamp = Instant.now().toString()

        // Create optimistic message
        val optimisticId = "opt-$idempotencyKey"
        val optimisticMessage = MessageItem(
            id = optimisticId,
            conversationId = conversationId,
            senderWqUserId = myId,
            recipientWqUserId = recipientWqUserId,
            isFromMe = true,
            content = cleanContent,
            contentType = contentType,
            deliveryStatus = "SENT",
            createdAt = timestamp,
            replyTo = findReplyQuote(replyToMessageId),
        )

        // Append optimistic item to active thread
        appendMessageToThread(optimisticMessage)

        // Perform REST network call
        val result = try {
            val req = SendMessageRequest(
                conversationId = conversationId,
                recipientWqUserId = recipientWqUserId,
                content = cleanContent,
                contentType = contentType,
                idempotencyKey = idempotencyKey,
                replyToMessageId = replyToMessageId,
            )
            val res = api().sendMessage(req)
            res.data
        } catch (e: Exception) {
            Log.e("WqChatRepository", "Failed to send message", e)
            null
        }

        if (result != null) {
            replaceOptimisticMessage(optimisticId, result)
            return result
        }

        return optimisticMessage
    }

    suspend fun replyMessage(
        conversationId: String,
        content: String,
        replyToMessageId: String,
    ): MessageItem? {
        val active = _activeThread.value ?: return null
        return sendMessage(
            conversationId = conversationId,
            recipientWqUserId = active.partner.wqUserId,
            content = content,
            replyToMessageId = replyToMessageId,
        )
    }

    suspend fun editMessage(messageId: String, newContent: String): Boolean {
        val clean = newContent.trim()
        if (clean.isBlank()) return false

        return try {
            val res = api().editMessage(messageId, EditMessageRequest(clean))
            val updated = res.data
            if (updated != null) {
                updateMessageInThread(updated)
                true
            } else false
        } catch (e: Exception) {
            Log.e("WqChatRepository", "Failed to edit message $messageId", e)
            false
        }
    }

    suspend fun deleteMessage(messageId: String, mode: String = "everyone"): Boolean {
        return try {
            api().deleteMessage(messageId, mode = mode)
            removeMessageFromThread(messageId)
            true
        } catch (e: Exception) {
            Log.e("WqChatRepository", "Failed to delete message $messageId", e)
            false
        }
    }

    suspend fun addReaction(messageId: String, emoji: String): Boolean {
        return try {
            val res = api().addReaction(messageId, ReactionRequest(emoji))
            val updated = res.data
            if (updated != null) {
                updateMessageInThread(updated)
                true
            } else false
        } catch (e: Exception) {
            Log.e("WqChatRepository", "Failed to add reaction to $messageId", e)
            false
        }
    }

    suspend fun verifyIntegrity(
        ciphertext: String,
        iv: String,
        authTag: String,
        conversationId: String,
    ): VerifyIntegrityResponse? {
        return try {
            val req = VerifyIntegrityRequest(
                ciphertext = ciphertext,
                iv = iv,
                authTag = authTag,
                conversationId = conversationId,
            )
            val res = api().verifyIntegrity(req)
            res.data
        } catch (e: Exception) {
            Log.e("WqChatRepository", "Failed to verify integrity", e)
            null
        }
    }

    fun sendTypingStart(conversationId: String) {
        socketManager.sendTypingStart(conversationId)
    }

    fun sendTypingStop(conversationId: String) {
        socketManager.sendTypingStop(conversationId)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Real-Time Socket Event Handling
    // ─────────────────────────────────────────────────────────────────────────

    private fun handleSocketEvent(event: SocketEvent) {
        when (event) {
            is SocketEvent.NewMessage -> {
                val msg = event.message
                val active = _activeThread.value
                if (active != null && active.conversationId == msg.conversationId) {
                    appendMessageToThread(msg)
                    if (!msg.isFromMe) {
                        scope.launch { markRead(msg.conversationId, listOf(msg.id)) }
                    }
                }
                updateConversationLastMessage(msg)
            }

            is SocketEvent.MessageDelivered -> {
                updateMessageDeliveryStatus(event.conversationId, event.messageId, "DELIVERED")
            }

            is SocketEvent.MessageRead -> {
                event.messageIds.forEach { id ->
                    updateMessageDeliveryStatus(event.conversationId, id, "READ")
                }
                decrementUnreadCount(event.conversationId, event.messageIds.size)
            }

            is SocketEvent.MessageEdited -> {
                updateMessageInThread(event.message)
            }

            is SocketEvent.MessageDeleted -> {
                removeMessageFromThread(event.messageId)
            }

            is SocketEvent.ConversationUpdated, SocketEvent.ForceUpdate -> {
                scope.launch { fetchConversations() }
            }

            is SocketEvent.TypingStart -> {
                val active = _activeThread.value
                if (active != null && active.conversationId == event.conversationId) {
                    _typingPartnerName.value = event.name
                }
            }

            is SocketEvent.TypingStop -> {
                val active = _activeThread.value
                if (active != null && active.conversationId == event.conversationId) {
                    _typingPartnerName.value = null
                }
            }

            is SocketEvent.PresenceOnline -> {
                updatePartnerOnlineStatus(event.wqUserId, isOnline = true)
            }

            is SocketEvent.PresenceOffline -> {
                updatePartnerOnlineStatus(event.wqUserId, isOnline = false)
            }
        }
    }

    private suspend fun markUnreadMessagesAsRead(thread: ThreadData) {
        val unreadIncoming = thread.messages
            .filter { !it.isFromMe && !it.isRead }
            .map { it.id }

        if (unreadIncoming.isNotEmpty()) {
            markRead(thread.conversationId, unreadIncoming)
        }
    }

    private suspend fun markRead(conversationId: String, messageIds: List<String>) {
        try {
            api().markRead(MarkReadRequest(conversationId, messageIds))
            decrementUnreadCount(conversationId, messageIds.size)
        } catch (e: Exception) {
            Log.e("WqChatRepository", "Failed to mark messages read", e)
        }
    }

    // ─────────────────────────────────────────────────────────────────────────
    // Internal State Helper Functions (Sorting & Deduplication)
    // ─────────────────────────────────────────────────────────────────────────

    fun sortConversations(list: List<ConversationItem>): List<ConversationItem> {
        return list.sortedWith(
            compareByDescending<ConversationItem> { it.isPinned }
                .thenByDescending { it.updatedAt.ifBlank { it.lastMessage?.createdAt.orEmpty() } }
        )
    }

    fun deduplicateAndSortMessages(list: List<MessageItem>): List<MessageItem> {
        return list.distinctBy { it.id }
            .sortedBy { it.createdAt }
    }

    private fun appendMessageToThread(msg: MessageItem) {
        _activeThread.update { current ->
            if (current == null || current.conversationId != msg.conversationId) return@update current
            val updatedMessages = deduplicateAndSortMessages(current.messages + msg)
            current.copy(messages = updatedMessages)
        }
    }

    private fun replaceOptimisticMessage(optimisticId: String, serverMsg: MessageItem) {
        _activeThread.update { current ->
            if (current == null || current.conversationId != serverMsg.conversationId) return@update current
            val filtered = current.messages.filter { it.id != optimisticId }
            val updatedMessages = deduplicateAndSortMessages(filtered + serverMsg)
            current.copy(messages = updatedMessages)
        }
    }

    private fun updateMessageInThread(msg: MessageItem) {
        _activeThread.update { current ->
            if (current == null || current.conversationId != msg.conversationId) return@update current
            val updated = current.messages.map { if (it.id == msg.id) msg else it }
            current.copy(messages = updated)
        }
    }

    private fun removeMessageFromThread(messageId: String) {
        _activeThread.update { current ->
            if (current == null) return@update current
            val updated = current.messages.map {
                if (it.id == messageId) it.copy(isDeleted = true, content = "This message was deleted") else it
            }
            current.copy(messages = updated)
        }
    }

    private fun updateMessageDeliveryStatus(conversationId: String, messageId: String, status: String) {
        _activeThread.update { current ->
            if (current == null || current.conversationId != conversationId) return@update current
            val updated = current.messages.map {
                if (it.id == messageId) it.copy(deliveryStatus = status, isRead = (status == "READ")) else it
            }
            current.copy(messages = updated)
        }
    }

    private fun updateConversationLastMessage(msg: MessageItem) {
        _conversations.update { list ->
            val existing = list.find { it.conversationId == msg.conversationId }
            if (existing != null) {
                val updatedItem = existing.copy(
                    lastMessage = msg,
                    updatedAt = msg.createdAt,
                    unreadCount = if (!msg.isFromMe && _activeThread.value?.conversationId != msg.conversationId) existing.unreadCount + 1 else existing.unreadCount,
                )
                sortConversations(listOf(updatedItem) + list.filter { it.conversationId != msg.conversationId })
            } else {
                list
            }
        }
    }

    private fun updateConversationInList(item: ConversationItem) {
        _conversations.update { list ->
            val next = list.filter { it.conversationId != item.conversationId }
            sortConversations(listOf(item) + next)
        }
    }

    private fun decrementUnreadCount(conversationId: String, count: Int) {
        _conversations.update { list ->
            list.map {
                if (it.conversationId == conversationId) {
                    val newCount = (it.unreadCount - count).coerceAtLeast(0)
                    it.copy(unreadCount = newCount)
                } else it
            }
        }
    }

    private fun updatePartnerOnlineStatus(wqUserId: String, isOnline: Boolean) {
        _conversations.update { list ->
            list.map { item ->
                if (item.partner.wqUserId == wqUserId) {
                    item.copy(partner = item.partner.copy(isOnline = isOnline))
                } else item
            }
        }
        _activeThread.update { current ->
            if (current != null && current.partner.wqUserId == wqUserId) {
                current.copy(partner = current.partner.copy(isOnline = isOnline))
            } else current
        }
    }

    private fun findReplyQuote(replyToMessageId: String?): MessageReplyQuote? {
        if (replyToMessageId == null) return null
        val active = _activeThread.value ?: return null
        val target = active.messages.find { it.id == replyToMessageId } ?: return null
        return MessageReplyQuote(
            id = target.id,
            senderWqUserId = target.senderWqUserId,
            senderName = if (target.isFromMe) "You" else active.partner.name,
            content = target.content,
        )
    }
}
