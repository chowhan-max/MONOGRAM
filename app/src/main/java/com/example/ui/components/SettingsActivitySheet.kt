package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.BackdropConfig
import com.example.domain.ThemeMode
import com.example.ui.theme.LocalMonogramColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsActivitySheet(
    username: String,
    themeMode: ThemeMode,
    isPrivateAccount: Boolean,
    isUpdatingPrivacy: Boolean,
    isUploadingAvatar: Boolean,
    pushNotificationsEnabled: Boolean = true,
    backdropConfig: BackdropConfig = BackdropConfig(),
    connectedDevicesCount: Int,
    savedCount: Int,
    archivedCount: Int,
    closeFriendsCount: Int,
    blockedCount: Int,
    onOpenConnectedDevices: () -> Unit,
    onEditUsername: () -> Unit,
    onEditBio: () -> Unit,
    onChangePhoto: () -> Unit,
    onChangePin: () -> Unit,
    onOpenSaved: () -> Unit,
    onOpenArchive: () -> Unit,
    onOpenActivity: () -> Unit,
    onTogglePushNotifications: (Boolean) -> Unit = {},
    onTogglePrivacy: (Boolean) -> Unit,
    onOpenCloseFriends: () -> Unit,
    onOpenBlocked: () -> Unit,
    onToggleTheme: (ThemeMode) -> Unit,
    onPickBackdropPhoto: (Uri) -> Unit = {},
    onBackdropBlurChanged: (Float) -> Unit = {},
    onResetBackdrop: () -> Unit = {},
    onLogout: () -> Unit,
    isDeveloper: Boolean = false,
    isDeletingAccount: Boolean = false,
    onDeleteAccount: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    var searchQuery by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    val normalizedQuery = searchQuery.trim().lowercase()

    // Zero-permission Android Photo Picker for custom backdrop wallpaper
    val backdropPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onPickBackdropPhoto(uri)
        }
    }

    fun matches(vararg keywords: String): Boolean {
        if (normalizedQuery.isEmpty()) return true
        return keywords.any { it.lowercase().contains(normalizedQuery) }
    }

    val showDevices = matches("where you're logged in", "devices", "sessions", "connected", "location", "remove", "account")
    val showEditUsername = matches("edit username", "handle", "name", username)
    val showEditBio = matches("edit bio", "profile", "about")
    val showChangePhoto = matches("change profile photo", "avatar", "picture", "photo")
    val showChangePin = matches("change secret pin", "password", "security", "pin")
    val showAccountSection = showDevices || showEditUsername || showEditBio || showChangePhoto || showChangePin

    val showSaved = matches("saved", "bookmarks", "collection")
    val showArchive = matches("archive", "archived posts", "hidden")
    val showActivity = matches("your activity", "activity", "likes", "comments", "follows")
    val showPushNotifications = matches("notifications", "push", "alerts", "likes", "comments", "followers")
    val showUsageSection = showSaved || showArchive || showActivity || showPushNotifications

    val showPrivacy = matches("profile privacy", "private account", "public", "followers")
    val showCloseFriends = matches("close friends", "green", "stories")
    val showBlocked = matches("blocked", "block", "unblock", "safety")
    val showPrivacySection = showPrivacy || showCloseFriends || showBlocked

    val showAppearance = matches("appearance", "theme", "dark", "light", "amoled", "white", "black")
    val showBackdrop = matches("backdrop", "wallpaper", "background", "blur", "photo", "silk", "glass")
    val showAppSection = showAppearance || showBackdrop

    val showLogout = matches("log out", "logout", "sign out", "login")
    val showDeleteAccount = !isDeveloper &&
        matches("delete account", "delete", "permanently", "remove account", "close account", "account")
    val hasAnyMatches = showAccountSection || showUsageSection || showPrivacySection || showAppSection || showLogout || showDeleteAccount

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (isLight) Color(0xFFF3F5FA) else Color(0xFF0A0812),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp),
        ) {
            // Top bar matching online_viewer_net (2).html Settings modal
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
            ) {
                MonogramGlassIconPill(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("settings_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back_cd),
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }

            // Crystal-Clear Glass Search Input
            MonogramGlassCard(
                elevated = true,
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 46.dp)
                        .padding(horizontal = 14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = stringResource(R.string.settings_search_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it.take(40) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onBackground,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_search_input"),
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier
                                .size(34.dp)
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

            if (!hasAnyMatches) {
                Text(
                    text = stringResource(R.string.settings_no_matches),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 28.dp),
                )
            }

            // Section 1: Your account (Grouped 3D Liquid Glass Card)
            if (showAccountSection) {
                SettingsSectionHeader(stringResource(R.string.settings_section_account))
                MonogramGlassCard(
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    var renderedAny = false
                    if (showDevices) {
                        SettingsNavigationRow(
                            icon = Icons.Filled.Devices,
                            title = stringResource(R.string.settings_where_logged_in),
                            subtitle = stringResource(R.string.settings_where_logged_in_subtitle),
                            trailingValue = connectedDevicesCount.takeIf { it > 0 }?.toString(),
                            testTag = "settings_connected_devices_row",
                            onClick = onOpenConnectedDevices,
                        )
                        renderedAny = true
                    }
                    if (showEditUsername) {
                        if (renderedAny) SettingsInnerDivider()
                        SettingsNavigationRow(
                            icon = Icons.Filled.AlternateEmail,
                            title = stringResource(R.string.profile_edit_username),
                            trailingValue = if (username.isNotBlank()) "@$username" else null,
                            testTag = "settings_edit_username_button",
                            onClick = onEditUsername,
                        )
                        renderedAny = true
                    }
                    if (showEditBio) {
                        if (renderedAny) SettingsInnerDivider()
                        SettingsNavigationRow(
                            icon = Icons.Filled.Edit,
                            title = stringResource(R.string.settings_edit_bio),
                            testTag = "settings_edit_bio_row",
                            onClick = onEditBio,
                        )
                        renderedAny = true
                    }
                    if (showChangePhoto) {
                        if (renderedAny) SettingsInnerDivider()
                        SettingsNavigationRow(
                            icon = Icons.Filled.CameraAlt,
                            title = stringResource(R.string.settings_change_photo),
                            trailingValue = if (isUploadingAvatar) "Uploading…" else null,
                            testTag = "settings_change_photo_row",
                            onClick = onChangePhoto,
                        )
                        renderedAny = true
                    }
                    if (showChangePin) {
                        if (renderedAny) SettingsInnerDivider()
                        SettingsNavigationRow(
                            icon = Icons.Filled.Key,
                            title = stringResource(R.string.settings_change_pin),
                            testTag = "settings_change_pin_row",
                            onClick = onChangePin,
                        )
                    }
                }
            }

            // Section 2: How you use Monogram
            if (showUsageSection) {
                SettingsSectionHeader(stringResource(R.string.settings_section_usage))
                MonogramGlassCard(
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    var renderedAny = false
                    if (showSaved) {
                        SettingsNavigationRow(
                            icon = Icons.Filled.BookmarkBorder,
                            title = stringResource(R.string.settings_saved),
                            trailingValue = savedCount.toString(),
                            testTag = "settings_saved_row",
                            onClick = onOpenSaved,
                        )
                        renderedAny = true
                    }
                    if (showArchive) {
                        if (renderedAny) SettingsInnerDivider()
                        SettingsNavigationRow(
                            icon = Icons.Filled.Archive,
                            title = stringResource(R.string.settings_archive),
                            trailingValue = archivedCount.toString(),
                            testTag = "settings_archive_button",
                            onClick = onOpenArchive,
                        )
                        renderedAny = true
                    }
                    if (showActivity) {
                        if (renderedAny) SettingsInnerDivider()
                        SettingsNavigationRow(
                            icon = Icons.Filled.NotificationsNone,
                            title = stringResource(R.string.settings_your_activity),
                            testTag = "settings_your_activity_row",
                            onClick = onOpenActivity,
                        )
                        renderedAny = true
                    }
                    if (showPushNotifications) {
                        if (renderedAny) SettingsInnerDivider()
                        SettingsSwitchRow(
                            icon = Icons.Filled.NotificationsNone,
                            title = stringResource(R.string.notif_settings_title),
                            subtitle = if (pushNotificationsEnabled) {
                                stringResource(R.string.notif_settings_subtitle_on)
                            } else {
                                stringResource(R.string.notif_settings_subtitle_off)
                            },
                            checked = pushNotificationsEnabled,
                            enabled = true,
                            switchTag = "settings_push_notifications_switch",
                            onCheckedChange = onTogglePushNotifications,
                        )
                    }
                }
            }

            // Section 3: Who can see your content
            if (showPrivacySection) {
                SettingsSectionHeader(stringResource(R.string.settings_section_privacy))
                MonogramGlassCard(
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    var renderedAny = false
                    if (showPrivacy) {
                        SettingsSwitchRow(
                            icon = Icons.Filled.Lock,
                            title = stringResource(R.string.settings_profile_privacy),
                            subtitle = if (isPrivateAccount) {
                                stringResource(R.string.settings_privacy_private)
                            } else {
                                stringResource(R.string.settings_privacy_public)
                            },
                            checked = isPrivateAccount,
                            enabled = !isUpdatingPrivacy,
                            switchTag = "settings_private_account_switch",
                            onCheckedChange = onTogglePrivacy,
                        )
                        renderedAny = true
                    }
                    if (showCloseFriends) {
                        if (renderedAny) SettingsInnerDivider()
                        SettingsNavigationRow(
                            icon = Icons.Filled.Star,
                            iconTint = extendedColors.closeFriendsGreen,
                            title = stringResource(R.string.close_friends_title),
                            trailingValue = closeFriendsCount.toString(),
                            testTag = "settings_close_friends_button",
                            onClick = onOpenCloseFriends,
                        )
                        renderedAny = true
                    }
                    if (showBlocked) {
                        if (renderedAny) SettingsInnerDivider()
                        SettingsNavigationRow(
                            icon = Icons.Filled.PersonOff,
                            title = stringResource(R.string.settings_blocked),
                            trailingValue = blockedCount.toString(),
                            testTag = "settings_blocked_users_button",
                            onClick = onOpenBlocked,
                        )
                    }
                }
            }

            // Section 4: Your app and media (Theme + Custom Backdrop Photo & Blur Studio)
            if (showAppSection) {
                SettingsSectionHeader(stringResource(R.string.settings_section_app))
                MonogramGlassCard(
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (showAppearance) {
                        SettingsSwitchRow(
                            icon = if (themeMode == ThemeMode.DARK) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                            title = stringResource(R.string.settings_appearance),
                            subtitle = if (themeMode == ThemeMode.DARK) {
                                stringResource(R.string.profile_theme_dark)
                            } else {
                                stringResource(R.string.profile_theme_light)
                            },
                            checked = themeMode == ThemeMode.DARK,
                            enabled = true,
                            switchTag = "settings_theme_switch",
                            onCheckedChange = { dark ->
                                onToggleTheme(if (dark) ThemeMode.DARK else ThemeMode.LIGHT)
                            },
                        )
                    }

                    if (showAppearance && showBackdrop) {
                        SettingsInnerDivider()
                    }

                    if (showBackdrop) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Image,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.backdrop_studio_title),
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                    )
                                    Text(
                                        text = stringResource(R.string.backdrop_studio_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            // Live miniature backdrop preview strip
                            if (backdropConfig.hasCustomPhoto) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(84.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer),
                                ) {
                                    AsyncImage(
                                        model = backdropConfig.customPhotoUri,
                                        contentDescription = "Custom backdrop preview",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .matchParentSize()
                                            .then(
                                                if (backdropConfig.blurRadiusDp > 0.5f) {
                                                    Modifier.blur(
                                                        radius = backdropConfig.blurRadiusDp.dp,
                                                        edgeTreatment = BlurredEdgeTreatment.Unbounded,
                                                    )
                                                } else {
                                                    Modifier
                                                },
                                            ),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(8.dp),
                                    ) {
                                        MonogramGlassPill(
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.BlurOn,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp),
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "${backdropConfig.blurRadiusDp.roundToInt()}dp blur",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }

                            // Action row: Upload / Change Photo + optional Reset to Silk
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                MonogramGlassButton(
                                    onClick = {
                                        backdropPickerLauncher.launch(
                                            PickVisualMediaRequest(
                                                ActivityResultContracts.PickVisualMedia.ImageOnly,
                                            ),
                                        )
                                    },
                                    activeBright = !backdropConfig.hasCustomPhoto,
                                    cornerRadius = 16.dp,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .testTag("settings_backdrop_upload_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Image,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(
                                            if (backdropConfig.hasCustomPhoto) {
                                                R.string.backdrop_change_photo
                                            } else {
                                                R.string.backdrop_upload_photo
                                            },
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                    )
                                }

                                if (backdropConfig.hasCustomPhoto) {
                                    MonogramGlassButton(
                                        onClick = onResetBackdrop,
                                        cornerRadius = 16.dp,
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                        modifier = Modifier
                                            .weight(0.85f)
                                            .height(44.dp)
                                            .testTag("settings_backdrop_reset_button"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = stringResource(R.string.backdrop_reset_silk),
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }

                            // Adjustable Live Blur Slider (0dp .. 32dp)
                            if (backdropConfig.hasCustomPhoto) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.backdrop_blur_label),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = "${backdropConfig.blurRadiusDp.roundToInt()} dp",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onBackground,
                                        )
                                    }
                                    Slider(
                                        value = backdropConfig.blurRadiusDp.coerceIn(0f, 32f),
                                        onValueChange = onBackdropBlurChanged,
                                        valueRange = 0f..32f,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("settings_backdrop_blur_slider"),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section 5: Login & Account Removal
            if (showLogout || showDeleteAccount) {
                SettingsSectionHeader(stringResource(R.string.settings_section_login))
                MonogramGlassCard(
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (showLogout) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .clickable(onClick = onLogout)
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("settings_logout_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                tint = extendedColors.likeCrimson,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(14.dp))
                            Text(
                                text = stringResource(R.string.profile_logout),
                                style = MaterialTheme.typography.titleMedium,
                                color = extendedColors.likeCrimson,
                            )
                        }
                    }
                    if (showLogout && showDeleteAccount) {
                        SettingsInnerDivider()
                    }
                    if (showDeleteAccount) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .clickable { showDeleteConfirm = true }
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("settings_delete_account_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteForever,
                                contentDescription = null,
                                tint = extendedColors.likeCrimson,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.settings_delete_account),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = extendedColors.likeCrimson,
                                )
                                Text(
                                    text = stringResource(R.string.settings_delete_account_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = {
                if (!isDeletingAccount) showDeleteConfirm = false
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
                    enabled = !isDeletingAccount,
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = extendedColors.likeCrimson,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier.testTag("confirm_delete_account_button"),
                ) {
                    if (isDeletingAccount) {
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
                    enabled = !isDeletingAccount,
                    onClick = { showDeleteConfirm = false },
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        letterSpacing = 0.9.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
    )
}

@Composable
private fun SettingsInnerDivider() {
    HorizontalDivider(
        thickness = 0.8.dp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun SettingsNavigationRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    trailingValue: String? = null,
    iconTint: Color = MaterialTheme.colorScheme.onBackground,
    testTag: String,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag(testTag),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(21.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!trailingValue.isNullOrBlank()) {
            Spacer(Modifier.width(8.dp))
            Text(
                text = trailingValue,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SettingsSwitchRow(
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
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(21.dp),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(switchTag),
        )
    }
}
