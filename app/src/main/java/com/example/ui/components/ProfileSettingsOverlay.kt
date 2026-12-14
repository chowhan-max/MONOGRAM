package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwitchAccount
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.BackdropConfig
import com.example.domain.ConnectedDevice
import com.example.domain.ProfileDetails
import com.example.domain.ThemeMode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.ProfileUiState
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

enum class SettingsSubRoute {
    MAIN,
    SESSIONS,
    USERNAME,
    BIO,
    PHOTO,
    PIN,
    SAVED,
    ARCHIVE,
    ACTIVITY,
    CLOSE_FRIENDS,
    BLOCKED,
    BACKDROP,
}

private val CloseFriendsGreen = Color(0xFF34D399)
private val LogoutCrimson = Color(0xFFFF4D5E)

@Composable
fun ProfileSettingsOverlay(
    initialRoute: SettingsSubRoute = SettingsSubRoute.MAIN,
    currentUserId: String,
    profileState: ProfileUiState,
    themeMode: ThemeMode,
    pushNotificationsEnabled: Boolean,
    backdropConfig: BackdropConfig,
    onCloseAll: () -> Unit,
    onLoadConnectedDevices: () -> Unit,
    onRemoveDevice: (ConnectedDevice) -> Unit,
    onRemoveAllOtherDevices: () -> Unit,
    onSaveUsername: (String, () -> Unit) -> Unit,
    onSaveBio: (String, () -> Unit) -> Unit,
    onUploadAvatar: (Uri) -> Unit,
    onChangePassword: (String, () -> Unit) -> Unit,
    onOpenPost: (String) -> Unit,
    onUnarchivePost: (String) -> Unit,
    onOpenNotificationsActivity: () -> Unit,
    onTogglePushNotifications: (Boolean) -> Unit,
    onTogglePrivacy: (Boolean) -> Unit,
    onLoadCloseFriends: () -> Unit,
    onSearchCloseFriends: (String) -> Unit,
    onToggleCloseFriend: (com.example.domain.PublicProfile) -> Unit,
    onLoadBlockedUsers: () -> Unit,
    onUnblockUser: (String) -> Unit,
    onToggleTheme: (ThemeMode) -> Unit,
    onPickBackdropPhoto: (Uri) -> Unit,
    onBackdropBlurChanged: (Float) -> Unit,
    onResetBackdrop: () -> Unit,
    onLogout: () -> Unit,
    passkeyStatusLabel: String = "Off",
    onOpenPasskeySetup: () -> Unit = {},
    savedAccountsCount: Int = 1,
    onOpenAccountsSwitcher: () -> Unit = {},
    isDeveloper: Boolean = false,
    onDeleteAccount: (onError: (String) -> Unit) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var activeRoute by remember(initialRoute) { mutableStateOf(initialRoute) }
    var openedDirectlyToSubScreen by remember(initialRoute) {
        mutableStateOf(initialRoute != SettingsSubRoute.MAIN)
    }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var showAmbientLightSheet by remember { mutableStateOf(false) }
    var showShakeSerendipitySheet by remember { mutableStateOf(false) }
    val ambientLightManager = LocalAmbientLightManager.current
    val ambientLightState = ambientLightManager?.state?.collectAsStateWithLifecycle()?.value
    val shakeSerendipityManager = LocalShakeSerendipityManager.current
    val shakeSerendipityState = shakeSerendipityManager?.state?.collectAsStateWithLifecycle()?.value

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(1800L)
            toastMessage = null
        }
    }

    fun navigateBack() {
        if (activeRoute != SettingsSubRoute.MAIN && !openedDirectlyToSubScreen) {
            activeRoute = SettingsSubRoute.MAIN
        } else {
            onCloseAll()
        }
    }

    BackHandler { navigateBack() }

    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val details: ProfileDetails? = profileState.details
    val username = details?.profile?.username.orEmpty()
    val bio = details?.profile?.bio.orEmpty()
    val isPrivateAccount = details?.profile?.isPrivate == true

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = modifier.fillMaxSize(),
        ) {
        AnimatedContent(
            targetState = activeRoute,
            transitionSpec = {
                (fadeIn(tween(200)) + slideInVertically(tween(240)) { it / 28 })
                    .togetherWith(fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 28 })
            },
            label = "settings_subscreen_transition",
        ) { route ->
            when (route) {
                SettingsSubRoute.MAIN -> SettingsMainScreen(
                    username = username,
                    isPrivateAccount = isPrivateAccount,
                    isUpdatingPrivacy = profileState.isUpdatingPrivacy,
                    themeMode = themeMode,
                    pushNotificationsEnabled = pushNotificationsEnabled,
                    backdropConfig = backdropConfig,
                    connectedDevicesCount = profileState.connectedDevices.size,
                    savedCount = details?.savedPosts?.size ?: 0,
                    archivedCount = details?.archivedPosts?.size ?: 0,
                    closeFriendsCount = profileState.closeFriends.size,
                    blockedCount = profileState.blockedUsers.size,
                    onBack = onCloseAll,
                    onOpenSessions = {
                        onLoadConnectedDevices()
                        activeRoute = SettingsSubRoute.SESSIONS
                    },
                    onOpenUsername = { activeRoute = SettingsSubRoute.USERNAME },
                    onOpenBio = { activeRoute = SettingsSubRoute.BIO },
                    onOpenPhoto = { activeRoute = SettingsSubRoute.PHOTO },
                    onOpenPin = { activeRoute = SettingsSubRoute.PIN },
                    onOpenSaved = { activeRoute = SettingsSubRoute.SAVED },
                    onOpenArchive = { activeRoute = SettingsSubRoute.ARCHIVE },
                    onOpenActivity = { activeRoute = SettingsSubRoute.ACTIVITY },
                    onTogglePushNotifications = onTogglePushNotifications,
                    onTogglePrivacy = onTogglePrivacy,
                    onOpenCloseFriends = {
                        onLoadCloseFriends()
                        activeRoute = SettingsSubRoute.CLOSE_FRIENDS
                    },
                    onOpenBlocked = {
                        onLoadBlockedUsers()
                        activeRoute = SettingsSubRoute.BLOCKED
                    },
                    onToggleTheme = onToggleTheme,
                    onOpenBackdrop = { activeRoute = SettingsSubRoute.BACKDROP },
                    ambientLightSummary = ambientLightState?.mode?.label ?: "Sensor Auto",
                    onOpenAmbientLight = { showAmbientLightSheet = true },
                    shakeSerendipitySummary = if (shakeSerendipityState?.isEnabled == false) {
                        "Off"
                    } else {
                        shakeSerendipityState?.sensitivity?.label ?: "Balanced"
                    },
                    onOpenShakeSerendipity = { showShakeSerendipitySheet = true },
                    passkeyStatusLabel = passkeyStatusLabel,
                    onOpenPasskeySetup = onOpenPasskeySetup,
                    isDeveloper = isDeveloper,
                    savedAccountsCount = savedAccountsCount,
                    onOpenAccountsSwitcher = onOpenAccountsSwitcher,
                    onLogout = {
                        toastMessage = "Logged out"
                        onLogout()
                    },
                    onDeleteAccount = { showDeleteAccountDialog = true },
                )

                SettingsSubRoute.SESSIONS -> SessionsSubScreen(
                    devices = profileState.connectedDevices,
                    isLoading = profileState.isLoadingDevices,
                    revokingSessionId = profileState.revokingSessionId,
                    isRevokingOthers = profileState.isRevokingOthers,
                    errorMessage = profileState.devicesErrorMessage,
                    onBack = { navigateBack() },
                    onRefresh = onLoadConnectedDevices,
                    onRemoveDevice = { device ->
                        onRemoveDevice(device)
                        toastMessage = "Session logged out"
                    },
                    onRemoveAllOtherDevices = {
                        onRemoveAllOtherDevices()
                        toastMessage = "Logged out of all other devices"
                    },
                )

                SettingsSubRoute.USERNAME -> EditUsernameSubScreen(
                    currentUsername = username,
                    onBack = { navigateBack() },
                    onSaveUsername = onSaveUsername,
                    onToast = { toastMessage = it },
                )

                SettingsSubRoute.BIO -> EditBioSubScreen(
                    currentBio = bio,
                    isSaving = profileState.isSavingBio,
                    onBack = { navigateBack() },
                    onSaveBio = onSaveBio,
                    onToast = { toastMessage = it },
                )

                SettingsSubRoute.PHOTO -> ChangePhotoSubScreen(
                    username = username,
                    avatarUrl = details?.profile?.avatarUrl,
                    isUploading = profileState.isUploadingAvatar,
                    onBack = { navigateBack() },
                    onUploadAvatar = { uri ->
                        onUploadAvatar(uri)
                        toastMessage = "Profile photo updated"
                    },
                )

                SettingsSubRoute.PIN -> ChangePinSubScreen(
                    username = username,
                    isChangingPin = profileState.isChangingPin,
                    onBack = { navigateBack() },
                    onChangePassword = onChangePassword,
                    onToast = { toastMessage = it },
                )

                SettingsSubRoute.SAVED -> SavedPostsSubScreen(
                    savedPosts = details?.savedPosts.orEmpty(),
                    onBack = { navigateBack() },
                    onOpenPost = { postId ->
                        onCloseAll()
                        onOpenPost(postId)
                    },
                )

                SettingsSubRoute.ARCHIVE -> ArchiveSubScreen(
                    archivedPosts = details?.archivedPosts.orEmpty(),
                    onBack = { navigateBack() },
                    onUnarchive = { postId ->
                        onUnarchivePost(postId)
                        toastMessage = "Restored to profile"
                    },
                )

                SettingsSubRoute.ACTIVITY -> YourActivitySubScreen(
                    details = details,
                    onBack = { navigateBack() },
                    onOpenNotificationsActivity = {
                        onCloseAll()
                        onOpenNotificationsActivity()
                    },
                )

                SettingsSubRoute.CLOSE_FRIENDS -> CloseFriendsSubScreen(
                    currentUserId = currentUserId,
                    closeFriends = profileState.closeFriends,
                    directoryUsers = profileState.closeFriendsDirectory,
                    isLoading = profileState.isLoadingCloseFriends,
                    onBack = { navigateBack() },
                    onSearchChange = onSearchCloseFriends,
                    onToggleFriend = onToggleCloseFriend,
                )

                SettingsSubRoute.BLOCKED -> BlockedUsersSubScreen(
                    blockedUsers = profileState.blockedUsers,
                    isLoading = profileState.isLoadingBlocked,
                    onBack = { navigateBack() },
                    onUnblockUser = { uid ->
                        onUnblockUser(uid)
                        toastMessage = "User unblocked"
                    },
                )

                SettingsSubRoute.BACKDROP -> BackdropStudioSubScreen(
                    backdropConfig = backdropConfig,
                    onBack = { navigateBack() },
                    onPickBackdropPhoto = { uri ->
                        onPickBackdropPhoto(uri)
                        toastMessage = "Backdrop updated"
                    },
                    onBackdropBlurChanged = onBackdropBlurChanged,
                    onResetBackdrop = {
                        onResetBackdrop()
                        toastMessage = "Reset to Silk backdrop"
                    },
                )
            }
        }

        ProfileFloatingToast(
            message = toastMessage,
            modifier = Modifier.align(Alignment.TopCenter),
        )
        }

        if (showDeleteAccountDialog) {
            val isDeleting = profileState.isDeletingAccount
            AlertDialog(
                onDismissRequest = {
                    if (!isDeleting) showDeleteAccountDialog = false
                },
                title = {
                    Text(
                        text = stringResource(
                            R.string.settings_delete_account_confirm_title,
                            username.ifBlank { "account" },
                        ),
                    )
                },
                text = {
                    Text(
                        text = stringResource(R.string.settings_delete_account_confirm_body),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                confirmButton = {
                    Button(
                        enabled = !isDeleting,
                        onClick = {
                            onDeleteAccount { errorMsg ->
                                showDeleteAccountDialog = false
                                toastMessage = errorMsg
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = LogoutCrimson,
                            contentColor = Color.White,
                        ),
                        modifier = Modifier.testTag("confirm_delete_account_button"),
                    ) {
                        if (isDeleting) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(stringResource(R.string.settings_delete_account_confirm_cta))
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !isDeleting,
                        onClick = { showDeleteAccountDialog = false },
                        modifier = Modifier.testTag("cancel_delete_account_button"),
                    ) {
                        Text(stringResource(R.string.action_cancel))
                    }
                },
            )
        }

        if (showAmbientLightSheet) {
            AmbientLightSheet(
                onDismiss = { showAmbientLightSheet = false },
            )
        }

        if (showShakeSerendipitySheet) {
            ShakeSerendipitySheet(
                posts = emptyList(),
                onDismiss = { showShakeSerendipitySheet = false },
            )
        }
    }
}

@Composable
private fun SettingsMainScreen(
    username: String,
    isPrivateAccount: Boolean,
    isUpdatingPrivacy: Boolean,
    themeMode: ThemeMode,
    pushNotificationsEnabled: Boolean,
    backdropConfig: BackdropConfig,
    connectedDevicesCount: Int,
    savedCount: Int,
    archivedCount: Int,
    closeFriendsCount: Int,
    blockedCount: Int,
    onBack: () -> Unit,
    onOpenSessions: () -> Unit,
    onOpenUsername: () -> Unit,
    onOpenBio: () -> Unit,
    onOpenPhoto: () -> Unit,
    onOpenPin: () -> Unit,
    onOpenSaved: () -> Unit,
    onOpenArchive: () -> Unit,
    onOpenActivity: () -> Unit,
    onTogglePushNotifications: (Boolean) -> Unit,
    onTogglePrivacy: (Boolean) -> Unit,
    onOpenCloseFriends: () -> Unit,
    onOpenBlocked: () -> Unit,
    onToggleTheme: (ThemeMode) -> Unit,
    onOpenBackdrop: () -> Unit,
    ambientLightSummary: String = "Sensor Auto",
    onOpenAmbientLight: () -> Unit = {},
    shakeSerendipitySummary: String = "Balanced",
    onOpenShakeSerendipity: () -> Unit = {},
    passkeyStatusLabel: String = "Off",
    onOpenPasskeySetup: () -> Unit = {},
    savedAccountsCount: Int = 1,
    onOpenAccountsSwitcher: () -> Unit = {},
    isDeveloper: Boolean = false,
    onLogout: () -> Unit,
    onDeleteAccount: () -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    val q = searchQuery.trim().lowercase()
    fun matches(vararg words: String): Boolean = q.isEmpty() || words.any { it.lowercase().contains(q) }

    val showDevices = matches("where you're logged in", "devices", "sessions", "locations")
    val showUsername = matches("edit username", "handle", username)
    val showBio = matches("edit bio", "profile")
    val showPhoto = matches("change profile photo", "avatar", "photo")
    val showPin = matches("change secret pin", "pin", "password", "security")
    val showGroup1 = showDevices || showUsername || showBio || showPhoto || showPin

    val showSaved = matches("saved", "bookmarks")
    val showArchive = matches("archive", "story")
    val showActivity = matches("your activity", "activity", "insights", "stats")
    val showNotif = matches("notifications", "likes", "comments", "followers")
    val showGroup2 = showSaved || showArchive || showActivity || showNotif

    val showPrivacy = matches("profile privacy", "public", "private")
    val showPasskey = matches("passkey", "stealth", "decoy", "vault", "lock", "pattern", "pin", "biometric", "privacy")
    val showCloseFriends = matches("close friends")
    val showBlocked = matches("blocked")
    val showGroup3 = showPrivacy || showPasskey || showCloseFriends || showBlocked

    val showAppearance = matches("appearance", "amoled", "theme", "dark", "light")
    val showBackdrop = matches("backdrop", "wallpaper", "blur", "photo")
    val showAmbientLight = matches("ambient", "light", "twilight", "shader", "lux", "warmth", "adaptive")
    val showShakeSerendipity = matches("shake", "shuffle", "serendipity", "motion", "kinetic", "accelerometer")
    val showGroup4 = showAppearance || showBackdrop || showAmbientLight || showShakeSerendipity

    val showAccounts = matches("accounts", "switch account", "add account", "multiple accounts", "login", username)
    val showLogout = matches("log out", "logout", "login")
    val showDeleteAccount = !isDeveloper &&
        matches("delete account", "delete", "permanently", "remove account", "close account", "account")

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize(),
    ) {
        ProfileGlassHeader(
            leading = {
                ProfileGlassIconPill(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back_cd),
                        modifier = Modifier.size(19.dp),
                    )
                }
            },
            title = {
                Text(
                    text = stringResource(R.string.settings_title),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailing = {
                LiquidThemeModePill(
                    isLight = themeMode == ThemeMode.LIGHT,
                    onClick = {
                        val next = if (themeMode == ThemeMode.LIGHT) ThemeMode.DARK else ThemeMode.LIGHT
                        onToggleTheme(next)
                    },
                    showIcon = false,
                    modifier = Modifier.testTag("settings_header_theme_toggle"),
                )
            },
            modifier = Modifier.widthIn(max = 480.dp),
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .padding(bottom = 28.dp),
        ) {
            // Search Card (rounded 18.dp, 44.dp height)
            ProfileGlassCard(cornerRadius = 18.dp) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .padding(horizontal = 14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.settings_search_hint),
                                fontSize = 13.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it.take(40) },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onBackground),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_search_input"),
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("settings_search_clear_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.action_cancel),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // Group 1: Your account
            if (showGroup1) {
                SettingsGroupBlock(label = stringResource(R.string.settings_section_account)) {
                    var rendered = false
                    if (showDevices) {
                        SettingsNavRow(
                            icon = Icons.Filled.Devices,
                            title = stringResource(R.string.settings_where_logged_in),
                            subtitle = stringResource(R.string.settings_where_logged_in_subtitle),
                            trailing = if (connectedDevicesCount > 0) "$connectedDevicesCount ›" else "›",
                            testTag = "settings_connected_devices_row",
                            onClick = onOpenSessions,
                        )
                        rendered = true
                    }
                    if (showUsername) {
                        if (rendered) SettingsGroupDivider()
                        SettingsNavRow(
                            icon = Icons.Filled.AlternateEmail,
                            title = stringResource(R.string.profile_edit_username),
                            trailing = if (username.isNotBlank()) "@$username ›" else "›",
                            testTag = "settings_edit_username_button",
                            onClick = onOpenUsername,
                        )
                        rendered = true
                    }
                    if (showBio) {
                        if (rendered) SettingsGroupDivider()
                        SettingsNavRow(
                            icon = Icons.Filled.Edit,
                            title = stringResource(R.string.settings_edit_bio),
                            trailing = "›",
                            testTag = "settings_edit_bio_row",
                            onClick = onOpenBio,
                        )
                        rendered = true
                    }
                    if (showPhoto) {
                        if (rendered) SettingsGroupDivider()
                        SettingsNavRow(
                            icon = Icons.Filled.CameraAlt,
                            title = stringResource(R.string.settings_change_photo),
                            trailing = "›",
                            testTag = "settings_change_photo_row",
                            onClick = onOpenPhoto,
                        )
                        rendered = true
                    }
                    if (showPin) {
                        if (rendered) SettingsGroupDivider()
                        SettingsNavRow(
                            icon = Icons.Filled.Key,
                            title = stringResource(R.string.settings_change_pin),
                            trailing = "›",
                            testTag = "settings_change_pin_row",
                            onClick = onOpenPin,
                        )
                    }
                }
            }

            // Group 2: How you use Monogram
            if (showGroup2) {
                SettingsGroupBlock(label = stringResource(R.string.settings_section_usage)) {
                    var rendered = false
                    if (showSaved) {
                        SettingsNavRow(
                            icon = Icons.Filled.BookmarkBorder,
                            title = stringResource(R.string.settings_saved),
                            trailing = "$savedCount ›",
                            testTag = "settings_saved_row",
                            onClick = onOpenSaved,
                        )
                        rendered = true
                    }
                    if (showArchive) {
                        if (rendered) SettingsGroupDivider()
                        SettingsNavRow(
                            icon = Icons.Filled.Archive,
                            title = stringResource(R.string.settings_archive),
                            trailing = "$archivedCount ›",
                            testTag = "settings_archive_button",
                            onClick = onOpenArchive,
                        )
                        rendered = true
                    }
                    if (showActivity) {
                        if (rendered) SettingsGroupDivider()
                        SettingsNavRow(
                            icon = Icons.Filled.BarChart,
                            title = stringResource(R.string.settings_your_activity),
                            trailing = "›",
                            testTag = "settings_your_activity_row",
                            onClick = onOpenActivity,
                        )
                        rendered = true
                    }
                    if (showNotif) {
                        if (rendered) SettingsGroupDivider()
                        SettingsToggleRow(
                            icon = Icons.Filled.NotificationsNone,
                            title = stringResource(R.string.notif_settings_title),
                            subtitle = stringResource(
                                if (pushNotificationsEnabled) R.string.notif_settings_subtitle_on
                                else R.string.notif_settings_subtitle_off,
                            ),
                            checked = pushNotificationsEnabled,
                            enabled = true,
                            switchTag = "settings_push_notifications_switch",
                            onCheckedChange = onTogglePushNotifications,
                        )
                    }
                }
            }

            // Group 3: Who can see your content
            if (showGroup3) {
                SettingsGroupBlock(label = stringResource(R.string.settings_section_privacy)) {
                    var rendered = false
                    if (showPrivacy) {
                        SettingsToggleRow(
                            icon = Icons.Filled.Lock,
                            title = stringResource(R.string.settings_profile_privacy),
                            subtitle = stringResource(
                                if (isPrivateAccount) R.string.settings_privacy_private
                                else R.string.settings_privacy_public,
                            ),
                            checked = isPrivateAccount,
                            enabled = !isUpdatingPrivacy,
                            switchTag = "settings_private_account_switch",
                            onCheckedChange = onTogglePrivacy,
                        )
                        rendered = true
                    }
                    if (showPasskey) {
                        if (rendered) SettingsGroupDivider()
                        SettingsNavRow(
                            icon = Icons.Filled.Key,
                            iconTint = Color(0xFF38BDF8),
                            title = stringResource(R.string.stealth_decoy_title),
                            trailing = "$passkeyStatusLabel ›",
                            testTag = "settings_passkey_stealth_button",
                            onClick = onOpenPasskeySetup,
                        )
                        rendered = true
                    }
                    if (showCloseFriends) {
                        if (rendered) SettingsGroupDivider()
                        SettingsNavRow(
                            icon = Icons.Filled.Star,
                            iconTint = CloseFriendsGreen,
                            title = stringResource(R.string.close_friends_title),
                            trailing = "$closeFriendsCount ›",
                            testTag = "settings_close_friends_button",
                            onClick = onOpenCloseFriends,
                        )
                        rendered = true
                    }
                    if (showBlocked) {
                        if (rendered) SettingsGroupDivider()
                        SettingsNavRow(
                            icon = Icons.Filled.PersonOff,
                            title = stringResource(R.string.settings_blocked),
                            trailing = "$blockedCount ›",
                            testTag = "settings_blocked_users_button",
                            onClick = onOpenBlocked,
                        )
                    }
                }
            }

            // Group 4: Your app and media
            if (showGroup4) {
                SettingsGroupBlock(label = stringResource(R.string.settings_section_app)) {
                    if (showAppearance) {
                        SettingsToggleRow(
                            icon = Icons.Filled.DarkMode,
                            title = stringResource(R.string.settings_appearance),
                            subtitle = if (themeMode == ThemeMode.DARK) "AMOLED Black" else "Light Alabaster",
                            checked = themeMode == ThemeMode.DARK,
                            enabled = true,
                            switchTag = "settings_theme_switch",
                            onCheckedChange = { dark ->
                                onToggleTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT)
                            },
                        )
                    }
                    if (showAppearance && showBackdrop) {
                        SettingsGroupDivider()
                    }
                    if (showBackdrop) {
                        SettingsNavRow(
                            icon = Icons.Filled.Image,
                            title = stringResource(R.string.backdrop_studio_title),
                            subtitle = stringResource(R.string.backdrop_studio_subtitle),
                            trailing = if (backdropConfig.hasCustomPhoto) {
                                "${backdropConfig.blurRadiusDp.roundToInt()}dp ›"
                            } else {
                                "Silk ›"
                            },
                            testTag = "settings_backdrop_row",
                            onClick = onOpenBackdrop,
                        )
                    }
                    if ((showAppearance || showBackdrop) && showAmbientLight) {
                        SettingsGroupDivider()
                    }
                    if (showAmbientLight) {
                        SettingsNavRow(
                            icon = Icons.Filled.WbTwilight,
                            title = stringResource(R.string.ambient_light_title),
                            subtitle = stringResource(R.string.ambient_light_subtitle),
                            trailing = "$ambientLightSummary ›",
                            testTag = "settings_ambient_light_row",
                            onClick = onOpenAmbientLight,
                        )
                    }
                    if ((showAppearance || showBackdrop || showAmbientLight) && showShakeSerendipity) {
                        SettingsGroupDivider()
                    }
                    if (showShakeSerendipity) {
                        SettingsNavRow(
                            icon = Icons.Filled.Shuffle,
                            title = stringResource(R.string.shake_serendipity_title),
                            subtitle = stringResource(R.string.shake_serendipity_subtitle),
                            trailing = "$shakeSerendipitySummary ›",
                            testTag = "settings_shake_serendipity_row",
                            onClick = onOpenShakeSerendipity,
                        )
                    }
                }
            }

            // Group 5: Login (Accounts Center, Log Out & Delete Account Permanently)
            if (showAccounts || showLogout || showDeleteAccount) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.settings_section_login),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    if (showAccounts) {
                        ProfileGlassCard {
                            SettingsNavRow(
                                icon = Icons.Filled.SwitchAccount,
                                title = stringResource(R.string.settings_accounts_row),
                                subtitle = stringResource(R.string.settings_accounts_subtitle),
                                trailing = stringResource(
                                    R.string.settings_accounts_count_short,
                                    savedAccountsCount.coerceAtLeast(1),
                                ),
                                testTag = "settings_accounts_switcher_row",
                                onClick = onOpenAccountsSwitcher,
                            )
                        }
                    }
                    if (showLogout) {
                        ProfileGlassCard(
                            onClick = onLogout,
                            modifier = Modifier.testTag("settings_logout_button"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Logout,
                                    contentDescription = null,
                                    tint = LogoutCrimson,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = if (username.isNotBlank()) {
                                        stringResource(R.string.profile_logout_user, username)
                                    } else {
                                        stringResource(R.string.profile_logout)
                                    },
                                    color = LogoutCrimson,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                    if (showDeleteAccount) {
                        ProfileGlassCard(
                            onClick = onDeleteAccount,
                            modifier = Modifier.testTag("settings_delete_account_button"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteForever,
                                    contentDescription = null,
                                    tint = LogoutCrimson,
                                    modifier = Modifier.size(18.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.settings_delete_account),
                                        color = LogoutCrimson,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = stringResource(R.string.settings_delete_account_subtitle),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontSize = 11.sp,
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

@Composable
private fun SettingsGroupBlock(
    label: String,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        ProfileGlassCard {
            content()
        }
    }
}

@Composable
private fun SettingsGroupDivider() {
    HorizontalDivider(
        thickness = 0.8.dp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
    )
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailing: String = "›",
    iconTint: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f),
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = trailing,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun SettingsToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    switchTag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 11.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f),
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ProfileGlassSwitch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(switchTag),
        )
    }
}
