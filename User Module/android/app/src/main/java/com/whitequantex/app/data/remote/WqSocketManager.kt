package com.whitequantex.app.data.remote

import android.util.Log
import com.google.gson.Gson
import com.whitequantex.app.data.config.AppSettingsStore
import com.whitequantex.app.data.config.WqSettings
import com.whitequantex.app.data.model.ConnectionStatus
import com.whitequantex.app.data.model.MessageItem
import com.whitequantex.app.data.model.UserSession
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

sealed class SocketEvent {
    data class NewMessage(val message: MessageItem) : SocketEvent()
    data class MessageDelivered(val conversationId: String, val messageId: String) : SocketEvent()
    data class MessageRead(val conversationId: String, val messageIds: List<String>, val readAt: String) : SocketEvent()
    data class MessageEdited(val message: MessageItem) : SocketEvent()
    data class MessageDeleted(val conversationId: String, val messageId: String, val mode: String) : SocketEvent()
    data class ConversationUpdated(val conversationId: String) : SocketEvent()
    data class TypingStart(val conversationId: String, val wqUserId: String, val name: String) : SocketEvent()
    data class TypingStop(val conversationId: String, val wqUserId: String) : SocketEvent()
    data class PresenceOnline(val wqUserId: String) : SocketEvent()
    data class PresenceOffline(val wqUserId: String) : SocketEvent()
    data object ForceUpdate : SocketEvent()
}

