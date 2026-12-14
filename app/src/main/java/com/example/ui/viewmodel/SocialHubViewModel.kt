package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.GhostModeShieldManager
import com.example.data.GroupCanvasSyncEngine
import com.example.data.MonogramRepository
import com.example.data.RealtimeConnectionState
import com.example.data.SupabaseRealtimeClient
import com.example.data.TranscriptionOutcome
import com.example.data.VoiceSpeechTranslationEngine
import com.example.domain.ActivityNotification
import com.example.domain.AppResult
import com.example.domain.CanvasPoint
import com.example.domain.CanvasStroke
import com.example.domain.DmConversation
import com.example.domain.DmMessage
import com.example.domain.GhostShieldStats
import com.example.domain.GroupCanvasCodec
import com.example.domain.GroupCanvasEngineMath
import com.example.domain.GroupCanvasWireAction
import com.example.domain.GroupConversation
import com.example.domain.GroupLiveCanvasState
import com.example.domain.GroupMember
import com.example.domain.GroupMessage
import com.example.domain.LiveCanvasMode
import com.example.domain.LiveCountdownState
import com.example.domain.LiveMusicState
import com.example.domain.PostItem
import com.example.domain.PublicProfile
import com.example.domain.TicTacToeState
import com.example.domain.UserNote
import com.example.domain.VoiceNoteSummarizer
import java.util.UUID
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

enum class InboxFilter {
    ALL,
    DIRECT,
    GROUPS,
}

data class MessagesUiState(
    val inboxFilter: InboxFilter = InboxFilter.ALL,
    val conversations: List<DmConversation> = emptyList(),
    val groupConversations: List<GroupConversation> = emptyList(),
    val notes: List<UserNote> = emptyList(),
    val isLoadingInbox: Boolean = false,
    val isSavingNote: Boolean = false,
    val activePartnerId: String? = null,
    val activePartnerUsername: String = "",
    val activePartnerAvatarUrl: String? = null,
    val realtimeState: RealtimeConnectionState = RealtimeConnectionState.DISCONNECTED,
    val isPartnerTyping: Boolean = false,
    val messages: List<DmMessage> = emptyList(),
    val isLoadingChat: Boolean = false,
    val draftText: String = "",
    val replyingTo: DmMessage? = null,
    val isSending: Boolean = false,
    val isUploadingAttachment: Boolean = false,
    val errorMessage: String? = null,
    val directoryUsers: List<PublicProfile> = emptyList(),
    // Group chat state
    val activeGroupId: String? = null,
    val activeGroupName: String = "",
    val activeGroupMembers: List<GroupMember> = emptyList(),
    val groupMessages: List<GroupMessage> = emptyList(),
    val groupDraft: String = "",
    val groupReplyingTo: GroupMessage? = null,
    val isLoadingGroupChat: Boolean = false,
    val isSendingGroupMessage: Boolean = false,
    val isUploadingGroupAttachment: Boolean = false,
    val isSavingGroupSettings: Boolean = false,
    val isCreatingGroup: Boolean = false,
    val groupErrorMessage: String? = null,
) {
    val totalUnreadCount: Int
        get() = conversations.sumOf { it.unreadCount } + groupConversations.sumOf { it.unreadCount }
}

data class ActivityUiState(
    val notifications: List<ActivityNotification> = emptyList(),
    val followRequests: List<PublicProfile> = emptyList(),
    val respondingRequestUserId: String? = null,
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
) {
    val unreadCount: Int
        get() = notifications.count { !it.isRead } + followRequests.size
}

data class ShareSheetState(
    val postToShare: PostItem? = null,
    val recipients: List<PublicProfile> = emptyList(),
    val searchQuery: String = "",
    val isLoadingRecipients: Boolean = false,
    val sendingToUserId: String? = null,
)

