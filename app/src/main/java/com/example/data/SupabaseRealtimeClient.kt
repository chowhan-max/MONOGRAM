package com.example.data

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.min

enum class RealtimeConnectionState {
    DISCONNECTED,
    CONNECTING,
    LIVE,
    RECONNECTING,
}

data class DmRealtimeSignal(
    val eventType: String, // "message" | "read" | "reaction" | "unsend"
    val senderId: String,
    val recipientId: String,
    val messageId: String,
) {
    fun involvesPartner(currentUserId: String, partnerId: String): Boolean {
        return (senderId == currentUserId && recipientId == partnerId) ||
            (senderId == partnerId && recipientId == currentUserId)
    }

    fun involvesUser(userId: String): Boolean = senderId == userId || recipientId == userId
}

data class DmTypingEvent(
    val senderId: String,
    val partnerId: String,
    val isTyping: Boolean,
)

data class CallRealtimePing(
    val callId: String,
    val callerId: String,
    val callerUsername: String,
    val targetId: String,
    val callType: String,
    val scope: String,
    val groupId: String?,
    val action: String, // "ring" | "cancel"
)

data class CoWatchSyncEvent(
    val callId: String,
    val senderId: String,
    val senderUsername: String,
    val reelPostId: String?,
    val isPlaying: Boolean = true,
    val reactionEmoji: String? = null,
    val sentAtMs: Long = System.currentTimeMillis(),
)

data class CallCaptionBroadcastEvent(
    val callId: String,
    val senderId: String,
    val senderUsername: String,
    val langCode: String,
    val text: String,
    val isFinal: Boolean,
    val seq: Long,
    val sentAtMs: Long = System.currentTimeMillis(),
)

data class GroupCanvasBroadcastEvent(
    val groupId: String,
    val senderId: String,
    val senderUsername: String,
    val payloadJson: String,
    val sentAtMs: Long = System.currentTimeMillis(),
)

/**
 * Real-time database listener & ephemeral presence client speaking the Supabase Realtime
 * (Phoenix Channels v1) WebSocket protocol over OkHttp.
 *
 * 1. Subscribes to `postgres_changes` INSERT events on `public.dm_realtime_signals` filtered by
 *    `recipient_id=eq.<userId>` and `sender_id=eq.<userId>` for zero-PII instant DM sync.
 * 2. Joins a lightweight Phoenix Broadcast channel per active 1-on-1 conversation
 *    (`realtime:dm_typing:<sortedIds>`) for sub-second live typing indicators with zero DB writes.
 */
