package com.whitequantex.app.data.model

import androidx.compose.runtime.Immutable

/**
 * Encrypted Real-Time Messaging System models and contracts.
 * Matches web `chatService.ts` and `socketTypes.ts`.
 */

enum class ConnectionStatus {
    CONNECTING,
    CONNECTED,
    DISCONNECTED,
    RECONNECTING,
}

@Immutable
data class ChatPartner(
    val id: String = "",
    val wqUserId: String = "",
    val name: String = "",
    val username: String = "",
    val headline: String = "",
    val avatarUrl: String = "",
    val verificationLevel: String = "GOLD",
    val trustScore: Int = 100,
    val isOnline: Boolean = false,
) {
    val displayHandle: String
        get() = username.takeIf { it.isNotBlank() }?.let { if (it.startsWith("@")) it else "@$it" } ?: "@user"
}

@Immutable
data class CryptoAuditEnvelope(
    val algorithm: String = "AES-256-GCM",
    val ciphertext: String = "",
    val iv: String = "",
    val authTag: String = "",
    val keyFingerprint: String = "",
    val integrityVerified: Boolean = true,
    val decryptedAt: String = "",
    val cipherMode: String = "GCM",
)

@Immutable
data class MessageItem(
    val id: String = "",
    val conversationId: String = "",
    val senderWqUserId: String = "",
    val recipientWqUserId: String = "",
    val isFromMe: Boolean = false,
    val content: String = "",
    val crypto: CryptoAuditEnvelope? = null,
    val contentType: String = "TEXT", // TEXT | CODE | DOCUMENT | IMAGE | SYSTEM
    val reactions: Map<String, Int> = emptyMap(),
    val isRead: Boolean = false,
    val readAt: String? = null,
    val deliveryStatus: String = "SENT", // SENT | DELIVERED | READ
    val isEdited: Boolean = false,
    val editedAt: String? = null,
    val isDeleted: Boolean = false,
    val createdAt: String = "",
    val replyTo: MessageReplyQuote? = null,
)

@Immutable
data class MessageReplyQuote(
    val id: String = "",
    val senderWqUserId: String = "",
    val senderName: String = "",
    val content: String = "",
)

@Immutable
data class ConversationItem(
    val conversationId: String = "",
    val partner: ChatPartner = ChatPartner(),
    val lastMessage: MessageItem? = null,
    val unreadCount: Int = 0,
    val keyFingerprint: String = "SHA256:WQ-GCM-SECURE",
    val encryptionAlgorithm: String = "AES-256-GCM",
    val isPinned: Boolean = false,
    val isMuted: Boolean = false,
    val isArchived: Boolean = false,
    val updatedAt: String = "",
)

@Immutable
data class ThreadData(
    val conversationId: String = "",
    val partner: ChatPartner = ChatPartner(),
    val keyFingerprint: String = "SHA256:WQ-GCM-SECURE",
    val encryptionAlgorithm: String = "AES-256-GCM",
    val messages: List<MessageItem> = emptyList(),
    val nextCursor: String? = null,
    val hasMore: Boolean = false,
)

// ── Retrofit Request DTOs ───────────────────────────────────────────────────

data class StartConversationRequest(
    val targetWqUserId: String,
    val targetUsername: String? = null,
    val targetName: String? = null,
)

data class SendMessageRequest(
    val conversationId: String,
    val recipientWqUserId: String,
    val content: String,
    val contentType: String = "TEXT",
    val idempotencyKey: String,
    val replyToMessageId: String? = null,
    val attachments: List<String> = emptyList(),
)

data class ReplyMessageRequest(
    val conversationId: String,
    val content: String,
    val replyToMessageId: String,
)

data class MarkReadRequest(
    val conversationId: String,
    val messageIds: List<String>,
)

data class EditMessageRequest(
    val content: String,
)

data class ReactionRequest(
    val emoji: String,
)

data class VerifyIntegrityRequest(
    val ciphertext: String,
    val iv: String,
    val authTag: String,
    val conversationId: String,
)

data class VerifyIntegrityResponse(
    val success: Boolean = true,
    val integrityVerified: Boolean = true,
    val algorithm: String = "AES-256-GCM",
    val keyFingerprint: String = "",
    val decryptedContent: String = "",
)
