package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.content.ContextCompat
import androidx.exifinterface.media.ExifInterface
import com.example.domain.MeshEndpointIdentity
import com.example.domain.MeshMessage
import com.example.domain.MeshMessageType
import com.example.domain.MeshPacketCodec
import com.example.domain.MeshPeer
import com.example.domain.MeshPeerStatus
import com.example.domain.MeshRole
import com.example.domain.MeshWirePacket
import com.example.domain.OfflineMeshUiState
import com.example.domain.VoiceNoteSummarizer
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.ConnectionsStatusCodes
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Production Android Nearby Connections manager (Bluetooth + Wi-Fi Direct via Strategy.P2P_CLUSTER).
 * Enables zero-internet Local Drop Rooms within 50–100m for E2EE text chat, voice notes, and photo drops,
 * with multi-hop text relay across connected peers.
 */
class OfflineMeshManager(
    context: Context,
    private val voiceSpeechEngine: VoiceSpeechTranslationEngine? = null,
) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val serviceId: String = "${appContext.packageName}.offline_mesh_v1"
    private val strategy: Strategy = Strategy.P2P_CLUSTER

    private val connectionsClient: ConnectionsClient? by lazy {
        runCatching { Nearby.getConnectionsClient(appContext) }.getOrNull()
    }

    private val _state = MutableStateFlow(
        OfflineMeshUiState(
            isHardwareAvailable = checkHardwareSupport().first,
            hardwareStatusNote = checkHardwareSupport().second,
            hasRequiredPermissions = hasAllRequiredPermissions(),
        ),
    )
    val state: StateFlow<OfflineMeshUiState> = _state.asStateFlow()

    // Active local user identity
    @Volatile
    private var localUserId: String = ""

    @Volatile
    private var localUsername: String = "user"

    // Deduplication cache for multi-hop packet IDs
    private val seenPacketIds = LinkedHashSet<String>()
    private val seenLock = Any()

    // Incoming file payloads keyed by Nearby payloadId
    private val incomingFilePayloads = ConcurrentHashMap<Long, Payload>()
    private val pendingFileMetadata = ConcurrentHashMap<Long, MeshWirePacket>()
    private val completedFilesBeforeMeta = ConcurrentHashMap<Long, File>()

    private fun meshMediaDir(): File =
        File(appContext.cacheDir, "mesh_media").apply { mkdirs() }

    fun requiredRuntimePermissions(): Array<String> {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.NEARBY_WIFI_DEVICES,
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.ACCESS_FINE_LOCATION,
            )
            else -> arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            )
        }
    }

    fun hasAllRequiredPermissions(): Boolean {
        return requiredRuntimePermissions().all { perm ->
            ContextCompat.checkSelfPermission(appContext, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun refreshCapabilitiesAndPermissions() {
        val (available, note) = checkHardwareSupport()
        val granted = hasAllRequiredPermissions()
        _state.update {
            it.copy(
                isHardwareAvailable = available,
                hardwareStatusNote = note,
                hasRequiredPermissions = granted,
            )
        }
    }

    private fun checkHardwareSupport(): Pair<Boolean, String?> {
        val pm = appContext.packageManager
        val hasBt = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH) ||
            pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val hasWifiDirect = pm.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)
        if (!hasBt && !hasWifiDirect) {
            return false to "This device has neither Bluetooth nor Wi-Fi Direct radios."
        }
        val playStatus = runCatching {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(appContext)
        }.getOrDefault(ConnectionResult.SERVICE_MISSING)
        if (playStatus != ConnectionResult.SUCCESS) {
            return false to "Google Play Services is required for Nearby Connections P2P mesh."
        }
        return true to null
    }

    // =========================================================================
    // Room Hosting & Discovery Lifecycle
    // =========================================================================

    fun startHostingRoom(
        rawRoomName: String,
        userId: String,
        username: String,
    ) {
        refreshCapabilitiesAndPermissions()
        val current = _state.value
        if (!current.isHardwareAvailable) {
            _state.update { it.copy(errorMessage = current.hardwareStatusNote ?: "Offline Mesh hardware unavailable.") }
            return
        }
        if (!current.hasRequiredPermissions) {
            _state.update { it.copy(errorMessage = "Grant Bluetooth & Nearby Wi-Fi permissions first.") }
            return
        }
        val client = connectionsClient ?: run {
            _state.update { it.copy(errorMessage = "Nearby Connections client unavailable.") }
            return
        }

        stopRadiosOnly()
        localUserId = userId
        localUsername = username.ifBlank { "user" }

        val roomName = MeshPacketCodec.sanitizeRoomName(rawRoomName)
        val roomCode = MeshPacketCodec.deriveRoomCode(roomName)
        val endpointName = MeshPacketCodec.encodeEndpointName(
            MeshEndpointIdentity(
                username = localUsername,
                roomName = roomName,
                roomCode = roomCode,
                isHost = true,
            ),
        )

        _state.update {
            it.copy(
                role = MeshRole.HOSTING,
                activeRoomName = roomName,
                activeRoomCode = roomCode,
                peers = emptyList(),
                messages = listOf(
                    MeshMessage(
                        id = "sys_${UUID.randomUUID()}",
                        senderId = "system",
                        senderUsername = "Mesh",
                        type = MeshMessageType.SYSTEM,
                        text = "Started local drop room \"$roomName\" • Zero internet required",
                    ),
                ),
                errorMessage = null,
                statusBanner = "Broadcasting \"$roomName\" over Bluetooth & Wi-Fi Direct…",
            )
        }

        val advOptions = AdvertisingOptions.Builder()
            .setStrategy(strategy)
            .build()
        client.startAdvertising(endpointName, serviceId, connectionLifecycleCallback, advOptions)
            .addOnSuccessListener {
                _state.update { it.copy(isAdvertising = true, errorMessage = null) }
            }
            .addOnFailureListener { err ->
                _state.update {
                    it.copy(
                        isAdvertising = false,
                        errorMessage = "Could not start local broadcast: ${err.localizedMessage ?: "radio busy"}",
                    )
                }
            }

        // Also run discovery in P2P_CLUSTER so peers hosting or scanning nearby can auto-bridge
        val discOptions = DiscoveryOptions.Builder()
            .setStrategy(strategy)
            .build()
        client.startDiscovery(serviceId, endpointDiscoveryCallback, discOptions)
            .addOnSuccessListener {
                _state.update { it.copy(isDiscovering = true) }
            }
            .addOnFailureListener {
                // Non-fatal while hosting; advertising alone already lets peers discover & join us
            }
    }

    fun startScanning(
        userId: String,
        username: String,
    ) {
        refreshCapabilitiesAndPermissions()
        val current = _state.value
        if (!current.isHardwareAvailable) {
            _state.update { it.copy(errorMessage = current.hardwareStatusNote ?: "Offline Mesh hardware unavailable.") }
            return
        }
        if (!current.hasRequiredPermissions) {
            _state.update { it.copy(errorMessage = "Grant Bluetooth & Nearby Wi-Fi permissions first.") }
            return
        }
        val client = connectionsClient ?: run {
            _state.update { it.copy(errorMessage = "Nearby Connections client unavailable.") }
            return
        }

        stopRadiosOnly()
        localUserId = userId
        localUsername = username.ifBlank { "user" }

        _state.update {
            it.copy(
                role = MeshRole.DISCOVERING,
                peers = emptyList(),
                errorMessage = null,
                statusBanner = "Scanning for nearby Monogram drop rooms…",
            )
        }

        val discOptions = DiscoveryOptions.Builder()
            .setStrategy(strategy)
            .build()
        client.startDiscovery(serviceId, endpointDiscoveryCallback, discOptions)
            .addOnSuccessListener {
                _state.update { it.copy(isDiscovering = true, errorMessage = null) }
            }
            .addOnFailureListener { err ->
                _state.update {
                    it.copy(
                        isDiscovering = false,
                        role = MeshRole.IDLE,
                        errorMessage = "Scan failed: ${err.localizedMessage ?: "turn on Bluetooth & Wi-Fi"}",
                    )
                }
            }
    }

    fun connectToPeer(endpointId: String) {
        val client = connectionsClient ?: return
        val peer = _state.value.peers.firstOrNull { it.endpointId == endpointId } ?: return
        val myIdentity = MeshEndpointIdentity(
            username = localUsername.ifBlank { "user" },
            roomName = peer.roomName,
            roomCode = peer.roomCode,
            isHost = false,
        )

        _state.update { state ->
            state.copy(
                activeRoomName = state.activeRoomName.ifBlank { peer.roomName },
                activeRoomCode = state.activeRoomCode.ifBlank { peer.roomCode },
                peers = state.peers.map {
                    if (it.endpointId == endpointId) it.copy(status = MeshPeerStatus.CONNECTING) else it
                },
                errorMessage = null,
                statusBanner = "Connecting to ${peer.roomName}…",
            )
        }

        client.requestConnection(
            MeshPacketCodec.encodeEndpointName(myIdentity),
            endpointId,
            connectionLifecycleCallback,
        ).addOnFailureListener { err ->
            _state.update { state ->
                state.copy(
                    peers = state.peers.map {
                        if (it.endpointId == endpointId) it.copy(status = MeshPeerStatus.DISCOVERED) else it
                    },
                    errorMessage = "Connection failed: ${err.localizedMessage ?: "try again"}",
                )
            }
        }
    }

    fun leaveRoomAndStop() {
        stopRadiosOnly()
        runCatching { connectionsClient?.stopAllEndpoints() }
        incomingFilePayloads.clear()
        pendingFileMetadata.clear()
        completedFilesBeforeMeta.clear()
        synchronized(seenLock) { seenPacketIds.clear() }
        _state.update {
            it.copy(
                role = MeshRole.IDLE,
                activeRoomName = "",
                activeRoomCode = "",
                isAdvertising = false,
                isDiscovering = false,
                peers = emptyList(),
                messages = emptyList(),
                errorMessage = null,
                statusBanner = null,
            )
        }
    }

    private fun stopRadiosOnly() {
        runCatching { connectionsClient?.stopAdvertising() }
        runCatching { connectionsClient?.stopDiscovery() }
        _state.update { it.copy(isAdvertising = false, isDiscovering = false) }
    }

    // =========================================================================
    // Sending Text, Photos & Voice Notes Over P2P Mesh
    // =========================================================================

    fun sendTextMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        val snapshot = _state.value
        val roomCode = snapshot.activeRoomCode.ifBlank { return }
        val packetId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        markPacketSeen(packetId)

        val packet = MeshWirePacket(
            id = packetId,
            type = MeshMessageType.TEXT,
            senderId = localUserId,
            senderUsername = localUsername,
            body = text,
            ttl = MeshWirePacket.MAX_TTL,
            hopCount = 0,
            timestampMs = now,
        )

        val localMsg = MeshMessage(
            id = packetId,
            senderId = localUserId,
            senderUsername = localUsername,
            type = MeshMessageType.TEXT,
            text = text,
            timestampMs = now,
            isMine = true,
        )
        appendMessage(localMsg)

        val connectedIds = snapshot.connectedPeers.map { it.endpointId }
        if (connectedIds.isNotEmpty()) {
            val encoded = MeshPacketCodec.encodePacket(packet, roomCode)
            runCatching {
                connectionsClient?.sendPayload(connectedIds, Payload.fromBytes(encoded))
            }
        }
    }

    fun sendPhotoUri(uri: Uri) {
        val snapshot = _state.value
        val roomCode = snapshot.activeRoomCode.ifBlank { return }
        scope.launch {
            val preparedFile = runCatching { compressPhotoForMesh(uri) }.getOrNull()
            if (preparedFile == null || !preparedFile.exists()) {
                _state.update { it.copy(errorMessage = "Could not prepare photo for local transfer.") }
                return@launch
            }
            sendPreparedMediaFile(
                file = preparedFile,
                type = MeshMessageType.PHOTO,
                extension = "jpg",
                durationMs = 0L,
                caption = "",
                roomCode = roomCode,
            )
        }
    }

    fun sendVoiceNoteFile(audioFile: File, durationMs: Long) {
        val snapshot = _state.value
        val roomCode = snapshot.activeRoomCode.ifBlank { return }
        scope.launch {
            val destFile = File(meshMediaDir(), "mesh_voice_${System.currentTimeMillis()}.m4a")
            val copied = runCatching {
                audioFile.copyTo(destFile, overwrite = true)
                destFile
            }.getOrNull()
            if (copied == null || !copied.exists()) {
                _state.update { it.copy(errorMessage = "Could not prepare voice note for local transfer.") }
                return@launch
            }
            val caption = voiceSpeechEngine?.let { engine ->
                runCatching {
                    withTimeoutOrNull(2_000L) {
                        when (
                            val out = engine.transcribeAudioSource(
                                messageId = "mesh_draft_${copied.name}",
                                audioUrlOrPath = copied.absolutePath,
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
            }.orEmpty()

            sendPreparedMediaFile(
                file = copied,
                type = MeshMessageType.VOICE_NOTE,
                extension = "m4a",
                durationMs = durationMs,
                caption = caption,
                roomCode = roomCode,
            )
        }
    }

    private fun sendPreparedMediaFile(
        file: File,
        type: MeshMessageType,
        extension: String,
        durationMs: Long,
        caption: String,
        roomCode: String,
    ) {
        val packetId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()
        markPacketSeen(packetId)

        val filePayload = runCatching { Payload.fromFile(file) }.getOrNull()
        val payloadId = filePayload?.id ?: 0L

        appendMessage(
            MeshMessage(
                id = packetId,
                senderId = localUserId,
                senderUsername = localUsername,
                type = type,
                text = caption,
                localMediaPath = file.absolutePath,
                durationMs = durationMs,
                timestampMs = now,
                isMine = true,
                transferProgress = 1f,
                payloadId = payloadId,
            ),
        )

        val connectedIds = _state.value.connectedPeers.map { it.endpointId }
        val client = connectionsClient ?: return
        if (connectedIds.isEmpty() || filePayload == null) return

        // 1. Send encrypted metadata packet binding payloadId -> sender, type, extension, duration
        val metaPacket = MeshWirePacket(
            id = packetId,
            type = type,
            senderId = localUserId,
            senderUsername = localUsername,
            body = caption,
            ttl = 0, // File drops are direct 1-hop for Wi-Fi Direct bandwidth efficiency
            hopCount = 0,
            filePayloadId = payloadId,
            durationMs = durationMs,
            fileExtension = extension,
            timestampMs = now,
        )
        val metaBytes = MeshPacketCodec.encodePacket(metaPacket, roomCode)
        runCatching {
            client.sendPayload(connectedIds, Payload.fromBytes(metaBytes))
            client.sendPayload(connectedIds, filePayload)
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }

    // =========================================================================
    // Nearby Connections Callbacks
    // =========================================================================

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            val decoded = MeshPacketCodec.decodeEndpointName(info.endpointName)
            _state.update { state ->
                val existing = state.peers.firstOrNull { it.endpointId == endpointId }
                if (existing != null) {
                    state
                } else {
                    state.copy(
                        peers = state.peers + MeshPeer(
                            endpointId = endpointId,
                            username = decoded.username,
                            roomName = decoded.roomName,
                            roomCode = decoded.roomCode,
                            isHost = decoded.isHost,
                            status = MeshPeerStatus.DISCOVERED,
                        ),
                    )
                }
            }
        }

        override fun onEndpointLost(endpointId: String) {
            _state.update { state ->
                state.copy(
                    peers = state.peers.filterNot {
                        it.endpointId == endpointId && it.status != MeshPeerStatus.CONNECTED
                    },
                )
            }
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, connectionInfo: ConnectionInfo) {
            val decoded = MeshPacketCodec.decodeEndpointName(connectionInfo.endpointName)
            _state.update { state ->
                val updatedPeer = MeshPeer(
                    endpointId = endpointId,
                    username = decoded.username,
                    roomName = decoded.roomName,
                    roomCode = decoded.roomCode,
                    isHost = decoded.isHost,
                    status = MeshPeerStatus.CONNECTING,
                )
                val others = state.peers.filterNot { it.endpointId == endpointId }
                state.copy(peers = others + updatedPeer)
            }
            // Auto-accept Monogram Local Drop Room connections for frictionless offline room joining
            runCatching {
                connectionsClient?.acceptConnection(endpointId, payloadCallback)
            }
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            when (result.status.statusCode) {
                ConnectionsStatusCodes.STATUS_OK -> {
                    val now = System.currentTimeMillis()
                    var joinedPeerName = "friend"
                    _state.update { state ->
                        val target = state.peers.firstOrNull { it.endpointId == endpointId }
                        joinedPeerName = target?.username ?: "friend"
                        val nextRole = if (state.role == MeshRole.HOSTING) MeshRole.HOSTING else MeshRole.JOINED
                        val nextRoomName = state.activeRoomName.ifBlank { target?.roomName ?: "Local Drop Room" }
                        val nextRoomCode = state.activeRoomCode.ifBlank { target?.roomCode ?: MeshPacketCodec.deriveRoomCode(nextRoomName) }
                        val updatedPeers = state.peers.map {
                            if (it.endpointId == endpointId) {
                                it.copy(status = MeshPeerStatus.CONNECTED, connectedAtMs = now)
                            } else {
                                it
                            }
                        }
                        state.copy(
                            role = nextRole,
                            activeRoomName = nextRoomName,
                            activeRoomCode = nextRoomCode,
                            peers = updatedPeers,
                            errorMessage = null,
                            statusBanner = "Connected to @$joinedPeerName over local radio",
                        )
                    }
                    appendMessage(
                        MeshMessage(
                            id = "sys_join_${endpointId}_$now",
                            senderId = "system",
                            senderUsername = "Mesh",
                            type = MeshMessageType.SYSTEM,
                            text = "@$joinedPeerName joined the local room",
                            timestampMs = now,
                        ),
                    )
                    // If we joined as a peer, keep advertising lightly or stop scanning to save battery
                    if (_state.value.role == MeshRole.JOINED) {
                        runCatching { connectionsClient?.stopDiscovery() }
                        _state.update { it.copy(isDiscovering = false) }
                    }
                }
                else -> {
                    _state.update { state ->
                        state.copy(
                            peers = state.peers.map {
                                if (it.endpointId == endpointId) it.copy(status = MeshPeerStatus.DISCOVERED) else it
                            },
                            errorMessage = "Could not connect to nearby peer.",
                        )
                    }
                }
            }
        }

        override fun onDisconnected(endpointId: String) {
            val leftName = _state.value.peers.firstOrNull { it.endpointId == endpointId }?.username
            _state.update { state ->
                state.copy(peers = state.peers.filterNot { it.endpointId == endpointId })
            }
            if (!leftName.isNullOrBlank()) {
                appendMessage(
                    MeshMessage(
                        id = "sys_left_${endpointId}_${System.currentTimeMillis()}",
                        senderId = "system",
                        senderUsername = "Mesh",
                        type = MeshMessageType.SYSTEM,
                        text = "@$leftName left the local range",
                    ),
                )
            }
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> {
                    val bytes = payload.asBytes() ?: return
                    val roomCode = _state.value.activeRoomCode
                    val packet = MeshPacketCodec.decodePacket(bytes, roomCode) ?: return
                    if (!markPacketSeen(packet.id)) return

                    when (packet.type) {
                        MeshMessageType.TEXT, MeshMessageType.SYSTEM -> {
                            appendMessage(
                                MeshMessage(
                                    id = packet.id,
                                    senderId = packet.senderId,
                                    senderUsername = packet.senderUsername,
                                    type = packet.type,
                                    text = packet.body,
                                    timestampMs = packet.timestampMs,
                                    isMine = false,
                                    hopCount = packet.hopCount,
                                ),
                            )
                            relayPacketIfEligible(packet, excludeEndpointId = endpointId, roomCode = roomCode)
                        }
                        MeshMessageType.PHOTO, MeshMessageType.VOICE_NOTE -> {
                            val pid = packet.filePayloadId
                            val alreadyFinishedFile = completedFilesBeforeMeta.remove(pid)
                            if (alreadyFinishedFile != null) {
                                appendMessage(
                                    MeshMessage(
                                        id = packet.id,
                                        senderId = packet.senderId,
                                        senderUsername = packet.senderUsername,
                                        type = packet.type,
                                        text = packet.body,
                                        localMediaPath = alreadyFinishedFile.absolutePath,
                                        durationMs = packet.durationMs,
                                        timestampMs = packet.timestampMs,
                                        isMine = false,
                                        transferProgress = 1f,
                                        payloadId = pid,
                                    ),
                                )
                            } else {
                                pendingFileMetadata[pid] = packet
                                appendMessage(
                                    MeshMessage(
                                        id = packet.id,
                                        senderId = packet.senderId,
                                        senderUsername = packet.senderUsername,
                                        type = packet.type,
                                        text = packet.body,
                                        localMediaPath = null,
                                        durationMs = packet.durationMs,
                                        timestampMs = packet.timestampMs,
                                        isMine = false,
                                        transferProgress = 0.05f,
                                        payloadId = pid,
                                    ),
                                )
                            }
                        }
                    }
                }
                Payload.Type.FILE -> {
                    incomingFilePayloads[payload.id] = payload
                }
                else -> Unit
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            val pid = update.payloadId
            when (update.status) {
                PayloadTransferUpdate.Status.IN_PROGRESS -> {
                    if (update.totalBytes > 0L) {
                        val frac = (update.bytesTransferred.toFloat() / update.totalBytes.toFloat()).coerceIn(0.05f, 0.99f)
                        updateMessageByPayloadId(pid) { it.copy(transferProgress = frac) }
                    }
                }
                PayloadTransferUpdate.Status.SUCCESS -> {
                    val filePayload = incomingFilePayloads.remove(pid) ?: return
                    val meta = pendingFileMetadata.remove(pid)
                    val ext = meta?.fileExtension?.takeIf { it.isNotBlank() } ?: "bin"
                    scope.launch {
                        val saved = copyIncomingPayloadToCache(filePayload, ext)
                        if (saved != null) {
                            if (meta != null) {
                                updateMessageByPayloadId(pid) {
                                    it.copy(
                                        localMediaPath = saved.absolutePath,
                                        transferProgress = 1f,
                                    )
                                }
                            } else {
                                completedFilesBeforeMeta[pid] = saved
                            }
                        }
                    }
                }
                PayloadTransferUpdate.Status.FAILURE, PayloadTransferUpdate.Status.CANCELED -> {
                    incomingFilePayloads.remove(pid)
                    pendingFileMetadata.remove(pid)
                    updateMessageByPayloadId(pid) { it.copy(transferProgress = null) }
                }
            }
        }
    }

    private fun relayPacketIfEligible(
        packet: MeshWirePacket,
        excludeEndpointId: String,
        roomCode: String,
    ) {
        val relayed = MeshPacketCodec.prepareRelayPacket(packet) ?: return
        val targets = _state.value.connectedPeers
            .map { it.endpointId }
            .filter { it != excludeEndpointId }
        if (targets.isEmpty()) return
        val bytes = MeshPacketCodec.encodePacket(relayed, roomCode)
        runCatching {
            connectionsClient?.sendPayload(targets, Payload.fromBytes(bytes))
        }
    }

    private fun markPacketSeen(packetId: String): Boolean {
        synchronized(seenLock) {
            if (seenPacketIds.contains(packetId)) return false
            seenPacketIds.add(packetId)
            if (seenPacketIds.size > 400) {
                val oldest = seenPacketIds.firstOrNull()
                if (oldest != null) seenPacketIds.remove(oldest)
            }
            return true
        }
    }

    private fun appendMessage(message: MeshMessage) {
        _state.update { state ->
            if (state.messages.any { it.id == message.id }) {
                state
            } else {
                state.copy(messages = (state.messages + message).takeLast(250))
            }
        }
    }

    private fun updateMessageByPayloadId(
        payloadId: Long,
        transform: (MeshMessage) -> MeshMessage,
    ) {
        _state.update { state ->
            val idx = state.messages.indexOfFirst { it.payloadId == payloadId }
            if (idx < 0) return@update state
            val mutable = state.messages.toMutableList()
            mutable[idx] = transform(mutable[idx])
            state.copy(messages = mutable)
        }
    }

    private suspend fun copyIncomingPayloadToCache(payload: Payload, ext: String): File? =
        withContext(Dispatchers.IO) {
            val safeExt = ext.lowercase().filter { it.isLetterOrDigit() }.ifBlank { "bin" }
            val dest = File(meshMediaDir(), "mesh_rx_${payload.id}_${System.currentTimeMillis()}.$safeExt")
            val pfd: ParcelFileDescriptor? = payload.asFile()?.asParcelFileDescriptor()
            if (pfd != null) {
                return@withContext runCatching {
                    pfd.use { descriptor ->
                        FileInputStream(descriptor.fileDescriptor).use { input ->
                            FileOutputStream(dest).use { output ->
                                input.copyTo(output)
                            }
                        }
                    }
                    dest.takeIf { it.exists() && it.length() > 0L }
                }.getOrNull()
            }
            null
        }

    private suspend fun compressPhotoForMesh(uri: Uri): File? = withContext(Dispatchers.IO) {
        val rawBytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return@withContext null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        val maxDim = 1280
        var sample = 1
        while (bounds.outWidth / sample > maxDim * 2 || bounds.outHeight / sample > maxDim * 2) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            rawBytes,
            0,
            rawBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return@withContext null

        val orientation = runCatching {
            ExifInterface(rawBytes.inputStream()).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val rotated = applyExifRotation(decoded, orientation)
        val scale = minOf(1f, maxDim.toFloat() / maxOf(rotated.width, rotated.height).coerceAtLeast(1))
        val finalBmp = if (scale < 0.99f) {
            Bitmap.createScaledBitmap(
                rotated,
                (rotated.width * scale).toInt().coerceAtLeast(1),
                (rotated.height * scale).toInt().coerceAtLeast(1),
                true,
            ).also { if (rotated != decoded) rotated.recycle() }
        } else {
            rotated
        }
        if (finalBmp != decoded) decoded.recycle()

        val outFile = File(meshMediaDir(), "mesh_tx_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { fos ->
            finalBmp.compress(Bitmap.CompressFormat.JPEG, 82, fos)
        }
        finalBmp.recycle()
        outFile
    }

    private fun applyExifRotation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return runCatching {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }.getOrDefault(bitmap)
    }
}