class SupabaseRealtimeClient(
    private val okHttpClient: OkHttpClient,
) {
    companion object {
        private const val TAG = "SupabaseRealtime"
        private const val DM_SIGNALS_TOPIC = "realtime:public:dm_realtime_signals"
        private const val HEARTBEAT_INTERVAL_MS = 25_000L
        private const val INITIAL_RECONNECT_MS = 2_000L
        private const val MAX_RECONNECT_MS = 30_000L

        fun typingTopicFor(userA: String, userB: String): String {
            val pair = listOf(userA.trim(), userB.trim()).sorted()
            return "realtime:dm_typing:${pair[0]}_${pair[1]}"
        }

        fun callRingTopicFor(userId: String): String = "realtime:call_ring:${userId.trim()}"

        fun coWatchTopicFor(callId: String): String = "realtime:cowatch:${callId.trim()}"

        fun groupCanvasTopicFor(groupId: String): String = "realtime:group_canvas:${groupId.trim()}"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refCounter = AtomicLong(1L)

    private val _connectionState = MutableStateFlow(RealtimeConnectionState.DISCONNECTED)
    val connectionState: StateFlow<RealtimeConnectionState> = _connectionState.asStateFlow()

    private val _dmSignals = MutableSharedFlow<DmRealtimeSignal>(extraBufferCapacity = 32)
    val dmSignals: SharedFlow<DmRealtimeSignal> = _dmSignals.asSharedFlow()

    private val _typingEvents = MutableSharedFlow<DmTypingEvent>(extraBufferCapacity = 32)
    val typingEvents: SharedFlow<DmTypingEvent> = _typingEvents.asSharedFlow()

    private val _callPings = MutableSharedFlow<CallRealtimePing>(extraBufferCapacity = 16)
    val callPings: SharedFlow<CallRealtimePing> = _callPings.asSharedFlow()

    private val _coWatchEvents = MutableSharedFlow<CoWatchSyncEvent>(extraBufferCapacity = 32)
    val coWatchEvents: SharedFlow<CoWatchSyncEvent> = _coWatchEvents.asSharedFlow()

    private val _callCaptions = MutableSharedFlow<CallCaptionBroadcastEvent>(extraBufferCapacity = 64)
    val callCaptions: SharedFlow<CallCaptionBroadcastEvent> = _callCaptions.asSharedFlow()

    private val _groupCanvasEvents = MutableSharedFlow<GroupCanvasBroadcastEvent>(extraBufferCapacity = 64)
    val groupCanvasEvents: SharedFlow<GroupCanvasBroadcastEvent> = _groupCanvasEvents.asSharedFlow()

    private val lock = Any()
    private var activeUserId: String? = null
    private var webSocket: WebSocket? = null
    private var activeTypingTopic: String? = null
    private var activeTypingJoinRef: String? = null
    private var activeCoWatchTopic: String? = null
    private var activeCoWatchJoinRef: String? = null
    private var activeGroupCanvasTopic: String? = null
    private var activeGroupCanvasJoinRef: String? = null
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var reconnectAttempt: Int = 0

    fun connectForUser(userId: String) {
        val cleanId = userId.trim()
        if (cleanId.isBlank()) {
            disconnect()
            return
        }
        synchronized(lock) {
            if (activeUserId == cleanId &&
                (_connectionState.value == RealtimeConnectionState.LIVE ||
                    _connectionState.value == RealtimeConnectionState.CONNECTING)
            ) {
                return
            }
            activeUserId = cleanId
            reconnectAttempt = 0
            reconnectJob?.cancel()
            reconnectJob = null
            openSocketLocked(cleanId, isReconnect = false)
        }
    }

    fun joinTypingChannel(currentUserId: String, partnerId: String) {
        if (currentUserId.isBlank() || partnerId.isBlank()) return
        val nextTopic = typingTopicFor(currentUserId, partnerId)
        synchronized(lock) {
            if (activeTypingTopic == nextTopic) return
            val ws = webSocket
            val prevTopic = activeTypingTopic
            if (prevTopic != null && ws != null) {
                sendLeaveFrameLocked(ws, prevTopic, activeTypingJoinRef)
            }
            activeTypingTopic = nextTopic
            activeTypingJoinRef = null
            if (ws != null && _connectionState.value == RealtimeConnectionState.LIVE) {
                sendTypingJoinFrameLocked(ws, nextTopic)
            }
        }
    }

    fun leaveTypingChannel() {
        synchronized(lock) {
            val prevTopic = activeTypingTopic ?: return
            val ws = webSocket
            if (ws != null) {
                sendLeaveFrameLocked(ws, prevTopic, activeTypingJoinRef)
            }
            activeTypingTopic = null
            activeTypingJoinRef = null
        }
    }

    fun sendTypingStatus(currentUserId: String, partnerId: String, isTyping: Boolean) {
        if (currentUserId.isBlank() || partnerId.isBlank()) return
        val topic = typingTopicFor(currentUserId, partnerId)
        synchronized(lock) {
            val ws = webSocket ?: return
            if (activeTypingTopic != topic) {
                val prev = activeTypingTopic
                if (prev != null) {
                    sendLeaveFrameLocked(ws, prev, activeTypingJoinRef)
                }
                activeTypingTopic = topic
                sendTypingJoinFrameLocked(ws, topic)
            }
            val innerPayload = JSONObject().apply {
                put("sender_id", currentUserId)
                put("partner_id", partnerId)
                put("is_typing", isTyping)
            }
            val broadcastPayload = JSONObject().apply {
                put("type", "broadcast")
                put("event", "typing")
                put("payload", innerPayload)
            }
            val frame = JSONObject().apply {
                put("topic", topic)
                put("event", "broadcast")
                put("payload", broadcastPayload)
                put("ref", refCounter.getAndIncrement().toString())
                activeTypingJoinRef?.let { put("join_ref", it) }
            }
            ws.send(frame.toString())
        }
    }

    fun sendCallPing(
        targetUserId: String,
        callId: String,
        callerId: String,
        callerUsername: String,
        callType: String,
        scope: String,
        groupId: String? = null,
        action: String = "ring",
    ) {
        val cleanTarget = targetUserId.trim()
        if (cleanTarget.isBlank() || callId.isBlank()) return
        val topic = callRingTopicFor(cleanTarget)
        val joinRef = synchronized(lock) {
            val ws = webSocket ?: return
            val ref = sendCallRingJoinFrameLocked(ws, topic)
            val innerPayload = JSONObject().apply {
                put("call_id", callId)
                put("caller_id", callerId)
                put("caller_username", callerUsername)
                put("target_id", cleanTarget)
                put("call_type", callType)
                put("scope", scope)
                put("group_id", groupId.orEmpty())
                put("action", action)
            }
            val broadcastPayload = JSONObject().apply {
                put("type", "broadcast")
                put("event", "call_ring")
                put("payload", innerPayload)
            }
            val frame = JSONObject().apply {
                put("topic", topic)
                put("event", "broadcast")
                put("payload", broadcastPayload)
                put("ref", refCounter.getAndIncrement().toString())
                put("join_ref", ref)
            }
            ws.send(frame.toString())
            ref
        }
        this@SupabaseRealtimeClient.scope.launch {
            delay(2_500L)
            synchronized(lock) {
                val ws = webSocket ?: return@synchronized
                if (cleanTarget != activeUserId) {
                    sendLeaveFrameLocked(ws, topic, joinRef)
                }
            }
        }
    }

    fun joinCoWatchChannel(callId: String) {
        if (callId.isBlank()) return
        val nextTopic = coWatchTopicFor(callId)
        synchronized(lock) {
            if (activeCoWatchTopic == nextTopic) return
            val ws = webSocket
            val prevTopic = activeCoWatchTopic
            if (prevTopic != null && ws != null) {
                sendLeaveFrameLocked(ws, prevTopic, activeCoWatchJoinRef)
            }
            activeCoWatchTopic = nextTopic
            activeCoWatchJoinRef = null
            if (ws != null && _connectionState.value == RealtimeConnectionState.LIVE) {
                activeCoWatchJoinRef = sendCallRingJoinFrameLocked(ws, nextTopic)
            }
        }
    }

    fun leaveCoWatchChannel() {
        synchronized(lock) {
            val prevTopic = activeCoWatchTopic ?: return
            val ws = webSocket
            if (ws != null) {
                sendLeaveFrameLocked(ws, prevTopic, activeCoWatchJoinRef)
            }
            activeCoWatchTopic = null
            activeCoWatchJoinRef = null
        }
    }

    fun sendCoWatchEvent(event: CoWatchSyncEvent) {
        if (event.callId.isBlank()) return
        val topic = coWatchTopicFor(event.callId)
        synchronized(lock) {
            val ws = webSocket ?: return
            if (activeCoWatchTopic != topic) {
                val prev = activeCoWatchTopic
                if (prev != null) {
                    sendLeaveFrameLocked(ws, prev, activeCoWatchJoinRef)
                }
                activeCoWatchTopic = topic
                activeCoWatchJoinRef = sendCallRingJoinFrameLocked(ws, topic)
            } else if (activeCoWatchJoinRef == null) {
                activeCoWatchJoinRef = sendCallRingJoinFrameLocked(ws, topic)
            }
            val innerPayload = JSONObject().apply {
                put("call_id", event.callId)
                put("sender_id", event.senderId)
                put("sender_username", event.senderUsername)
                put("reel_post_id", event.reelPostId.orEmpty())
                put("is_playing", event.isPlaying)
                put("reaction_emoji", event.reactionEmoji.orEmpty())
                put("sent_at_ms", event.sentAtMs)
            }
            val broadcastPayload = JSONObject().apply {
                put("type", "broadcast")
                put("event", "cowatch")
                put("payload", innerPayload)
            }
            val frame = JSONObject().apply {
                put("topic", topic)
                put("event", "broadcast")
                put("payload", broadcastPayload)
                put("ref", refCounter.getAndIncrement().toString())
                activeCoWatchJoinRef?.let { put("join_ref", it) }
            }
            ws.send(frame.toString())
        }
    }

    fun sendCallCaption(event: CallCaptionBroadcastEvent) {
        if (event.callId.isBlank() || event.text.isBlank()) return
        val topic = coWatchTopicFor(event.callId)
        synchronized(lock) {
            val ws = webSocket ?: return
            if (activeCoWatchTopic != topic) {
                val prev = activeCoWatchTopic
                if (prev != null) {
                    sendLeaveFrameLocked(ws, prev, activeCoWatchJoinRef)
                }
                activeCoWatchTopic = topic
                activeCoWatchJoinRef = sendCallRingJoinFrameLocked(ws, topic)
            } else if (activeCoWatchJoinRef == null) {
                activeCoWatchJoinRef = sendCallRingJoinFrameLocked(ws, topic)
            }
            val innerPayload = JSONObject().apply {
                put("call_id", event.callId)
                put("sender_id", event.senderId)
                put("sender_username", event.senderUsername)
                put("lang_code", event.langCode)
                put("text", event.text)
                put("is_final", event.isFinal)
                put("seq", event.seq)
                put("sent_at_ms", event.sentAtMs)
            }
            val broadcastPayload = JSONObject().apply {
                put("type", "broadcast")
                put("event", "call_caption")
                put("payload", innerPayload)
            }
            val frame = JSONObject().apply {
                put("topic", topic)
                put("event", "broadcast")
                put("payload", broadcastPayload)
                put("ref", refCounter.getAndIncrement().toString())
                activeCoWatchJoinRef?.let { put("join_ref", it) }
            }
            ws.send(frame.toString())
        }
    }

    fun joinGroupCanvasChannel(groupId: String) {
        if (groupId.isBlank()) return
        val nextTopic = groupCanvasTopicFor(groupId)
        synchronized(lock) {
            if (activeGroupCanvasTopic == nextTopic) return
            val ws = webSocket
            val prevTopic = activeGroupCanvasTopic
            if (prevTopic != null && ws != null) {
                sendLeaveFrameLocked(ws, prevTopic, activeGroupCanvasJoinRef)
            }
            activeGroupCanvasTopic = nextTopic
            activeGroupCanvasJoinRef = null
            if (ws != null && _connectionState.value == RealtimeConnectionState.LIVE) {
                activeGroupCanvasJoinRef = sendCallRingJoinFrameLocked(ws, nextTopic)
            }
        }
    }

    fun leaveGroupCanvasChannel() {
        synchronized(lock) {
            val prevTopic = activeGroupCanvasTopic ?: return
            val ws = webSocket
            if (ws != null) {
                sendLeaveFrameLocked(ws, prevTopic, activeGroupCanvasJoinRef)
            }
            activeGroupCanvasTopic = null
            activeGroupCanvasJoinRef = null
        }
    }

    fun sendGroupCanvasEvent(
        groupId: String,
        senderId: String,
        senderUsername: String,
        payloadJson: String,
    ) {
        if (groupId.isBlank() || payloadJson.isBlank()) return
        val topic = groupCanvasTopicFor(groupId)
        synchronized(lock) {
            val ws = webSocket ?: return
            if (activeGroupCanvasTopic != topic) {
                val prev = activeGroupCanvasTopic
                if (prev != null) {
                    sendLeaveFrameLocked(ws, prev, activeGroupCanvasJoinRef)
                }
                activeGroupCanvasTopic = topic
                activeGroupCanvasJoinRef = sendCallRingJoinFrameLocked(ws, topic)
            } else if (activeGroupCanvasJoinRef == null) {
                activeGroupCanvasJoinRef = sendCallRingJoinFrameLocked(ws, topic)
            }
            val nowMs = System.currentTimeMillis()
            val innerPayload = JSONObject().apply {
                put("group_id", groupId)
                put("sender_id", senderId)
                put("sender_username", senderUsername)
                put("payload_json", payloadJson)
                put("sent_at_ms", nowMs)
            }
            val broadcastPayload = JSONObject().apply {
                put("type", "broadcast")
                put("event", "group_canvas")
                put("payload", innerPayload)
            }
            val frame = JSONObject().apply {
                put("topic", topic)
                put("event", "broadcast")
                put("payload", broadcastPayload)
                put("ref", refCounter.getAndIncrement().toString())
                activeGroupCanvasJoinRef?.let { put("join_ref", it) }
            }
            ws.send(frame.toString())
        }
    }

    fun disconnect() {
        synchronized(lock) {
            activeUserId = null
            activeTypingTopic = null
            activeTypingJoinRef = null
            activeCoWatchTopic = null
            activeCoWatchJoinRef = null
            activeGroupCanvasTopic = null
            activeGroupCanvasJoinRef = null
            reconnectAttempt = 0
            heartbeatJob?.cancel()
            heartbeatJob = null
            reconnectJob?.cancel()
            reconnectJob = null
            val existing = webSocket
            webSocket = null
            existing?.close(1000, "Session ended")
            _connectionState.value = RealtimeConnectionState.DISCONNECTED
        }
    }

    private fun openSocketLocked(userId: String, isReconnect: Boolean) {
        heartbeatJob?.cancel()
        heartbeatJob = null
        webSocket?.cancel()
        webSocket = null
        activeTypingJoinRef = null

        val url = SupabaseConfig.realtimeWebSocketUrl
        if (url.isNullOrBlank()) {
            _connectionState.value = RealtimeConnectionState.DISCONNECTED
            return
        }

        _connectionState.value = if (isReconnect) {
            RealtimeConnectionState.RECONNECTING
        } else {
            RealtimeConnectionState.CONNECTING
        }

        val request = Request.Builder()
            .url(url)
            .build()

        val listener = object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                synchronized(lock) {
                    if (webSocket !== ws || activeUserId != userId) {
                        ws.close(1000, "Stale socket")
                        return
                    }
                    reconnectAttempt = 0
                    sendDmSignalsJoinFrameLocked(ws, userId)
                    sendCallRingJoinFrameLocked(ws, callRingTopicFor(userId))
                    activeTypingTopic?.let { topic ->
                        sendTypingJoinFrameLocked(ws, topic)
                    }
                    activeCoWatchTopic?.let { topic ->
                        activeCoWatchJoinRef = sendCallRingJoinFrameLocked(ws, topic)
                    }
                    activeGroupCanvasTopic?.let { topic ->
                        activeGroupCanvasJoinRef = sendCallRingJoinFrameLocked(ws, topic)
                    }
                    startHeartbeatLocked(ws)
                }
            }

            override fun onMessage(ws: WebSocket, text: String) {
                handleFrame(ws, userId, text)
            }

            override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                ws.close(1000, null)
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                scheduleReconnectIfCurrent(ws, userId)
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "Realtime socket failure: ${t.message}")
                scheduleReconnectIfCurrent(ws, userId)
            }
        }

        webSocket = okHttpClient.newWebSocket(request, listener)
    }

    private fun sendDmSignalsJoinFrameLocked(ws: WebSocket, userId: String) {
        val nextRef = refCounter.getAndIncrement().toString()

        val incomingFilter = JSONObject().apply {
            put("event", "INSERT")
            put("schema", "public")
            put("table", "dm_realtime_signals")
            put("filter", "recipient_id=eq.$userId")
        }
        val outgoingFilter = JSONObject().apply {
            put("event", "INSERT")
            put("schema", "public")
            put("table", "dm_realtime_signals")
            put("filter", "sender_id=eq.$userId")
        }

        val postgresChanges = JSONArray().apply {
            put(incomingFilter)
            put(outgoingFilter)
        }
        val config = JSONObject().apply {
            put("broadcast", JSONObject().put("self", false))
            put("presence", JSONObject().put("key", ""))
            put("postgres_changes", postgresChanges)
        }
        val payload = JSONObject().apply {
            put("config", config)
            if (SupabaseConfig.anonKey.isNotBlank()) {
                put("access_token", SupabaseConfig.anonKey)
            }
        }
        val frame = JSONObject().apply {
            put("topic", DM_SIGNALS_TOPIC)
            put("event", "phx_join")
            put("payload", payload)
            put("ref", nextRef)
            put("join_ref", nextRef)
        }
        ws.send(frame.toString())
    }

    private fun sendTypingJoinFrameLocked(ws: WebSocket, topic: String) {
        val nextRef = refCounter.getAndIncrement().toString()
        activeTypingJoinRef = nextRef
        val config = JSONObject().apply {
            put("broadcast", JSONObject().apply {
                put("self", false)
                put("ack", false)
            })
            put("presence", JSONObject().put("key", ""))
        }
        val payload = JSONObject().apply {
            put("config", config)
            if (SupabaseConfig.anonKey.isNotBlank()) {
                put("access_token", SupabaseConfig.anonKey)
            }
        }
        val frame = JSONObject().apply {
            put("topic", topic)
            put("event", "phx_join")
            put("payload", payload)
            put("ref", nextRef)
            put("join_ref", nextRef)
        }
        ws.send(frame.toString())
    }

    private fun sendCallRingJoinFrameLocked(ws: WebSocket, topic: String): String {
        val nextRef = refCounter.getAndIncrement().toString()
        val config = JSONObject().apply {
            put("broadcast", JSONObject().apply {
                put("self", false)
                put("ack", false)
            })
            put("presence", JSONObject().put("key", ""))
        }
        val payload = JSONObject().apply {
            put("config", config)
            if (SupabaseConfig.anonKey.isNotBlank()) {
                put("access_token", SupabaseConfig.anonKey)
            }
        }
        val frame = JSONObject().apply {
            put("topic", topic)
            put("event", "phx_join")
            put("payload", payload)
            put("ref", nextRef)
            put("join_ref", nextRef)
        }
        ws.send(frame.toString())
        return nextRef
    }

    private fun sendLeaveFrameLocked(ws: WebSocket, topic: String, joinRef: String?) {
        val frame = JSONObject().apply {
            put("topic", topic)
            put("event", "phx_leave")
            put("payload", JSONObject())
            put("ref", refCounter.getAndIncrement().toString())
            if (joinRef != null) put("join_ref", joinRef)
        }
        ws.send(frame.toString())
    }

    private fun startHeartbeatLocked(ws: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive) {
                delay(HEARTBEAT_INTERVAL_MS)
                val stillActive = synchronized(lock) { webSocket === ws && activeUserId != null }
                if (!stillActive) break
                val hb = JSONObject().apply {
                    put("topic", "phoenix")
                    put("event", "heartbeat")
                    put("payload", JSONObject())
                    put("ref", refCounter.getAndIncrement().toString())
                }
                ws.send(hb.toString())
            }
        }
    }

    private fun handleFrame(ws: WebSocket, userId: String, rawText: String) {
        val json = runCatching { JSONObject(rawText) }.getOrNull() ?: return
        val event = json.optString("event")
        val topic = json.optString("topic")

        when (event) {
            "phx_reply" -> {
                if (topic == DM_SIGNALS_TOPIC) {
                    val status = json.optJSONObject("payload")?.optString("status")
                    if (status == "ok") {
                        synchronized(lock) {
                            if (webSocket === ws && activeUserId == userId) {
                                _connectionState.value = RealtimeConnectionState.LIVE
                                // Ensure typing channel joins once connection is confirmed LIVE
                                val typingTopic = activeTypingTopic
                                if (typingTopic != null && activeTypingJoinRef == null) {
                                    sendTypingJoinFrameLocked(ws, typingTopic)
                                }
                            }
                        }
                    } else if (status == "error") {
                        Log.w(TAG, "Realtime join rejected: $rawText")
                        synchronized(lock) {
                            if (webSocket === ws && activeUserId == userId) {
                                _connectionState.value = RealtimeConnectionState.RECONNECTING
                            }
                        }
                    }
                }
            }

            "system" -> {
                val status = json.optJSONObject("payload")?.optString("status")
                if (status == "ok" && topic == DM_SIGNALS_TOPIC) {
                    synchronized(lock) {
                        if (webSocket === ws && activeUserId == userId) {
                            _connectionState.value = RealtimeConnectionState.LIVE
                        }
                    }
                }
            }

            "broadcast" -> {
                val payload = json.optJSONObject("payload") ?: return
                val broadcastEvent = payload.optString("event")
                if (broadcastEvent == "typing") {
                    val inner = payload.optJSONObject("payload") ?: return
                    val senderId = inner.optString("sender_id")
                    val partnerId = inner.optString("partner_id")
                    val isTyping = inner.optBoolean("is_typing", false)
                    if (senderId.isNotBlank() && senderId != userId) {
                        _typingEvents.tryEmit(
                            DmTypingEvent(
                                senderId = senderId,
                                partnerId = partnerId,
                                isTyping = isTyping,
                            ),
                        )
                    }
                } else if (broadcastEvent == "call_ring") {
                    val inner = payload.optJSONObject("payload") ?: return
                    val callId = inner.optString("call_id")
                    val callerId = inner.optString("caller_id")
                    val callerUsername = inner.optString("caller_username").ifBlank { "user" }
                    val targetId = inner.optString("target_id")
                    val callType = inner.optString("call_type").ifBlank { "audio" }
                    val scope = inner.optString("scope").ifBlank { "direct" }
                    val groupId = inner.optString("group_id").takeIf { it.isNotBlank() }
                    val action = inner.optString("action").ifBlank { "ring" }
                    if (callId.isNotBlank() && callerId != userId && (targetId.isBlank() || targetId == userId)) {
                        _callPings.tryEmit(
                            CallRealtimePing(
                                callId = callId,
                                callerId = callerId,
                                callerUsername = callerUsername,
                                targetId = targetId,
                                callType = callType,
                                scope = scope,
                                groupId = groupId,
                                action = action,
                            ),
                        )
                    }
                } else if (broadcastEvent == "cowatch") {
                    val inner = payload.optJSONObject("payload") ?: return
                    val callId = inner.optString("call_id")
                    val senderId = inner.optString("sender_id")
                    val senderUsername = inner.optString("sender_username").ifBlank { "friend" }
                    val reelPostId = inner.optString("reel_post_id").takeIf { it.isNotBlank() }
                    val isPlaying = inner.optBoolean("is_playing", true)
                    val reactionEmoji = inner.optString("reaction_emoji").takeIf { it.isNotBlank() }
                    val sentAtMs = inner.optLong("sent_at_ms", System.currentTimeMillis())
                    if (callId.isNotBlank() && senderId != userId) {
                        _coWatchEvents.tryEmit(
                            CoWatchSyncEvent(
                                callId = callId,
                                senderId = senderId,
                                senderUsername = senderUsername,
                                reelPostId = reelPostId,
                                isPlaying = isPlaying,
                                reactionEmoji = reactionEmoji,
                                sentAtMs = sentAtMs,
                            ),
                        )
                    }
                } else if (broadcastEvent == "call_caption") {
                    val inner = payload.optJSONObject("payload") ?: return
                    val callId = inner.optString("call_id")
                    val senderId = inner.optString("sender_id")
                    val senderUsername = inner.optString("sender_username").ifBlank { "friend" }
                    val langCode = inner.optString("lang_code").ifBlank { "en" }
                    val captionText = inner.optString("text")
                    val isFinal = inner.optBoolean("is_final", false)
                    val seq = inner.optLong("seq", 0L)
                    val sentAtMs = inner.optLong("sent_at_ms", System.currentTimeMillis())
                    if (callId.isNotBlank() && captionText.isNotBlank() && senderId != userId) {
                        _callCaptions.tryEmit(
                            CallCaptionBroadcastEvent(
                                callId = callId,
                                senderId = senderId,
                                senderUsername = senderUsername,
                                langCode = langCode,
                                text = captionText,
                                isFinal = isFinal,
                                seq = seq,
                                sentAtMs = sentAtMs,
                            ),
                        )
                    }
                } else if (broadcastEvent == "group_canvas") {
                    val inner = payload.optJSONObject("payload") ?: return
                    val groupId = inner.optString("group_id")
                    val senderId = inner.optString("sender_id")
                    val senderUsername = inner.optString("sender_username").ifBlank { "friend" }
                    val payloadJson = inner.optString("payload_json")
                    val sentAtMs = inner.optLong("sent_at_ms", System.currentTimeMillis())
                    if (groupId.isNotBlank() && payloadJson.isNotBlank() && senderId != userId) {
                        _groupCanvasEvents.tryEmit(
                            GroupCanvasBroadcastEvent(
                                groupId = groupId,
                                senderId = senderId,
                                senderUsername = senderUsername,
                                payloadJson = payloadJson,
                                sentAtMs = sentAtMs,
                            ),
                        )
                    }
                }
            }

            "postgres_changes" -> {
                val payload = json.optJSONObject("payload") ?: return
                val data = payload.optJSONObject("data") ?: return
                val record = data.optJSONObject("record") ?: return
                val eventType = record.optString("event_type").ifBlank { "message" }
                val senderId = record.optString("sender_id")
                val recipientId = record.optString("recipient_id")
                val messageId = record.optString("message_id")
                if (senderId.isNotBlank() && recipientId.isNotBlank()) {
                    val signal = DmRealtimeSignal(
                        eventType = eventType,
                        senderId = senderId,
                        recipientId = recipientId,
                        messageId = messageId,
                    )
                    if (signal.involvesUser(userId)) {
                        _dmSignals.tryEmit(signal)
                    }
                }
            }

            "phx_error", "phx_close" -> {
                if (topic == DM_SIGNALS_TOPIC) {
                    scheduleReconnectIfCurrent(ws, userId)
                }
            }
        }
    }

    private fun scheduleReconnectIfCurrent(ws: WebSocket, userId: String) {
        synchronized(lock) {
            if (webSocket !== ws || activeUserId != userId) return
            webSocket = null
            activeTypingJoinRef = null
            heartbeatJob?.cancel()
            heartbeatJob = null
            _connectionState.value = RealtimeConnectionState.RECONNECTING

            val delayMs = min(
                MAX_RECONNECT_MS,
                INITIAL_RECONNECT_MS * (1L shl reconnectAttempt.coerceAtMost(4)),
            )
            reconnectAttempt = (reconnectAttempt + 1).coerceAtMost(5)

            reconnectJob?.cancel()
            reconnectJob = scope.launch {
                delay(delayMs)
                synchronized(lock) {
                    if (activeUserId == userId && webSocket == null) {
                        openSocketLocked(userId, isReconnect = true)
                    }
                }
            }
        }
    }
}
