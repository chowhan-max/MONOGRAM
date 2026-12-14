package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.BackdropConfig
import com.example.domain.FounderInviteStatus
import com.example.domain.FounderPassState
import com.example.domain.MediaType
import com.example.domain.PostItem
import com.example.domain.ProfileTab
import com.example.domain.PublicProfile
import com.example.domain.ThemeMode
import com.example.domain.TimeFormatters
import com.example.domain.UserSession
import com.example.ui.components.AccountSwitcherSheet
import com.example.ui.components.DestructiveConfirmDialog
import com.example.ui.components.FounderPassesSheet
import com.example.ui.components.LiquidRibbonStudioBackdrop
import com.example.ui.components.MonogramAvatar
import com.example.ui.components.MonogramMediaImage
import com.example.ui.components.OfflineErrorBanner
import com.example.ui.components.PrivateProfileLockedCard
import com.example.ui.components.ProfileGlassCard
import com.example.ui.components.ProfileGlassHeader
import com.example.ui.components.ProfileGlassIconPill
import com.example.ui.components.ProfileGlassPill
import com.example.ui.components.ProfileSettingsOverlay
import com.example.ui.components.ReportContentDialog
import com.example.ui.components.SettingsSubRoute
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.viewmodel.AuthMode
import com.example.ui.viewmodel.ProfileViewModel

private enum class FollowListSheetMode {
    NONE,
    FOLLOWERS,
    FOLLOWING,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    targetUserId: String,
    currentUserId: String,
    themeMode: ThemeMode,
    showBackButton: Boolean,
    viewModel: ProfileViewModel,
    onBack: () -> Unit,
    onPostClick: (String) -> Unit,
    onUserClick: (String) -> Unit,
    onMessageUser: (partnerId: String, partnerUsername: String, partnerAvatarUrl: String?) -> Unit,
    onToggleTheme: (ThemeMode) -> Unit,
    onLogout: () -> Unit,
    onUserBlockedOrUnblocked: () -> Unit,
    onOpenActivity: () -> Unit = {},
    onAddStoryClick: () -> Unit = {},
    pushNotificationsEnabled: Boolean = true,
    onTogglePushNotifications: (Boolean) -> Unit = {},
    backdropConfig: BackdropConfig = BackdropConfig(),
    onPickBackdropPhoto: (Uri) -> Unit = {},
    onBackdropBlurChanged: (Float) -> Unit = {},
    onResetBackdrop: () -> Unit = {},
    isDeveloper: Boolean = false,
    onAccountDeleted: () -> Unit = {},
    savedAccounts: List<UserSession> = emptyList(),
    onSwitchAccount: (String) -> Unit = {},
    onRemoveAccount: (String) -> Unit = {},
    onAddAccount: (AuthMode) -> Unit = {},
    founderPassState: FounderPassState = FounderPassState(),
    onMarkFounderCodeSent: (String) -> Unit = {},
    onRedeemFounderCode: (String, (Boolean) -> Unit) -> Unit = { _, cb -> cb(false) },
    onOpenHandshakeCard: () -> Unit = {},
    onOpenDigitalTwin: ((targetHandle: String, bio: String, recentCaptions: List<String>) -> Unit)? = null,
    passkeyStatusLabel: String = "Off",
    onOpenPasskeySetup: () -> Unit = {},
    verifiedBpm: Int = 72,
    onOpenLivePpg: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.profileState.collectAsStateWithLifecycle()
    val extendedColors = LocalMonogramColors.current
    val context = LocalContext.current
    val isOwnProfile = targetUserId == currentUserId
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    var settingsOverlayInitialRoute by remember { mutableStateOf<SettingsSubRoute?>(null) }
    var showAccountSwitcher by remember { mutableStateOf(false) }
    var showFounderPasses by remember { mutableStateOf(false) }
    var otherMenuExpanded by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showBlockDialog by remember { mutableStateOf(false) }
    var showDevSuspendDialog by remember { mutableStateOf(false) }
    var showDevDeleteAccountDialog by remember { mutableStateOf(false) }
    var followListMode by remember { mutableStateOf(FollowListSheetMode.NONE) }

