package com.whitequantex.app.data.remote

import com.whitequantex.app.data.model.ApiEnvelope
import com.whitequantex.app.data.model.ConversationItem
import com.whitequantex.app.data.model.EditMessageRequest
import com.whitequantex.app.data.model.MarkReadRequest
import com.whitequantex.app.data.model.MessageItem
import com.whitequantex.app.data.model.ReactionRequest
import com.whitequantex.app.data.model.ReplyMessageRequest
import com.whitequantex.app.data.model.SendMessageRequest
import com.whitequantex.app.data.model.StartConversationRequest
import com.whitequantex.app.data.model.ThreadData
import com.whitequantex.app.data.model.VerifyIntegrityRequest
import com.whitequantex.app.data.model.VerifyIntegrityResponse
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * Retrofit contract for Node.js Encrypted Real-Time Messaging endpoints.
 * Operates on Node.js base URL with `X-WQ-User-*` identity headers attached.
 */
interface WqChatApiService {

    @GET("messages/conversations")
    suspend fun getConversations(): ApiEnvelope<List<ConversationItem>>

    @GET("messages/conversations/{conversationId}")
    suspend fun getThread(
        @Path("conversationId") conversationId: String,
        @Query("before") before: String? = null,
        @Query("limit") limit: Int = 50,
    ): ApiEnvelope<ThreadData>

    @POST("messages/start")
    suspend fun startConversation(
        @Body request: StartConversationRequest,
    ): ApiEnvelope<ConversationItem>

    @POST("messages/send")
    suspend fun sendMessage(
        @Body request: SendMessageRequest,
    ): ApiEnvelope<MessageItem>

    @POST("messages/reply")
    suspend fun replyMessage(
        @Body request: ReplyMessageRequest,
    ): ApiEnvelope<MessageItem>

    @POST("messages/read")
    suspend fun markRead(
        @Body request: MarkReadRequest,
    ): ApiEnvelope<Any>

    @GET("messages/sync")
    suspend fun syncMessages(
        @Query("conversationId") conversationId: String? = null,
        @Query("since") since: String? = null,
    ): ApiEnvelope<List<MessageItem>>

    @GET("messages/presence")
    suspend fun checkPresence(
        @Query("userIds") userIds: String,
    ): ApiEnvelope<Map<String, Boolean>>

    @PUT("messages/{messageId}")
    suspend fun editMessage(
        @Path("messageId") messageId: String,
        @Body request: EditMessageRequest,
    ): ApiEnvelope<MessageItem>

    @DELETE("messages/{messageId}")
    suspend fun deleteMessage(
        @Path("messageId") messageId: String,
        @Query("mode") mode: String = "everyone",
    ): ApiEnvelope<Any>

    @POST("messages/{messageId}/reactions")
    suspend fun addReaction(
        @Path("messageId") messageId: String,
        @Body request: ReactionRequest,
    ): ApiEnvelope<MessageItem>

    @POST("messages/conversations/{conversationId}/pin")
    suspend fun togglePin(
        @Path("conversationId") conversationId: String,
    ): ApiEnvelope<ConversationItem>

    @POST("messages/conversations/{conversationId}/mute")
    suspend fun toggleMute(
        @Path("conversationId") conversationId: String,
    ): ApiEnvelope<ConversationItem>

    @POST("messages/conversations/{conversationId}/archive")
    suspend fun toggleArchive(
        @Path("conversationId") conversationId: String,
    ): ApiEnvelope<ConversationItem>

    @POST("messages/verify-integrity")
    suspend fun verifyIntegrity(
        @Body request: VerifyIntegrityRequest,
    ): ApiEnvelope<VerifyIntegrityResponse>
}
