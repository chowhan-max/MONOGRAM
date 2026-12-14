package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SpeakerGroup
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.VoiceRecorderHelper
import com.example.domain.CallSessionInfo
import com.example.domain.CallType
import com.example.domain.GhostChatKey
import com.example.domain.GroupConversation
import com.example.domain.GroupMessage
import com.example.domain.GroupMessageType
import com.example.domain.HandshakePayload
import com.example.domain.HandshakeType
import com.example.domain.PublicProfile
import com.example.domain.TimeFormatters
import com.example.domain.TwinGroupMessageSample
import com.example.ui.components.FullScreenPhotoPreviewDialog
import com.example.ui.components.GhostModeWindowEffect
import com.example.ui.components.GhostShieldBanner
import com.example.ui.components.GhostShieldInfoDialog
import com.example.ui.components.GroupLiveCanvasMiniBar
import com.example.ui.components.GroupLiveCanvasOverlay
import com.example.ui.components.HandshakeCardSheet
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.VoiceNoteBubble
import com.example.ui.components.VoiceNotePlayerController
import com.example.ui.components.formatAudioDuration
import com.example.ui.components.rememberVoiceNotePlayerController
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.SocialHubViewModel
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupChatScreen(
    currentUserId: String,
    groupId: String,
    initialGroupName: String,
    viewModel: SocialHubViewModel,
    activeGroupCall: CallSessionInfo?,
    onBack: () -> Unit,
    onOpenMemberProfile: (String) -> Unit,
    onStartVoiceCall: (groupId: String, groupName: String) -> Unit,
    onStartVideoCall: (groupId: String, groupName: String) -> Unit,
    onJoinActiveCall: (CallSessionInfo) -> Unit,
    onHandshakeScanned: (HandshakePayload) -> Unit = {},
    onOpenSilentBeam: ((groupId: String, groupName: String) -> Unit)? = null,
    onOpenTwinBriefing: ((groupName: String, messages: List<TwinGroupMessageSample>) -> Unit)? = null,
    onOpenSwarmAudio: ((groupId: String, groupName: String) -> Unit)? = null,
    currentUsername: String = "You",
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by viewModel.messagesState.collectAsStateWithLifecycle()
    val canvasState by viewModel.groupCanvasState.collectAsStateWithLifecycle()
    val ghostChatKeys by viewModel.ghostChatKeys.collectAsStateWithLifecycle()
    val ghostShieldStats by viewModel.ghostShieldStats.collectAsStateWithLifecycle()
    val groupGhostKey = remember(groupId) { GhostChatKey.group(groupId) }
    val isGhostEnabled = groupGhostKey in ghostChatKeys
    val extendedColors = LocalMonogramColors.current
    val listState = rememberLazyListState()
    val voicePlayer = rememberVoiceNotePlayerController()
    val voiceRecorder = remember { VoiceRecorderHelper(context.applicationContext) }

    var isRecording by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableLongStateOf(0L) }
    var localVoiceError by remember { mutableStateOf<String?>(null) }
    var selectedMessageForActions by remember { mutableStateOf<GroupMessage?>(null) }
    var previewPhotoUrl by remember { mutableStateOf<String?>(null) }
    var showGroupInfoSheet by remember { mutableStateOf(false) }
    var showEventDropQr by remember { mutableStateOf(false) }
    var showE2eeInfo by remember { mutableStateOf(false) }
    var showGhostShieldDialog by remember { mutableStateOf(false) }
    var captureAlertCount by remember(groupId) { mutableIntStateOf(0) }

    val resolvedGroupName = state.activeGroupName
        .takeIf { state.activeGroupId == groupId && it.isNotBlank() }
        ?: initialGroupName.ifBlank { "Group Chat" }

    GhostModeWindowEffect(
        enabled = isGhostEnabled,
        token = "ghost_group_$groupId",
        onCaptureAttemptDetected = { captureAlertCount += 1 },
    )

    DisposableEffect(voiceRecorder, groupId) {
        onDispose {
            voiceRecorder.cancel()
            viewModel.leaveGroupCanvasView()
        }
    }

    fun startRecordingAudio() {
        localVoiceError = null
        voiceRecorder.start()
            .onSuccess {
                recordingElapsedMs = 0L
                isRecording = true
            }
            .onFailure { err ->
                localVoiceError = err.message ?: "Could not start microphone."
                isRecording = false
            }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startRecordingAudio()
        } else {
            localVoiceError = context.getString(R.string.dm_mic_permission_denied)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.sendGroupPhotoMessage(uri)
        }
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            delay(250L)
            recordingElapsedMs += 250L
        }
    }

    LaunchedEffect(groupId) {
        viewModel.openGroupChat(groupId, initialGroupName)
        while (true) {
            delay(3_000L)
            viewModel.refreshActiveGroupChat(groupId, silent = true)
        }
    }

    LaunchedEffect(state.groupMessages.size) {
        if (state.groupMessages.isNotEmpty()) {
            listState.animateScrollToItem(state.groupMessages.lastIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        TopAppBar(
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            viewModel.loadGroupMembers(groupId)
                            viewModel.loadUserDirectory("")
                            showGroupInfoSheet = true
                        }
                        .padding(vertical = 4.dp)
                        .testTag("group_header_info_trigger"),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, extendedColors.hairline),
                        modifier = Modifier.size(36.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Group,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = resolvedGroupName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val memberCount = state.activeGroupMembers.size
                            .takeIf { it > 0 }
                            ?: state.groupConversations.firstOrNull { it.groupId == groupId }?.memberCount
                            ?: 1
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.group_members_tap_info, memberCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Surface(
                                color = Color(0xFF10B981).copy(alpha = 0.16f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .clickable { showE2eeInfo = true }
                                    .testTag("group_e2ee_badge"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = stringResource(R.string.e2ee_dialog_title),
                                        tint = Color(0xFF10B981),
                                        modifier = Modifier.size(10.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.e2ee_badge_label),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF10B981),
                                    )
                                }
                            }
                        }
                    }
                }
            },
            navigationIcon = {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("group_chat_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back_cd),
                    )
                }
            },
            actions = {
                if (onOpenSwarmAudio != null) {
                    IconButton(
                        onClick = { onOpenSwarmAudio(groupId, resolvedGroupName) },
                        modifier = Modifier.testTag("group_swarm_audio_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SpeakerGroup,
                            contentDescription = stringResource(R.string.swarm_open_cd),
                            tint = Color(0xFFC084FC),
                        )
                    }
                }
                if (onOpenTwinBriefing != null) {
                    IconButton(
                        onClick = {
                            val samples = state.groupMessages.map { msg ->
                                TwinGroupMessageSample(
                                    senderHandle = msg.senderUsername.ifBlank { "member" },
                                    body = msg.body,
                                )
                            }
                            onOpenTwinBriefing(resolvedGroupName, samples)
                        },
                        modifier = Modifier.testTag("group_twin_briefing_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Psychology,
                            contentDescription = stringResource(R.string.twin_briefing_cd),
                            tint = Color(0xFF38BDF8),
                        )
                    }
                }
                IconButton(
                    onClick = { showGhostShieldDialog = true },
                    modifier = Modifier.testTag("group_ghost_shield_button"),
                ) {
                    Icon(
                        imageVector = if (isGhostEnabled) Icons.Filled.Shield else Icons.Outlined.Shield,
                        contentDescription = stringResource(R.string.ghost_mode_toggle_cd),
                        tint = if (isGhostEnabled) Color(0xFF38BDF8) else MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(
                    onClick = {
                        if (canvasState.isExpanded) {
                            viewModel.minimizeGroupCanvas()
                        } else {
                            viewModel.openGroupCanvas()
                        }
                    },
                    modifier = Modifier.testTag("group_live_canvas_button"),
                ) {
                    Box {
                        Icon(
                            imageVector = Icons.Filled.DashboardCustomize,
                            contentDescription = stringResource(R.string.canvas_open_cd),
                            tint = if (canvasState.isExpanded) Color(0xFF7DD3FC) else MaterialTheme.colorScheme.onSurface,
                        )
                        if (canvasState.hasRemoteActivity && !canvasState.isExpanded) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(CircleShape)
                                    .background(Color(0xFF10B981)),
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { onStartVoiceCall(groupId, resolvedGroupName) },
                    modifier = Modifier.testTag("group_voice_call_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = stringResource(R.string.call_start_voice_cd),
                    )
                }
                IconButton(
                    onClick = { onStartVideoCall(groupId, resolvedGroupName) },
                    modifier = Modifier.testTag("group_video_call_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Videocam,
                        contentDescription = stringResource(R.string.call_start_video_cd),
                    )
                }
                IconButton(
                    onClick = { showEventDropQr = true },
                    modifier = Modifier.testTag("group_event_drop_qr_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.QrCode2,
                        contentDescription = stringResource(R.string.handshake_event_drop_title),
                    )
                }
                IconButton(
                    onClick = {
                        viewModel.loadGroupMembers(groupId)
                        viewModel.loadUserDirectory("")
                        showGroupInfoSheet = true
                    },
                    modifier = Modifier.testTag("group_info_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Info,
                        contentDescription = stringResource(R.string.group_info_cd),
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.background,
            ),
        )
        HorizontalDivider(thickness = 1.dp, color = extendedColors.hairline)

        GhostShieldBanner(
            visible = isGhostEnabled,
            captureAlertCount = captureAlertCount,
            onClick = { showGhostShieldDialog = true },
        )

        if (activeGroupCall != null) {
            Surface(
                color = Color(0xFF0E3B26),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onJoinActiveCall(activeGroupCall) }
                    .testTag("group_active_call_banner"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = if (activeGroupCall.callType == CallType.VIDEO) {
                                Icons.Filled.Videocam
                            } else {
                                Icons.Filled.Call
                            },
                            contentDescription = null,
                            tint = Color(0xFF34D399),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (activeGroupCall.callType == CallType.VIDEO) {
                                    stringResource(R.string.call_ongoing_video)
                                } else {
                                    stringResource(R.string.call_ongoing_voice)
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = PureWhite,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = stringResource(R.string.call_participants_in_call, activeGroupCall.participantCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = PureWhite.copy(alpha = 0.78f),
                            )
                        }
                    }
                    Surface(
                        color = Color(0xFF10B981),
                        shape = RoundedCornerShape(999.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.call_join_button),
                            style = MaterialTheme.typography.labelMedium,
                            color = ObsidianCanvas,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = extendedColors.hairline)
        }

        if (!canvasState.isExpanded && (
                canvasState.hasRemoteActivity ||
                    canvasState.music.isPlaying ||
                    canvasState.countdown.isRunning
                )
        ) {
            GroupLiveCanvasMiniBar(
                state = canvasState,
                onExpand = viewModel::openGroupCanvas,
                onClose = viewModel::closeGroupCanvas,
            )
        }

        GroupLiveCanvasOverlay(
            state = canvasState,
            currentUserId = currentUserId,
            currentUsername = currentUsername,
            onSwitchMode = viewModel::switchCanvasMode,
            onMinimize = viewModel::minimizeGroupCanvas,
            onClose = viewModel::closeGroupCanvas,
            onFinishStroke = viewModel::addCanvasStroke,
            onUndoStroke = viewModel::undoCanvasStroke,
            onClearStrokes = viewModel::clearCanvasStrokes,
            onPostDrawingSnapshot = viewModel::postCanvasDrawingSnapshot,
            onSelectTrack = viewModel::selectCanvasTrack,
            onToggleMusicPlayPause = viewModel::toggleCanvasMusicPlayPause,
            onStartCountdown = viewModel::startCanvasCountdown,
            onToggleCountdownPause = viewModel::toggleCanvasCountdownPause,
            onAddCountdownMinute = viewModel::addCanvasCountdownMinute,
            onResetCountdown = viewModel::resetCanvasCountdown,
            onJoinGameSide = viewModel::joinCanvasGameSide,
            onPlayGameCell = viewModel::playCanvasGameCell,
            onResetGame = viewModel::resetCanvasGame,
        )

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                state.isLoadingGroupChat && state.groupMessages.isEmpty() -> {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                }
                state.groupMessages.isEmpty() && state.groupErrorMessage == null -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Group,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = resolvedGroupName,
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.group_chat_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                state.groupMessages.isEmpty() && state.groupErrorMessage != null -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Text(
                            text = state.groupErrorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { viewModel.refreshActiveGroupChat(groupId, silent = false) }) {
                            Text(stringResource(R.string.action_retry))
                        }
                    }
                }
                else -> {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 600.dp)
                            .testTag("group_chat_list"),
                    ) {
                        items(
                            state.groupMessages,
                            key = { it.id.ifBlank { "${it.createdAt}_${it.senderId}_${it.body.hashCode()}" } },
                        ) { msg ->
                            GroupMessageRow(
                                message = msg,
                                isMine = msg.senderId == currentUserId,
                                voicePlayer = voicePlayer,
                                onAuthorClick = { onOpenMemberProfile(msg.senderId) },
                                onOpenPhotoPreview = { url -> previewPhotoUrl = url },
                                onLongPress = { selectedMessageForActions = msg },
                            )
                        }
                    }
                }
            }
        }

        val bannerError = localVoiceError ?: state.groupErrorMessage?.takeIf { state.groupMessages.isNotEmpty() }
        if (!bannerError.isNullOrBlank()) {
            Text(
                text = bannerError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        if (state.isUploadingGroupAttachment) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.dm_uploading_media),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        state.groupReplyingTo?.let { replyTarget ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.dm_replying_to, replyTarget.senderUsername),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val preview = when {
                            replyTarget.messageType == GroupMessageType.AUDIO -> stringResource(R.string.dm_voice_note_label)
                            replyTarget.messageType == GroupMessageType.IMAGE -> stringResource(R.string.dm_photo_label)
                            else -> replyTarget.body
                        }
                        Text(
                            text = preview,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(
                        onClick = { viewModel.setGroupReplyTarget(null) },
                        modifier = Modifier.testTag("group_cancel_reply_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.dm_cancel_recording_cd),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = extendedColors.hairline)

        if (isRecording) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("group_recording_bar"),
            ) {
                IconButton(
                    onClick = {
                        voiceRecorder.cancel()
                        isRecording = false
                        recordingElapsedMs = 0L
                    },
                    modifier = Modifier.testTag("group_cancel_recording_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.dm_cancel_recording_cd),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(extendedColors.likeCrimson),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "${stringResource(R.string.dm_recording)}  ${formatAudioDuration(recordingElapsedMs)}",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        isRecording = false
                        voiceRecorder.stop()
                            .onSuccess { (file, durationMs) ->
                                viewModel.sendGroupVoiceMessage(file, durationMs)
                            }
                            .onFailure { err ->
                                localVoiceError = err.message ?: "Recording failed."
                            }
                        recordingElapsedMs = 0L
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag("group_send_recording_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.dm_send_voice_cd),
                        tint = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                IconButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    enabled = !state.isUploadingGroupAttachment && !state.isSendingGroupMessage,
                    modifier = Modifier.testTag("group_attach_photo_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = stringResource(R.string.dm_attach_photo_cd),
                    )
                }

                OutlinedTextField(
                    value = state.groupDraft,
                    onValueChange = {
                        localVoiceError = null
                        viewModel.onGroupDraftChanged(it)
                    },
                    placeholder = { Text(stringResource(R.string.group_input_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("group_message_input"),
                )
                Spacer(Modifier.width(4.dp))

                if (state.groupDraft.isBlank()) {
                    IconButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                startRecordingAudio()
                            } else {
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        enabled = !state.isUploadingGroupAttachment && !state.isSendingGroupMessage,
                        modifier = Modifier.testTag("group_record_voice_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = stringResource(R.string.dm_record_voice_cd),
                        )
                    }
                } else {
                    IconButton(
                        onClick = viewModel::sendGroupTextMessage,
                        enabled = !state.isSendingGroupMessage && !state.isUploadingGroupAttachment,
                        modifier = Modifier.testTag("group_send_button"),
                    ) {
                        if (state.isSendingGroupMessage) {
                            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.action_send_cd),
                            )
                        }
                    }
                }
            }
        }
    }

    selectedMessageForActions?.let { msg ->
        ModalBottomSheet(
            onDismissRequest = { selectedMessageForActions = null },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            viewModel.setGroupReplyTarget(msg)
                            selectedMessageForActions = null
                        }
                        .testTag("group_msg_action_reply"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Reply, contentDescription = null)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.dm_reply), style = MaterialTheme.typography.titleMedium)
                    }
                }
                if (msg.senderId == currentUserId) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                viewModel.unsendGroupMessage(msg.id)
                                selectedMessageForActions = null
                            }
                            .testTag("group_msg_action_unsend"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(16.dp),
                        ) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = null,
                                tint = extendedColors.likeCrimson,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                stringResource(R.string.dm_unsend),
                                style = MaterialTheme.typography.titleMedium,
                                color = extendedColors.likeCrimson,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showGroupInfoSheet) {
        GroupInfoSheet(
            groupId = groupId,
            groupName = resolvedGroupName,
            currentUserId = currentUserId,
            viewModel = viewModel,
            onDismiss = { showGroupInfoSheet = false },
            onOpenMemberProfile = { uid ->
                showGroupInfoSheet = false
                onOpenMemberProfile(uid)
            },
            onLeftGroup = {
                showGroupInfoSheet = false
                onBack()
            },
        )
    }

    if (showEventDropQr) {
        HandshakeCardSheet(
            targetId = groupId,
            displayLabel = resolvedGroupName,
            initialType = HandshakeType.GROUP_DROP,
            onHandshakeScanned = onHandshakeScanned,
            onDismiss = { showEventDropQr = false },
            onOpenSilentBeam = onOpenSilentBeam?.let { launcher ->
                { launcher(groupId, resolvedGroupName) }
            },
        )
    }

    previewPhotoUrl?.let { url ->
        FullScreenPhotoPreviewDialog(
            imageUrl = url,
            onDismiss = { previewPhotoUrl = null },
        )
    }

    if (showE2eeInfo) {
        AlertDialog(
            onDismissRequest = { showE2eeInfo = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = null,
                    tint = Color(0xFF10B981),
                )
            },
            title = { Text(stringResource(R.string.e2ee_dialog_title)) },
            text = {
                Text(
                    text = stringResource(R.string.e2ee_group_dialog_body),
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                TextButton(onClick = { showE2eeInfo = false }) {
                    Text(stringResource(R.string.action_done))
                }
            },
        )
    }

    if (showGhostShieldDialog) {
        GhostShieldInfoDialog(
            chatLabel = resolvedGroupName,
            isGhostEnabled = isGhostEnabled,
            isVaultEnforced = false,
            shieldStats = ghostShieldStats,
            onToggleGhost = {
                viewModel.toggleGhostChat(groupGhostKey, resolvedGroupName)
            },
            onDismiss = { showGhostShieldDialog = false },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupMessageRow(
    message: GroupMessage,
    isMine: Boolean,
    voicePlayer: VoiceNotePlayerController,
    onAuthorClick: () -> Unit,
    onOpenPhotoPreview: (String) -> Unit,
    onLongPress: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current

    if (message.messageType == GroupMessageType.SYSTEM) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, extendedColors.hairline),
            ) {
                Text(
                    text = message.body,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
        return
    }

    Row(
        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (!isMine) {
            Box(
                modifier = Modifier
                    .padding(end = 8.dp, bottom = 4.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onAuthorClick),
            ) {
                MonogramAvatar(
                    username = message.senderUsername,
                    avatarUrl = message.senderAvatarUrl,
                    size = 28.dp,
                )
            }
        }

        Column(
            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
            modifier = Modifier.widthIn(max = 290.dp),
        ) {
            if (!isMine) {
                Text(
                    text = "@${message.senderUsername}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .padding(start = 6.dp, bottom = 3.dp)
                        .clickable(onClick = onAuthorClick),
                )
            }

            val bubbleBg = if (isMine) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
            val bubbleContentColor = if (isMine) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurface
            }

            Surface(
                color = bubbleBg,
                shape = RoundedCornerShape(
                    topStart = 18.dp,
                    topEnd = 18.dp,
                    bottomStart = if (isMine) 18.dp else 4.dp,
                    bottomEnd = if (isMine) 4.dp else 18.dp,
                ),
                border = if (isMine) null else BorderStroke(1.dp, extendedColors.hairline),
                modifier = Modifier.combinedClickable(
                    onClick = {
                        if (message.messageType == GroupMessageType.IMAGE && !message.mediaUrl.isNullOrBlank()) {
                            onOpenPhotoPreview(message.mediaUrl)
                        }
                    },
                    onLongClick = onLongPress,
                ),
            ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                    if (!message.replyPreview.isNullOrBlank()) {
                        Surface(
                            color = bubbleContentColor.copy(alpha = 0.10f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                                if (!message.replySenderUsername.isNullOrBlank()) {
                                    Text(
                                        text = "@${message.replySenderUsername}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = bubbleContentColor.copy(alpha = 0.9f),
                                    )
                                }
                                Text(
                                    text = message.replyPreview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = bubbleContentColor.copy(alpha = 0.78f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    when (message.messageType) {
                        GroupMessageType.IMAGE -> {
                            if (!message.mediaUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = message.mediaUrl,
                                    contentDescription = stringResource(R.string.dm_photo_label),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 140.dp, max = 240.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                )
                            }
                            if (message.body.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = message.body,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = bubbleContentColor,
                                )
                            }
                        }
                        GroupMessageType.AUDIO -> {
                            val audioUrl = message.mediaUrl.orEmpty()
                            if (audioUrl.isNotBlank()) {
                                VoiceNoteBubble(
                                    messageId = message.id,
                                    audioUrl = audioUrl,
                                    durationMs = message.audioDurationMs,
                                    isMine = isMine,
                                    controller = voicePlayer,
                                    contentColor = bubbleContentColor,
                                    embeddedTranscriptBody = message.body,
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.dm_voice_note_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = bubbleContentColor,
                                )
                            }
                        }
                        else -> {
                            Text(
                                text = message.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = bubbleContentColor,
                            )
                        }
                    }

                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = TimeFormatters.formatRelativeTime(message.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = bubbleContentColor.copy(alpha = 0.65f),
                        modifier = Modifier.align(Alignment.End),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun CreateGroupSheet(
    currentUserId: String,
    viewModel: SocialHubViewModel,
    onDismiss: () -> Unit,
    onGroupCreated: (GroupConversation) -> Unit,
) {
    val state by viewModel.messagesState.collectAsStateWithLifecycle()
    val extendedColors = LocalMonogramColors.current
    var groupName by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    val selectedMembers = remember { mutableStateListOf<PublicProfile>() }

    LaunchedEffect(Unit) {
        viewModel.loadUserDirectory("")
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.group_create_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 12.dp),
            )

            OutlinedTextField(
                value = groupName,
                onValueChange = { groupName = it.take(60) },
                label = { Text(stringResource(R.string.group_name_label)) },
                placeholder = { Text(stringResource(R.string.group_name_hint)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_group_name_input"),
            )

            Spacer(Modifier.height(10.dp))

            if (selectedMembers.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                ) {
                    selectedMembers.forEach { user ->
                        InputChip(
                            selected = true,
                            onClick = { selectedMembers.removeAll { it.id == user.id } },
                            label = { Text("@${user.username}") },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.action_remove_cd),
                                    modifier = Modifier.size(16.dp),
                                )
                            },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = {
                    searchQuery = it.take(30)
                    viewModel.loadUserDirectory(searchQuery)
                },
                placeholder = { Text(stringResource(R.string.group_search_members_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("create_group_search_input"),
            )

            Spacer(Modifier.height(10.dp))

            val candidates = state.directoryUsers.filterNot { it.id == currentUserId }
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 260.dp),
            ) {
                items(candidates, key = { it.id }) { user ->
                    val isSelected = selectedMembers.any { it.id == user.id }
                    Surface(
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.surfaceContainerHighest
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else extendedColors.hairline,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (isSelected) {
                                    selectedMembers.removeAll { it.id == user.id }
                                } else {
                                    selectedMembers.add(user)
                                }
                            }
                            .testTag("create_group_member_${user.username}"),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            MonogramAvatar(
                                username = user.username,
                                avatarUrl = user.avatarUrl,
                                size = 36.dp,
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = "@${user.username}",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Button(
                onClick = {
                    viewModel.createGroupChat(
                        name = groupName,
                        memberIds = selectedMembers.map { it.id },
                        onCreated = onGroupCreated,
                    )
                },
                enabled = groupName.trim().isNotEmpty() && !state.isCreatingGroup,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("create_group_submit_button"),
            ) {
                if (state.isCreatingGroup) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.group_create_cta, selectedMembers.size + 1),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupInfoSheet(
    groupId: String,
    groupName: String,
    currentUserId: String,
    viewModel: SocialHubViewModel,
    onDismiss: () -> Unit,
    onOpenMemberProfile: (String) -> Unit,
    onLeftGroup: () -> Unit,
) {
    val state by viewModel.messagesState.collectAsStateWithLifecycle()
    val extendedColors = LocalMonogramColors.current

    var editName by remember(groupName) { mutableStateOf(groupName) }
    var showAddMembers by remember { mutableStateOf(false) }
    var addSearchQuery by remember { mutableStateOf("") }
    val pendingAddIds = remember { mutableStateListOf<String>() }
    var confirmLeave by remember { mutableStateOf(false) }

    val amAdmin = state.activeGroupMembers.any { it.userId == currentUserId && it.isAdmin }
    val existingMemberIds = remember(state.activeGroupMembers) {
        state.activeGroupMembers.map { it.userId }.toSet()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = stringResource(R.string.group_info_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(bottom = 12.dp),
            )

            // Rename Group Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = editName,
                    onValueChange = { editName = it.take(60) },
                    label = { Text(stringResource(R.string.group_name_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("group_rename_input"),
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { viewModel.renameGroup(groupId, editName) },
                    enabled = editName.trim().isNotEmpty() &&
                        editName.trim() != groupName &&
                        !state.isSavingGroupSettings,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("group_rename_save_button"),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }

            Spacer(Modifier.height(14.dp))

            // Members Header + Add Toggle
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.group_members_heading, state.activeGroupMembers.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                TextButton(
                    onClick = {
                        showAddMembers = !showAddMembers
                        if (showAddMembers) {
                            addSearchQuery = ""
                            pendingAddIds.clear()
                            viewModel.loadUserDirectory("")
                        }
                    },
                    modifier = Modifier.testTag("group_toggle_add_members_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PersonAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (showAddMembers) stringResource(R.string.action_done)
                        else stringResource(R.string.group_add_members),
                    )
                }
            }

            if (showAddMembers) {
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = addSearchQuery,
                    onValueChange = {
                        addSearchQuery = it.take(30)
                        viewModel.loadUserDirectory(addSearchQuery)
                    },
                    placeholder = { Text(stringResource(R.string.group_search_members_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("group_add_member_search"),
                )
                Spacer(Modifier.height(8.dp))
                val addCandidates = state.directoryUsers.filterNot { it.id in existingMemberIds }
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 180.dp),
                ) {
                    items(addCandidates, key = { it.id }) { user ->
                        val picked = user.id in pendingAddIds
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(
                                1.dp,
                                if (picked) MaterialTheme.colorScheme.primary else extendedColors.hairline,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (picked) pendingAddIds.remove(user.id) else pendingAddIds.add(user.id)
                                },
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                MonogramAvatar(
                                    username = user.username,
                                    avatarUrl = user.avatarUrl,
                                    size = 34.dp,
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("@${user.username}", modifier = Modifier.weight(1f))
                                if (picked) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }
                if (pendingAddIds.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            viewModel.addMembersToGroup(groupId, pendingAddIds.toList()) {
                                pendingAddIds.clear()
                                showAddMembers = false
                            }
                        },
                        enabled = !state.isSavingGroupSettings,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("group_confirm_add_members_button"),
                    ) {
                        Text(stringResource(R.string.group_add_selected_cta, pendingAddIds.size))
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 220.dp),
            ) {
                items(state.activeGroupMembers, key = { it.userId }) { member ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, extendedColors.hairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onOpenMemberProfile(member.userId) },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        ) {
                            MonogramAvatar(
                                username = member.username,
                                avatarUrl = member.avatarUrl,
                                size = 36.dp,
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (member.userId == currentUserId) {
                                        "@${member.username} (You)"
                                    } else {
                                        "@${member.username}"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                if (member.isAdmin) {
                                    Text(
                                        text = stringResource(R.string.group_admin_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (amAdmin && member.userId != currentUserId) {
                                IconButton(
                                    onClick = {
                                        viewModel.removeMemberFromGroup(groupId, member.userId, member.username)
                                    },
                                    enabled = !state.isSavingGroupSettings,
                                    modifier = Modifier.testTag("group_remove_member_${member.username}"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PersonRemove,
                                        contentDescription = stringResource(R.string.group_remove_member_cd),
                                        tint = extendedColors.likeCrimson,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            OutlinedButton(
                onClick = { confirmLeave = true },
                enabled = !state.isSavingGroupSettings,
                border = BorderStroke(1.dp, extendedColors.likeCrimson),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = extendedColors.likeCrimson),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("group_leave_button"),
            ) {
                Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.group_leave_cta), fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(16.dp))
        }
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(stringResource(R.string.group_leave_confirm_title)) },
            text = { Text(stringResource(R.string.group_leave_confirm_body, groupName)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmLeave = false
                        viewModel.leaveGroup(groupId, onLeft = onLeftGroup)
                    },
                ) {
                    Text(
                        stringResource(R.string.group_leave_cta),
                        color = extendedColors.likeCrimson,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
