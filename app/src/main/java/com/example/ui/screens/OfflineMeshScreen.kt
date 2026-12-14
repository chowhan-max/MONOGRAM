package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.VoiceRecorderHelper
import com.example.domain.MeshMessage
import com.example.domain.MeshMessageType
import com.example.domain.MeshPeer
import com.example.domain.MeshPeerStatus
import com.example.domain.MeshRole
import com.example.domain.OfflineMeshUiState
import com.example.ui.components.FullScreenPhotoPreviewDialog
import com.example.ui.components.ProfileGlassCard
import com.example.ui.components.ProfileGlassHeader
import com.example.ui.components.ProfileGlassIconPill
import com.example.ui.components.ProfileGlassPill
import com.example.ui.components.VoiceNoteBubble
import com.example.ui.components.VoiceNotePlayerController
import com.example.ui.components.formatAudioDuration
import com.example.ui.components.rememberVoiceNotePlayerController
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.viewmodel.OfflineMeshViewModel
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun OfflineMeshScreen(
    currentUserId: String,
    currentUsername: String,
    viewModel: OfflineMeshViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val accentCyan = if (isLight) Color(0xFF0284C7) else Color(0xFF38BDF8)
    val accentEmerald = if (isLight) Color(0xFF059669) else Color(0xFF34D399)

    var roomNameInput by remember { mutableStateOf("$currentUsername's Drop") }
    var draftMessage by remember { mutableStateOf("") }
    var previewPhotoPath by remember { mutableStateOf<String?>(null) }

    val voicePlayer = rememberVoiceNotePlayerController()
    val voiceRecorder = remember(context) { VoiceRecorderHelper(context) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableLongStateOf(0L) }

    DisposableEffect(voiceRecorder) {
        onDispose { voiceRecorder.cancel() }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshPermissions()
    }

    LaunchedEffect(isRecordingVoice) {
        if (isRecordingVoice) {
            val start = System.currentTimeMillis()
            while (isRecordingVoice) {
                recordingElapsedMs = System.currentTimeMillis() - start
                delay(120L)
            }
        } else {
            recordingElapsedMs = 0L
        }
    }

    val meshPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { _ ->
        viewModel.refreshPermissions()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.sendPhoto(uri)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            voiceRecorder.start()
                .onSuccess { isRecordingVoice = true }
                .onFailure {
                    Toast.makeText(context, "Could not start microphone.", Toast.LENGTH_SHORT).show()
                }
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.dm_mic_permission_denied),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    fun startVoiceRecording() {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        voiceRecorder.start()
            .onSuccess { isRecordingVoice = true }
            .onFailure {
                Toast.makeText(context, "Could not start voice recording.", Toast.LENGTH_SHORT).show()
            }
    }

    fun finishAndSendVoiceNote() {
        isRecordingVoice = false
        voiceRecorder.stop()
            .onSuccess { (file, durationMs) ->
                viewModel.sendVoiceNote(file, durationMs)
            }
            .onFailure { err ->
                Toast.makeText(
                    context,
                    err.message ?: "Voice note was too short.",
                    Toast.LENGTH_SHORT,
                ).show()
            }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize(),
    ) {
        ProfileGlassHeader(
            leading = {
                ProfileGlassIconPill(
                    onClick = onBack,
                    modifier = Modifier.testTag("mesh_back_button"),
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CellTower,
                        contentDescription = null,
                        tint = if (state.isInRoom) accentEmerald else accentCyan,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (state.isInRoom && state.activeRoomName.isNotBlank()) {
                            state.activeRoomName
                        } else {
                            stringResource(R.string.mesh_title)
                        },
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            trailing = {
                if (state.isInRoom || state.isDiscovering) {
                    ProfileGlassPill(
                        onClick = {
                            if (isRecordingVoice) {
                                isRecordingVoice = false
                                voiceRecorder.cancel()
                            }
                            viewModel.leaveRoom()
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("mesh_leave_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.mesh_leave_room_cta),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFF43F5E),
                        )
                    }
                }
            },
            modifier = Modifier.widthIn(max = 600.dp),
        )

        AnimatedVisibility(visible = !state.errorMessage.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFFF43F5E).copy(alpha = 0.16f),
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = state.errorMessage.orEmpty(),
                        fontSize = 12.sp,
                        color = if (isLight) Color(0xFFBE123C) else Color(0xFFFDA4AF),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = viewModel::clearError,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Dismiss error",
                            tint = Color(0xFFF43F5E),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }

        if (!state.isInRoom) {
            OfflineMeshLobbyContent(
                state = state,
                roomNameInput = roomNameInput,
                onRoomNameChanged = { roomNameInput = it.take(36) },
                onRequestPermissions = {
                    meshPermissionLauncher.launch(viewModel.requiredPermissions())
                },
                onHostRoom = {
                    viewModel.hostLocalRoom(
                        roomName = roomNameInput,
                        userId = currentUserId,
                        username = currentUsername,
                    )
                },
                onToggleScan = {
                    if (state.isDiscovering) {
                        viewModel.leaveRoom()
                    } else {
                        viewModel.startScanning(currentUserId, currentUsername)
                    }
                },
                onJoinPeer = viewModel::joinDiscoveredRoom,
                accentCyan = accentCyan,
                accentEmerald = accentEmerald,
                isLight = isLight,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
            )
        } else {
            OfflineMeshActiveRoomContent(
                state = state,
                draftMessage = draftMessage,
                onDraftChanged = { draftMessage = it },
                isRecordingVoice = isRecordingVoice,
                recordingElapsedMs = recordingElapsedMs,
                voicePlayer = voicePlayer,
                onSendText = {
                    viewModel.sendText(draftMessage)
                    draftMessage = ""
                },
                onPickPhoto = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
                onStartVoice = ::startVoiceRecording,
                onCancelVoice = {
                    isRecordingVoice = false
                    voiceRecorder.cancel()
                },
                onSendVoice = ::finishAndSendVoiceNote,
                onPreviewPhoto = { path -> previewPhotoPath = path },
                accentCyan = accentCyan,
                accentEmerald = accentEmerald,
                isLight = isLight,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
            )
        }
    }

    val activePreview = previewPhotoPath
    if (activePreview != null) {
        FullScreenPhotoPreviewDialog(
            imageUrl = Uri.fromFile(File(activePreview)).toString(),
            onDismiss = { previewPhotoPath = null },
        )
    }
}

@Composable
private fun OfflineMeshLobbyContent(
    state: OfflineMeshUiState,
    roomNameInput: String,
    onRoomNameChanged: (String) -> Unit,
    onRequestPermissions: () -> Unit,
    onHostRoom: () -> Unit,
    onToggleScan: () -> Unit,
    onJoinPeer: (String) -> Unit,
    accentCyan: Color,
    accentEmerald: Color,
    isLight: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        // Hero Radar Liquid Glass Card
        ProfileGlassCard(
            cornerRadius = 26.dp,
            thickMul = 1.05f,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 20.dp),
            ) {
                MeshRadarPulseOrb(
                    isActive = state.isDiscovering || state.isAdvertising,
                    ringColor = if (state.isDiscovering) accentEmerald else accentCyan,
                    modifier = Modifier.size(116.dp),
                )

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = accentEmerald.copy(alpha = 0.14f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WifiOff,
                            contentDescription = null,
                            tint = accentEmerald,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = stringResource(R.string.mesh_zero_internet_badge),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentEmerald,
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.mesh_subtitle),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Hardware fallback banner if Bluetooth / Wi-Fi Direct / Play Services missing
        if (!state.isHardwareAvailable) {
            ProfileGlassCard(
                cornerRadius = 22.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF59E0B).copy(alpha = 0.12f))
                        .padding(16.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = state.hardwareStatusNote ?: stringResource(R.string.mesh_unavailable_fallback),
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }

        // Runtime Permissions Card
        if (state.isHardwareAvailable && !state.hasRequiredPermissions) {
            ProfileGlassCard(
                cornerRadius = 24.dp,
                thickMul = 1.05f,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mesh_permissions_card"),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(18.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Sensors,
                            contentDescription = null,
                            tint = accentCyan,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = stringResource(R.string.mesh_permissions_title),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        text = stringResource(R.string.mesh_permissions_body),
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ProfileGlassPill(
                        activeBright = true,
                        onClick = onRequestPermissions,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("mesh_grant_permissions_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.mesh_grant_permissions_cta),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }

        // Host Local Drop Room Card
        ProfileGlassCard(
            cornerRadius = 24.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.mesh_host_card_title),
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isLight) Color.Black.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.07f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 13.dp),
                    ) {
                        if (roomNameInput.isEmpty()) {
                            Text(
                                text = stringResource(R.string.mesh_room_name_hint),
                                fontSize = 13.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        BasicTextField(
                            value = roomNameInput,
                            onValueChange = onRoomNameChanged,
                            singleLine = true,
                            textStyle = TextStyle(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onBackground,
                            ),
                            cursorBrush = SolidColor(accentCyan),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mesh_room_name_input"),
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ProfileGlassPill(
                        activeBright = true,
                        onClick = {
                            if (!state.hasRequiredPermissions) {
                                onRequestPermissions()
                            } else {
                                onHostRoom()
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("mesh_host_room_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Podcasts,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.mesh_host_cta),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }

                    ProfileGlassPill(
                        activeBright = state.isDiscovering,
                        onClick = {
                            if (!state.hasRequiredPermissions) {
                                onRequestPermissions()
                            } else {
                                onToggleScan()
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("mesh_scan_rooms_button"),
                    ) {
                        Icon(
                            imageVector = if (state.isDiscovering) Icons.Filled.Stop else Icons.Filled.Radar,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (state.isDiscovering) R.string.mesh_stop_scan_cta else R.string.mesh_scan_cta,
                            ),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Discovered Nearby Rooms List
        ProfileGlassCard(
            cornerRadius = 24.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(16.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.mesh_discovered_heading),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (state.isDiscovering) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = accentEmerald,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                if (state.isDiscovering) {
                    Text(
                        text = stringResource(R.string.mesh_scanning_hint),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = accentEmerald,
                    )
                }

                val discovered = state.discoveredRooms
                if (discovered.isEmpty()) {
                    Text(
                        text = stringResource(R.string.mesh_no_rooms_yet),
                        fontSize = 12.5.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                } else {
                    discovered.forEach { peer ->
                        DiscoveredMeshPeerRow(
                            peer = peer,
                            accentCyan = accentCyan,
                            onJoin = { onJoinPeer(peer.endpointId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoveredMeshPeerRow(
    peer: MeshPeer,
    accentCyan: Color,
    onJoin: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("mesh_peer_${peer.endpointId}"),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                text = peer.roomName,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "@${peer.username} • #${peer.roomCode}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                color = accentCyan,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(10.dp))
        ProfileGlassPill(
            activeBright = peer.status == MeshPeerStatus.DISCOVERED,
            onClick = { if (peer.status == MeshPeerStatus.DISCOVERED) onJoin() },
            contentPadding = PaddingValues(horizontal = 14.dp),
            modifier = Modifier.height(38.dp),
        ) {
            Text(
                text = if (peer.status == MeshPeerStatus.CONNECTING) {
                    stringResource(R.string.mesh_connecting_label)
                } else {
                    stringResource(R.string.mesh_join_cta)
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun OfflineMeshActiveRoomContent(
    state: OfflineMeshUiState,
    draftMessage: String,
    onDraftChanged: (String) -> Unit,
    isRecordingVoice: Boolean,
    recordingElapsedMs: Long,
    voicePlayer: VoiceNotePlayerController,
    onSendText: () -> Unit,
    onPickPhoto: () -> Unit,
    onStartVoice: () -> Unit,
    onCancelVoice: () -> Unit,
    onSendVoice: () -> Unit,
    onPreviewPhoto: (String) -> Unit,
    accentCyan: Color,
    accentEmerald: Color,
    isLight: Boolean,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Connected peers & E2EE room status bar
        ProfileGlassCard(
            cornerRadius = 20.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(accentEmerald),
                        )
                        Text(
                            text = if (state.connectedPeers.isEmpty()) {
                                stringResource(R.string.mesh_waiting_for_peers)
                            } else {
                                stringResource(R.string.mesh_connected_count, state.connectedPeers.size)
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = accentEmerald,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = "#${state.activeRoomCode}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = accentEmerald,
                        )
                    }
                }

                if (state.connectedPeers.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                    ) {
                        state.connectedPeers.forEach { peer ->
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = accentCyan.copy(alpha = 0.14f),
                            ) {
                                Text(
                                    text = "@${peer.username}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = accentCyan,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Message stream
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("mesh_message_list"),
        ) {
            if (state.messages.size <= 1) {
                item(key = "mesh_empty_hint") {
                    Text(
                        text = stringResource(R.string.mesh_empty_room_hint),
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                    )
                }
            }
            items(state.messages, key = { it.id }) { msg ->
                MeshMessageRow(
                    message = msg,
                    voicePlayer = voicePlayer,
                    onPreviewPhoto = onPreviewPhoto,
                    accentCyan = accentCyan,
                    accentEmerald = accentEmerald,
                    isLight = isLight,
                )
            }
        }

        // Liquid Glass Composer
        ProfileGlassCard(
            cornerRadius = 24.dp,
            thickMul = 1.05f,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            if (isRecordingVoice) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    IconButton(
                        onClick = onCancelVoice,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mesh_cancel_voice_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.dm_cancel_recording_cd),
                            tint = Color(0xFFF43F5E),
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF43F5E)),
                        )
                        Text(
                            text = "${stringResource(R.string.dm_recording)} ${formatAudioDuration(recordingElapsedMs)}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    ProfileGlassPill(
                        activeBright = true,
                        onClick = onSendVoice,
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        modifier = Modifier
                            .height(42.dp)
                            .testTag("mesh_send_voice_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.dm_send_voice_cd),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    IconButton(
                        onClick = onPickPhoto,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("mesh_pick_photo_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = stringResource(R.string.mesh_drop_photo_cd),
                            tint = accentCyan,
                            modifier = Modifier.size(21.dp),
                        )
                    }

                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 8.dp),
                    ) {
                        if (draftMessage.isEmpty()) {
                            Text(
                                text = stringResource(R.string.mesh_input_hint),
                                fontSize = 13.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        BasicTextField(
                            value = draftMessage,
                            onValueChange = onDraftChanged,
                            textStyle = TextStyle(
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onBackground,
                            ),
                            cursorBrush = SolidColor(accentCyan),
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mesh_message_input"),
                        )
                    }

                    if (draftMessage.isBlank()) {
                        IconButton(
                            onClick = onStartVoice,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("mesh_record_voice_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = stringResource(R.string.mesh_record_voice_cd),
                                tint = accentEmerald,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    } else {
                        ProfileGlassPill(
                            activeBright = true,
                            onClick = onSendText,
                            contentPadding = PaddingValues(0.dp),
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("mesh_send_text_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.mesh_send_cd),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MeshMessageRow(
    message: MeshMessage,
    voicePlayer: VoiceNotePlayerController,
    onPreviewPhoto: (String) -> Unit,
    accentCyan: Color,
    accentEmerald: Color,
    isLight: Boolean,
) {
    if (message.type == MeshMessageType.SYSTEM) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
            ) {
                Text(
                    text = message.text,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
        return
    }

    val timeLabel = remember(message.timestampMs) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(message.timestampMs))
    }

    Column(
        horizontalAlignment = if (message.isMine) Alignment.End else Alignment.Start,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            if (!message.isMine) {
                Text(
                    text = "@${message.senderUsername}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accentCyan,
                )
            }
            if (message.hopCount > 0) {
                Text(
                    text = stringResource(R.string.mesh_relay_hop_badge, message.hopCount),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.5.sp,
                    color = accentEmerald,
                )
            }
            Text(
                text = timeLabel,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        ProfileGlassCard(
            cornerRadius = 20.dp,
            thickMul = if (message.isMine) 1.08f else 0.96f,
            modifier = Modifier.widthIn(min = 84.dp, max = 290.dp),
        ) {
            Box(
                modifier = if (message.isMine) {
                    Modifier.background(accentCyan.copy(alpha = if (isLight) 0.14f else 0.16f))
                } else {
                    Modifier
                },
            ) {
            when (message.type) {
                MeshMessageType.TEXT -> {
                    Text(
                        text = message.text,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    )
                }

                MeshMessageType.PHOTO -> {
                    val path = message.localMediaPath
                    if (!path.isNullOrBlank() && File(path).exists()) {
                        AsyncImage(
                            model = File(path),
                            contentDescription = stringResource(R.string.dm_photo_label),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1.1f)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onPreviewPhoto(path) },
                        )
                    } else {
                        val pct = ((message.transferProgress ?: 0f) * 100f).toInt().coerceIn(0, 99)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp),
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = accentCyan,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.mesh_transferring_media, pct),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                MeshMessageType.VOICE_NOTE -> {
                    val path = message.localMediaPath
                    if (!path.isNullOrBlank() && File(path).exists()) {
                        VoiceNoteBubble(
                            messageId = message.id,
                            audioUrl = Uri.fromFile(File(path)).toString(),
                            durationMs = message.durationMs,
                            isMine = message.isMine,
                            controller = voicePlayer,
                            contentColor = MaterialTheme.colorScheme.onBackground,
                            embeddedTranscriptBody = message.text,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    } else {
                        val pct = ((message.transferProgress ?: 0f) * 100f).toInt().coerceIn(0, 99)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp),
                        ) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = accentEmerald,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.mesh_transferring_media, pct),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                MeshMessageType.SYSTEM -> Unit
            }
            }
        }
    }
}

@Composable
private fun MeshRadarPulseOrb(
    isActive: Boolean,
    ringColor: Color,
    modifier: Modifier = Modifier,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "mesh_radar")
    val progress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isActive) 2200 else 3800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "mesh_radar_ring",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.5f)
            val maxR = size.minDimension * 0.48f
            for (wave in 0 until 3) {
                val p = (progress + wave / 3f) % 1f
                val r = maxR * (0.24f + 0.76f * p)
                val alpha = (1f - p) * if (isActive) 0.55f else 0.25f
                drawCircle(
                    color = ringColor.copy(alpha = alpha),
                    radius = r,
                    center = center,
                    style = Stroke(width = 1.6.dp.toPx()),
                )
            }
            drawCircle(
                color = ringColor.copy(alpha = if (isActive) 0.20f else 0.10f),
                radius = maxR * 0.34f,
                center = center,
            )
        }
        Icon(
            imageVector = Icons.Filled.CellTower,
            contentDescription = null,
            tint = ringColor,
            modifier = Modifier.size(28.dp),
        )
    }
}