    LaunchedEffect(targetUserId) {
        viewModel.loadProfile(targetUserId)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize(),
    ) {
        ProfileGlassHeader(
            leading = if (showBackButton) {
                {
                    ProfileGlassIconPill(
                        onClick = onBack,
                        modifier = Modifier.testTag("profile_back_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back_cd),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            } else {
                null
            },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = if (isOwnProfile) {
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showAccountSwitcher = true }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                            .testTag("profile_account_switcher_button")
                    } else {
                        Modifier
                    },
                ) {
                    if (state.details?.profile?.isPrivate == true) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = stringResource(R.string.privacy_account_title),
                            modifier = Modifier
                                .size(17.dp)
                                .padding(end = 4.dp),
                        )
                    }
                    Text(
                        text = state.details?.profile?.username?.let { "@$it" }
                            ?: stringResource(R.string.nav_profile),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isOwnProfile) {
                        Spacer(Modifier.width(3.dp))
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            contentDescription = stringResource(R.string.accounts_switch_cd),
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            },
            trailing = {
                if (isOwnProfile) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onOpenDigitalTwin != null) {
                            ProfileGlassPill(
                                onClick = {
                                    val det = state.details
                                    onOpenDigitalTwin(
                                        det?.profile?.username.orEmpty(),
                                        det?.profile?.bio.orEmpty(),
                                        det?.posts?.map { it.caption }?.filter { it.isNotBlank() }.orEmpty(),
                                    )
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                                modifier = Modifier.testTag("profile_own_digital_twin_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Psychology,
                                    contentDescription = stringResource(R.string.twin_open_cd),
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.profile_3d_twin_pill),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                )
                            }
                        }
                        ProfileGlassIconPill(
                            onClick = onOpenHandshakeCard,
                            modifier = Modifier.testTag("profile_qr_nfc_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCode2,
                                contentDescription = stringResource(R.string.handshake_card_title),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        ProfileGlassIconPill(
                            onClick = {
                                viewModel.preloadSettingsMetadata()
                                settingsOverlayInitialRoute = SettingsSubRoute.MAIN
                            },
                            modifier = Modifier.testTag("profile_settings_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = stringResource(R.string.profile_settings_cd),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                } else if (state.details != null) {
                    Box {
                        ProfileGlassIconPill(
                            onClick = { otherMenuExpanded = true },
                            modifier = Modifier.testTag("profile_more_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.feed_more_cd),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = otherMenuExpanded,
                            onDismissRequest = { otherMenuExpanded = false },
                        ) {
                            if (isDeveloper) {
                                val targetSuspended = state.details?.profile?.isSuspended == true
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (targetSuspended) "Restore Account" else "Suspend Account",
                                            color = if (targetSuspended) MaterialTheme.colorScheme.primary else extendedColors.likeCrimson,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = if (targetSuspended) Icons.Filled.CheckCircle else Icons.Filled.Block,
                                            contentDescription = null,
                                            tint = if (targetSuspended) MaterialTheme.colorScheme.primary else extendedColors.likeCrimson,
                                        )
                                    },
                                    onClick = {
                                        otherMenuExpanded = false
                                        showDevSuspendDialog = true
                                    },
                                )
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "Delete Account",
                                            color = extendedColors.likeCrimson,
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = null,
                                            tint = extendedColors.likeCrimson,
                                        )
                                    },
                                    onClick = {
                                        otherMenuExpanded = false
                                        showDevDeleteAccountDialog = true
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text("Report Account") },
                                leadingIcon = { Icon(Icons.Filled.Flag, contentDescription = null) },
                                onClick = {
                                    otherMenuExpanded = false
                                    showReportDialog = true
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = stringResource(R.string.action_block_user),
                                        color = extendedColors.likeCrimson,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.PersonOff,
                                        contentDescription = null,
                                        tint = extendedColors.likeCrimson,
                                    )
                                },
                                onClick = {
                                    otherMenuExpanded = false
                                    showBlockDialog = true
                                },
                            )
                        }
                    }
                }
            },
            modifier = Modifier.widthIn(max = 540.dp),
        )

        PullToRefreshBox(
            isRefreshing = state.isLoading && state.details != null,
            onRefresh = { viewModel.loadProfile(targetUserId) },
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize(),
            ) {
                when {
                    state.isLoading && state.details == null -> {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier
                                .padding(top = 64.dp)
                                .size(30.dp),
                        )
                    }

                    state.details == null -> {
                        OfflineErrorBanner(
                            message = state.errorMessage ?: "Could not load profile.",
                            onRetry = { viewModel.loadProfile(targetUserId) },
                            modifier = Modifier.padding(top = 16.dp),
                        )
                    }

                    else -> {
                        val details = state.details!!
                        val availableTabs = remember(isOwnProfile) {
                            if (isOwnProfile) {
                                listOf(ProfileTab.POSTS, ProfileTab.REELS, ProfileTab.SAVED)
                            } else {
                                listOf(ProfileTab.POSTS, ProfileTab.REELS)
                            }
                        }
                        val activeTab = if (state.selectedTab in availableTabs) {
                            state.selectedTab
                        } else {
                            ProfileTab.POSTS
                        }
                        val displayedPosts = remember(details, activeTab) {
                            when (activeTab) {
                                ProfileTab.POSTS -> details.posts
                                ProfileTab.REELS -> details.posts.filter { it.mediaType == MediaType.VIDEO }
                                ProfileTab.SAVED -> details.savedPosts
                            }
                        }

                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 124.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 540.dp)
                                .testTag("profile_grid"),
                        ) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "profile_header") {
                                ProfileGlassCard(
                                    cornerRadius = 26.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 6.dp),
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(16.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                    ) {
                                        // Avatar + 3-col Stats Row
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(68.dp)
                                                    .testTag("profile_avatar"),
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(68.dp)
                                                        .clip(CircleShape)
                                                        .border(
                                                            width = 1.dp,
                                                            color = if (isLight) {
                                                                Color.Black.copy(alpha = 0.14f)
                                                            } else {
                                                                Color.White.copy(alpha = 0.25f)
                                                            },
                                                            shape = CircleShape,
                                                        ),
                                                ) {
                                                    MonogramAvatar(
                                                        username = details.profile.username,
                                                        avatarUrl = details.profile.avatarUrl,
                                                        size = 68.dp,
                                                        hasFounderRing = isOwnProfile && founderPassState.hasFounderRing,
                                                        onClick = if (isOwnProfile && !state.isUploadingAvatar) {
                                                            { settingsOverlayInitialRoute = SettingsSubRoute.PHOTO }
                                                        } else {
                                                            null
                                                        },
                                                    )
                                                }
                                                if (state.isUploadingAvatar) {
                                                    CircularProgressIndicator(
                                                        strokeWidth = 2.dp,
                                                        modifier = Modifier.size(26.dp),
                                                    )
                                                } else if (isOwnProfile) {
                                                    Surface(
                                                        color = if (isLight) Color(0xFF0A0912) else Color.White,
                                                        contentColor = if (isLight) Color.White else Color.Black,
                                                        shape = CircleShape,
                                                        shadowElevation = 4.dp,
                                                        modifier = Modifier
                                                            .align(Alignment.BottomEnd)
                                                            .offset(x = 2.dp, y = 2.dp)
                                                            .size(24.dp),
                                                    ) {
                                                        Box(contentAlignment = Alignment.Center) {
                                                            Icon(
                                                                imageVector = Icons.Filled.CameraAlt,
                                                                contentDescription = stringResource(R.string.profile_change_photo),
                                                                modifier = Modifier.size(13.dp),
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.weight(1f),
                                            ) {
                                                ProfileStatCounter(
                                                    count = details.posts.size,
                                                    label = stringResource(R.string.profile_posts),
                                                    onClick = null,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                ProfileStatCounter(
                                                    count = details.followerCount,
                                                    label = stringResource(R.string.profile_followers),
                                                    onClick = { followListMode = FollowListSheetMode.FOLLOWERS },
                                                    tag = "profile_followers_stat",
                                                    modifier = Modifier.weight(1f),
                                                )
                                                ProfileStatCounter(
                                                    count = details.followingCount,
                                                    label = stringResource(R.string.profile_following),
                                                    onClick = { followListMode = FollowListSheetMode.FOLLOWING },
                                                    tag = "profile_following_stat",
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                        }

                                        // Handle + Bio
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Text(
                                                    text = "@${details.profile.username}",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onBackground,
                                                )
                                                if (isOwnProfile && founderPassState.hasFounderRing) {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = Color(0xFF38BDF8).copy(alpha = 0.16f),
                                                        border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f)),
                                                    ) {
                                                        Text(
                                                            text = "FOUNDER",
                                                            fontFamily = JetBrainsMonoFontFamily,
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = if (isLight) Color(0xFF0369A1) else Color(0xFF7DD3FC),
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                        )
                                                    }
                                                }
                                                if (onOpenLivePpg != null) {
                                                    Surface(
                                                        shape = RoundedCornerShape(999.dp),
                                                        color = Color(0xFFFB7185).copy(alpha = 0.14f),
                                                        border = BorderStroke(1.dp, Color(0xFFFB7185).copy(alpha = 0.36f)),
                                                        modifier = Modifier
                                                            .clip(RoundedCornerShape(999.dp))
                                                            .clickable(onClick = onOpenLivePpg)
                                                            .testTag("profile_live_ppg_pill"),
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Filled.FavoriteBorder,
                                                                contentDescription = null,
                                                                tint = Color(0xFFFB7185),
                                                                modifier = Modifier.size(11.dp),
                                                            )
                                                            Spacer(Modifier.width(3.dp))
                                                            Text(
                                                                text = stringResource(R.string.profile_bpm_pill, verifiedBpm),
                                                                fontFamily = JetBrainsMonoFontFamily,
                                                                fontSize = 9.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = if (isLight) Color(0xFFBE123C) else Color(0xFFFDA4AF),
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Text(
                                                text = details.profile.bio.ifBlank {
                                                    stringResource(R.string.profile_no_bio)
                                                },
                                                fontSize = 12.5.sp,
                                                lineHeight = 18.sp,
                                                color = if (details.profile.bio.isBlank()) {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                } else {
                                                    MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                                                },
                                            )
                                        }

                                        // Own vs Other Action Pills
                                        if (isOwnProfile) {
                                            Column(
                                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) {
                                                    ProfileGlassPill(
                                                        onClick = {
                                                            viewModel.preloadSettingsMetadata()
                                                            settingsOverlayInitialRoute = SettingsSubRoute.MAIN
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(44.dp)
                                                            .testTag("profile_edit_bio_button"),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Edit,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp),
                                                        )
                                                        Spacer(Modifier.width(5.dp))
                                                        Text(
                                                            text = stringResource(R.string.profile_edit_bio),
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }

                                                    ProfileGlassPill(
                                                        onClick = { settingsOverlayInitialRoute = SettingsSubRoute.PHOTO },
                                                        contentPadding = PaddingValues(horizontal = 8.dp),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(44.dp)
                                                            .testTag("profile_change_photo_button"),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.CameraAlt,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp),
                                                        )
                                                        Spacer(Modifier.width(5.dp))
                                                        Text(
                                                            text = stringResource(R.string.profile_change_photo),
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }

                                                Row(
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) {
                                                    val readyPasses = founderPassState.codes.count {
                                                        it.status == FounderInviteStatus.AVAILABLE
                                                    }
                                                    ProfileGlassPill(
                                                        onClick = { showFounderPasses = true },
                                                        contentPadding = PaddingValues(horizontal = 10.dp),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(42.dp)
                                                            .testTag("profile_founder_passes_button"),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.AutoAwesome,
                                                            contentDescription = null,
                                                            tint = Color(0xFF38BDF8),
                                                            modifier = Modifier.size(15.dp),
                                                        )
                                                        Spacer(Modifier.width(5.dp))
                                                        Text(
                                                            text = "Founder Passes ($readyPasses)",
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }

                                                    ProfileGlassPill(
                                                        onClick = onOpenHandshakeCard,
                                                        contentPadding = PaddingValues(horizontal = 10.dp),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(42.dp)
                                                            .testTag("profile_handshake_card_button"),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.QrCode2,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(15.dp),
                                                        )
                                                        Spacer(Modifier.width(5.dp))
                                                        Text(
                                                            text = "QR / NFC Card",
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1,
                                                            softWrap = false,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }

                                                    ProfileGlassIconPill(
                                                        size = 42.dp,
                                                        onClick = {
                                                            runCatching {
                                                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                                    type = "text/plain"
                                                                    putExtra(
                                                                        Intent.EXTRA_TEXT,
                                                                        "Check out @${details.profile.username} on Monogram",
                                                                    )
                                                                }
                                                                context.startActivity(
                                                                    Intent.createChooser(sendIntent, "Share @${details.profile.username}"),
                                                                )
                                                            }
                                                        },
                                                        modifier = Modifier.testTag("profile_share_button"),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Share,
                                                            contentDescription = stringResource(R.string.profile_share_btn),
                                                            modifier = Modifier.size(17.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                val followLabel = when {
                                                    details.isFollowedByMe -> stringResource(R.string.profile_following_btn)
                                                    details.isRequestedByMe -> stringResource(R.string.profile_requested_btn)
                                                    else -> stringResource(R.string.profile_follow)
                                                }
                                                ProfileGlassPill(
                                                    activeBright = !details.isFollowedByMe && !details.isRequestedByMe,
                                                    enabled = !state.isTogglingFollow,
                                                    onClick = { viewModel.toggleFollow(targetUserId) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(44.dp)
                                                        .testTag("profile_follow_button"),
                                                ) {
                                                    Text(
                                                        text = followLabel,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                }

                                                ProfileGlassPill(
                                                    onClick = {
                                                        onMessageUser(
                                                            details.profile.id,
                                                            details.profile.username,
                                                            details.profile.avatarUrl,
                                                        )
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(44.dp)
                                                        .testTag("profile_message_button"),
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.profile_message_btn),
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                    )
                                                }

                                                if (onOpenDigitalTwin != null) {
                                                    ProfileGlassIconPill(
                                                        size = 44.dp,
                                                        onClick = {
                                                            onOpenDigitalTwin(
                                                                details.profile.username,
                                                                details.profile.bio,
                                                                details.posts.map { it.caption }.filter { it.isNotBlank() },
                                                            )
                                                        },
                                                        modifier = Modifier.testTag("profile_visitor_digital_twin_button"),
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Psychology,
                                                            contentDescription = stringResource(R.string.twin_open_cd),
                                                            tint = Color(0xFF38BDF8),
                                                            modifier = Modifier.size(19.dp),
                                                        )
                                                    }
                                                }

                                                ProfileGlassIconPill(
                                                    size = 44.dp,
                                                    onClick = {
                                                        runCatching {
                                                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                                type = "text/plain"
                                                                putExtra(
                                                                    Intent.EXTRA_TEXT,
                                                                    "Check out @${details.profile.username} on Monogram",
                                                                )
                                                            }
                                                            context.startActivity(
                                                                Intent.createChooser(sendIntent, "Share @${details.profile.username}"),
                                                            )
                                                        }
                                                    },
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Share,
                                                        contentDescription = "Share profile",
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            val isPrivateLocked = !isOwnProfile && !isDeveloper && details.profile.isPrivate && !details.isFollowedByMe
                            if (isPrivateLocked) {
                                item(span = { GridItemSpan(maxLineSpan) }, key = "private_locked") {
                                    Column {
                                        HorizontalDivider(
                                            thickness = 0.8.dp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                                        )
                                        PrivateProfileLockedCard(username = details.profile.username)
                                    }
                                }
                            } else {
                                // Clean Transparent Media Tabs matching `.prof-tab` in HTML
                                item(span = { GridItemSpan(maxLineSpan) }, key = "profile_tabs") {
                                    Column(modifier = Modifier.padding(top = 6.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth()) {
                                            availableTabs.forEach { tab ->
                                                val selected = activeTab == tab
                                                val icon = when (tab) {
                                                    ProfileTab.POSTS -> Icons.Filled.GridOn
                                                    ProfileTab.REELS -> Icons.Filled.Videocam
                                                    ProfileTab.SAVED -> Icons.Filled.BookmarkBorder
                                                }
                                                val label = when (tab) {
                                                    ProfileTab.POSTS -> stringResource(R.string.profile_posts)
                                                    ProfileTab.REELS -> stringResource(R.string.reels_title)
                                                    ProfileTab.SAVED -> "Saved"
                                                }
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clickable { viewModel.selectTab(tab) }
                                                        .testTag("profile_tab_${tab.name.lowercase()}"),
                                                ) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(44.dp),
                                                    ) {
                                                        Icon(
                                                            imageVector = icon,
                                                            contentDescription = label,
                                                            tint = if (selected) {
                                                                MaterialTheme.colorScheme.onBackground
                                                            } else {
                                                                MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f)
                                                            },
                                                            modifier = Modifier.size(20.dp),
                                                        )
                                                    }
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(2.dp)
                                                            .background(
                                                                if (selected) {
                                                                    MaterialTheme.colorScheme.onBackground
                                                                } else {
                                                                    Color.Transparent
                                                                },
                                                            ),
                                                    )
                                                }
                                            }
                                        }
                                        HorizontalDivider(
                                            thickness = 0.8.dp,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                                        )
                                    }
                                }

                                if (displayedPosts.isEmpty()) {
                                    item(span = { GridItemSpan(maxLineSpan) }, key = "empty_profile_tab") {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 32.dp, vertical = 44.dp),
                                        ) {
                                            val emptyCopy = when (activeTab) {
                                                ProfileTab.POSTS -> stringResource(R.string.profile_no_posts)
                                                ProfileTab.REELS -> stringResource(R.string.profile_no_reels)
                                                ProfileTab.SAVED -> stringResource(R.string.profile_no_saved)
                                            }
                                            Text(
                                                text = emptyCopy,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 13.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center,
                                            )
                                        }
                                    }
                                } else {
                                    items(displayedPosts, key = { "${activeTab.name}_${it.id}" }) { post ->
                                        ProfileGridTile(
                                            post = post,
                                            aspectRatio = if (activeTab == ProfileTab.REELS) 0.62f else 1f,
                                            onClick = { onPostClick(post.id) },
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

    // Full-screen Settings & 11 Sub-Screens Overlay (covers Floating Nav Bar just like HTML `.modal-sheet`)
    if (settingsOverlayInitialRoute != null) {
        Dialog(
            onDismissRequest = { settingsOverlayInitialRoute = null },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
                LiquidRibbonStudioBackdrop(
                    backdropConfig = backdropConfig,
                ) {
                    ProfileSettingsOverlay(
                        initialRoute = settingsOverlayInitialRoute!!,
                        currentUserId = currentUserId,
                        profileState = state,
                        themeMode = themeMode,
                        pushNotificationsEnabled = pushNotificationsEnabled,
                        backdropConfig = backdropConfig,
                        passkeyStatusLabel = passkeyStatusLabel,
                        onOpenPasskeySetup = {
                            settingsOverlayInitialRoute = null
                            onOpenPasskeySetup()
                        },
                        onCloseAll = { settingsOverlayInitialRoute = null },
                        onLoadConnectedDevices = viewModel::loadConnectedDevices,
                        onRemoveDevice = { device ->
                            viewModel.removeConnectedDevice(device) {
                                settingsOverlayInitialRoute = null
                                onLogout()
                            }
                        },
                        onRemoveAllOtherDevices = viewModel::removeAllOtherDevices,
                        onSaveUsername = viewModel::updateUsername,
                        onSaveBio = viewModel::updateBio,
                        onUploadAvatar = viewModel::uploadAvatar,
                        onChangePassword = viewModel::changePin,
                        onOpenPost = onPostClick,
                        onUnarchivePost = { postId ->
                            viewModel.archivePost(postId, archived = false) {
                                onUserBlockedOrUnblocked()
                            }
                        },
                        onOpenNotificationsActivity = onOpenActivity,
                        onTogglePushNotifications = onTogglePushNotifications,
                        onTogglePrivacy = { enabled -> viewModel.setPrivateAccount(enabled) },
                        onLoadCloseFriends = { viewModel.loadCloseFriends("") },
                        onSearchCloseFriends = viewModel::searchCloseFriendsDirectory,
                        onToggleCloseFriend = viewModel::toggleCloseFriend,
                        onLoadBlockedUsers = viewModel::loadBlockedUsers,
                        onUnblockUser = { uid ->
                            viewModel.unblockUser(uid) { onUserBlockedOrUnblocked() }
                        },
                        onToggleTheme = onToggleTheme,
                        onPickBackdropPhoto = onPickBackdropPhoto,
                        onBackdropBlurChanged = onBackdropBlurChanged,
                        onResetBackdrop = onResetBackdrop,
                        onLogout = {
                            settingsOverlayInitialRoute = null
                            onLogout()
                        },
                        savedAccountsCount = savedAccounts.size.coerceAtLeast(1),
                        onOpenAccountsSwitcher = {
                            settingsOverlayInitialRoute = null
                            showAccountSwitcher = true
                        },
                        isDeveloper = isDeveloper,
                        onDeleteAccount = { onError ->
                            viewModel.deleteOwnAccount(
                                onDeleted = {
                                    settingsOverlayInitialRoute = null
                                    onAccountDeleted()
                                },
                                onError = onError,
                            )
                        },
                    )
                }
            }
        }
    }

    // Followers / Following Modal Bottom Sheet
    if (followListMode != FollowListSheetMode.NONE && state.details != null) {
        val details = state.details!!
        val users = if (followListMode == FollowListSheetMode.FOLLOWERS) {
            details.followerProfiles
        } else {
            details.followingProfiles
        }
        val title = if (followListMode == FollowListSheetMode.FOLLOWERS) {
            stringResource(R.string.profile_followers)
        } else {
            stringResource(R.string.profile_following)
        }

        ModalBottomSheet(
            onDismissRequest = { followListMode = FollowListSheetMode.NONE },
            containerColor = if (isLight) Color(0xFFF6F8FC) else Color(0xFF0C0C12),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp),
            ) {
                Text(
                    text = title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(bottom = 12.dp),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                Spacer(Modifier.height(10.dp))
                if (users.isEmpty()) {
                    Text(
                        text = "No accounts yet.",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(vertical = 28.dp),
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                    ) {
                        items(users, key = { it.id }) { user ->
                            FollowUserRow(
                                user = user,
                                onClick = {
                                    followListMode = FollowListSheetMode.NONE
                                    onUserClick(user.id)
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    if (showReportDialog) {
        ReportContentDialog(
            onDismiss = { showReportDialog = false },
            onSubmit = { reason ->
                viewModel.reportProfileUser(targetUserId, reason)
                showReportDialog = false
            },
        )
    }

    if (showBlockDialog && state.details != null) {
        val uname = state.details!!.profile.username
        DestructiveConfirmDialog(
            title = stringResource(R.string.dialog_block_title, uname),
            body = stringResource(R.string.dialog_block_body),
            confirmLabel = stringResource(R.string.action_block_user),
            onDismiss = { showBlockDialog = false },
            onConfirm = {
                showBlockDialog = false
                viewModel.blockProfileUser(targetUserId, uname) {
                    onUserBlockedOrUnblocked()
                    if (showBackButton) onBack()
                }
            },
        )
    }

    if (showDevSuspendDialog && state.details != null && isDeveloper) {
        val target = state.details!!.profile
        val nextSuspended = !target.isSuspended
        DestructiveConfirmDialog(
            title = if (nextSuspended) "Suspend @${target.username}?" else "Restore @${target.username}?",
            body = if (nextSuspended) {
                "Immediately revokes all active sessions and prevents @${target.username} from signing in."
            } else {
                "Allows @${target.username} to sign in again."
            },
            confirmLabel = if (nextSuspended) "Suspend" else "Restore",
            onDismiss = { showDevSuspendDialog = false },
            onConfirm = {
                showDevSuspendDialog = false
                viewModel.suspendTargetUser(target.id, nextSuspended) {
                    onUserBlockedOrUnblocked()
                }
            },
        )
    }

    if (showDevDeleteAccountDialog && state.details != null && isDeveloper) {
        val target = state.details!!.profile
        DestructiveConfirmDialog(
            title = "Delete @${target.username}?",
            body = "Permanently deletes @${target.username} and all their posts, reels, stories, comments, and sessions. This cannot be undone.",
            confirmLabel = "Delete Account",
            onDismiss = { showDevDeleteAccountDialog = false },
            onConfirm = {
                showDevDeleteAccountDialog = false
                viewModel.deleteTargetUserAccount(target.id) {
                    onUserBlockedOrUnblocked()
                    if (showBackButton) onBack()
                }
            },
        )
    }

    if (showAccountSwitcher && isOwnProfile) {
        val currentAccountList = if (savedAccounts.isNotEmpty()) {
            savedAccounts
        } else {
            state.details?.profile?.let { prof ->
                listOf(
                    UserSession(
                        userId = prof.id,
                        username = prof.username,
                        bio = prof.bio,
                        avatarUrl = prof.avatarUrl,
                        sessionToken = "",
                        isPrivate = prof.isPrivate,
                        isDeveloper = isDeveloper,
                    ),
                )
            }.orEmpty()
        }
        AccountSwitcherSheet(
            savedAccounts = currentAccountList,
            activeUserId = currentUserId,
            onDismiss = { showAccountSwitcher = false },
            onSwitchAccount = onSwitchAccount,
            onRemoveAccount = onRemoveAccount,
            onAddAccount = onAddAccount,
        )
    }

    if (showFounderPasses && isOwnProfile) {
        FounderPassesSheet(
            username = state.details?.profile?.username.orEmpty(),
            passState = founderPassState,
            onMarkCodeSent = onMarkFounderCodeSent,
            onRedeemCode = onRedeemFounderCode,
            onDismiss = { showFounderPasses = false },
        )
    }
}

@Composable
private fun ProfileStatCounter(
    count: Int,
    label: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    tag: String? = null,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 2.dp, vertical = 4.dp)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
    ) {
        Text(
            text = count.toString(),
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
        )
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun FollowUserRow(
    user: PublicProfile,
    onClick: () -> Unit,
) {
    ProfileGlassCard(
        cornerRadius = 18.dp,
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            MonogramAvatar(
                username = user.username,
                avatarUrl = user.avatarUrl,
                size = 38.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "@${user.username}",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                if (user.bio.isNotBlank()) {
                    Text(
                        text = user.bio,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ProfileGridTile(
    post: PostItem,
    aspectRatio: Float,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .testTag("profile_post_tile_${post.id}"),
    ) {
        MonogramMediaImage(
            url = if (post.mediaType == MediaType.VIDEO) {
                post.thumbnailUrl ?: post.mediaUrl
            } else {
                post.mediaUrl
            },
            contentDescription = post.caption.ifBlank { "Post by @${post.authorUsername}" },
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        if (post.mediaType == MediaType.VIDEO) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(11.dp),
                    )
                    if (post.durationMs > 0L) {
                        Text(
                            text = TimeFormatters.formatDuration(post.durationMs),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.5.sp,
                            color = Color.White,
                        )
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color.Black.copy(alpha = 0.56f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = "3D",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF7DD3FC),
                )
            }
        }
    }
}
