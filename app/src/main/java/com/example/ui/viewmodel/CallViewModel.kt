package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import android.util.Log
import com.example.data.CallCaptionBroadcastEvent
import com.example.data.CoWatchSyncEvent
import com.example.data.MonogramRepository
import com.example.data.SupabaseRealtimeClient
import com.example.domain.AppResult
import com.example.domain.CallParticipantInfo
import com.example.domain.CallScope
import com.example.domain.CallSessionInfo
import com.example.domain.CallSignalEvent
import com.example.domain.CallType
import com.example.domain.CoWatchReactionBurst
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class ActiveCallUi(
    val callId: String,
    val scope: CallScope,
    val callType: CallType,
    val title: String,
    val avatarUrl: String?,
    val groupId: String? = null,
    val isOutgoing: Boolean = false,
)

data class CallUiState(
    val incomingCall: CallSessionInfo? = null,
    val activeCall: ActiveCallUi? = null,
    val activeGroupCalls: Map<String, CallSessionInfo> = emptyMap(),
    val participants: List<CallParticipantInfo> = emptyList(),
    val isMuted: Boolean = false,
    val isCameraEnabled: Boolean = true,
    val isSpeakerOn: Boolean = false,
    val hasRemoteVideo: Boolean = false,
    val elapsedSeconds: Long = 0L,
    val connectionStatus: String = "Ringing…",
    val errorMessage: String? = null,
    val isCoWatching: Boolean = false,
    val coWatchReelPostId: String? = null,
    val coWatchIsPlaying: Boolean = true,
    val coWatchSyncedBy: String? = null,
    val coWatchReactions: List<CoWatchReactionBurst> = emptyList(),
)

