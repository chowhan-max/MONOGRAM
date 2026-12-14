package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.ConnectedDevice
import com.example.domain.TimeFormatters
import com.example.ui.theme.LocalMonogramColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConnectedDevicesSheet(
    devices: List<ConnectedDevice>,
    isLoading: Boolean,
    revokingSessionId: String?,
    isRevokingOthers: Boolean,
    errorMessage: String?,
    onRefresh: () -> Unit,
    onRemoveDevice: (ConnectedDevice) -> Unit,
    onRemoveAllOtherDevices: () -> Unit,
    onDismiss: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pendingRemoveDevice by remember { mutableStateOf<ConnectedDevice?>(null) }
    var showRemoveAllConfirm by remember { mutableStateOf(false) }

    val currentDevices = remember(devices) { devices.filter { it.isCurrent } }
    val otherDevices = remember(devices) { devices.filterNot { it.isCurrent } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.devices_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onRefresh,
                    enabled = !isLoading,
                    modifier = Modifier.testTag("devices_refresh_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.feed_retry),
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("devices_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Total Connected Count Summary Card
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, extendedColors.hairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("devices_summary_card"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = CircleShape,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Devices,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (devices.size) {
                                1 -> stringResource(R.string.devices_count_single)
                                else -> stringResource(R.string.devices_count_plural, devices.size)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.settings_where_logged_in_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            when {
                isLoading && devices.isEmpty() -> {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 40.dp),
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
                    }
                }

                errorMessage != null && devices.isEmpty() -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, extendedColors.hairline),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = extendedColors.likeCrimson,
                            )
                            Text(
                                text = stringResource(R.string.devices_schema_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = onRefresh,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("devices_retry_button"),
                            ) {
                                Text(stringResource(R.string.feed_retry))
                            }
                        }
                    }
                }

                devices.isEmpty() -> {
                    Text(
                        text = stringResource(R.string.devices_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }

                else -> {
                    if (currentDevices.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.devices_this_device_section),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                        currentDevices.forEach { device ->
                            ConnectedDeviceCard(
                                device = device,
                                isRevoking = revokingSessionId == device.sessionId,
                                onRemoveClick = { pendingRemoveDevice = device },
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                    }

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = extendedColors.hairline,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )

                    Text(
                        text = stringResource(R.string.devices_other_devices_section),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, bottom = 8.dp),
                    )

                    if (otherDevices.isEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, extendedColors.hairline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = stringResource(R.string.devices_no_other_devices),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    } else {
                        otherDevices.forEach { device ->
                            ConnectedDeviceCard(
                                device = device,
                                isRevoking = revokingSessionId == device.sessionId,
                                onRemoveClick = { pendingRemoveDevice = device },
                            )
                            Spacer(Modifier.height(10.dp))
                        }

                        Spacer(Modifier.height(8.dp))

                        Button(
                            onClick = { showRemoveAllConfirm = true },
                            enabled = !isRevokingOthers && revokingSessionId == null,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = extendedColors.likeCrimson,
                                contentColor = MaterialTheme.colorScheme.onTertiary,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("devices_logout_all_others_button"),
                        ) {
                            if (isRevokingOthers) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onTertiary,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Text(stringResource(R.string.devices_logout_all_others))
                            }
                        }
                    }
                }
            }
        }
    }

    pendingRemoveDevice?.let { device ->
        DestructiveConfirmDialog(
            title = stringResource(R.string.devices_remove_confirm_title),
            body = if (device.isCurrent) {
                stringResource(R.string.devices_remove_current_body)
            } else {
                stringResource(
                    R.string.devices_remove_confirm_body,
                    device.deviceName,
                    device.locationLabel,
                )
            },
            confirmLabel = stringResource(R.string.devices_remove_cta),
            onDismiss = { pendingRemoveDevice = null },
            onConfirm = {
                pendingRemoveDevice = null
                onRemoveDevice(device)
            },
        )
    }

    if (showRemoveAllConfirm) {
        DestructiveConfirmDialog(
            title = stringResource(R.string.devices_remove_all_title),
            body = stringResource(R.string.devices_remove_all_body, otherDevices.size),
            confirmLabel = stringResource(R.string.profile_logout),
            onDismiss = { showRemoveAllConfirm = false },
            onConfirm = {
                showRemoveAllConfirm = false
                onRemoveAllOtherDevices()
            },
        )
    }
}

@Composable
private fun ConnectedDeviceCard(
    device: ConnectedDevice,
    isRevoking: Boolean,
    onRemoveClick: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    val activityLabel = if (device.isCurrent) {
        stringResource(R.string.devices_active_now)
    } else {
        val relative = TimeFormatters.formatRelativeTime(device.lastActiveAt).ifBlank { "recently" }
        stringResource(R.string.devices_active_ago, relative)
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(
            width = 1.dp,
            color = if (device.isCurrent) extendedColors.closeFriendsGreen.copy(alpha = 0.55f) else extendedColors.hairline,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("device_card_${device.sessionId}"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = CircleShape,
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.Smartphone,
                        contentDescription = device.deviceName,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = device.deviceName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (device.isCurrent) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(extendedColors.closeFriendsGreen),
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))

                Text(
                    text = "${device.deviceOs} • $activityLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (device.isCurrent) {
                        extendedColors.closeFriendsGreen
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(4.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.devices_connected_from, device.locationLabel),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(Modifier.width(10.dp))

            OutlinedButton(
                onClick = onRemoveClick,
                enabled = !isRevoking,
                border = BorderStroke(
                    width = 1.dp,
                    color = extendedColors.likeCrimson.copy(alpha = 0.7f),
                ),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = extendedColors.likeCrimson,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("devices_remove_${device.sessionId}"),
            ) {
                if (isRevoking) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = extendedColors.likeCrimson,
                        modifier = Modifier.size(16.dp),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.devices_remove_cta),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}