class WqSocketManager(
    private val settings: WqSettings,
    private val gson: Gson = Gson(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _connectionStatus = MutableStateFlow(ConnectionStatus.DISCONNECTED)
    val connectionStatus: StateFlow<ConnectionStatus> = _connectionStatus.asStateFlow()

    private val _events = MutableSharedFlow<SocketEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<SocketEvent> = _events.asSharedFlow()

    @Volatile
    private var socket: Socket? = null

    @Volatile
    private var activeUserId: String? = null

    @Volatile
    private var activeBaseUrl: String? = null

    init {
        scope.launch {
            settings.sessionFlow.collect { session ->
                val snapshot = runCatching { settings.snapshot() }.getOrNull()
                val nodeUrl = snapshot?.nodeBaseUrl ?: AppSettingsStore.DEFAULT_NODE_BASE_URL
                syncSocket(session, nodeUrl)
            }
        }
    }

    @Synchronized
    fun syncSocket(session: UserSession?, nodeBaseUrl: String) {
        val userId = session?.userId?.takeIf { it.isNotBlank() }
        val rootUrl = cleanRootUrl(nodeBaseUrl)

        if (userId == null) {
            disconnect()
            return
        }

        if (socket != null && activeUserId == userId && activeBaseUrl == rootUrl && socket?.connected() == true) {
            return
        }

        disconnect()

        activeUserId = userId
        activeBaseUrl = rootUrl
        _connectionStatus.value = ConnectionStatus.CONNECTING

        try {
            val opts = IO.Options().apply {
                transports = arrayOf("websocket", "polling")
                reconnection = true
                reconnectionAttempts = 15
                reconnectionDelay = 1000
                auth = mapOf(
                    "wqUserId" to userId,
                    "username" to (session.username.takeIf { it.isNotBlank() } ?: "user"),
                )
                query = "wqUserId=$userId&username=${session.username}"
            }

            val newSocket = IO.socket(rootUrl, opts)

            newSocket.on(Socket.EVENT_CONNECT) {
                _connectionStatus.value = ConnectionStatus.CONNECTED
                Log.d("WqSocketManager", "Socket.IO connected to $rootUrl for user $userId")
            }

            newSocket.on(Socket.EVENT_DISCONNECT) {
                _connectionStatus.value = ConnectionStatus.DISCONNECTED
                Log.d("WqSocketManager", "Socket.IO disconnected")
            }

            newSocket.on(Socket.EVENT_CONNECT_ERROR) { args ->
                _connectionStatus.value = ConnectionStatus.RECONNECTING
                Log.w("WqSocketManager", "Socket.IO connect error: ${args.firstOrNull()}")
            }

            // Bind Socket.IO custom chat events
            newSocket.on("message:new") { args ->
                parseJson<MessageItem>(args.firstOrNull())?.let {
                    _events.tryEmit(SocketEvent.NewMessage(it))
                }
            }

            newSocket.on("message:delivered") { args ->
                val obj = args.firstOrNull() as? JSONObject
                if (obj != null) {
                    val cId = obj.optString("conversationId")
                    val mId = obj.optString("messageId")
                    _events.tryEmit(SocketEvent.MessageDelivered(cId, mId))
                }
            }

            newSocket.on("message:read") { args ->
                val obj = args.firstOrNull() as? JSONObject
                if (obj != null) {
                    val cId = obj.optString("conversationId")
                    val mIdsJson = obj.optJSONArray("messageIds")
                    val mIds = mutableListOf<String>()
                    if (mIdsJson != null) {
                        for (i in 0 until mIdsJson.length()) {
                            mIds.add(mIdsJson.optString(i))
                        }
                    }
                    val readAt = obj.optString("readAt")
                    _events.tryEmit(SocketEvent.MessageRead(cId, mIds, readAt))
                }
            }

            newSocket.on("message:edited") { args ->
                parseJson<MessageItem>(args.firstOrNull())?.let {
                    _events.tryEmit(SocketEvent.MessageEdited(it))
                }
            }

            newSocket.on("message:deleted") { args ->
                val obj = args.firstOrNull() as? JSONObject
                if (obj != null) {
                    val cId = obj.optString("conversationId")
                    val mId = obj.optString("messageId")
                    val mode = obj.optString("mode", "everyone")
                    _events.tryEmit(SocketEvent.MessageDeleted(cId, mId, mode))
                }
            }

            newSocket.on("conversation:updated") { args ->
                val obj = args.firstOrNull() as? JSONObject
                val cId = obj?.optString("conversationId").orEmpty()
                _events.tryEmit(SocketEvent.ConversationUpdated(cId))
            }

            newSocket.on("typing:start") { args ->
                val obj = args.firstOrNull() as? JSONObject
                if (obj != null) {
                    val cId = obj.optString("conversationId")
                    val uId = obj.optString("wqUserId")
                    val name = obj.optString("name", "User")
                    _events.tryEmit(SocketEvent.TypingStart(cId, uId, name))
                }
            }

            newSocket.on("typing:stop") { args ->
                val obj = args.firstOrNull() as? JSONObject
                if (obj != null) {
                    val cId = obj.optString("conversationId")
                    val uId = obj.optString("wqUserId")
                    _events.tryEmit(SocketEvent.TypingStop(cId, uId))
                }
            }

            newSocket.on("presence:online") { args ->
                val uId = (args.firstOrNull() as? JSONObject)?.optString("wqUserId")
                    ?: (args.firstOrNull() as? String).orEmpty()
                if (uId.isNotBlank()) _events.tryEmit(SocketEvent.PresenceOnline(uId))
            }

            newSocket.on("presence:offline") { args ->
                val uId = (args.firstOrNull() as? JSONObject)?.optString("wqUserId")
                    ?: (args.firstOrNull() as? String).orEmpty()
                if (uId.isNotBlank()) _events.tryEmit(SocketEvent.PresenceOffline(uId))
            }

            newSocket.on("chat:force_update") {
                _events.tryEmit(SocketEvent.ForceUpdate)
            }

            newSocket.connect()
            socket = newSocket
        } catch (e: Exception) {
            Log.e("WqSocketManager", "Failed to initialize Socket.IO client", e)
            _connectionStatus.value = ConnectionStatus.DISCONNECTED
        }
    }

    fun joinConversation(conversationId: String) {
        val payload = JSONObject().apply { put("conversationId", conversationId) }
        socket?.emit("conversation:join", payload)
    }

    fun leaveConversation(conversationId: String) {
        val payload = JSONObject().apply { put("conversationId", conversationId) }
        socket?.emit("conversation:leave", payload)
    }

    fun sendTypingStart(conversationId: String) {
        val payload = JSONObject().apply { put("conversationId", conversationId) }
        socket?.emit("typing:start", payload)
    }

    fun sendTypingStop(conversationId: String) {
        val payload = JSONObject().apply { put("conversationId", conversationId) }
        socket?.emit("typing:stop", payload)
    }

    fun requestSync(conversationId: String? = null, since: String? = null) {
        val payload = JSONObject().apply {
            if (conversationId != null) put("conversationId", conversationId)
            if (since != null) put("since", since)
        }
        socket?.emit("sync:request", payload)
    }

    @Synchronized
    fun disconnect() {
        try {
            socket?.off()
            socket?.disconnect()
            socket?.close()
        } catch (_: Exception) {}
        socket = null
        activeUserId = null
        activeBaseUrl = null
        _connectionStatus.value = ConnectionStatus.DISCONNECTED
    }

    private fun cleanRootUrl(url: String): String {
        var clean = url.trim()
        if (clean.endsWith("/api/")) {
            clean = clean.substring(0, clean.length - 5)
        } else if (clean.endsWith("/api")) {
            clean = clean.substring(0, clean.length - 4)
        }
        if (clean.endsWith("/")) {
            clean = clean.substring(0, clean.length - 1)
        }
        return clean.ifBlank { "http://10.0.2.2:3001" }
    }

    private inline fun <reified T> parseJson(raw: Any?): T? {
        if (raw == null) return null
        return try {
            val jsonStr = raw.toString()
            gson.fromJson(jsonStr, T::class.java)
        } catch (e: Exception) {
            Log.w("WqSocketManager", "Failed to parse Socket.IO payload into ${T::class.java.simpleName}: ${e.message}")
            null
        }
    }
}
