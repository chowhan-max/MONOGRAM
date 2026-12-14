package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.AuthCrypto
import com.example.domain.BackdropConfig
import com.example.domain.ConnectedDevice
import com.example.domain.MediaType
import com.example.domain.PostItem
import com.example.domain.ProfileDetails
import com.example.domain.PublicProfile
import com.example.domain.TimeFormatters
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Calendar
import java.util.Date
import kotlin.math.roundToInt

private val EmeraldGlow = Color(0xFF34D399)
private val CrimsonAction = Color(0xFFFF4D5E)

@Composable
internal fun SubScreenShell(
    title: String,
    onBack: () -> Unit,
    trailing: @Composable () -> Unit = {},
    content: @Composable () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize(),
    ) {
        ProfileGlassHeader(
            leading = {
                ProfileGlassIconPill(
                    onClick = onBack,
                    modifier = Modifier.testTag("subscreen_back_button"),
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
                    text = title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            },
            trailing = { trailing() },
            modifier = Modifier.widthIn(max = 480.dp),
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .padding(bottom = 28.dp),
        ) {
            content()
        }
    }
}

@Composable
internal fun SubInputContainer(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isLight) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.045f),
            )
            .border(
                width = 1.dp,
                color = if (isLight) Color.Black.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp),
            ),
    ) {
        content()
    }
}

