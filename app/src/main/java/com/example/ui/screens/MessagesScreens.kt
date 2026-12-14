package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.RealtimeConnectionState
import com.example.data.VoiceRecorderHelper
import com.example.domain.BiometricAuthHelper
import com.example.domain.BiometricCapability
import com.example.domain.CallSessionInfo
import com.example.domain.CallType
import com.example.domain.DmConversation
import com.example.domain.DmMessage
import com.example.domain.DmMessageType
import com.example.domain.GhostChatKey
import com.example.domain.GroupConversation
import com.example.domain.PostItem
import com.example.domain.ThemeMode
import com.example.domain.TimeFormatters
import com.example.ui.components.ChatDateDivider
import com.example.ui.components.ChatMessageBubble
import com.example.ui.components.FullScreenPhotoPreviewDialog
import com.example.ui.components.GhostModeWindowEffect
import com.example.ui.components.GhostShieldBanner
import com.example.ui.components.GhostShieldInfoDialog
import com.example.ui.components.LiquidRibbonStudioBackdrop
import com.example.ui.components.LiquidThemeModePill
import com.example.ui.components.LocalBackdropConfig
import com.example.ui.components.MessageActionsSheet
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.NoteComposerSheet
import com.example.ui.components.NotesTraySection
import com.example.ui.components.OfflineErrorBanner
import com.example.ui.components.ProfileGlassCard
import com.example.ui.components.ProfileGlassHeader
import com.example.ui.components.ProfileGlassIconPill
import com.example.ui.components.ProfileGlassPill
import com.example.ui.components.TypingOrbLoader
import com.example.ui.components.formatAudioDuration
import com.example.ui.components.rememberVoiceNotePlayerController
import com.example.ui.theme.PlusJakartaFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.InboxFilter
import com.example.ui.viewmodel.SocialHubViewModel
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesInboxScreen(
    currentUserId: String,
    viewModel: SocialHubViewModel,
    onBack: () -> Unit,
    onOpenChat: (partnerId: String, partnerUsername: String, partnerAvatarUrl: String?) -> Unit,
    modifier: Modifier = Modifier,
    currentUsername: String = "",
    currentAvatarUrl: String? = null,
    onOpenGroupChat: (groupId: String, groupName: String) -> Unit = { _, _ -> },
    activeGroupCallIds: Set<String> = emptySet(),
    incomingCallerId: String? = null,
    themeMode: ThemeMode = ThemeMode.DARK,
    onToggleTheme: (() -> Unit)? = null,
    isOfflineMeshActive: Boolean = false,
    offlineMeshPeerCount: Int = 0,
    onOpenOfflineMesh: () -> Unit = {},
    onOpenSilentBeam: () -> Unit = {},
    showBackButton: Boolean = true,
) {
    val context = LocalContext.current
    val state by viewModel.messagesState.collectAsStateWithLifecycle()
    val lockedPartnerIds by viewModel.lockedDmPartnerIds.collectAsStateWithLifecycle()
    val ghostChatKeys by viewModel.ghostChatKeys.collectAsStateWithLifecycle()
    val extendedColors = LocalMonogramColors.current
    val isLight = themeMode == ThemeMode.LIGHT
    var showNewChatSheet by remember { mutableStateOf(false) }
    var showCreateGroupSheet by remember { mutableStateOf(false) }
    var directoryQuery by remember { mutableStateOf("") }
    var noteComposerInitial by remember { mutableStateOf<String?>(null) }
    var vaultUnlocked by remember { mutableStateOf(false) }
    var showVaultOnly by remember { mutableStateOf(false) }
    var vaultActionTarget by remember { mutableStateOf<DmConversation?>(null) }

    GhostModeWindowEffect(
        enabled = showVaultOnly && vaultUnlocked,
        token = "vault_inbox",
    )

    LaunchedEffect(Unit) {
        viewModel.loadInbox(silent = false)
    }

    LaunchedEffect(state.realtimeState) {
        val intervalMs = if (state.realtimeState == RealtimeConnectionState.LIVE) 25_000L else 5_000L
        while (true) {
            delay(intervalMs)
            viewModel.loadInbox(silent = true)
        }
    }

    fun requestUnlockVault() {
        if (vaultUnlocked) {
            showVaultOnly = true
            return
        }
        val activity = BiometricAuthHelper.findFragmentActivity(context)
        val capability = BiometricAuthHelper.checkCapability(context)
        if (activity != null && capability == BiometricCapability.AVAILABLE) {
            BiometricAuthHelper.authenticate(
                activity = activity,
                title = context.getString(R.string.vault_locked_title),
                subtitle = context.getString(R.string.vault_locked_subtitle, lockedPartnerIds.size),
                onSuccess = {
                    vaultUnlocked = true
                    showVaultOnly = true
                },
                onError = { _ -> },
            )
        } else {
            // Graceful fallback on devices without biometrics enrolled
            vaultUnlocked = true
            showVaultOnly = true
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        ProfileGlassHeader(
            leading = if (showBackButton) {
                {
                    ProfileGlassIconPill(
                        onClick = onBack,
                        modifier = Modifier.testTag("messages_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back_cd),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            } else {
                null
            },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = stringResource(R.string.messages_title),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    RealtimeStatusPill(state = state.realtimeState)
                }
            },
            trailing = {
                if (onToggleTheme != null) {
                    LiquidThemeModePill(
                        isLight = isLight,
                        onClick = onToggleTheme,
                        showIcon = false,
                        modifier = Modifier.testTag("messages_theme_toggle"),
                    )
                }
                ProfileGlassIconPill(
                    onClick = onOpenSilentBeam,
                    modifier = Modifier.testTag("messages_silent_beam_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Waves,
                        contentDescription = stringResource(R.string.ultrasonic_open_cd),
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(17.dp),
                    )
                }
                ProfileGlassIconPill(
                    onClick = { showCreateGroupSheet = true },
                    modifier = Modifier.testTag("messages_new_group_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.GroupAdd,
                        contentDescription = stringResource(R.string.group_create_title),
                        modifier = Modifier.size(18.dp),
                    )
                }
                ProfileGlassIconPill(
                    onClick = {
                        directoryQuery = ""
                        viewModel.loadUserDirectory("")
                        showNewChatSheet = true
                    },
                    modifier = Modifier.testTag("messages_new_chat_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = stringResource(R.string.messages_new_chat),
                        modifier = Modifier.size(17.dp),
                    )
                }
            },
        )

        PullToRefreshBox(
            isRefreshing = state.isLoadingInbox,
            onRefresh = { viewModel.loadInbox(silent = false) },
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp),
                ) {
                    ProfileGlassCard(
                        cornerRadius = 26.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 4.dp),
                    ) {
                        NotesTraySection(
                            currentUserId = currentUserId,
                            currentUsername = currentUsername,
                            currentAvatarUrl = currentAvatarUrl,
                            notes = state.notes,
                            onEditOwnNote = { existing -> noteComposerInitial = existing },
                            onNoteClick = { note ->
                                onOpenChat(note.userId, note.username, note.avatarUrl)
                            },
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        ProfileGlassPill(
                            activeBright = !showVaultOnly && state.inboxFilter == InboxFilter.ALL,
                            onClick = {
                                showVaultOnly = false
                                viewModel.setInboxFilter(InboxFilter.ALL)
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("messages_filter_all"),
                        ) {
                            Text(
                                text = stringResource(R.string.messages_filter_all),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        ProfileGlassPill(
                            activeBright = !showVaultOnly && state.inboxFilter == InboxFilter.DIRECT,
                            onClick = {
                                showVaultOnly = false
                                viewModel.setInboxFilter(InboxFilter.DIRECT)
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("messages_filter_direct"),
                        ) {
                            Text(
                                text = stringResource(R.string.messages_filter_direct),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        ProfileGlassPill(
                            activeBright = !showVaultOnly && state.inboxFilter == InboxFilter.GROUPS,
                            onClick = {
                                showVaultOnly = false
                                viewModel.setInboxFilter(InboxFilter.GROUPS)
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("messages_filter_groups"),
                        ) {
                            Text(
                                text = if (state.groupConversations.isNotEmpty()) {
                                    "${stringResource(R.string.messages_filter_groups)} (${state.groupConversations.size})"
                                } else {
                                    stringResource(R.string.messages_filter_groups)
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        ProfileGlassPill(
                            activeBright = showVaultOnly,
                            onClick = { requestUnlockVault() },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("messages_filter_vault"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = if (vaultUnlocked && showVaultOnly) Icons.Filled.LockOpen else Icons.Filled.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = stringResource(R.string.vault_filter_pill, lockedPartnerIds.size),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                        ProfileGlassPill(
                            activeBright = isOfflineMeshActive,
                            onClick = onOpenOfflineMesh,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("messages_open_offline_mesh"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CellTower,
                                    contentDescription = null,
                                    tint = if (isOfflineMeshActive) Color(0xFF10B981) else MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = if (offlineMeshPeerCount > 0) {
                                        "${stringResource(R.string.mesh_pill_label)} ($offlineMeshPeerCount)"
                                    } else {
                                        stringResource(R.string.mesh_pill_label)
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }

                    if (showVaultOnly && vaultUnlocked) {
                        Surface(
                            color = Color(0xFF0E293B).copy(alpha = 0.85f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                                .testTag("vault_unlocked_banner"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.LockOpen,
                                        contentDescription = null,
                                        tint = Color(0xFF38BDF8),
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.vault_locked_title),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PureWhite,
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        vaultUnlocked = false
                                        showVaultOnly = false
                                    },
                                    modifier = Modifier.testTag("vault_relock_button"),
                                ) {
                                    Text(
                                        text = stringResource(R.string.vault_relock_cta),
                                        color = Color(0xFF38BDF8),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    if (!state.errorMessage.isNullOrBlank()) {
                        OfflineErrorBanner(
                            message = state.errorMessage.orEmpty(),
                            onRetry = { viewModel.loadInbox(silent = false) },
                        )
                    }

                    val visibleConversations = remember(state.conversations, lockedPartnerIds, showVaultOnly, vaultUnlocked) {
                        if (showVaultOnly && vaultUnlocked) {
                            state.conversations.filter { it.partnerId in lockedPartnerIds }
                        } else {
                            state.conversations.filterNot { it.partnerId in lockedPartnerIds }
                        }
                    }
                    val showDirect = showVaultOnly || state.inboxFilter != InboxFilter.GROUPS
                    val showGroups = !showVaultOnly && state.inboxFilter != InboxFilter.DIRECT
                    val hasAnyVisible = (showDirect && visibleConversations.isNotEmpty()) ||
                        (showGroups && state.groupConversations.isNotEmpty())

                    if (!hasAnyVisible && !state.isLoadingInbox) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    start = 24.dp,
                                    end = 24.dp,
                                    top = 24.dp,
                                    bottom = if (showBackButton) 24.dp else 112.dp,
                                ),
                        ) {
                            ProfileGlassCard(cornerRadius = 26.dp) {
                                Text(
                                    text = when {
                                        showVaultOnly -> stringResource(R.string.vault_empty)
                                        state.inboxFilter == InboxFilter.GROUPS -> stringResource(R.string.group_inbox_empty)
                                        else -> stringResource(R.string.messages_empty)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp, vertical = 28.dp),
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 112.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("messages_inbox_list"),
                        ) {
                            if (showGroups && state.groupConversations.isNotEmpty()) {
                                items(state.groupConversations, key = { "grp_${it.groupId}" }) { group ->
                                    GroupConversationRow(
                                        group = group,
                                        hasActiveCall = group.groupId in activeGroupCallIds,
                                        onClick = { onOpenGroupChat(group.groupId, group.name) },
                                    )
                                }
                            }
                            if (showDirect && visibleConversations.isNotEmpty()) {
                                items(visibleConversations, key = { "dm_${it.partnerId}" }) { conv ->
                                    ConversationRow(
                                        conversation = conv,
                                        isIncomingCall = conv.partnerId == incomingCallerId,
                                        isVaultLocked = conv.partnerId in lockedPartnerIds,
                                        onClick = {
                                            onOpenChat(conv.partnerId, conv.partnerUsername, conv.partnerAvatarUrl)
                                        },
                                        onLongClick = { vaultActionTarget = conv },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    vaultActionTarget?.let { target ->
        val isLocked = target.partnerId in lockedPartnerIds
        val targetGhostKey = GhostChatKey.direct(target.partnerId)
        val isGhostProtected = targetGhostKey in ghostChatKeys
        AlertDialog(
            onDismissRequest = { vaultActionTarget = null },
            title = { Text("@${target.partnerUsername}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isLocked) {
                            "Move this conversation back to your main Inbox?"
                        } else {
                            "Hide this conversation inside your biometric-protected Stealth DM Vault?"
                        },
                    )
                    TextButton(
                        onClick = {
                            viewModel.toggleGhostChat(targetGhostKey, "@${target.partnerUsername}")
                            vaultActionTarget = null
                        },
                        modifier = Modifier.testTag("inbox_ghost_shield_toggle_button"),
                    ) {
                        Icon(
                            imageVector = if (isGhostProtected) Icons.Filled.Shield else Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = if (isGhostProtected) Color(0xFF38BDF8) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isGhostProtected) {
                                stringResource(R.string.ghost_mode_disable_action)
                            } else {
                                stringResource(R.string.ghost_mode_enable_action)
                            },
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.toggleLockedDmPartner(target.partnerId, target.partnerUsername)
                        vaultActionTarget = null
                    },
                    modifier = Modifier.testTag("vault_toggle_confirm_button"),
                ) {
                    Text(
                        text = if (isLocked) {
                            stringResource(R.string.vault_unlock_chat_action)
                        } else {
                            stringResource(R.string.vault_lock_chat_action)
                        },
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { vaultActionTarget = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showCreateGroupSheet) {
        CreateGroupSheet(
            currentUserId = currentUserId,
            viewModel = viewModel,
            onDismiss = { showCreateGroupSheet = false },
            onGroupCreated = { created ->
                showCreateGroupSheet = false
                onOpenGroupChat(created.groupId, created.name)
            },
        )
    }

    noteComposerInitial?.let { initial ->
        NoteComposerSheet(
            initialNote = initial,
            isSaving = state.isSavingNote,
            onDismiss = { noteComposerInitial = null },
            onSave = { body ->
                viewModel.saveUserNote(body) {
                    noteComposerInitial = null
                }
            },
        )
    }

    if (showNewChatSheet) {
        Dialog(
            onDismissRequest = { showNewChatSheet = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            BackHandler { showNewChatSheet = false }
            LiquidRibbonStudioBackdrop(backdropConfig = LocalBackdropConfig.current) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .imePadding(),
                    ) {
                        ProfileGlassHeader(
                            leading = {
                                ProfileGlassIconPill(
                                    onClick = { showNewChatSheet = false },
                                    modifier = Modifier.testTag("new_chat_back_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.action_back_cd),
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                            title = {
                                Text(
                                    text = stringResource(R.string.messages_new_chat),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            },
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 600.dp)
                                .align(Alignment.CenterHorizontally)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            ProfileGlassCard(
                                cornerRadius = 18.dp,
                                thickMul = 0.9f,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 16.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.new_chat_to_label),
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Box(
                                        contentAlignment = Alignment.CenterStart,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        if (directoryQuery.isEmpty()) {
                                            Text(
                                                text = "Search @username…",
                                                fontSize = 13.5.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        BasicTextField(
                                            value = directoryQuery,
                                            onValueChange = {
                                                directoryQuery = it.take(30)
                                                viewModel.loadUserDirectory(directoryQuery)
                                            },
                                            singleLine = true,
                                            textStyle = TextStyle(
                                                fontFamily = PlusJakartaFontFamily,
                                                fontSize = 13.5.sp,
                                                color = MaterialTheme.colorScheme.onBackground,
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("new_chat_search_input"),
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.new_chat_suggested_creators).uppercase(),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                letterSpacing = 0.7.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                            Spacer(Modifier.height(6.dp))

                            val users = state.directoryUsers.filterNot { it.id == currentUserId }
                            ProfileGlassCard(
                                cornerRadius = 26.dp,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                LazyColumn(
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    itemsIndexed(users, key = { _, u -> u.id }) { index, user ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    showNewChatSheet = false
                                                    onOpenChat(user.id, user.username, user.avatarUrl)
                                                }
                                                .padding(horizontal = 16.dp, vertical = 13.dp)
                                                .testTag("new_chat_user_${user.username}"),
                                        ) {
                                            MonogramAvatar(
                                                username = user.username,
                                                avatarUrl = user.avatarUrl,
                                                size = 40.dp,
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Text(
                                                text = "@${user.username}",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onBackground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text(
                                                text = stringResource(R.string.new_chat_action_chat),
                                                fontSize = 12.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (index < users.lastIndex) {
                                            HorizontalDivider(
                                                thickness = 1.dp,
                                                color = extendedColors.hairline,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RealtimeStatusPill(
    state: RealtimeConnectionState,
    modifier: Modifier = Modifier,
) {
    val dotColor = when (state) {
        RealtimeConnectionState.LIVE -> Color(0xFF10B981)
        RealtimeConnectionState.CONNECTING -> Color(0xFF38BDF8)
        RealtimeConnectionState.RECONNECTING -> Color(0xFFF59E0B)
        RealtimeConnectionState.DISCONNECTED -> Color(0xFF6B7280)
    }
    val label = when (state) {
        RealtimeConnectionState.LIVE -> stringResource(R.string.dm_live_badge)
        RealtimeConnectionState.CONNECTING -> stringResource(R.string.dm_syncing_badge)
        RealtimeConnectionState.RECONNECTING -> stringResource(R.string.dm_reconnecting_badge)
        RealtimeConnectionState.DISCONNECTED -> stringResource(R.string.dm_syncing_badge)
    }
    ProfileGlassCard(
        cornerRadius = 999.dp,
        thickMul = 0.85f,
        modifier = modifier
            .widthIn(min = 56.dp)
            .height(24.dp)
            .testTag("dm_realtime_status_pill"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .height(24.dp)
                .padding(horizontal = 8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ConversationRow(
    conversation: DmConversation,
    isIncomingCall: Boolean = false,
    isVaultLocked: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
) {
    val extendedColors = LocalMonogramColors.current
    ProfileGlassCard(
        cornerRadius = 24.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .testTag("dm_thread_${conversation.partnerUsername}"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
        ) {
            MonogramAvatar(
                username = conversation.partnerUsername,
                avatarUrl = conversation.partnerAvatarUrl,
                size = 44.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = "@${conversation.partnerUsername}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (isVaultLocked) {
                            Spacer(Modifier.width(5.dp))
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = stringResource(R.string.vault_locked_title),
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(13.dp),
                            )
                        }
                    }
                    if (isIncomingCall) {
                        Surface(
                            color = Color(0xFF10B981),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier
                                .padding(start = 6.dp)
                                .testTag("dm_incoming_call_badge_${conversation.partnerUsername}"),
                        ) {
                            Text(
                                text = stringResource(R.string.call_live_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = ObsidianCanvas,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    } else {
                        Text(
                            text = TimeFormatters.formatRelativeTime(conversation.lastMessageAt),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = com.example.domain.HapticPulseCodec.formatPreviewOrOriginal(conversation.lastMessage),
                        fontSize = 12.5.sp,
                        color = if (conversation.unreadCount > 0) {
                            MaterialTheme.colorScheme.onBackground
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (conversation.unreadCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(extendedColors.likeCrimson),
                        ) {
                            Text(
                                text = if (conversation.unreadCount > 9) "9+" else conversation.unreadCount.toString(),
                                color = PureWhite,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupConversationRow(
    group: GroupConversation,
    hasActiveCall: Boolean,
    onClick: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    ProfileGlassCard(
        cornerRadius = 24.dp,
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("group_thread_${group.groupId}"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                    .border(1.dp, extendedColors.hairline, CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Filled.Group,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.size(21.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = group.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (hasActiveCall) {
                        Surface(
                            color = Color(0xFF10B981),
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.padding(start = 6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.call_live_badge),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.Black,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    } else if (group.lastMessageAt.isNotBlank()) {
                        Text(
                            text = TimeFormatters.formatRelativeTime(group.lastMessageAt),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = group.lastMessage.ifBlank {
                            stringResource(R.string.group_member_count_short, group.memberCount)
                        },
                        fontSize = 12.5.sp,
                        color = if (group.unreadCount > 0) {
                            MaterialTheme.colorScheme.onBackground
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (group.unreadCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(extendedColors.likeCrimson),
                        ) {
                            Text(
                                text = if (group.unreadCount > 9) "9+" else group.unreadCount.toString(),
                                color = PureWhite,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DirectChatScreen(
    currentUserId: String,
    partnerId: String,
    partnerUsername: String,
    partnerAvatarUrl: String?,
    viewModel: SocialHubViewModel,
    onBack: () -> Unit,
    onOpenPartnerProfile: (String) -> Unit,
    onOpenSharedPost: (String) -> Unit,
    modifier: Modifier = Modifier,
    onStartVoiceCall: () -> Unit = {},
    onStartVideoCall: () -> Unit = {},
    incomingCallFromPartner: CallSessionInfo? = null,
    onAcceptIncomingCall: () -> Unit = {},
    onDeclineIncomingCall: () -> Unit = {},
    onOpenQrVerify: () -> Unit = {},
    availablePostsToShare: List<PostItem> = emptyList(),
) {
    val context = LocalContext.current
    val state by viewModel.messagesState.collectAsStateWithLifecycle()
    val verifiedPeerKeys by viewModel.verifiedPeerPublicKeys.collectAsStateWithLifecycle()
    val lockedPartnerIds by viewModel.lockedDmPartnerIds.collectAsStateWithLifecycle()
    val ghostChatKeys by viewModel.ghostChatKeys.collectAsStateWithLifecycle()
    val ghostShieldStats by viewModel.ghostShieldStats.collectAsStateWithLifecycle()
    val isPeerVerified = verifiedPeerKeys.containsKey(partnerId)
    val isThreadLockedInVault = partnerId in lockedPartnerIds
    val dmGhostKey = remember(partnerId) { GhostChatKey.direct(partnerId) }
    val isGhostEnabled = dmGhostKey in ghostChatKeys
    val effectiveGhostSecured = isGhostEnabled || isThreadLockedInVault
    val extendedColors = LocalMonogramColors.current
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val listState = rememberLazyListState()
    val voicePlayer = rememberVoiceNotePlayerController()
    val voiceRecorder = remember { VoiceRecorderHelper(context.applicationContext) }

    var isRecording by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableLongStateOf(0L) }
    var localVoiceError by remember { mutableStateOf<String?>(null) }
    var selectedMessageForActions by remember { mutableStateOf<DmMessage?>(null) }
    var previewPhotoUrl by remember { mutableStateOf<String?>(null) }
    var showE2eeInfoDialog by remember { mutableStateOf(false) }
    var showGhostShieldDialog by remember { mutableStateOf(false) }
    var showHapticOrbSheet by remember { mutableStateOf(false) }
    var showSharePostSheet by remember { mutableStateOf(false) }
    var sharePostQuery by remember { mutableStateOf("") }
    var captureAlertCount by remember(partnerId) { mutableIntStateOf(0) }
    var safetyFingerprint by remember { mutableStateOf("") }
    val hapticPulseManager = com.example.ui.components.LocalHapticPulseManager.current
    val seenIncomingPulseIds = remember(partnerId) { mutableSetOf<String>() }
    var pulseBaselineInitialized by remember(partnerId) { mutableStateOf(false) }

    LaunchedEffect(state.messages, partnerId) {
        if (!pulseBaselineInitialized) {
            if (state.messages.isNotEmpty() || !state.isLoadingChat) {
                state.messages.forEach { seenIncomingPulseIds.add(it.id) }
                pulseBaselineInitialized = true
            }
            return@LaunchedEffect
        }
        for (msg in state.messages) {
            if (seenIncomingPulseIds.add(msg.id) && msg.senderId != currentUserId && msg.messageType == DmMessageType.TEXT) {
                val pulse = com.example.domain.HapticPulseCodec.decode(msg.body)
                if (pulse != null) {
                    hapticPulseManager?.playPulse(
                        preset = pulse.preset,
                        intensity = pulse.intensity,
                        senderLabel = "@$partnerUsername",
                    )
                }
            }
        }
    }

    GhostModeWindowEffect(
        enabled = effectiveGhostSecured,
        token = "ghost_dm_$partnerId",
        onCaptureAttemptDetected = { captureAlertCount += 1 },
    )

    LaunchedEffect(partnerId, verifiedPeerKeys) {
        safetyFingerprint = viewModel.getSafetyFingerprint(partnerId)
    }

    DisposableEffect(voiceRecorder) {
        onDispose { voiceRecorder.cancel() }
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
            viewModel.sendPhotoMessage(uri)
        }
    }

    LaunchedEffect(isRecording) {
        while (isRecording) {
            delay(250L)
            recordingElapsedMs += 250L
        }
    }

    DisposableEffect(partnerId) {
        onDispose { viewModel.closeChat(partnerId) }
    }

    LaunchedEffect(partnerId) {
        viewModel.openChat(partnerId, partnerUsername, partnerAvatarUrl)
    }

    LaunchedEffect(partnerId, state.realtimeState) {
        val intervalMs = if (state.realtimeState == RealtimeConnectionState.LIVE) 25_000L else 4_000L
        while (true) {
            delay(intervalMs)
            viewModel.refreshActiveChat(partnerId, silent = true)
        }
    }

    val timelineItems = remember(state.messages) {
        buildList<Any> {
            var lastDayKey: String? = null
            for (msg in state.messages) {
                val dayKey = TimeFormatters.calendarDayKey(msg.createdAt)
                if (dayKey.isNotBlank() && dayKey != lastDayKey) {
                    add("date_$dayKey" to TimeFormatters.formatChatDateHeader(msg.createdAt))
                    lastDayKey = dayKey
                }
                add(msg)
            }
        }
    }
    val lastOutgoingMessageId = remember(state.messages, currentUserId) {
        state.messages.lastOrNull { it.senderId == currentUserId }?.id
    }

    LaunchedEffect(timelineItems.size, state.isPartnerTyping) {
        val totalItems = timelineItems.size + if (state.isPartnerTyping) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
    ) {
        ProfileGlassHeader(
            leading = {
                ProfileGlassIconPill(
                    onClick = onBack,
                    modifier = Modifier.testTag("chat_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back_cd),
                        modifier = Modifier.size(18.dp),
                    )
                }
            },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenPartnerProfile(partnerId) }
                        .padding(vertical = 2.dp),
                ) {
                    MonogramAvatar(
                        username = partnerUsername,
                        avatarUrl = state.activePartnerAvatarUrl ?: partnerAvatarUrl,
                        size = 34.dp,
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "@$partnerUsername",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            val isLive = state.realtimeState == RealtimeConnectionState.LIVE
                            val statusDotColor = when {
                                state.isPartnerTyping -> Color(0xFF38BDF8)
                                isLive -> Color(0xFF10B981)
                                else -> Color(0xFF38BDF8)
                            }
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(statusDotColor),
                            )
                            Text(
                                text = when {
                                    state.isPartnerTyping -> stringResource(R.string.dm_typing_status)
                                    isLive -> stringResource(R.string.dm_live_badge)
                                    else -> stringResource(R.string.dm_syncing_badge)
                                },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                color = if (state.isPartnerTyping) {
                                    Color(0xFF38BDF8)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                            Surface(
                                color = Color(0xFF10B981).copy(alpha = 0.16f),
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .clickable { showE2eeInfoDialog = true }
                                    .testTag("dm_e2ee_badge"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                ) {
                                    Icon(
                                        imageVector = if (isPeerVerified) Icons.Filled.VerifiedUser else Icons.Filled.Lock,
                                        contentDescription = stringResource(R.string.e2ee_dialog_title),
                                        tint = Color(0xFF10B981),
                                        modifier = Modifier.size(10.dp),
                                    )
                                    Text(
                                        text = if (isPeerVerified) {
                                            stringResource(R.string.e2ee_verified_badge_label)
                                        } else {
                                            stringResource(R.string.e2ee_badge_label)
                                        },
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF10B981),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            trailing = {
                ProfileGlassIconPill(
                    onClick = { showGhostShieldDialog = true },
                    modifier = Modifier.testTag("dm_ghost_shield_button"),
                ) {
                    Icon(
                        imageVector = if (effectiveGhostSecured) Icons.Filled.Shield else Icons.Outlined.Shield,
                        contentDescription = stringResource(R.string.ghost_mode_toggle_cd),
                        tint = if (effectiveGhostSecured) Color(0xFF38BDF8) else LocalContentColor.current,
                        modifier = Modifier.size(17.dp),
                    )
                }
                ProfileGlassIconPill(
                    onClick = onStartVoiceCall,
                    modifier = Modifier.testTag("dm_voice_call_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Call,
                        contentDescription = stringResource(R.string.call_start_voice_cd),
                        modifier = Modifier.size(17.dp),
                    )
                }
                ProfileGlassIconPill(
                    onClick = onStartVideoCall,
                    modifier = Modifier.testTag("dm_video_call_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Videocam,
                        contentDescription = stringResource(R.string.call_start_video_cd),
                        modifier = Modifier.size(18.dp),
                    )
                }
                ProfileGlassIconPill(
                    onClick = { viewModel.refreshActiveChat(partnerId, silent = false) },
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = "Refresh chat",
                        modifier = Modifier.size(17.dp),
                    )
                }
            },
        )

        GhostShieldBanner(
            visible = effectiveGhostSecured,
            captureAlertCount = captureAlertCount,
            onClick = { showGhostShieldDialog = true },
        )

        // Spatial Chat Quick Strip (Share Post, 3D Orb Pulse, Ghost Shield, QR Verify, E2EE Key)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("dm_spatial_quick_strip"),
        ) {
            ProfileGlassPill(
                onClick = { showSharePostSheet = true },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                modifier = Modifier.testTag("dm_quick_share_post_pill"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Photo,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.dm_share_post_pill),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            ProfileGlassPill(
                onClick = { showHapticOrbSheet = true },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                modifier = Modifier.testTag("dm_quick_orb_pulse_pill"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Vibration,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.dm_quick_orb_pulse),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            ProfileGlassPill(
                activeBright = effectiveGhostSecured,
                onClick = { showGhostShieldDialog = true },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                modifier = Modifier.testTag("dm_quick_ghost_shield_pill"),
            ) {
                Icon(
                    imageVector = if (effectiveGhostSecured) Icons.Filled.Shield else Icons.Outlined.Shield,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.dm_quick_ghost_shield),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            ProfileGlassPill(
                onClick = onOpenQrVerify,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                modifier = Modifier.testTag("dm_quick_qr_verify_pill"),
            ) {
                Icon(
                    imageVector = Icons.Filled.QrCode2,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.dm_quick_qr_verify),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            ProfileGlassPill(
                activeBright = isPeerVerified,
                onClick = { showE2eeInfoDialog = true },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                modifier = Modifier.testTag("dm_quick_e2ee_pill"),
            ) {
                Icon(
                    imageVector = if (isPeerVerified) Icons.Filled.VerifiedUser else Icons.Filled.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.dm_quick_e2ee_key),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }

        AnimatedVisibility(
            visible = incomingCallFromPartner != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            incomingCallFromPartner?.let { incoming ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Surface(
                        color = Color(0xFF0E3B26),
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                            .testTag("dm_incoming_call_banner"),
                    ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = if (incoming.callType == CallType.VIDEO) {
                                    Icons.Filled.Videocam
                                } else {
                                    Icons.Filled.Call
                                },
                                contentDescription = null,
                                tint = Color(0xFF34D399),
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (incoming.callType == CallType.VIDEO) {
                                        stringResource(R.string.call_incoming_video)
                                    } else {
                                        stringResource(R.string.call_incoming_voice)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = PureWhite,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = stringResource(R.string.call_ringing_subtitle),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PureWhite.copy(alpha = 0.78f),
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                color = Color(0xFFFF2E54),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .clickable(onClick = onDeclineIncomingCall)
                                    .testTag("dm_banner_decline_call"),
                            ) {
                                Text(
                                    text = stringResource(R.string.call_banner_decline),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PureWhite,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                            Surface(
                                color = Color(0xFF10B981),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier
                                    .clickable(onClick = onAcceptIncomingCall)
                                    .testTag("dm_banner_answer_call"),
                            ) {
                                Text(
                                    text = stringResource(R.string.call_banner_answer),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ObsidianCanvas,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                    }
                }
                }
            }
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            when {
                state.isLoadingChat && state.messages.isEmpty() -> {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                }
                state.messages.isEmpty() && state.errorMessage == null -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(24.dp),
                    ) {
                        MonogramAvatar(
                            username = partnerUsername,
                            avatarUrl = state.activePartnerAvatarUrl ?: partnerAvatarUrl,
                            size = 64.dp,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "@$partnerUsername",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Send a message, photo, or voice note to start.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                state.messages.isEmpty() && state.errorMessage != null -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(24.dp),
                    ) {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(8.dp))
                        TextButton(onClick = { viewModel.refreshActiveChat(partnerId, silent = false) }) {
                            Text("Retry loading messages")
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
                            .testTag("direct_chat_list"),
                    ) {
                        items(
                            timelineItems,
                            key = { item ->
                                when (item) {
                                    is Pair<*, *> -> item.first.toString()
                                    is DmMessage -> item.id.ifBlank { "${item.createdAt}_${item.senderId}_${item.body.hashCode()}" }
                                    else -> item.hashCode().toString()
                                }
                            },
                        ) { item ->
                            when (item) {
                                is Pair<*, *> -> {
                                    ChatDateDivider(label = item.second.toString())
                                }
                                is DmMessage -> {
                                    ChatMessageBubble(
                                        message = item,
                                        isMine = item.senderId == currentUserId,
                                        voicePlayer = voicePlayer,
                                        onOpenSharedPost = onOpenSharedPost,
                                        onOpenPhotoPreview = { url -> previewPhotoUrl = url },
                                        onLongPress = { selectedMessageForActions = item },
                                        showReadLabel = item.id == lastOutgoingMessageId,
                                    )
                                }
                            }
                        }

                        if (state.isPartnerTyping) {
                            item(key = "dm_typing_orb_item") {
                                TypingOrbLoader()
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = state.isPartnerTyping && state.messages.isEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                TypingOrbLoader()
            }
        }

        val bannerError = localVoiceError ?: state.errorMessage?.takeIf { state.messages.isNotEmpty() }
        if (!bannerError.isNullOrBlank()) {
            Text(
                text = bannerError,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        if (state.isUploadingAttachment) {
            ProfileGlassCard(
                cornerRadius = 18.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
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
        }

        state.replyingTo?.let { replyTarget ->
            ProfileGlassCard(
                cornerRadius = 18.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.dm_replying_to, replyTarget.senderUsername),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        val preview = when {
                            replyTarget.messageType == DmMessageType.AUDIO -> stringResource(R.string.dm_voice_note_label)
                            replyTarget.messageType == DmMessageType.IMAGE -> stringResource(R.string.dm_photo_label)
                            replyTarget.body.isNotBlank() -> com.example.domain.HapticPulseCodec.formatPreviewOrOriginal(replyTarget.body)
                            else -> stringResource(R.string.messages_shared_post)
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
                        onClick = { viewModel.setReplyTarget(null) },
                        modifier = Modifier.testTag("dm_cancel_reply_button"),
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

        if (isRecording) {
            ProfileGlassCard(
                cornerRadius = 999.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .align(Alignment.CenterHorizontally)
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .testTag("dm_recording_bar"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    ProfileGlassIconPill(
                        onClick = {
                            voiceRecorder.cancel()
                            isRecording = false
                            recordingElapsedMs = 0L
                        },
                        modifier = Modifier.testTag("dm_cancel_recording_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.dm_cancel_recording_cd),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(extendedColors.likeCrimson),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "${stringResource(R.string.dm_recording)}  ${formatAudioDuration(recordingElapsedMs)}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f),
                    )
                    ProfileGlassPill(
                        onClick = {
                            isRecording = false
                            voiceRecorder.stop()
                                .onSuccess { (file, durationMs) ->
                                    viewModel.sendVoiceMessage(file, durationMs)
                                }
                                .onFailure { err ->
                                    localVoiceError = err.message ?: "Recording failed."
                                }
                            recordingElapsedMs = 0L
                        },
                        activeBright = true,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(38.dp)
                            .testTag("dm_send_recording_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.dm_send_voice_cd),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .align(Alignment.CenterHorizontally)
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                ProfileGlassIconPill(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    enabled = !state.isUploadingAttachment && !state.isSending,
                    modifier = Modifier.testTag("chat_attach_photo_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = stringResource(R.string.dm_attach_photo_cd),
                        modifier = Modifier.size(18.dp),
                    )
                }

                ProfileGlassIconPill(
                    onClick = { showHapticOrbSheet = true },
                    enabled = !state.isSending,
                    modifier = Modifier.testTag("dm_haptic_pulse_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Vibration,
                        contentDescription = stringResource(R.string.haptic_orb_open_cd),
                        modifier = Modifier.size(18.dp),
                    )
                }

                ProfileGlassCard(
                    cornerRadius = 999.dp,
                    thickMul = 0.9f,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                    ) {
                        if (state.draftText.isEmpty()) {
                            Text(
                                text = stringResource(R.string.messages_input_hint),
                                fontSize = 13.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BasicTextField(
                            value = state.draftText,
                            onValueChange = {
                                localVoiceError = null
                                viewModel.onChatDraftChanged(it)
                            },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontFamily = PlusJakartaFontFamily,
                                fontSize = 13.5.sp,
                                color = MaterialTheme.colorScheme.onBackground,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("chat_message_input"),
                        )
                    }
                }

                if (state.draftText.isBlank()) {
                    ProfileGlassIconPill(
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
                        enabled = !state.isUploadingAttachment && !state.isSending,
                        modifier = Modifier.testTag("chat_record_voice_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = stringResource(R.string.dm_record_voice_cd),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    ProfileGlassPill(
                        onClick = viewModel::sendMessage,
                        activeBright = true,
                        enabled = !state.isSending && !state.isUploadingAttachment,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(44.dp)
                            .testTag("chat_send_button"),
                    ) {
                        if (state.isSending) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = if (isLight) Color.White else Color.Black,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.action_send_cd),
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    selectedMessageForActions?.let { msg ->
        MessageActionsSheet(
            message = msg,
            isMine = msg.senderId == currentUserId,
            onDismiss = { selectedMessageForActions = null },
            onReact = { emoji -> viewModel.reactToMessage(msg.id, emoji) },
            onReply = { viewModel.setReplyTarget(msg) },
            onUnsend = { viewModel.unsendMessage(msg.id) },
        )
    }

    previewPhotoUrl?.let { url ->
        FullScreenPhotoPreviewDialog(
            imageUrl = url,
            onDismiss = { previewPhotoUrl = null },
        )
    }

    if (showE2eeInfoDialog) {
        AlertDialog(
            onDismissRequest = { showE2eeInfoDialog = false },
            icon = {
                Icon(
                    imageVector = if (isPeerVerified) Icons.Filled.VerifiedUser else Icons.Filled.Lock,
                    contentDescription = null,
                    tint = Color(0xFF10B981),
                )
            },
            title = { Text(stringResource(R.string.e2ee_dialog_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isPeerVerified) {
                            stringResource(R.string.e2ee_dm_verified_body, partnerUsername)
                        } else {
                            stringResource(R.string.e2ee_dm_dialog_body)
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (safetyFingerprint.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = stringResource(R.string.e2ee_safety_number_label),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF10B981),
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = safetyFingerprint,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onBackground,
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = {
                            viewModel.toggleLockedDmPartner(partnerId, partnerUsername)
                            showE2eeInfoDialog = false
                        },
                        modifier = Modifier.testTag("dm_dialog_toggle_vault_button"),
                    ) {
                        Icon(
                            imageVector = if (isThreadLockedInVault) Icons.Filled.LockOpen else Icons.Filled.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isThreadLockedInVault) {
                                stringResource(R.string.vault_unlock_chat_action)
                            } else {
                                stringResource(R.string.vault_lock_chat_action)
                            },
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showE2eeInfoDialog = false
                        onOpenQrVerify()
                    },
                    modifier = Modifier.testTag("dm_e2ee_verify_qr_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.QrCode2,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.e2ee_verify_qr_cta))
                }
            },
            dismissButton = {
                TextButton(onClick = { showE2eeInfoDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showGhostShieldDialog) {
        GhostShieldInfoDialog(
            chatLabel = "@$partnerUsername",
            isGhostEnabled = isGhostEnabled,
            isVaultEnforced = isThreadLockedInVault,
            shieldStats = ghostShieldStats,
            onToggleGhost = {
                viewModel.toggleGhostChat(dmGhostKey, "@$partnerUsername")
            },
            onDismiss = { showGhostShieldDialog = false },
        )
    }

    if (showHapticOrbSheet && hapticPulseManager != null) {
        com.example.ui.components.HapticPulseOrbSheet(
            partnerUsername = partnerUsername,
            manager = hapticPulseManager,
            onSendPulseMessage = { encoded ->
                viewModel.sendHapticPulseMessage(encoded)
            },
            onDismiss = { showHapticOrbSheet = false },
        )
    }

    if (showSharePostSheet) {
        ModalBottomSheet(
            onDismissRequest = { showSharePostSheet = false },
            containerColor = if (isLight) {
                Color(0xFFF6F7FA)
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            modifier = Modifier.testTag("dm_share_post_sheet"),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = stringResource(R.string.dm_share_post_sheet_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = sharePostQuery,
                    onValueChange = { sharePostQuery = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.dm_share_post_search_hint)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Search,
                            contentDescription = null,
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dm_share_post_search_input"),
                )
                Spacer(Modifier.height(12.dp))
                val q = sharePostQuery.trim().removePrefix("@").lowercase()
                val matchingPosts = availablePostsToShare.filter { post ->
                    q.isBlank() ||
                        post.authorUsername.lowercase().contains(q) ||
                        post.caption.lowercase().contains(q)
                }
                if (matchingPosts.isEmpty()) {
                    Text(
                        text = stringResource(R.string.dm_share_post_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                    ) {
                        items(matchingPosts, key = { it.id }) { post ->
                            ProfileGlassCard(
                                cornerRadius = 18.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("dm_share_post_item_${post.id}"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                ) {
                                    AsyncImage(
                                        model = post.thumbnailUrl ?: post.mediaUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "@${post.authorUsername}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onBackground,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = post.caption.ifBlank { stringResource(R.string.messages_shared_post) },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    ProfileGlassPill(
                                        activeBright = true,
                                        onClick = {
                                            viewModel.sharePostToActivePartner(post) {
                                                showSharePostSheet = false
                                                sharePostQuery = ""
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                        modifier = Modifier.testTag("dm_share_post_send_${post.id}"),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.dm_share_post_send_btn),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