class SocialHubViewModel(
    private val repository: MonogramRepository,
    private val realtimeClient: SupabaseRealtimeClient,
    private val voiceSpeechEngine: VoiceSpeechTranslationEngine? = null,
    private val groupCanvasSyncEngine: GroupCanvasSyncEngine? = null,
    private val ghostShieldManager: GhostModeShieldManager? = null,
) : ViewModel() {

    private var currentSessionUserId: String? = null
    private var currentSessionUsername: String = "friend"
    private var partnerTypingTimeoutJob: Job? = null
    private var lastTypingBroadcastAtMs: Long = 0L
    private var lastTypingBroadcastActive: Boolean = false

    private val _messagesState = MutableStateFlow(MessagesUiState())
    val messagesState: StateFlow<MessagesUiState> = _messagesState.asStateFlow()

    private val _groupCanvasState = MutableStateFlow(GroupLiveCanvasState())
    val groupCanvasState: StateFlow<GroupLiveCanvasState> = _groupCanvasState.asStateFlow()

    private val _activityState = MutableStateFlow(ActivityUiState())
    val activityState: StateFlow<ActivityUiState> = _activityState.asStateFlow()

    private val _shareState = MutableStateFlow(ShareSheetState())
    val shareState: StateFlow<ShareSheetState> = _shareState.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 6)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _liveNotificationBanner = MutableStateFlow<ActivityNotification?>(null)
    val liveNotificationBanner: StateFlow<ActivityNotification?> = _liveNotificationBanner.asStateFlow()

    val pushNotificationsEnabled: StateFlow<Boolean> = repository.pushNotificationsEnabledFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = true,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val lockedDmPartnerIds: StateFlow<Set<String>> = repository.sessionFlow
        .flatMapLatest { session ->
            if (session == null) {
                flowOf(emptySet())
            } else {
                repository.lockedDmPartnerIdsFlow(session.userId)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptySet(),
        )

    fun toggleLockedDmPartner(partnerId: String, partnerUsername: String = "") {
        if (partnerId.isBlank()) return
        viewModelScope.launch {
            val userId = repository.sessionFlow.first()?.userId ?: return@launch
            val nowLocked = repository.toggleLockedDmPartner(userId = userId, partnerId = partnerId)
            val label = if (partnerUsername.isNotBlank()) "@$partnerUsername" else "Chat"
            _events.tryEmit(
                if (nowLocked) "$label moved to Stealth Vault." else "$label moved back to Inbox.",
            )
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val ghostChatKeys: StateFlow<Set<String>> = repository.sessionFlow
        .flatMapLatest { session ->
            if (session == null) {
                flowOf(emptySet())
            } else {
                repository.ghostChatKeysFlow(session.userId)
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptySet(),
        )

    val ghostShieldStats: StateFlow<GhostShieldStats> =
        ghostShieldManager?.stats ?: MutableStateFlow(GhostShieldStats())

    fun toggleGhostChat(chatKey: String, chatLabel: String = "Chat") {
        if (chatKey.isBlank()) return
        viewModelScope.launch {
            val userId = repository.sessionFlow.first()?.userId ?: return@launch
            val nowGhost = repository.toggleGhostChat(userId = userId, chatKey = chatKey)
            _events.tryEmit(
                if (nowGhost) {
                    "Hardware Ghost Shield ON for $chatLabel (FLAG_SECURE)."
                } else {
                    "Ghost Shield turned off for $chatLabel."
                },
            )
        }
    }

    val verifiedPeerPublicKeys: StateFlow<Map<String, String>> =
        repository.verifiedPeerPublicKeysFlow.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyMap(),
        )

    suspend fun getSafetyFingerprint(partnerId: String? = null): String =
        repository.getSafetyFingerprint(partnerId)

    suspend fun getOwnPublicKeyB64(): String? =
        repository.getOrCreateOwnE2eeIdentity()?.publicKeyB64

    fun verifyPeerPublicKey(peerUserId: String, publicKeyB64: String, peerUsername: String = "") {
        if (peerUserId.isBlank() || publicKeyB64.isBlank()) return
        viewModelScope.launch {
            val saved = repository.saveVerifiedPeerPublicKey(peerUserId, publicKeyB64)
            if (saved) {
                val label = if (peerUsername.isNotBlank()) "@$peerUsername" else "contact"
                _events.tryEmit("E2EE ECDH key verified for $label.")
                if (_messagesState.value.activePartnerId == peerUserId) {
                    refreshActiveChat(peerUserId, silent = true)
                }
                loadInbox(silent = true)
            }
        }
    }

    fun dismissLiveBanner() {
        _liveNotificationBanner.value = null
    }

    fun setPushNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setPushNotificationsEnabled(enabled)
            if (!enabled) {
                _liveNotificationBanner.value = null
            }
            _events.tryEmit(
                if (enabled) "Push notifications enabled." else "Push notifications paused.",
            )
        }
    }

    suspend fun pollNotificationsForSession(expectedUserId: String) {
        if (expectedUserId.isBlank()) return
        loadFollowRequestsInternal()
        when (val res = repository.loadNotifications()) {
            is AppResult.Success -> {
                val filtered = res.data.filter { item ->
                    (item.recipientId.isBlank() || item.recipientId == expectedUserId) &&
                        item.actorId != expectedUserId
                }
                _activityState.update {
                    it.copy(
                        notifications = filtered,
                        isLoading = false,
                    )
                }
                val newlyAlerted = repository.dispatchPushNotificationsIfTargeted(
                    expectedUserId = expectedUserId,
                    notifications = filtered,
                )
                if (newlyAlerted.isNotEmpty()) {
                    _liveNotificationBanner.value = newlyAlerted.first()
                }
            }
            is AppResult.Error -> Unit
        }
    }

    init {
        viewModelScope.launch {
            repository.sessionFlow.collect { session ->
                currentSessionUserId = session?.userId
                currentSessionUsername = session?.username?.takeIf { it.isNotBlank() } ?: "friend"
                if (session != null) {
                    realtimeClient.connectForUser(session.userId)
                    _messagesState.update { state ->
                        state.copy(
                            notes = state.notes.map { note ->
                                if (note.userId == session.userId) {
                                    note.copy(username = session.username, avatarUrl = session.avatarUrl)
                                } else {
                                    note
                                }
                            },
                            messages = state.messages.map { msg ->
                                if (msg.senderId == session.userId) {
                                    msg.copy(senderUsername = session.username)
                                } else {
                                    msg
                                }
                            },
                            directoryUsers = state.directoryUsers.map { user ->
                                if (user.id == session.userId) {
                                    user.copy(username = session.username, avatarUrl = session.avatarUrl)
                                } else {
                                    user
                                }
                            },
                        )
                    }
                    _activityState.update { state ->
                        state.copy(
                            notifications = state.notifications.map { notif ->
                                if (notif.actorId == session.userId) {
                                    notif.copy(actorUsername = session.username, actorAvatarUrl = session.avatarUrl)
                                } else {
                                    notif
                                }
                            },
                        )
                    }
                    _shareState.update { state ->
                        state.copy(
                            postToShare = state.postToShare?.let { post ->
                                if (post.userId == session.userId) {
                                    post.copy(authorUsername = session.username, authorAvatarUrl = session.avatarUrl)
                                } else {
                                    post
                                }
                            },
                            recipients = state.recipients.map { user ->
                                if (user.id == session.userId) {
                                    user.copy(username = session.username, avatarUrl = session.avatarUrl)
                                } else {
                                    user
                                }
                            },
                        )
                    }
                } else {
                    realtimeClient.disconnect()
                }
            }
        }
        viewModelScope.launch {
            realtimeClient.connectionState.collect { connState ->
                _messagesState.update { it.copy(realtimeState = connState) }
            }
        }
        viewModelScope.launch {
            realtimeClient.dmSignals.collect { signal ->
                val myId = currentSessionUserId ?: return@collect
                if (!signal.involvesUser(myId)) return@collect
                val openPartner = _messagesState.value.activePartnerId
                if (openPartner != null && signal.involvesPartner(myId, openPartner)) {
                    if (signal.eventType == "message" && signal.senderId == openPartner) {
                        partnerTypingTimeoutJob?.cancel()
                        _messagesState.update { it.copy(isPartnerTyping = false) }
                    }
                    refreshActiveChat(openPartner, silent = true)
                }
                loadInbox(silent = true)
            }
        }
        viewModelScope.launch {
            realtimeClient.typingEvents.collect { event ->
                val openPartner = _messagesState.value.activePartnerId ?: return@collect
                if (event.senderId != openPartner) return@collect
                partnerTypingTimeoutJob?.cancel()
                _messagesState.update { it.copy(isPartnerTyping = event.isTyping) }
                if (event.isTyping) {
                    partnerTypingTimeoutJob = viewModelScope.launch {
                        delay(4_500L)
                        _messagesState.update { it.copy(isPartnerTyping = false) }
                    }
                }
            }
        }
        viewModelScope.launch {
            realtimeClient.groupCanvasEvents.collect { evt ->
                val activeGroupId = _messagesState.value.activeGroupId ?: return@collect
                if (evt.groupId != activeGroupId) return@collect
                val wire = GroupCanvasCodec.decodeAction(evt.payloadJson) ?: return@collect
                applyCanvasWireAction(
                    action = wire,
                    actorId = evt.senderId,
                    actorUsername = evt.senderUsername,
                    isRemote = true,
                )
            }
        }
        viewModelScope.launch {
            repository.incomingPushEvents.collect { pushNotif ->
                val myId = currentSessionUserId ?: return@collect
                if ((pushNotif.recipientId.isBlank() || pushNotif.recipientId == myId) &&
                    pushNotif.actorId != myId
                ) {
                    _liveNotificationBanner.value = pushNotif
                    pollNotificationsForSession(myId)
                }
            }
        }
        refreshBadges()
    }

    override fun onCleared() {
        groupCanvasSyncEngine?.release()
        realtimeClient.leaveGroupCanvasChannel()
        realtimeClient.disconnect()
        super.onCleared()
    }

    fun refreshBadges() {
        viewModelScope.launch {
            launch { loadInbox(silent = true) }
            launch { loadActivity(markRead = false, silent = true) }
        }
    }

    fun loadInbox(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _messagesState.update { it.copy(isLoadingInbox = true, errorMessage = null) }
            }
            launch { loadNotesInternal() }
            launch { loadGroupConversationsInternal() }
            when (val res = repository.loadDmConversations()) {
                is AppResult.Success -> {
                    _messagesState.update {
                        it.copy(conversations = res.data, isLoadingInbox = false, errorMessage = null)
                    }
                }
                is AppResult.Error -> {
                    if (!silent) {
                        _messagesState.update { it.copy(isLoadingInbox = false, errorMessage = res.message) }
                    }
                }
            }
        }
    }

    private suspend fun loadGroupConversationsInternal() {
        when (val res = repository.loadGroupConversations()) {
            is AppResult.Success -> _messagesState.update { it.copy(groupConversations = res.data) }
            is AppResult.Error -> Unit
        }
    }

    fun setInboxFilter(filter: InboxFilter) {
        _messagesState.update { it.copy(inboxFilter = filter) }
    }

    private suspend fun loadNotesInternal() {
        when (val res = repository.loadActiveNotes()) {
            is AppResult.Success -> _messagesState.update { it.copy(notes = res.data) }
            is AppResult.Error -> Unit
        }
    }

    fun saveUserNote(body: String, onDone: () -> Unit = {}) {
        if (_messagesState.value.isSavingNote) return
        viewModelScope.launch {
            _messagesState.update { it.copy(isSavingNote = true) }
            when (val res = repository.saveUserNote(body)) {
                is AppResult.Success -> {
                    _messagesState.update { it.copy(isSavingNote = false) }
                    loadNotesInternal()
                    _events.tryEmit(if (body.isBlank()) "Note cleared." else "Note shared for 24h.")
                    onDone()
                }
                is AppResult.Error -> {
                    _messagesState.update { it.copy(isSavingNote = false) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun loadUserDirectory(query: String = "") {
        viewModelScope.launch {
            when (val res = repository.searchUsers(query)) {
                is AppResult.Success -> _messagesState.update { it.copy(directoryUsers = res.data) }
                is AppResult.Error -> Unit
            }
        }
    }

    fun openChat(partnerId: String, partnerUsername: String, partnerAvatarUrl: String? = null) {
        partnerTypingTimeoutJob?.cancel()
        lastTypingBroadcastAtMs = 0L
        lastTypingBroadcastActive = false
        _messagesState.update {
            it.copy(
                activePartnerId = partnerId,
                activePartnerUsername = partnerUsername,
                activePartnerAvatarUrl = partnerAvatarUrl,
                isPartnerTyping = false,
                messages = emptyList(),
                replyingTo = null,
                isLoadingChat = true,
                errorMessage = null,
            )
        }
        currentSessionUserId?.let { myId ->
            realtimeClient.joinTypingChannel(myId, partnerId)
        }
        refreshActiveChat(partnerId, silent = false)
    }

    fun closeChat(partnerId: String) {
        val myId = currentSessionUserId
        if (myId != null && lastTypingBroadcastActive) {
            realtimeClient.sendTypingStatus(myId, partnerId, isTyping = false)
            lastTypingBroadcastActive = false
        }
        partnerTypingTimeoutJob?.cancel()
        realtimeClient.leaveTypingChannel()
        _messagesState.update { state ->
            if (state.activePartnerId == partnerId) {
                state.copy(activePartnerId = null, replyingTo = null, isPartnerTyping = false)
            } else {
                state
            }
        }
    }

    fun refreshActiveChat(partnerId: String, silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _messagesState.update { it.copy(isLoadingChat = true, errorMessage = null) }
            }
            when (val res = repository.loadDmMessages(partnerId)) {
                is AppResult.Success -> {
                    _messagesState.update { state ->
                        state.copy(
                            messages = res.data,
                            isLoadingChat = false,
                            errorMessage = null,
                            conversations = state.conversations.map { conv ->
                                if (conv.partnerId == partnerId) conv.copy(unreadCount = 0) else conv
                            },
                        )
                    }
                }
                is AppResult.Error -> {
                    _messagesState.update {
                        it.copy(
                            isLoadingChat = false,
                            errorMessage = if (silent && it.messages.isNotEmpty()) it.errorMessage else res.message,
                        )
                    }
                }
            }
        }
    }

    fun onChatDraftChanged(text: String) {
        val clipped = text.take(1000)
        _messagesState.update { it.copy(draftText = clipped) }
        val myId = currentSessionUserId ?: return
        val partnerId = _messagesState.value.activePartnerId ?: return
        val now = System.currentTimeMillis()
        if (clipped.isNotBlank()) {
            if (!lastTypingBroadcastActive || now - lastTypingBroadcastAtMs >= 1_800L) {
                lastTypingBroadcastActive = true
                lastTypingBroadcastAtMs = now
                realtimeClient.sendTypingStatus(myId, partnerId, isTyping = true)
            }
        } else if (lastTypingBroadcastActive) {
            lastTypingBroadcastActive = false
            lastTypingBroadcastAtMs = now
            realtimeClient.sendTypingStatus(myId, partnerId, isTyping = false)
        }
    }

    fun setReplyTarget(message: DmMessage?) {
        _messagesState.update { it.copy(replyingTo = message) }
    }

    fun sendMessage() {
        val state = _messagesState.value
        val partnerId = state.activePartnerId ?: return
        val body = state.draftText.trim()
        if (body.isEmpty() || state.isSending) return
        val replyId = state.replyingTo?.id
        currentSessionUserId?.let { myId ->
            if (lastTypingBroadcastActive) {
                lastTypingBroadcastActive = false
                realtimeClient.sendTypingStatus(myId, partnerId, isTyping = false)
            }
        }

        viewModelScope.launch {
            _messagesState.update { it.copy(isSending = true, errorMessage = null) }
            when (val res = repository.sendDirectMessage(partnerId, body, replyToId = replyId)) {
                is AppResult.Success -> {
                    _messagesState.update { cur ->
                        cur.copy(
                            messages = (cur.messages.filterNot { it.id == res.data.id }) + res.data,
                            draftText = "",
                            replyingTo = null,
                            isSending = false,
                        )
                    }
                    loadInbox(silent = true)
                }
                is AppResult.Error -> {
                    _messagesState.update { it.copy(isSending = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun sendHapticPulseMessage(encodedPulseBody: String) {
        val state = _messagesState.value
        val partnerId = state.activePartnerId ?: return
        val body = encodedPulseBody.trim()
        if (body.isEmpty() || state.isSending) return
        val replyId = state.replyingTo?.id

        viewModelScope.launch {
            _messagesState.update { it.copy(isSending = true, errorMessage = null) }
            when (val res = repository.sendDirectMessage(partnerId, body, replyToId = replyId)) {
                is AppResult.Success -> {
                    _messagesState.update { cur ->
                        cur.copy(
                            messages = (cur.messages.filterNot { it.id == res.data.id }) + res.data,
                            replyingTo = null,
                            isSending = false,
                        )
                    }
                    loadInbox(silent = true)
                }
                is AppResult.Error -> {
                    _messagesState.update { it.copy(isSending = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun sendPhotoMessage(imageUri: Uri) {
        val state = _messagesState.value
        val partnerId = state.activePartnerId ?: return
        if (state.isSending || state.isUploadingAttachment) return
        val caption = state.draftText.trim()
        val replyId = state.replyingTo?.id

        viewModelScope.launch {
            _messagesState.update { it.copy(isUploadingAttachment = true, errorMessage = null) }
            when (val res = repository.sendDmPhoto(partnerId, imageUri, caption, replyId)) {
                is AppResult.Success -> {
                    _messagesState.update { cur ->
                        cur.copy(
                            messages = (cur.messages.filterNot { it.id == res.data.id }) + res.data,
                            draftText = "",
                            replyingTo = null,
                            isUploadingAttachment = false,
                        )
                    }
                    loadInbox(silent = true)
                }
                is AppResult.Error -> {
                    _messagesState.update { it.copy(isUploadingAttachment = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun sendVoiceMessage(audioFile: File, durationMs: Long) {
        val state = _messagesState.value
        val partnerId = state.activePartnerId ?: return
        if (state.isSending || state.isUploadingAttachment) {
            runCatching { audioFile.delete() }
            return
        }
        val replyId = state.replyingTo?.id

        viewModelScope.launch {
            _messagesState.update { it.copy(isUploadingAttachment = true, errorMessage = null) }
            val embeddedBody = transcribeLocalDraftSafely(audioFile, durationMs)
            when (
                val res = repository.sendDmVoiceNote(
                    recipientId = partnerId,
                    audioFile = audioFile,
                    durationMs = durationMs,
                    replyToId = replyId,
                    transcriptBody = embeddedBody,
                )
            ) {
                is AppResult.Success -> {
                    _messagesState.update { cur ->
                        cur.copy(
                            messages = (cur.messages.filterNot { it.id == res.data.id }) + res.data,
                            replyingTo = null,
                            isUploadingAttachment = false,
                        )
                    }
                    loadInbox(silent = true)
                }
                is AppResult.Error -> {
                    _messagesState.update { it.copy(isUploadingAttachment = false, errorMessage = res.message) }
                }
            }
        }
    }

    private suspend fun transcribeLocalDraftSafely(audioFile: File, durationMs: Long): String {
        val engine = voiceSpeechEngine ?: return ""
        return runCatching {
            withTimeoutOrNull(2_200L) {
                val draftId = "draft_${System.currentTimeMillis()}_${audioFile.name}"
                when (
                    val out = engine.transcribeAudioSource(
                        messageId = draftId,
                        audioUrlOrPath = audioFile.absolutePath,
                        durationMs = durationMs,
                    )
                ) {
                    is TranscriptionOutcome.Success -> VoiceNoteSummarizer.encodeMessageBody(
                        transcript = out.transcript.originalText,
                        languageCode = out.transcript.detectedLanguageCode,
                    )
                    is TranscriptionOutcome.Unavailable -> ""
                }
            }.orEmpty()
        }.getOrDefault("")
    }

    fun reactToMessage(messageId: String, emoji: String) {
        val current = _messagesState.value.messages.firstOrNull { it.id == messageId } ?: return
        val optimistic = if (current.reaction == emoji) null else emoji
        _messagesState.update { state ->
            state.copy(
                messages = state.messages.map { m ->
                    if (m.id == messageId) m.copy(reaction = optimistic) else m
                },
            )
        }
        viewModelScope.launch {
            when (val res = repository.reactToDm(messageId, emoji)) {
                is AppResult.Success -> {
                    _messagesState.update { state ->
                        state.copy(
                            messages = state.messages.map { m ->
                                if (m.id == messageId) m.copy(reaction = res.data) else m
                            },
                        )
                    }
                }
                is AppResult.Error -> {
                    _messagesState.update { state ->
                        state.copy(
                            messages = state.messages.map { m ->
                                if (m.id == messageId) m.copy(reaction = current.reaction) else m
                            },
                        )
                    }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun unsendMessage(messageId: String) {
        viewModelScope.launch {
            when (val res = repository.unsendDm(messageId)) {
                is AppResult.Success -> {
                    _messagesState.update { state ->
                        state.copy(
                            messages = state.messages.filterNot { it.id == messageId },
                            replyingTo = if (state.replyingTo?.id == messageId) null else state.replyingTo,
                        )
                    }
                    loadInbox(silent = true)
                }
                is AppResult.Error -> _events.tryEmit(res.message)
            }
        }
    }

    // --- Group Chats ---

    fun createGroupChat(
        name: String,
        memberIds: List<String>,
        onCreated: (GroupConversation) -> Unit,
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank() || _messagesState.value.isCreatingGroup) return
        viewModelScope.launch {
            _messagesState.update { it.copy(isCreatingGroup = true, groupErrorMessage = null) }
            when (val res = repository.createGroupChat(cleanName, memberIds)) {
                is AppResult.Success -> {
                    _messagesState.update { state ->
                        state.copy(
                            isCreatingGroup = false,
                            groupConversations = listOf(res.data) + state.groupConversations.filterNot { it.groupId == res.data.groupId },
                        )
                    }
                    _events.tryEmit("Group \"${res.data.name}\" created.")
                    onCreated(res.data)
                }
                is AppResult.Error -> {
                    _messagesState.update { it.copy(isCreatingGroup = false, groupErrorMessage = res.message) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun openGroupChat(groupId: String, groupName: String) {
        if (_groupCanvasState.value.groupId != groupId) {
            groupCanvasSyncEngine?.stopAudioOnly()
            _groupCanvasState.value = GroupLiveCanvasState(groupId = groupId)
        }
        realtimeClient.joinGroupCanvasChannel(groupId)
        _messagesState.update {
            it.copy(
                activeGroupId = groupId,
                activeGroupName = groupName,
                groupMessages = emptyList(),
                activeGroupMembers = emptyList(),
                groupReplyingTo = null,
                isLoadingGroupChat = true,
                groupErrorMessage = null,
            )
        }
        refreshActiveGroupChat(groupId, silent = false)
        loadGroupMembers(groupId)
    }

    fun leaveGroupCanvasView() {
        groupCanvasSyncEngine?.stopAudioOnly()
        realtimeClient.leaveGroupCanvasChannel()
        _groupCanvasState.update { it.copy(isExpanded = false, music = it.music.copy(isPlaying = false)) }
    }

    fun openGroupCanvas() {
        val groupId = _messagesState.value.activeGroupId ?: return
        realtimeClient.joinGroupCanvasChannel(groupId)
        _groupCanvasState.update { state ->
            state.copy(
                groupId = groupId,
                isExpanded = true,
                hasRemoteActivity = false,
            )
        }
    }

    fun minimizeGroupCanvas() {
        _groupCanvasState.update { it.copy(isExpanded = false) }
    }

    fun closeGroupCanvas() {
        groupCanvasSyncEngine?.stopAudioOnly()
        _groupCanvasState.update {
            it.copy(
                isExpanded = false,
                hasRemoteActivity = false,
                music = it.music.copy(isPlaying = false),
            )
        }
    }

    fun switchCanvasMode(mode: LiveCanvasMode) {
        val wire = GroupCanvasWireAction(action = "mode_switch", mode = mode.name)
        applyAndBroadcastCanvasAction(wire)
    }

    fun addCanvasStroke(colorArgb: Long, widthNorm: Float, points: List<CanvasPoint>) {
        if (points.isEmpty()) return
        val wire = GroupCanvasWireAction(
            action = "stroke_add",
            strokeId = UUID.randomUUID().toString(),
            colorArgb = colorArgb,
            strokeWidthNorm = widthNorm,
            points = GroupCanvasCodec.flattenPoints(points),
        )
        applyAndBroadcastCanvasAction(wire)
    }

    fun undoCanvasStroke() {
        applyAndBroadcastCanvasAction(GroupCanvasWireAction(action = "stroke_undo"))
    }

    fun clearCanvasStrokes() {
        applyAndBroadcastCanvasAction(GroupCanvasWireAction(action = "stroke_clear"))
    }

    fun postCanvasDrawingSnapshot() {
        val strokes = _groupCanvasState.value.strokes
        val engine = groupCanvasSyncEngine ?: return
        if (strokes.isEmpty()) return
        viewModelScope.launch {
            val uri = engine.exportStrokesToPngUri(strokes)
            if (uri != null) {
                sendGroupPhotoMessage(uri)
                _events.tryEmit("Posted Live Canvas drawing to group.")
            }
        }
    }

    fun selectCanvasTrack(trackId: String, customTitle: String?, customLocalUri: String?) {
        val now = System.currentTimeMillis()
        _groupCanvasState.update {
            it.copy(
                music = it.music.copy(
                    trackId = trackId,
                    customTrackTitle = customTitle,
                    customLocalUri = customLocalUri,
                    isPlaying = true,
                    basePositionMs = 0L,
                    updatedAtEpochMs = now,
                    djUsername = currentSessionUsername,
                ),
            )
        }
        groupCanvasSyncEngine?.syncPlayback(_groupCanvasState.value.music)
        broadcastCanvasAction(
            GroupCanvasWireAction(
                action = "music_sync",
                trackId = trackId,
                customTrackTitle = customTitle,
                isPlaying = true,
                basePositionMs = 0L,
                updatedAtEpochMs = now,
            ),
        )
    }

    fun toggleCanvasMusicPlayPause() {
        val cur = _groupCanvasState.value.music
        val now = System.currentTimeMillis()
        val nextPlaying = !cur.isPlaying
        val nextBasePos = if (cur.isPlaying) {
            GroupCanvasEngineMath.computeSyncedTrackPositionMs(cur, now)
        } else {
            cur.basePositionMs
        }
        val wire = GroupCanvasWireAction(
            action = "music_sync",
            trackId = cur.trackId,
            customTrackTitle = cur.customTrackTitle,
            isPlaying = nextPlaying,
            basePositionMs = nextBasePos,
            updatedAtEpochMs = now,
        )
        applyAndBroadcastCanvasAction(wire)
    }

    fun startCanvasCountdown(label: String, durationMs: Long) {
        val now = System.currentTimeMillis()
        val wire = GroupCanvasWireAction(
            action = "countdown_sync",
            countdownLabel = label.trim().ifBlank { "Squad Sprint" },
            countdownDurationMs = durationMs,
            countdownTargetEpochMs = now + durationMs,
            countdownIsRunning = true,
            countdownPausedRemainingMs = durationMs,
        )
        applyAndBroadcastCanvasAction(wire)
    }

    fun toggleCanvasCountdownPause() {
        val cur = _groupCanvasState.value.countdown
        val now = System.currentTimeMillis()
        val wire = if (cur.isRunning) {
            val rem = GroupCanvasEngineMath.computeCountdownRemainingMs(cur, now)
            GroupCanvasWireAction(
                action = "countdown_sync",
                countdownLabel = cur.label,
                countdownDurationMs = cur.durationMs,
                countdownTargetEpochMs = 0L,
                countdownIsRunning = false,
                countdownPausedRemainingMs = rem,
            )
        } else {
            val rem = cur.pausedRemainingMs.coerceAtLeast(1_000L)
            GroupCanvasWireAction(
                action = "countdown_sync",
                countdownLabel = cur.label,
                countdownDurationMs = cur.durationMs,
                countdownTargetEpochMs = now + rem,
                countdownIsRunning = true,
                countdownPausedRemainingMs = rem,
            )
        }
        applyAndBroadcastCanvasAction(wire)
    }

    fun addCanvasCountdownMinute() {
        val cur = _groupCanvasState.value.countdown
        val now = System.currentTimeMillis()
        val rem = GroupCanvasEngineMath.computeCountdownRemainingMs(cur, now) + 60_000L
        val wire = GroupCanvasWireAction(
            action = "countdown_sync",
            countdownLabel = cur.label,
            countdownDurationMs = (cur.durationMs + 60_000L),
            countdownTargetEpochMs = if (cur.isRunning) now + rem else 0L,
            countdownIsRunning = cur.isRunning,
            countdownPausedRemainingMs = rem,
        )
        applyAndBroadcastCanvasAction(wire)
    }

    fun resetCanvasCountdown() {
        val cur = _groupCanvasState.value.countdown
        val wire = GroupCanvasWireAction(
            action = "countdown_sync",
            countdownLabel = cur.label,
            countdownDurationMs = cur.durationMs,
            countdownTargetEpochMs = 0L,
            countdownIsRunning = false,
            countdownPausedRemainingMs = cur.durationMs,
        )
        applyAndBroadcastCanvasAction(wire)
    }

    fun joinCanvasGameSide(side: String) {
        if (side != "X" && side != "O") return
        applyAndBroadcastCanvasAction(
            GroupCanvasWireAction(action = "game_claim", gameSide = side),
        )
    }

    fun playCanvasGameCell(cellIndex: Int) {
        if (cellIndex !in 0..8) return
        val game = _groupCanvasState.value.game
        if (game.winner != null || game.board.getOrNull(cellIndex)?.isNotBlank() == true) return
        val myId = currentSessionUserId ?: return
        val expectedOwner = if (game.nextTurn == "X") game.playerXId else game.playerOId
        if (expectedOwner != null && expectedOwner != myId) {
            _events.tryEmit("Waiting for ${if (game.nextTurn == "X") game.playerXName ?: "X" else game.playerOName ?: "O"}'s turn.")
            return
        }
        applyAndBroadcastCanvasAction(
            GroupCanvasWireAction(action = "game_move", gameCellIndex = cellIndex),
        )
    }

    fun resetCanvasGame() {
        applyAndBroadcastCanvasAction(GroupCanvasWireAction(action = "game_reset"))
    }

    private fun applyAndBroadcastCanvasAction(action: GroupCanvasWireAction) {
        val myId = currentSessionUserId.orEmpty()
        applyCanvasWireAction(
            action = action,
            actorId = myId,
            actorUsername = currentSessionUsername,
            isRemote = false,
        )
        broadcastCanvasAction(action)
    }

    private fun broadcastCanvasAction(action: GroupCanvasWireAction) {
        val groupId = _messagesState.value.activeGroupId ?: return
        val myId = currentSessionUserId ?: return
        realtimeClient.sendGroupCanvasEvent(
            groupId = groupId,
            senderId = myId,
            senderUsername = currentSessionUsername,
            payloadJson = GroupCanvasCodec.encodeAction(action),
        )
    }

    private fun applyCanvasWireAction(
        action: GroupCanvasWireAction,
        actorId: String,
        actorUsername: String,
        isRemote: Boolean,
    ) {
        _groupCanvasState.update { state ->
            var next = state.copy(
                lastActiveUsername = actorUsername,
                hasRemoteActivity = if (isRemote && !state.isExpanded) true else state.hasRemoteActivity,
                activePeers = if (actorUsername.isNotBlank()) (state.activePeers + actorUsername) else state.activePeers,
            )
            when (action.action) {
                "mode_switch" -> {
                    next = next.copy(mode = LiveCanvasMode.fromName(action.mode))
                }
                "stroke_add" -> {
                    val pts = GroupCanvasCodec.unflattenPoints(action.points)
                    if (pts.isNotEmpty()) {
                        val stroke = CanvasStroke(
                            id = action.strokeId ?: UUID.randomUUID().toString(),
                            authorId = actorId,
                            authorUsername = actorUsername,
                            colorArgb = action.colorArgb ?: 0xFFFFFFFFL,
                            strokeWidthNorm = action.strokeWidthNorm ?: 0.011f,
                            points = pts,
                        )
                        next = next.copy(
                            mode = if (isRemote && !state.isExpanded) LiveCanvasMode.DRAW else state.mode,
                            strokes = (state.strokes + stroke).takeLast(120),
                        )
                    }
                }
                "stroke_undo" -> {
                    val idx = state.strokes.indexOfLast { it.authorId == actorId }
                    if (idx >= 0) {
                        val mutable = state.strokes.toMutableList()
                        mutable.removeAt(idx)
                        next = next.copy(strokes = mutable)
                    }
                }
                "stroke_clear" -> {
                    next = next.copy(strokes = emptyList())
                }
                "music_sync" -> {
                    val trackId = action.trackId ?: state.music.trackId
                    val isCustomSameUri = state.music.customTrackTitle == action.customTrackTitle
                    val updatedMusic = LiveMusicState(
                        trackId = trackId,
                        customTrackTitle = action.customTrackTitle,
                        customLocalUri = if (isCustomSameUri) state.music.customLocalUri else null,
                        isPlaying = action.isPlaying ?: false,
                        basePositionMs = action.basePositionMs ?: 0L,
                        updatedAtEpochMs = action.updatedAtEpochMs ?: System.currentTimeMillis(),
                        djUsername = actorUsername,
                    )
                    groupCanvasSyncEngine?.syncPlayback(updatedMusic)
                    next = next.copy(
                        mode = if (isRemote && !state.isExpanded) LiveCanvasMode.MUSIC else state.mode,
                        music = updatedMusic,
                    )
                }
                "countdown_sync" -> {
                    next = next.copy(
                        mode = if (isRemote && !state.isExpanded) LiveCanvasMode.COUNTDOWN else state.mode,
                        countdown = LiveCountdownState(
                            label = action.countdownLabel ?: state.countdown.label,
                            durationMs = action.countdownDurationMs ?: state.countdown.durationMs,
                            targetEpochMs = action.countdownTargetEpochMs ?: 0L,
                            isRunning = action.countdownIsRunning ?: false,
                            pausedRemainingMs = action.countdownPausedRemainingMs ?: state.countdown.pausedRemainingMs,
                            creatorUsername = actorUsername,
                        ),
                    )
                }
                "game_claim" -> {
                    val side = action.gameSide
                    val g = state.game
                    val updatedGame = when (side) {
                        "X" -> g.copy(
                            playerXId = actorId,
                            playerXName = actorUsername,
                            playerOId = if (g.playerOId == actorId) null else g.playerOId,
                            playerOName = if (g.playerOId == actorId) null else g.playerOName,
                        )
                        "O" -> g.copy(
                            playerOId = actorId,
                            playerOName = actorUsername,
                            playerXId = if (g.playerXId == actorId) null else g.playerXId,
                            playerXName = if (g.playerXId == actorId) null else g.playerXName,
                        )
                        else -> g
                    }
                    next = next.copy(game = updatedGame)
                }
                "game_move" -> {
                    val idx = action.gameCellIndex ?: -1
                    val g = state.game
                    if (idx in 0..8 && g.winner == null && g.board[idx].isBlank()) {
                        val turn = g.nextTurn
                        val newBoard = g.board.toMutableList().apply { set(idx, turn) }
                        val (winner, winLine) = GroupCanvasEngineMath.evaluateTicTacToeWinner(newBoard)
                        val autoXId = if (turn == "X" && g.playerXId == null) actorId else g.playerXId
                        val autoXName = if (turn == "X" && g.playerXName == null) actorUsername else g.playerXName
                        val autoOId = if (turn == "O" && g.playerOId == null) actorId else g.playerOId
                        val autoOName = if (turn == "O" && g.playerOName == null) actorUsername else g.playerOName
                        next = next.copy(
                            mode = if (isRemote && !state.isExpanded) LiveCanvasMode.GAME else state.mode,
                            game = g.copy(
                                board = newBoard,
                                playerXId = autoXId,
                                playerXName = autoXName,
                                playerOId = autoOId,
                                playerOName = autoOName,
                                nextTurn = if (turn == "X") "O" else "X",
                                winner = winner,
                                winLine = winLine,
                                scoreX = if (winner == "X") g.scoreX + 1 else g.scoreX,
                                scoreO = if (winner == "O") g.scoreO + 1 else g.scoreO,
                                scoreDraws = if (winner == "DRAW") g.scoreDraws + 1 else g.scoreDraws,
                            ),
                        )
                    }
                }
                "game_reset" -> {
                    val g = state.game
                    next = next.copy(
                        game = g.copy(
                            board = List(9) { "" },
                            nextTurn = "X",
                            winner = null,
                            winLine = emptyList(),
                        ),
                    )
                }
            }
            next
        }
    }

    fun refreshActiveGroupChat(groupId: String, silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _messagesState.update { it.copy(isLoadingGroupChat = true, groupErrorMessage = null) }
            }
            when (val res = repository.loadGroupMessages(groupId)) {
                is AppResult.Success -> {
                    _messagesState.update { state ->
                        state.copy(
                            groupMessages = res.data,
                            isLoadingGroupChat = false,
                            groupErrorMessage = null,
                            groupConversations = state.groupConversations.map { g ->
                                if (g.groupId == groupId) g.copy(unreadCount = 0) else g
                            },
                        )
                    }
                }
                is AppResult.Error -> {
                    _messagesState.update {
                        it.copy(
                            isLoadingGroupChat = false,
                            groupErrorMessage = if (silent && it.groupMessages.isNotEmpty()) it.groupErrorMessage else res.message,
                        )
                    }
                }
            }
        }
    }

    fun loadGroupMembers(groupId: String) {
        viewModelScope.launch {
            when (val res = repository.loadGroupMembers(groupId)) {
                is AppResult.Success -> {
                    _messagesState.update { state ->
                        state.copy(
                            activeGroupMembers = res.data,
                            groupConversations = state.groupConversations.map { g ->
                                if (g.groupId == groupId) g.copy(memberCount = res.data.size) else g
                            },
                        )
                    }
                }
                is AppResult.Error -> Unit
            }
        }
    }

    fun onGroupDraftChanged(text: String) {
        _messagesState.update { it.copy(groupDraft = text.take(1000)) }
    }

    fun setGroupReplyTarget(message: GroupMessage?) {
        _messagesState.update { it.copy(groupReplyingTo = message) }
    }

    fun sendGroupTextMessage() {
        val state = _messagesState.value
        val groupId = state.activeGroupId ?: return
        val body = state.groupDraft.trim()
        if (body.isEmpty() || state.isSendingGroupMessage) return
        val replyId = state.groupReplyingTo?.id

        viewModelScope.launch {
            _messagesState.update { it.copy(isSendingGroupMessage = true, groupErrorMessage = null) }
            when (val res = repository.sendGroupTextMessage(groupId, body, replyId)) {
                is AppResult.Success -> {
                    _messagesState.update { cur ->
                        cur.copy(
                            groupMessages = cur.groupMessages + res.data,
                            groupDraft = "",
                            groupReplyingTo = null,
                            isSendingGroupMessage = false,
                        )
                    }
                    loadInbox(silent = true)
                }
                is AppResult.Error -> {
                    _messagesState.update { it.copy(isSendingGroupMessage = false, groupErrorMessage = res.message) }
                }
            }
        }
    }

    fun sendGroupPhotoMessage(imageUri: Uri) {
        val state = _messagesState.value
        val groupId = state.activeGroupId ?: return
        if (state.isSendingGroupMessage || state.isUploadingGroupAttachment) return
        val caption = state.groupDraft.trim()
        val replyId = state.groupReplyingTo?.id

        viewModelScope.launch {
            _messagesState.update { it.copy(isUploadingGroupAttachment = true, groupErrorMessage = null) }
            when (val res = repository.sendGroupPhotoMessage(groupId, imageUri, caption, replyId)) {
                is AppResult.Success -> {
                    _messagesState.update { cur ->
                        cur.copy(
                            groupMessages = cur.groupMessages + res.data,
                            groupDraft = "",
                            groupReplyingTo = null,
                            isUploadingGroupAttachment = false,
                        )
                    }
                    loadInbox(silent = true)
                }
                is AppResult.Error -> {
                    _messagesState.update { it.copy(isUploadingGroupAttachment = false, groupErrorMessage = res.message) }
                }
            }
        }
    }

    fun sendGroupVoiceMessage(audioFile: File, durationMs: Long) {
        val state = _messagesState.value
        val groupId = state.activeGroupId ?: return
        if (state.isSendingGroupMessage || state.isUploadingGroupAttachment) {
            runCatching { audioFile.delete() }
            return
        }
        val replyId = state.groupReplyingTo?.id

        viewModelScope.launch {
            _messagesState.update { it.copy(isUploadingGroupAttachment = true, groupErrorMessage = null) }
            val embeddedBody = transcribeLocalDraftSafely(audioFile, durationMs)
            when (
                val res = repository.sendGroupVoiceNote(
                    groupId = groupId,
                    audioFile = audioFile,
                    durationMs = durationMs,
                    replyToId = replyId,
                    transcriptBody = embeddedBody,
                )
            ) {
                is AppResult.Success -> {
                    _messagesState.update { cur ->
                        cur.copy(
                            groupMessages = cur.groupMessages + res.data,
                            groupReplyingTo = null,
                            isUploadingGroupAttachment = false,
                        )
                    }
                    loadInbox(silent = true)
                }
                is AppResult.Error -> {
                    _messagesState.update { it.copy(isUploadingGroupAttachment = false, groupErrorMessage = res.message) }
                }
            }
        }
    }

    fun unsendGroupMessage(messageId: String) {
        viewModelScope.launch {
            when (val res = repository.unsendGroupMessage(messageId)) {
                is AppResult.Success -> {
                    _messagesState.update { state ->
                        state.copy(
                            groupMessages = state.groupMessages.filterNot { it.id == messageId },
                            groupReplyingTo = if (state.groupReplyingTo?.id == messageId) null else state.groupReplyingTo,
                        )
                    }
                    loadInbox(silent = true)
                }
                is AppResult.Error -> _events.tryEmit(res.message)
            }
        }
    }

    fun renameGroup(groupId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isBlank() || _messagesState.value.isSavingGroupSettings) return
        viewModelScope.launch {
            _messagesState.update { it.copy(isSavingGroupSettings = true) }
            when (val res = repository.renameGroupChat(groupId, clean)) {
                is AppResult.Success -> {
                    _messagesState.update { state ->
                        state.copy(
                            isSavingGroupSettings = false,
                            activeGroupName = if (state.activeGroupId == groupId) res.data else state.activeGroupName,
                            groupConversations = state.groupConversations.map { g ->
                                if (g.groupId == groupId) g.copy(name = res.data) else g
                            },
                        )
                    }
                    refreshActiveGroupChat(groupId, silent = true)
                    _events.tryEmit("Group renamed to \"${res.data}\".")
                }
                is AppResult.Error -> {
                    _messagesState.update { it.copy(isSavingGroupSettings = false) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun addMembersToGroup(groupId: String, memberIds: List<String>, onDone: () -> Unit = {}) {
        if (memberIds.isEmpty() || _messagesState.value.isSavingGroupSettings) return
        viewModelScope.launch {
            _messagesState.update { it.copy(isSavingGroupSettings = true) }
            when (val res = repository.addGroupMembers(groupId, memberIds)) {
                is AppResult.Success -> {
                    _messagesState.update { it.copy(isSavingGroupSettings = false) }
                    loadGroupMembers(groupId)
                    refreshActiveGroupChat(groupId, silent = true)
                    loadInbox(silent = true)
                    _events.tryEmit("Added ${res.data} member${if (res.data == 1) "" else "s"}.")
                    onDone()
                }
                is AppResult.Error -> {
                    _messagesState.update { it.copy(isSavingGroupSettings = false) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun removeMemberFromGroup(groupId: String, targetUserId: String, username: String) {
        if (_messagesState.value.isSavingGroupSettings) return
        viewModelScope.launch {
            _messagesState.update { it.copy(isSavingGroupSettings = true) }
            when (val res = repository.removeGroupMember(groupId, targetUserId)) {
                is AppResult.Success -> {
                    _messagesState.update { state ->
                        state.copy(
                            isSavingGroupSettings = false,
                            activeGroupMembers = state.activeGroupMembers.filterNot { it.userId == targetUserId },
                        )
                    }
                    refreshActiveGroupChat(groupId, silent = true)
                    loadInbox(silent = true)
                    _events.tryEmit("Removed @$username.")
                }
                is AppResult.Error -> {
                    _messagesState.update { it.copy(isSavingGroupSettings = false) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun leaveGroup(groupId: String, onLeft: () -> Unit) {
        if (_messagesState.value.isSavingGroupSettings) return
        viewModelScope.launch {
            _messagesState.update { it.copy(isSavingGroupSettings = true) }
            when (val res = repository.leaveGroupChat(groupId)) {
                is AppResult.Success -> {
                    _messagesState.update { state ->
                        state.copy(
                            isSavingGroupSettings = false,
                            activeGroupId = if (state.activeGroupId == groupId) null else state.activeGroupId,
                            groupConversations = state.groupConversations.filterNot { it.groupId == groupId },
                        )
                    }
                    _events.tryEmit("You left the group.")
                    onLeft()
                }
                is AppResult.Error -> {
                    _messagesState.update { it.copy(isSavingGroupSettings = false) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun loadActivity(markRead: Boolean = true, silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _activityState.update { it.copy(isLoading = true, errorMessage = null) }
            }
            launch { loadFollowRequestsInternal() }
            when (val res = repository.loadNotifications()) {
                is AppResult.Success -> {
                    _activityState.update {
                        it.copy(
                            notifications = if (markRead) res.data.map { n -> n.copy(isRead = true) } else res.data,
                            isLoading = false,
                            errorMessage = null,
                        )
                    }
                    if (markRead) {
                        repository.cancelLocalNotifications()
                        if (res.data.any { !it.isRead }) {
                            repository.markNotificationsRead()
                        }
                    }
                }
                is AppResult.Error -> {
                    if (!silent) {
                        _activityState.update { it.copy(isLoading = false, errorMessage = res.message) }
                    }
                }
            }
        }
    }

    private suspend fun loadFollowRequestsInternal() {
        when (val res = repository.loadPendingFollowRequests()) {
            is AppResult.Success -> _activityState.update { it.copy(followRequests = res.data) }
            is AppResult.Error -> Unit
        }
    }

    fun respondFollowRequest(
        requesterId: String,
        username: String,
        approve: Boolean,
        onResponded: () -> Unit = {},
    ) {
        if (_activityState.value.respondingRequestUserId != null) return
        viewModelScope.launch {
            _activityState.update { it.copy(respondingRequestUserId = requesterId) }
            when (val res = repository.respondToFollowRequest(requesterId, approve)) {
                is AppResult.Success -> {
                    _activityState.update { state ->
                        state.copy(
                            followRequests = state.followRequests.filterNot { it.id == requesterId },
                            respondingRequestUserId = null,
                        )
                    }
                    _events.tryEmit(
                        if (approve) "Confirmed @$username's follow request."
                        else "Removed @$username's request.",
                    )
                    onResponded()
                }
                is AppResult.Error -> {
                    _activityState.update { it.copy(respondingRequestUserId = null) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun openShareSheet(post: PostItem) {
        _shareState.value = ShareSheetState(postToShare = post, isLoadingRecipients = true)
        viewModelScope.launch {
            when (val res = repository.searchUsers("")) {
                is AppResult.Success -> {
                    _shareState.update { it.copy(recipients = res.data, isLoadingRecipients = false) }
                }
                is AppResult.Error -> {
                    _shareState.update { it.copy(isLoadingRecipients = false) }
                }
            }
        }
    }

    fun onShareSearchChanged(query: String) {
        _shareState.update { it.copy(searchQuery = query.take(30)) }
        viewModelScope.launch {
            when (val res = repository.searchUsers(query)) {
                is AppResult.Success -> _shareState.update { it.copy(recipients = res.data) }
                is AppResult.Error -> Unit
            }
        }
    }

    fun dismissShareSheet() {
        _shareState.value = ShareSheetState()
    }

    fun sharePostToUser(recipient: PublicProfile) {
        val post = _shareState.value.postToShare ?: return
        viewModelScope.launch {
            _shareState.update { it.copy(sendingToUserId = recipient.id) }
            val captionNote = if (post.caption.isNotBlank()) {
                "Shared @${post.authorUsername}'s post: ${post.caption.take(80)}"
            } else {
                "Shared @${post.authorUsername}'s post"
            }
            when (val res = repository.sendDirectMessage(recipient.id, captionNote, sharedPostId = post.id)) {
                is AppResult.Success -> {
                    _shareState.value = ShareSheetState()
                    _messagesState.update { state ->
                        if (state.activePartnerId == recipient.id && state.messages.none { it.id == res.data.id }) {
                            state.copy(messages = state.messages + res.data)
                        } else {
                            state
                        }
                    }
                    _events.tryEmit("Sent to @${recipient.username}.")
                    loadInbox(silent = true)
                }
                is AppResult.Error -> {
                    _shareState.update { it.copy(sendingToUserId = null) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    fun sharePostToActivePartner(post: PostItem, onComplete: () -> Unit = {}) {
        val partnerId = _messagesState.value.activePartnerId ?: return
        val partnerUsername = _messagesState.value.activePartnerUsername.ifBlank { "friend" }
        viewModelScope.launch {
            _messagesState.update { it.copy(isSending = true, errorMessage = null) }
            val captionNote = if (post.caption.isNotBlank()) {
                "Shared @${post.authorUsername}'s post: ${post.caption.take(80)}"
            } else {
                "Shared @${post.authorUsername}'s post"
            }
            when (val res = repository.sendDirectMessage(partnerId, captionNote, sharedPostId = post.id)) {
                is AppResult.Success -> {
                    _messagesState.update { state ->
                        val updated = if (state.messages.none { it.id == res.data.id }) {
                            state.messages + res.data
                        } else {
                            state.messages
                        }
                        state.copy(isSending = false, messages = updated)
                    }
                    _events.tryEmit("Shared @${post.authorUsername}'s post with @$partnerUsername.")
                    loadInbox(silent = true)
                    onComplete()
                }
                is AppResult.Error -> {
                    _messagesState.update { it.copy(isSending = false, errorMessage = res.message) }
                    _events.tryEmit(res.message)
                }
            }
        }
    }

    class Factory(
        private val repository: MonogramRepository,
        private val realtimeClient: SupabaseRealtimeClient,
        private val voiceSpeechEngine: VoiceSpeechTranslationEngine? = null,
        private val groupCanvasSyncEngine: GroupCanvasSyncEngine? = null,
        private val ghostShieldManager: GhostModeShieldManager? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SocialHubViewModel(
                repository,
                realtimeClient,
                voiceSpeechEngine,
                groupCanvasSyncEngine,
                ghostShieldManager,
            ) as T
    }
}