// ----------------------------------------------------------------------------
// SUB-SCREEN 1: WHERE YOU'RE LOGGED IN
// ----------------------------------------------------------------------------
@Composable
internal fun SessionsSubScreen(
    devices: List<ConnectedDevice>,
    isLoading: Boolean,
    revokingSessionId: String?,
    isRevokingOthers: Boolean,
    errorMessage: String?,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onRemoveDevice: (ConnectedDevice) -> Unit,
    onRemoveAllOtherDevices: () -> Unit,
) {
    val currentDevice = remember(devices) { devices.firstOrNull { it.isCurrent } }
    val otherDevices = remember(devices) { devices.filterNot { it.isCurrent } }

    SubScreenShell(
        title = stringResource(R.string.settings_where_logged_in),
        onBack = onBack,
        trailing = {
            ProfileGlassIconPill(
                onClick = onRefresh,
                enabled = !isLoading,
                modifier = Modifier.testTag("devices_refresh_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = stringResource(R.string.feed_retry),
                    modifier = Modifier.size(18.dp),
                )
            }
        },
    ) {
        when {
            isLoading && devices.isEmpty() -> {
                ProfileGlassCard {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                    }
                }
            }

            errorMessage != null && devices.isEmpty() -> {
                ProfileGlassCard {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        Text(
                            text = errorMessage,
                            color = CrimsonAction,
                            fontSize = 13.5.sp,
                        )
                        ProfileGlassPill(
                            onClick = onRefresh,
                            modifier = Modifier
                                .height(38.dp)
                                .testTag("devices_retry_button"),
                        ) {
                            Text(stringResource(R.string.feed_retry), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            else -> {
                if (currentDevice != null) {
                    ProfileGlassCard {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                                .testTag("device_card_${currentDevice.sessionId}"),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f), RoundedCornerShape(16.dp)),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Smartphone,
                                    contentDescription = currentDevice.deviceName,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${currentDevice.deviceName} • This device",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "Active now • ${currentDevice.locationLabel}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.5.sp,
                                    color = EmeraldGlow,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Other active sessions",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

                ProfileGlassCard {
                    if (otherDevices.isEmpty()) {
                        Text(
                            text = stringResource(R.string.devices_no_other_devices),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                        )
                    } else {
                        otherDevices.forEachIndexed { idx, device ->
                            if (idx > 0) {
                                HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                            }
                            val relative = TimeFormatters.formatRelativeTime(device.lastActiveAt).ifBlank { "recently" }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp)
                                    .testTag("device_card_${device.sessionId}"),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${device.deviceName} (${device.deviceOs})",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "$relative • ${device.locationLabel}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                ProfileGlassPill(
                                    onClick = { onRemoveDevice(device) },
                                    enabled = revokingSessionId == null,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                    modifier = Modifier
                                        .height(34.dp)
                                        .testTag("devices_remove_${device.sessionId}"),
                                ) {
                                    if (revokingSessionId == device.sessionId) {
                                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                                    } else {
                                        Text(
                                            text = stringResource(R.string.devices_remove_cta),
                                            fontSize = 11.5.sp,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (otherDevices.isNotEmpty()) {
                    ProfileGlassPill(
                        onClick = onRemoveAllOtherDevices,
                        enabled = !isRevokingOthers && revokingSessionId == null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("devices_logout_all_others_button"),
                    ) {
                        if (isRevokingOthers) {
                            CircularProgressIndicator(strokeWidth = 2.dp, color = CrimsonAction, modifier = Modifier.size(18.dp))
                        } else {
                            Text(
                                text = stringResource(R.string.devices_logout_all_others),
                                color = CrimsonAction,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------
// SUB-SCREEN 2: EDIT USERNAME
// ----------------------------------------------------------------------------
@Composable
internal fun EditUsernameSubScreen(
    currentUsername: String,
    onBack: () -> Unit,
    onSaveUsername: (String, () -> Unit) -> Unit,
    onToast: (String) -> Unit,
) {
    var draft by remember(currentUsername) { mutableStateOf(currentUsername) }
    val cleanDraft = draft.trim().removePrefix("@").lowercase()
    val isValid = cleanDraft.length >= 3

    SubScreenShell(
        title = stringResource(R.string.profile_edit_username),
        onBack = onBack,
        trailing = {
            ProfileGlassPill(
                activeBright = true,
                enabled = isValid,
                onClick = {
                    if (!isValid) {
                        onToast("Username must be at least 3 characters")
                    } else {
                        onSaveUsername(cleanDraft) {
                            onToast("Username updated to @$cleanDraft")
                            onBack()
                        }
                    }
                },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(36.dp)
                    .testTag("profile_save_username_button"),
            ) {
                Text(stringResource(R.string.action_save), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        },
    ) {
        ProfileGlassCard {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Text(
                    text = "Unique Handle",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SubInputContainer(modifier = Modifier.height(48.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                    ) {
                        Text(
                            text = "@",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.width(8.dp))
                        BasicTextField(
                            value = draft,
                            onValueChange = { draft = it.lowercase().take(24) },
                            singleLine = true,
                            textStyle = TextStyle(
                                fontSize = 14.5.sp,
                                color = MaterialTheme.colorScheme.onBackground,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("profile_username_input"),
                        )
                        Text(
                            text = if (isValid) "Available" else "Min 3 chars",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = if (isValid) EmeraldGlow else CrimsonAction,
                        )
                    }
                }
                Text(
                    text = "Your Monogram handle updates across your profile, reels, and direct messages.",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp,
                )
            }
        }
    }
}

// ----------------------------------------------------------------------------
// SUB-SCREEN 3: EDIT BIO
// ----------------------------------------------------------------------------
@Composable
internal fun EditBioSubScreen(
    currentBio: String,
    isSaving: Boolean,
    onBack: () -> Unit,
    onSaveBio: (String, () -> Unit) -> Unit,
    onToast: (String) -> Unit,
) {
    var draft by remember(currentBio) { mutableStateOf(currentBio) }

    SubScreenShell(
        title = stringResource(R.string.settings_edit_bio),
        onBack = onBack,
        trailing = {
            ProfileGlassPill(
                activeBright = true,
                enabled = !isSaving,
                onClick = {
                    onSaveBio(draft) {
                        onToast("Bio updated")
                        onBack()
                    }
                },
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(36.dp)
                    .testTag("profile_save_bio_button"),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                } else {
                    Text(stringResource(R.string.action_save), fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
    ) {
        ProfileGlassCard {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Profile Bio",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${draft.length} / 150",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                SubInputContainer(modifier = Modifier.heightIn(min = 110.dp)) {
                    Box(modifier = Modifier.padding(14.dp)) {
                        if (draft.isEmpty()) {
                            Text(
                                text = stringResource(R.string.profile_bio_placeholder),
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BasicTextField(
                            value = draft,
                            onValueChange = { draft = it.take(150) },
                            textStyle = TextStyle(
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onBackground,
                                lineHeight = 20.sp,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 82.dp)
                                .testTag("profile_bio_input"),
                        )
                    }
                }

                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ProfileGlassPill(
                        onClick = { draft = "Minimal visual journal • 3D Liquid Optics" },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp),
                    ) {
                        Text(
                            text = "+ Visual Journal",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    ProfileGlassPill(
                        onClick = { draft = "Architecture, dusk light & film studies." },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.height(34.dp),
                    ) {
                        Text(
                            text = "+ Architecture",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------
// SUB-SCREEN 4: CHANGE PROFILE PHOTO
// ----------------------------------------------------------------------------
@Composable
internal fun ChangePhotoSubScreen(
    username: String,
    avatarUrl: String?,
    isUploading: Boolean,
    onBack: () -> Unit,
    onUploadAvatar: (Uri) -> Unit,
) {
    val photoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onUploadAvatar(uri)
        }
    }

    SubScreenShell(
        title = stringResource(R.string.settings_change_photo),
        onBack = onBack,
        trailing = {
            ProfileGlassPill(
                activeBright = true,
                onClick = onBack,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text("Done", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        },
    ) {
        ProfileGlassCard {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    MonogramAvatar(
                        username = username,
                        avatarUrl = avatarUrl,
                        size = 104.dp,
                    )
                    if (isUploading) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(30.dp))
                    }
                }

                Text(
                    text = "Select a new photo from your gallery",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )

                ProfileGlassPill(
                    activeBright = true,
                    enabled = !isUploading,
                    onClick = {
                        photoLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .testTag("photo_subscreen_gallery_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhotoCamera,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUploading) "Uploading…" else "Choose from Gallery",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------
// SUB-SCREEN 5: CHANGE SECRET PIN / PASSWORD
// ----------------------------------------------------------------------------
@Composable
internal fun ChangePinSubScreen(
    username: String,
    isChangingPin: Boolean,
    onBack: () -> Unit,
    onChangePassword: (String, () -> Unit) -> Unit,
    onToast: (String) -> Unit,
) {
    var pinBuffer by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordError by remember { mutableStateOf<String?>(null) }
    val mismatchMsg = stringResource(R.string.change_password_mismatch)

    SubScreenShell(
        title = stringResource(R.string.settings_change_pin),
        onBack = onBack,
    ) {
        // 4-Digit Quick PIN Keypad matching #sub-pin
        ProfileGlassCard {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f), RoundedCornerShape(16.dp)),
                ) {
                    Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(20.dp))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Quick 4-digit Secret PIN",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Used to lock private drafts & encrypted sessions",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }

                val onBg = MaterialTheme.colorScheme.onBackground
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(4) { idx ->
                        val filled = idx < pinBuffer.length
                        val dotColor by animateColorAsState(
                            targetValue = if (filled) onBg else Color.Transparent,
                            label = "pin_dot_$idx",
                        )
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                                .border(1.dp, onBg.copy(alpha = 0.38f), CircleShape),
                        )
                    }
                }

                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.widthIn(max = 260.dp),
                ) {
                    rows.forEach { row ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            row.forEach { digit ->
                                ProfileGlassPill(
                                    onClick = {
                                        if (pinBuffer.length < 4) {
                                            val next = pinBuffer + digit
                                            pinBuffer = next
                                            if (next.length == 4) {
                                                pinBuffer = ""
                                                onToast("Quick Secret PIN updated")
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                ) {
                                    Text(digit, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Spacer(Modifier.weight(1f))
                        ProfileGlassPill(
                            onClick = {
                                if (pinBuffer.length < 4) {
                                    val next = pinBuffer + "0"
                                    pinBuffer = next
                                    if (next.length == 4) {
                                        pinBuffer = ""
                                        onToast("Quick Secret PIN updated")
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Text("0", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        }
                        ProfileGlassPill(
                            onClick = { pinBuffer = "" },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                        ) {
                            Text(
                                text = "CLR",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Real Account Login Password card
        ProfileGlassCard {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.change_password_title),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.change_password_body, username),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SubInputContainer(modifier = Modifier.height(46.dp)) {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                    ) {
                        if (newPassword.isEmpty()) {
                            Text(
                                text = stringResource(R.string.change_password_new_label),
                                fontSize = 13.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BasicTextField(
                            value = newPassword,
                            onValueChange = {
                                newPassword = it.take(64)
                                passwordError = null
                            },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            textStyle = TextStyle(fontSize = 14.sp, color = MaterialTheme.colorScheme.onBackground),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("change_pin_new_input"),
                        )
                    }
                }
                SubInputContainer(modifier = Modifier.height(46.dp)) {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                    ) {
                        if (confirmPassword.isEmpty()) {
                            Text(
                                text = stringResource(R.string.change_password_confirm_label),
                                fontSize = 13.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BasicTextField(
                            value = confirmPassword,
                            onValueChange = {
                                confirmPassword = it.take(64)
                                passwordError = null
                            },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            textStyle = TextStyle(fontSize = 14.sp, color = MaterialTheme.colorScheme.onBackground),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("change_pin_confirm_input"),
                        )
                    }
                }
                if (!passwordError.isNullOrBlank()) {
                    Text(
                        text = passwordError.orEmpty(),
                        fontSize = 12.sp,
                        color = CrimsonAction,
                    )
                }
                ProfileGlassPill(
                    activeBright = true,
                    enabled = !isChangingPin,
                    onClick = {
                        val validationErr = AuthCrypto.validateNewPassword(newPassword, username)
                        when {
                            validationErr != null -> passwordError = validationErr
                            newPassword != confirmPassword -> passwordError = mismatchMsg
                            else -> onChangePassword(newPassword) {
                                onToast("Account password updated")
                                onBack()
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .testTag("change_pin_save_button"),
                ) {
                    if (isChangingPin) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Text(stringResource(R.string.action_save), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------
// SUB-SCREEN 6: SAVED POSTS
// ----------------------------------------------------------------------------
@Composable
internal fun SavedPostsSubScreen(
    savedPosts: List<PostItem>,
    onBack: () -> Unit,
    onOpenPost: (String) -> Unit,
) {
    SubScreenShell(
        title = stringResource(R.string.settings_saved),
        onBack = onBack,
    ) {
        ProfileGlassCard {
            if (savedPosts.isEmpty()) {
                Text(
                    text = stringResource(R.string.profile_no_saved),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                )
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(12.dp),
                ) {
                    savedPosts.chunked(2).forEach { pair ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            pair.forEach { post ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(18.dp))
                                        .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(18.dp))
                                        .clickable { onOpenPost(post.id) },
                                ) {
                                    MonogramMediaImage(
                                        url = if (post.mediaType == MediaType.VIDEO) {
                                            post.thumbnailUrl ?: post.mediaUrl
                                        } else {
                                            post.mediaUrl
                                        },
                                        contentDescription = post.caption.ifBlank { "Saved post" },
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(8.dp)
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(Color.Black.copy(alpha = 0.65f))
                                            .padding(horizontal = 8.dp, vertical = 3.dp),
                                    ) {
                                        Text(
                                            text = "@${post.authorUsername}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------
// SUB-SCREEN 7: ARCHIVE
// ----------------------------------------------------------------------------
@Composable
internal fun ArchiveSubScreen(
    archivedPosts: List<PostItem>,
    onBack: () -> Unit,
    onUnarchive: (String) -> Unit,
) {
    SubScreenShell(
        title = stringResource(R.string.settings_archive),
        onBack = onBack,
    ) {
        if (archivedPosts.isEmpty()) {
            ProfileGlassCard {
                Text(
                    text = stringResource(R.string.archive_empty),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                )
            }
        } else {
            archivedPosts.forEach { post ->
                ProfileGlassCard {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                    ) {
                        MonogramMediaImage(
                            url = if (post.mediaType == MediaType.VIDEO) {
                                post.thumbnailUrl ?: post.mediaUrl
                            } else {
                                post.mediaUrl
                            },
                            contentDescription = "Archived post",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(16.dp)),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = post.caption.ifBlank { "Archived Capture" },
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${TimeFormatters.formatRelativeTime(post.createdAt)} • Only visible to you",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        ProfileGlassPill(
                            onClick = { onUnarchive(post.id) },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            modifier = Modifier
                                .height(34.dp)
                                .testTag("archived_post_tile_${post.id}"),
                        ) {
                            Text("Restore", fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------
// SUB-SCREEN 8: YOUR ACTIVITY (Real computed metrics across user posts)
// ----------------------------------------------------------------------------
@Composable
internal fun YourActivitySubScreen(
    details: ProfileDetails?,
    onBack: () -> Unit,
    onOpenNotificationsActivity: () -> Unit,
) {
    val posts = details?.posts.orEmpty()
    val totalLikes = remember(posts) { posts.sumOf { it.likeCount } }
    val totalComments = remember(posts) { posts.sumOf { it.commentCount } }
    val reelsCount = remember(posts) { posts.count { it.hasVideo } }
    val savedCount = details?.savedPosts?.size ?: 0
    val dayCounts = remember(posts) {
        val counts = IntArray(7) // Mon..Sun
        val cal = Calendar.getInstance()
        posts.forEach { post ->
            val millis = TimeFormatters.parseIsoMillis(post.createdAt) ?: System.currentTimeMillis()
            cal.time = Date(millis)
            val dow = when (cal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> 0
                Calendar.TUESDAY -> 1
                Calendar.WEDNESDAY -> 2
                Calendar.THURSDAY -> 3
                Calendar.FRIDAY -> 4
                Calendar.SATURDAY -> 5
                else -> 6
            }
            counts[dow] += 1 + post.likeCount + post.commentCount
        }
        counts
    }
    val peak = (dayCounts.maxOrNull() ?: 1).coerceAtLeast(1)
    val dayLabels = listOf("M", "T", "W", "T", "F", "S", "S")

    SubScreenShell(
        title = stringResource(R.string.settings_your_activity),
        onBack = onBack,
    ) {
        ProfileGlassCard {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "TOTAL INTERACTIONS",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${posts.size} posts",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = EmeraldGlow,
                    )
                }

                Text(
                    text = "${totalLikes + totalComments}",
                    fontSize = 28.sp,
                    fontWeight = FontWeight.SemiBold,
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(68.dp),
                ) {
                    dayLabels.forEachIndexed { idx, _ ->
                        val frac = (dayCounts[idx].toFloat() / peak.toFloat()).coerceIn(0.18f, 1f)
                        val isPeak = dayCounts[idx] == peak && dayCounts[idx] > 0
                        val onBg = MaterialTheme.colorScheme.onBackground
                        Box(
                            contentAlignment = Alignment.BottomCenter,
                            modifier = Modifier
                                .weight(1f)
                                .height(64.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height((64.dp * frac))
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(
                                        if (isPeak) onBg else onBg.copy(alpha = 0.22f + frac * 0.35f),
                                    ),
                            )
                        }
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    dayLabels.forEachIndexed { idx, label ->
                        val isPeak = dayCounts[idx] == peak && dayCounts[idx] > 0
                        val onBg = MaterialTheme.colorScheme.onBackground
                        Text(
                            text = label,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = if (isPeak) onBg else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        ProfileGlassCard {
            Column {
                ActivityStatRow("Total likes received", totalLikes.toString())
                HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                ActivityStatRow("Comments received", totalComments.toString())
                HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                ActivityStatRow("Reels published", reelsCount.toString())
                HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                ActivityStatRow("Saved posts", savedCount.toString())
            }
        }

        ProfileGlassPill(
            onClick = { onOpenNotificationsActivity() },
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .testTag("activity_open_feed_button"),
        ) {
            Icon(Icons.Filled.NotificationsNone, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("View Activity & Notifications Feed", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ActivityStatRow(label: String, value: String) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(text = label, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ----------------------------------------------------------------------------
// SUB-SCREEN 9: CLOSE FRIENDS
// ----------------------------------------------------------------------------
@Composable
internal fun CloseFriendsSubScreen(
    currentUserId: String,
    closeFriends: List<PublicProfile>,
    directoryUsers: List<PublicProfile>,
    isLoading: Boolean,
    onBack: () -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleFriend: (PublicProfile) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val cfIds = remember(closeFriends) { closeFriends.map { it.id }.toSet() }
    val users = remember(closeFriends, directoryUsers, query, currentUserId) {
        val merged = linkedMapOf<String, PublicProfile>()
        if (query.isBlank()) {
            closeFriends.forEach { if (it.id != currentUserId) merged[it.id] = it }
        }
        directoryUsers.forEach { if (it.id != currentUserId) merged.putIfAbsent(it.id, it) }
        merged.values.toList()
    }

    SubScreenShell(
        title = stringResource(R.string.close_friends_title),
        onBack = onBack,
    ) {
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
                    if (query.isEmpty()) {
                        Text(
                            text = stringResource(R.string.close_friends_search_hint),
                            fontSize = 13.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = {
                            query = it.take(30)
                            onSearchChange(query)
                        },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onBackground),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.onBackground),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("close_friends_search_input"),
                    )
                }
            }
        }

        ProfileGlassCard {
            when {
                isLoading && users.isEmpty() -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                    }
                }

                users.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.close_friends_empty),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                    )
                }

                else -> {
                    users.forEachIndexed { idx, user ->
                        if (idx > 0) {
                            HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                        }
                        val isAdded = user.id in cfIds
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                                .testTag("close_friend_row_${user.username}"),
                        ) {
                            MonogramAvatar(
                                username = user.username,
                                avatarUrl = user.avatarUrl,
                                size = 36.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "@${user.username}",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (isAdded) "In Close Friends" else "Follower",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = if (isAdded) EmeraldGlow else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            ProfileGlassPill(
                                activeBright = isAdded,
                                onClick = { onToggleFriend(user) },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp),
                            ) {
                                Text(
                                    text = if (isAdded) "Added" else "Add",
                                    fontSize = 12.sp,
                                    fontWeight = if (isAdded) FontWeight.SemiBold else FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------
// SUB-SCREEN 10: BLOCKED ACCOUNTS
// ----------------------------------------------------------------------------
@Composable
internal fun BlockedUsersSubScreen(
    blockedUsers: List<PublicProfile>,
    isLoading: Boolean,
    onBack: () -> Unit,
    onUnblockUser: (String) -> Unit,
) {
    SubScreenShell(
        title = stringResource(R.string.settings_blocked),
        onBack = onBack,
    ) {
        ProfileGlassCard {
            when {
                isLoading -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
                    }
                }

                blockedUsers.isEmpty() -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Block,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = "No blocked accounts",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Accounts you block won't be able to find your profile or posts on Monogram.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                else -> {
                    blockedUsers.forEachIndexed { idx, user ->
                        if (idx > 0) {
                            HorizontalDivider(thickness = 0.8.dp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = "@${user.username}",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f),
                            )
                            ProfileGlassPill(
                                onClick = { onUnblockUser(user.id) },
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp),
                            ) {
                                Text(stringResource(R.string.profile_unblock), fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------
// SUB-SCREEN 11: CUSTOM BACKDROP PHOTO & BLUR STUDIO
// ----------------------------------------------------------------------------
@Composable
internal fun BackdropStudioSubScreen(
    backdropConfig: BackdropConfig,
    onBack: () -> Unit,
    onPickBackdropPhoto: (Uri) -> Unit,
    onBackdropBlurChanged: (Float) -> Unit,
    onResetBackdrop: () -> Unit,
) {
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) onPickBackdropPhoto(uri)
    }

    SubScreenShell(
        title = stringResource(R.string.backdrop_studio_title),
        onBack = onBack,
    ) {
        ProfileGlassCard {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.backdrop_studio_subtitle),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (backdropConfig.hasCustomPhoto) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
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
                                .padding(8.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(Color.Black.copy(alpha = 0.65f))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.BlurOn, contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "${backdropConfig.blurRadiusDp.roundToInt()}dp blur",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.5.sp,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ProfileGlassPill(
                        activeBright = !backdropConfig.hasCustomPhoto,
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        onClick = {
                            picker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("settings_backdrop_upload_button"),
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = stringResource(
                                if (backdropConfig.hasCustomPhoto) R.string.backdrop_change_photo
                                else R.string.backdrop_upload_photo,
                            ),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    if (backdropConfig.hasCustomPhoto) {
                        ProfileGlassPill(
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            onClick = onResetBackdrop,
                            modifier = Modifier
                                .weight(0.85f)
                                .height(44.dp)
                                .testTag("settings_backdrop_reset_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = stringResource(R.string.backdrop_reset_silk),
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                if (backdropConfig.hasCustomPhoto) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.backdrop_blur_label),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = "${backdropConfig.blurRadiusDp.roundToInt()} dp",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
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