class CallViewModel(
    private val repository: MonogramRepository,
    private val realtimeClient: SupabaseRealtimeClient? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CallUiState())
    val uiState: StateFlow<CallUiState> = _uiState.asStateFlow()

    private val _incomingSignals = MutableSharedFlow<CallSignalEvent>(extraBufferCapacity = 64)
    val incomingSignals: SharedFlow<CallSignalEvent> = _incomingSignals.asSharedFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _callCaptions = MutableSharedFlow<CallCaptionBroadcastEvent>(extraBufferCapacity = 64)
    val callCaptions: SharedFlow<CallCaptionBroadcastEvent> = _callCaptions.asSharedFlow()

    private val dismissedCallIds = mutableSetOf<String>()
    private val pendingDirectTargetByCallId = mutableMapOf<String, String>()
    private var lastSignalId: Long = 0L
    private var activeCallPollingJob: Job? = null
    private var timerJob: Job? = null
    private var currentUserId: String = ""
    private var currentUsername: String = ""
    private var lastNotifiedCallId: String? = null
    private var lastPollErrorMessage: String? = null

    init {
        realtimeClient?.let { client ->
            viewModelScope.launch {
                client.callPings.collect { ping ->
                    val uid = currentUserId
                    if (uid.isBlank()) return@collect
                    if (ping.targetId.isNotBlank() && ping.targetId != uid) return@collect
                    if (ping.callerId == uid) return@collect

                    if (ping.action.equals("cancel", ignoreCase = true)) {
                        dismissedCallIds.add(ping.callId)
                        repository.clearIncomingCallNotification(ping.callId)
                        if (lastNotifiedCallId == ping.callId) lastNotifiedCallId = null
                        _uiState.update { state ->
                            if (state.incomingCall?.callId == ping.callId) {
                                state.copy(incomingCall = null)
                            } else {
                                state
                            }
                        }
                        return@collect
                    }

                    if (ping.callId in dismissedCallIds || _uiState.value.activeCall?.callId == ping.callId) {
                        return@collect
                    }

                    val previewCall = CallSessionInfo(
                        callId = ping.callId,
                        scope = CallScope.fromWire(ping.scope),
                        callType = CallType.fromWire(ping.callType),
                        callerId = ping.callerId,
                        callerUsername = ping.callerUsername.ifBlank { "user" },
                        callerAvatarUrl = null,
                        groupId = ping.groupId,
                        groupName = null,
                        status = "ringing",
                        myState = "ringing",
                        participantCount = 1,
                        createdAt = "",
                    )
                    if (_uiState.value.activeCall == null && _uiState.value.incomingCall == null) {
                        _uiState.update { it.copy(incomingCall = previewCall) }
                        if (lastNotifiedCallId != previewCall.callId) {
                            lastNotifiedCallId = previewCall.callId
                            repository.notifyIncomingCall(uid, previewCall)
                        }
                    }
                    pollIncomingCallsOnce(uid)
                }
            }
            viewModelScope.launch {
                client.coWatchEvents.collect { evt ->
                    val activeCall = _uiState.value.activeCall ?: return@collect
                    if (evt.callId != activeCall.callId) return@collect
                    if (evt.senderId == currentUserId) return@collect

                    val burst = evt.reactionEmoji?.takeIf { it.isNotBlank() }?.let { emoji ->
                        CoWatchReactionBurst(
                            id = UUID.randomUUID().toString(),
                            emoji = emoji,
                            senderUsername = evt.senderUsername,
                            timestampMs = evt.sentAtMs,
                        )
                    }
                    _uiState.update { state ->
                        state.copy(
                            isCoWatching = true,
                            coWatchReelPostId = evt.reelPostId ?: state.coWatchReelPostId,
                            coWatchIsPlaying = evt.isPlaying,
                            coWatchSyncedBy = evt.senderUsername,
                            coWatchReactions = if (burst != null) {
                                (state.coWatchReactions + burst).takeLast(12)
                            } else {
                                state.coWatchReactions
                            },
                        )
                    }
                    if (burst != null) {
                        scheduleReactionPrune(burst.id)
                    }
                }
            }
            viewModelScope.launch {
                client.callCaptions.collect { evt ->
                    val activeCall = _uiState.value.activeCall ?: return@collect
                    if (evt.callId != activeCall.callId) return@collect
                    if (evt.senderId == currentUserId) return@collect
                    _callCaptions.tryEmit(evt)
                }
            }
        }
    }

    private fun scheduleReactionPrune(reactionId: String) {
        viewModelScope.launch {
            delay(2_600L)
            _uiState.update { state ->
                state.copy(coWatchReactions = state.coWatchReactions.filterNot { it.id == reactionId })
            }
        }
    }

    fun enterCoWatchMode(initialReelPostId: String? = null) {
        val active = _uiState.value.activeCall ?: return
        realtimeClient?.joinCoWatchChannel(active.callId)
        _uiState.update { state ->
            state.copy(
                isCoWatching = true,
                coWatchReelPostId = initialReelPostId ?: state.coWatchReelPostId,
                coWatchSyncedBy = currentUsername.ifBlank { null },
            )
        }
        if (!initialReelPostId.isNullOrBlank()) {
            broadcastCoWatchReel(initialReelPostId, isPlaying = true)
        }
    }

    fun exitCoWatchMode() {
        _uiState.update { state ->
            state.copy(
                isCoWatching = false,
                coWatchReactions = emptyList(),
            )
        }
    }

    fun broadcastCoWatchReel(postId: String, isPlaying: Boolean = true) {
        val active = _uiState.value.activeCall ?: return
        if (!_uiState.value.isCoWatching) return
        _uiState.update {
            it.copy(
                coWatchReelPostId = postId,
                coWatchIsPlaying = isPlaying,
                coWatchSyncedBy = currentUsername.ifBlank { "you" },
            )
        }
        realtimeClient?.sendCoWatchEvent(
            CoWatchSyncEvent(
                callId = active.callId,
                senderId = currentUserId,
                senderUsername = currentUsername.ifBlank { "friend" },
                reelPostId = postId,
                isPlaying = isPlaying,
            ),
        )
    }

    fun sendCoWatchReaction(emoji: String) {
        val active = _uiState.value.activeCall ?: return
        val burst = CoWatchReactionBurst(
            id = UUID.randomUUID().toString(),
            emoji = emoji,
            senderUsername = currentUsername.ifBlank { "you" },
        )
        _uiState.update { state ->
            state.copy(coWatchReactions = (state.coWatchReactions + burst).takeLast(12))
        }
        scheduleReactionPrune(burst.id)
        realtimeClient?.sendCoWatchEvent(
            CoWatchSyncEvent(
                callId = active.callId,
                senderId = currentUserId,
                senderUsername = currentUsername.ifBlank { "friend" },
                reelPostId = _uiState.value.coWatchReelPostId,
                isPlaying = _uiState.value.coWatchIsPlaying,
                reactionEmoji = emoji,
            ),
        )
    }

    fun sendCallCaption(langCode: String, text: String, isFinal: Boolean, seq: Long) {
        val active = _uiState.value.activeCall ?: return
        val clean = text.trim()
        if (clean.isBlank()) return
        realtimeClient?.sendCallCaption(
            CallCaptionBroadcastEvent(
                callId = active.callId,
                senderId = currentUserId,
                senderUsername = currentUsername.ifBlank { "friend" },
                langCode = langCode,
                text = clean,
                isFinal = isFinal,
                seq = seq,
            ),
        )
    }

    fun setCurrentUser(userId: String, username: String = "") {
        if (username.isNotBlank()) currentUsername = username
        if (currentUserId != userId) {
            currentUserId = userId
            if (userId.isBlank()) {
                stopActiveCallLoops()
                lastNotifiedCallId?.let { repository.clearIncomingCallNotification(it) }
                lastNotifiedCallId = null
                lastPollErrorMessage = null
                _uiState.value = CallUiState()
                dismissedCallIds.clear()
                pendingDirectTargetByCallId.clear()
            }
        }
    }

    fun setCurrentUserId(userId: String) {
        setCurrentUser(userId)
    }

    suspend fun pollIncomingCallsOnce(expectedUserId: String) {
        if (expectedUserId.isBlank()) return
        currentUserId = expectedUserId
        when (val res = repository.pollIncomingAndActiveCalls()) {
            is AppResult.Success -> {
                lastPollErrorMessage = null
                val calls = res.data
                val activeCallId = _uiState.value.activeCall?.callId

                val groupMap = calls
                    .filter { it.scope == CallScope.GROUP && it.groupId != null && it.status != "ended" }
                    .associateBy { it.groupId!! }

                val ringing = calls.firstOrNull { call ->
                    call.callId != activeCallId &&
                        call.callId !in dismissedCallIds &&
                        call.callerId != expectedUserId &&
                        call.myState == "ringing" &&
                        call.status != "ended"
                }

                if (ringing != null && _uiState.value.activeCall == null) {
                    if (lastNotifiedCallId != ringing.callId) {
                        lastNotifiedCallId?.let { repository.clearIncomingCallNotification(it) }
                        lastNotifiedCallId = ringing.callId
                        repository.notifyIncomingCall(expectedUserId, ringing)
                    }
                } else {
                    lastNotifiedCallId?.let { prevId ->
                        repository.clearIncomingCallNotification(prevId)
                        lastNotifiedCallId = null
                    }
                }

                _uiState.update { state ->
                    state.copy(
                        activeGroupCalls = groupMap,
                        incomingCall = if (state.activeCall != null) null else ringing,
                    )
                }
            }
            is AppResult.Error -> {
                Log.w("CallViewModel", "pollIncomingCallsOnce error: ${res.message}")
                if (!res.isOffline && res.message.isNotBlank() && res.message != lastPollErrorMessage) {
                    lastPollErrorMessage = res.message
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun startDirectCall(
        recipientId: String,
        recipientUsername: String,
        recipientAvatarUrl: String?,
        callType: CallType,
    ) {
        if (_uiState.value.activeCall != null) return
        viewModelScope.launch {
            when (val res = repository.startCallSession(
                scope = CallScope.DIRECT,
                callType = callType,
                recipientId = recipientId,
            )) {
                is AppResult.Success -> {
                    pendingDirectTargetByCallId[res.data.callId] = recipientId
                    realtimeClient?.sendCallPing(
                        targetUserId = recipientId,
                        callId = res.data.callId,
                        callerId = currentUserId,
                        callerUsername = currentUsername.ifBlank { res.data.callerUsername },
                        callType = callType.wireValue,
                        scope = CallScope.DIRECT.wireValue,
                        action = "ring",
                    )
                    enterActiveCall(
                        ActiveCallUi(
                            callId = res.data.callId,
                            scope = CallScope.DIRECT,
                            callType = callType,
                            title = "@$recipientUsername",
                            avatarUrl = recipientAvatarUrl,
                            isOutgoing = true,
                        ),
                    )
                }
                is AppResult.Error -> {
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun startOrJoinGroupCall(
        groupId: String,
        groupName: String,
        callType: CallType,
    ) {
        if (_uiState.value.activeCall != null) return
        val existing = _uiState.value.activeGroupCalls[groupId]
        if (existing != null) {
            joinExistingGroupCall(existing)
            return
        }
        viewModelScope.launch {
            when (val res = repository.startCallSession(
                scope = CallScope.GROUP,
                callType = callType,
                groupId = groupId,
            )) {
                is AppResult.Success -> {
                    enterActiveCall(
                        ActiveCallUi(
                            callId = res.data.callId,
                            scope = CallScope.GROUP,
                            callType = res.data.callType,
                            title = groupName.ifBlank { res.data.displayTitle },
                            avatarUrl = null,
                            groupId = groupId,
                            isOutgoing = true,
                        ),
                    )
                }
                is AppResult.Error -> {
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun joinExistingGroupCall(call: CallSessionInfo) {
        if (_uiState.value.activeCall != null) return
        viewModelScope.launch {
            when (val res = repository.respondToCall(call.callId, accept = true)) {
                is AppResult.Success -> {
                    enterActiveCall(
                        ActiveCallUi(
                            callId = call.callId,
                            scope = CallScope.GROUP,
                            callType = call.callType,
                            title = call.displayTitle,
                            avatarUrl = null,
                            groupId = call.groupId,
                            isOutgoing = false,
                        ),
                    )
                }
                is AppResult.Error -> {
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun acceptIncomingCall() {
        val incoming = _uiState.value.incomingCall ?: return
        repository.clearIncomingCallNotification(incoming.callId)
        if (lastNotifiedCallId == incoming.callId) lastNotifiedCallId = null
        viewModelScope.launch {
            when (val res = repository.respondToCall(incoming.callId, accept = true)) {
                is AppResult.Success -> {
                    enterActiveCall(
                        ActiveCallUi(
                            callId = incoming.callId,
                            scope = incoming.scope,
                            callType = incoming.callType,
                            title = incoming.displayTitle,
                            avatarUrl = incoming.callerAvatarUrl,
                            groupId = incoming.groupId,
                            isOutgoing = false,
                        ),
                    )
                }
                is AppResult.Error -> {
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun declineIncomingCall() {
        val incoming = _uiState.value.incomingCall ?: return
        dismissedCallIds.add(incoming.callId)
        repository.clearIncomingCallNotification(incoming.callId)
        if (lastNotifiedCallId == incoming.callId) lastNotifiedCallId = null
        _uiState.update { it.copy(incomingCall = null) }
        viewModelScope.launch {
            repository.respondToCall(incoming.callId, accept = false)
        }
    }

    fun endCurrentCall() {
        val active = _uiState.value.activeCall ?: return
        dismissedCallIds.add(active.callId)
        val directTarget = pendingDirectTargetByCallId.remove(active.callId)
        if (active.isOutgoing && !directTarget.isNullOrBlank()) {
            realtimeClient?.sendCallPing(
                targetUserId = directTarget,
                callId = active.callId,
                callerId = currentUserId,
                callerUsername = currentUsername,
                callType = active.callType.wireValue,
                scope = active.scope.wireValue,
                action = "cancel",
            )
        }
        stopActiveCallLoops()
        realtimeClient?.leaveCoWatchChannel()
        _uiState.update {
            it.copy(
                activeCall = null,
                participants = emptyList(),
                elapsedSeconds = 0L,
                isMuted = false,
                isCameraEnabled = true,
                isSpeakerOn = false,
                hasRemoteVideo = false,
                connectionStatus = "Ended",
                errorMessage = null,
                isCoWatching = false,
                coWatchReelPostId = null,
                coWatchSyncedBy = null,
                coWatchReactions = emptyList(),
            )
        }
        viewModelScope.launch {
            repository.endOrLeaveCall(active.callId)
        }
    }

    fun sendSignalFromWebView(targetId: String?, signalType: String, payload: String) {
        val callId = _uiState.value.activeCall?.callId ?: return
        viewModelScope.launch {
            repository.sendCallSignal(
                callId = callId,
                targetId = targetId?.takeIf { it.isNotBlank() },
                signalType = signalType,
                payload = payload,
            )
        }
    }

    fun onWebViewConnectionState(status: String) {
        _uiState.update { state ->
            when {
                status == "connected" -> state.copy(connectionStatus = "Connected")
                status == "reconnecting" -> state.copy(connectionStatus = "Reconnecting…")
                status.startsWith("media_error:") -> state.copy(
                    errorMessage = status.removePrefix("media_error:"),
                )
                else -> state
            }
        }
    }

    fun onRemoteVideoCountChanged(count: Int) {
        _uiState.update { it.copy(hasRemoteVideo = count > 0) }
    }

    fun showCallError(message: String) {
        _events.tryEmit(message)
    }

    fun toggleMute() {
        _uiState.update { it.copy(isMuted = !it.isMuted) }
    }

    fun toggleCamera() {
        _uiState.update { it.copy(isCameraEnabled = !it.isCameraEnabled) }
    }

    fun toggleSpeaker() {
        _uiState.update { it.copy(isSpeakerOn = !it.isSpeakerOn) }
    }

    private fun enterActiveCall(call: ActiveCallUi) {
        stopActiveCallLoops()
        lastSignalId = 0L
        realtimeClient?.joinCoWatchChannel(call.callId)
        _uiState.update {
            it.copy(
                incomingCall = null,
                activeCall = call,
                participants = emptyList(),
                isMuted = false,
                isCameraEnabled = call.callType == CallType.VIDEO,
                isSpeakerOn = call.callType == CallType.VIDEO,
                hasRemoteVideo = false,
                elapsedSeconds = 0L,
                connectionStatus = if (call.isOutgoing) "Ringing…" else "Connecting…",
                errorMessage = null,
                isCoWatching = false,
                coWatchReelPostId = null,
                coWatchSyncedBy = null,
                coWatchReactions = emptyList(),
            )
        }

        activeCallPollingJob = viewModelScope.launch {
            var emptyElapsed = 0
            while (isActive) {
                val activeId = _uiState.value.activeCall?.callId ?: break

                when (val sigRes = repository.pollCallSignals(activeId, lastSignalId)) {
                    is AppResult.Success -> {
                        for (sig in sigRes.data) {
                            if (sig.id > lastSignalId) lastSignalId = sig.id
                            _incomingSignals.tryEmit(sig)
                        }
                    }
                    is AppResult.Error -> Unit
                }

                when (val stateRes = repository.getCallState(activeId)) {
                    is AppResult.Success -> {
                        val rows = stateRes.data
                        val callStatus = rows.firstOrNull()?.callStatus ?: "active"
                        val otherJoined = rows.any { it.userId != currentUserId && it.state == "joined" }

                        _uiState.update { state ->
                            val nextStatus = when {
                                callStatus == "ended" -> "Call ended"
                                otherJoined && state.connectionStatus == "Ringing…" -> "Connected"
                                else -> state.connectionStatus
                            }
                            state.copy(participants = rows, connectionStatus = nextStatus)
                        }

                        if (otherJoined && timerJob == null) {
                            startElapsedTimer()
                        }

                        if (callStatus == "ended") {
                            _events.tryEmit("Call ended.")
                            endCurrentCall()
                            break
                        }

                        // Auto-timeout direct outgoing calls if everyone declined
                        if (call.scope == CallScope.DIRECT) {
                            val others = rows.filter { it.userId != currentUserId }
                            if (others.isNotEmpty() && others.all { it.state == "declined" || it.state == "left" }) {
                                _events.tryEmit("Call declined.")
                                endCurrentCall()
                                break
                            }
                        }

                        if (!otherJoined) {
                            emptyElapsed++
                            if (call.scope == CallScope.DIRECT && emptyElapsed > 40) {
                                _events.tryEmit("No answer.")
                                endCurrentCall()
                                break
                            }
                        }
                    }
                    is AppResult.Error -> Unit
                }

                delay(1_200L)
            }
        }
    }

    private fun startElapsedTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(1_000L)
                _uiState.update { it.copy(elapsedSeconds = it.elapsedSeconds + 1L) }
            }
        }
    }

    private fun stopActiveCallLoops() {
        activeCallPollingJob?.cancel()
        activeCallPollingJob = null
        timerJob?.cancel()
        timerJob = null
    }

    override fun onCleared() {
        stopActiveCallLoops()
        super.onCleared()
    }

    class Factory(
        private val repository: MonogramRepository,
        private val realtimeClient: SupabaseRealtimeClient? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CallViewModel(repository, realtimeClient) as T
    }
}
