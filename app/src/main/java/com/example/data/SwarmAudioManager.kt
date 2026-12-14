package com.example.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import com.example.domain.SwarmBeatFrame
import com.example.domain.SwarmChannelSynthesizer
import com.example.domain.SwarmClockSample
import com.example.domain.SwarmClockSyncMath
import com.example.domain.SwarmLightMode
import com.example.domain.SwarmPeerNode
import com.example.domain.SwarmRole
import com.example.domain.SwarmSpeakerChannel
import com.example.domain.SwarmTrackPreset
import com.example.domain.SwarmWireCodec
import com.example.domain.SwarmWirePacket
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

data class SwarmAudioUiState(
    val role: SwarmRole = SwarmRole.IDLE,
    val roomName: String = "Swarm Stage",
    val localHandle: String = "you",
    val localChannel: SwarmSpeakerChannel = SwarmSpeakerChannel.CENTER_SUB,
    val selectedPreset: SwarmTrackPreset = SwarmTrackPreset.CYBER_PULSE,
    val customTrackName: String? = null,
    val lightMode: SwarmLightMode = SwarmLightMode.ROOM_WAVE,
    val ledFlashEnabled: Boolean = true,
    val hasFlashHardware: Boolean = false,
    val isNearbySupported: Boolean = true,
    val isScanningOrHosting: Boolean = false,
    val peers: List<SwarmPeerNode> = emptyList(),
    val clockOffsetMs: Long = 0L,
    val averageRttMs: Long = 0L,
    val beatFrame: SwarmBeatFrame = SwarmBeatFrame(),
    val statusMessage: String? = null,
    val errorMessage: String? = null,
) {
    val totalLinkedPhones: Int
        get() = (peers.size + 1).coerceIn(1, 10)
}

/**
 * Hardware manager for Feature 9: Multi-Phone "Swarm Audio" & Synced Lightshows.
 *
 * - Coordinates 3 to 10 nearby Android devices via Google Nearby Connections (`Strategy.P2P_STAR`,
 *   Wi-Fi Direct + Bluetooth) using NTP 4-timestamp millisecond clock synchronization.
 * - Assigns each phone a distinct spatial speaker channel (Center Sub, Front L/R, Surround L/R, etc.)
 *   and synthesizes sample-accurate spatial audio via Android `AudioTrack` (or synced `ExoPlayer`
 *   when a custom audio track is beamed to the swarm).
 * - Flashes synchronized AMOLED liquid-glass waves at 60fps and pulses the rear Camera LED
 *   via `CameraManager.setTorchMode` in millisecond lock with the beat.
 */
class SwarmAudioManager(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val serviceId: String = "${appContext.packageName}.swarm_audio_v1"

    private val connectionsClient: ConnectionsClient? by lazy {
        runCatching { Nearby.getConnectionsClient(appContext) }.getOrNull()
    }

    private val cameraManager: CameraManager? by lazy {
        runCatching { appContext.getSystemService(Context.CAMERA_SERVICE) as? CameraManager }.getOrNull()
    }

    private val rearFlashCameraId: String? by lazy {
        findRearFlashCameraId()
    }

    private val isNearbyAvailable: Boolean by lazy {
        runCatching {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(appContext) ==
                ConnectionResult.SUCCESS
        }.getOrDefault(false)
    }

    private val _state = MutableStateFlow(
        SwarmAudioUiState(
            hasFlashHardware = rearFlashCameraId != null,
            isNearbySupported = isNearbyAvailable,
        ),
    )
    val state: StateFlow<SwarmAudioUiState> = _state.asStateFlow()

    @Volatile
    private var hostEndpointId: String? = null

    @Volatile
    private var pingSeq: Int = 0

    @Volatile
    private var activeStartHostMs: Long = 0L

    @Volatile
    private var activeBpm: Int = SwarmTrackPreset.CYBER_PULSE.bpm

    @Volatile
    private var activeCustomAudioFile: File? = null

    @Volatile
    private var torchCurrentlyOn: Boolean = false

    private val clockSamples = ArrayDeque<SwarmClockSample>()
    private val pendingEndpointNames = ConcurrentHashMap<String, String>()
    private val incomingFilePayloads = ConcurrentHashMap<Long, Payload>()

    private var clockSyncJob: Job? = null
    private var audioPlaybackJob: Job? = null
    private var visualBeatJob: Job? = null
    private var exoPlayer: ExoPlayer? = null

    fun requiredRuntimePermissions(): Array<String> = when {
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

    fun hasAllPermissions(): Boolean = requiredRuntimePermissions().all { perm ->
        ContextCompat.checkSelfPermission(appContext, perm) == PackageManager.PERMISSION_GRANTED
    }

    fun configureRoom(roomName: String, localHandle: String) {
        _state.update {
            it.copy(
                roomName = roomName.ifBlank { "Swarm Stage" },
                localHandle = localHandle.ifBlank { "you" },
            )
        }
    }

    fun selectPreset(preset: SwarmTrackPreset) {
        activeCustomAudioFile = null
        _state.update {
            it.copy(
                selectedPreset = preset,
                customTrackName = null,
                errorMessage = null,
            )
        }
        if (_state.value.beatFrame.isPlaying && _state.value.role != SwarmRole.PEER) {
            startSynchronizedPlayback()
        }
    }

    fun setLightMode(mode: SwarmLightMode) {
        _state.update { it.copy(lightMode = mode) }
    }

    fun setLedFlashEnabled(enabled: Boolean) {
        _state.update { it.copy(ledFlashEnabled = enabled) }
        if (!enabled) setTorchSafely(false)
    }

    fun selectLocalChannel(channel: SwarmSpeakerChannel) {
        _state.update { it.copy(localChannel = channel) }
    }

    fun importCustomAudioTrack(uri: Uri, displayName: String?) {
        scope.launch(Dispatchers.IO) {
            runCatching {
                val dir = File(appContext.cacheDir, "swarm_tracks").apply { mkdirs() }
                val safeName = (displayName ?: "swarm_track_${System.currentTimeMillis()}.mp3")
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val outFile = File(dir, safeName)
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                } ?: error("Cannot read selected audio file.")
                activeCustomAudioFile = outFile
                _state.update {
                    it.copy(
                        customTrackName = safeName,
                        statusMessage = "Loaded $safeName — ready to sync across swarm.",
                        errorMessage = null,
                    )
                }
                // If hosting with connected peers, beam the audio file immediately
                if (_state.value.role == SwarmRole.HOST) {
                    broadcastFileToPeers(outFile)
                }
            }.onFailure { err ->
                _state.update { it.copy(errorMessage = err.message ?: "Could not load audio file.") }
            }
        }
    }

    /**
     * Starts advertising as the Swarm Host (Master Clock + Center Sub channel) over Wi-Fi Direct / Nearby.
     */
    fun startHostSwarm() {
        val client = connectionsClient
        if (!isNearbyAvailable || client == null) {
            _state.update {
                it.copy(
                    role = SwarmRole.HOST,
                    localChannel = SwarmSpeakerChannel.CENTER_SUB,
                    isScanningOrHosting = false,
                    statusMessage = "Solo Swarm Stage active (Play Services Nearby unavailable on this device).",
                )
            }
            return
        }
        if (!hasAllPermissions()) {
            _state.update { it.copy(errorMessage = "Grant Nearby & Bluetooth permissions to link nearby phones.") }
            return
        }

        leaveSwarm()
        _state.update {
            it.copy(
                role = SwarmRole.HOST,
                localChannel = SwarmSpeakerChannel.CENTER_SUB,
                clockOffsetMs = 0L,
                averageRttMs = 0L,
                isScanningOrHosting = true,
                statusMessage = "Hosting Swarm '${it.roomName}' • Waiting for 2–9 nearby phones…",
                errorMessage = null,
            )
        }

        val options = AdvertisingOptions.Builder()
            .setStrategy(Strategy.P2P_STAR)
            .build()
        val endpointLabel = "${_state.value.localHandle}|${_state.value.roomName}"
        client.startAdvertising(endpointLabel, serviceId, connectionLifecycleCallback, options)
            .addOnFailureListener { err ->
                _state.update {
                    it.copy(
                        isScanningOrHosting = false,
                        errorMessage = err.localizedMessage ?: "Failed to advertise Swarm room.",
                    )
                }
            }
    }

    /**
     * Starts discovering a nearby Swarm Host and automatically locks clocks upon joining.
     */
    fun joinNearbySwarm() {
        val client = connectionsClient
        if (!isNearbyAvailable || client == null) {
            _state.update { it.copy(errorMessage = "Nearby Connections is unavailable on this device.") }
            return
        }
        if (!hasAllPermissions()) {
            _state.update { it.copy(errorMessage = "Grant Nearby & Bluetooth permissions to join a nearby Swarm.") }
            return
        }

        leaveSwarm()
        _state.update {
            it.copy(
                role = SwarmRole.PEER,
                isScanningOrHosting = true,
                statusMessage = "Scanning for nearby Monogram Swarm Host…",
                errorMessage = null,
            )
        }

        val options = DiscoveryOptions.Builder()
            .setStrategy(Strategy.P2P_STAR)
            .build()
        client.startDiscovery(serviceId, endpointDiscoveryCallback, options)
            .addOnFailureListener { err ->
                _state.update {
                    it.copy(
                        isScanningOrHosting = false,
                        errorMessage = err.localizedMessage ?: "Failed to scan for nearby Swarms.",
                    )
                }
            }
    }

    /**
     * Schedules synchronized start (+550 ms future host timestamp so every phone starts on the exact same millisecond!).
     */
    fun startSynchronizedPlayback() {
        val st = _state.value
        val preset = st.selectedPreset
        val startHostTime = SystemClock.elapsedRealtime() + 550L
        val customName = st.customTrackName.orEmpty()

        if (st.role == SwarmRole.HOST) {
            val packet = SwarmWirePacket.PlayCommand(
                trackId = preset.id,
                customFileName = customName,
                bpm = preset.bpm,
                startHostTimeMs = startHostTime,
                lightMode = st.lightMode,
                ledEnabled = st.ledFlashEnabled,
            )
            broadcastBytesToPeers(SwarmWireCodec.encode(packet))
        }

        launchLocalSyncedPlayback(
            preset = preset,
            customFile = activeCustomAudioFile,
            bpm = preset.bpm,
            startHostTimeMs = startHostTime,
            lightMode = st.lightMode,
        )
    }

    fun stopPlayback() {
        if (_state.value.role == SwarmRole.HOST) {
            broadcastBytesToPeers(SwarmWireCodec.encode(SwarmWirePacket.StopCommand))
        }
        stopLocalPlaybackOnly()
    }

    fun leaveSwarm() {
        stopLocalPlaybackOnly()
        clockSyncJob?.cancel()
        clockSyncJob = null
        hostEndpointId = null
        clockSamples.clear()
        pendingEndpointNames.clear()
        incomingFilePayloads.clear()

        runCatching {
            connectionsClient?.stopAdvertising()
            connectionsClient?.stopDiscovery()
            connectionsClient?.stopAllEndpoints()
        }

        _state.update {
            it.copy(
                role = SwarmRole.IDLE,
                isScanningOrHosting = false,
                peers = emptyList(),
                clockOffsetMs = 0L,
                averageRttMs = 0L,
                statusMessage = null,
            )
        }
    }

    private fun stopLocalPlaybackOnly() {
        audioPlaybackJob?.cancel()
        audioPlaybackJob = null
        visualBeatJob?.cancel()
        visualBeatJob = null
        setTorchSafely(false)
        scope.launch(Dispatchers.Main) {
            runCatching {
                exoPlayer?.stop()
                exoPlayer?.release()
                exoPlayer = null
            }
        }
        _state.update {
            it.copy(beatFrame = SwarmBeatFrame(isPlaying = false))
        }
    }

    private fun launchLocalSyncedPlayback(
        preset: SwarmTrackPreset,
        customFile: File?,
        bpm: Int,
        startHostTimeMs: Long,
        lightMode: SwarmLightMode,
    ) {
        stopLocalPlaybackOnly()
        activeStartHostMs = startHostTimeMs
        activeBpm = bpm

        // 1. 60fps Synchronized AMOLED Lightshow + Camera LED Beat Pulse Loop
        visualBeatJob = scope.launch {
            while (isActive) {
                val st = _state.value
                val hostNow = currentSyncedHostTimeMs()
                val frame = SwarmClockSyncMath.computeBeatFrame(
                    hostNowMs = hostNow,
                    playStartHostMs = activeStartHostMs,
                    bpm = activeBpm,
                    channel = st.localChannel,
                    totalNodes = st.totalLinkedPhones,
                    lightMode = st.lightMode,
                )
                _state.update { it.copy(beatFrame = frame) }

                val wantLed = st.ledFlashEnabled && frame.isPlaying && frame.shouldFireLed
                if (wantLed != torchCurrentlyOn) {
                    setTorchSafely(wantLed)
                }
                delay(16L) // ~60fps visual & LED phase lock
            }
        }

        // 2. Sample-Accurate Spatial Audio Playback Loop
        if (customFile != null && customFile.exists()) {
            audioPlaybackJob = scope.launch {
                val waitMs = startHostTimeMs - currentSyncedHostTimeMs()
                if (waitMs > 0L) delay(waitMs)
                withContext(Dispatchers.Main) {
                    runCatching {
                        val player = ExoPlayer.Builder(appContext).build()
                        exoPlayer = player
                        player.setMediaItem(MediaItem.fromUri(Uri.fromFile(customFile)))
                        player.repeatMode = ExoPlayer.REPEAT_MODE_ALL
                        player.prepare()
                        val seekMs = (currentSyncedHostTimeMs() - startHostTimeMs).coerceAtLeast(0L)
                        if (seekMs > 25L) player.seekTo(seekMs)
                        player.playWhenReady = true
                    }
                }
            }
        } else {
            audioPlaybackJob = scope.launch(Dispatchers.Default) {
                var track: AudioTrack? = null
                try {
                    val minBuf = AudioTrack.getMinBufferSize(
                        SwarmChannelSynthesizer.SAMPLE_RATE,
                        AudioFormat.CHANNEL_OUT_STEREO,
                        AudioFormat.ENCODING_PCM_16BIT,
                    ).coerceAtLeast(4096)

                    track = AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build(),
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setSampleRate(SwarmChannelSynthesizer.SAMPLE_RATE)
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                                .build(),
                        )
                        .setBufferSizeInBytes(maxOf(minBuf, 8192))
                        .setTransferMode(AudioTrack.MODE_STREAM)
                        .build()

                    if (track.state != AudioTrack.STATE_INITIALIZED) return@launch

                    val waitMs = startHostTimeMs - currentSyncedHostTimeMs()
                    if (waitMs > 0L) delay(waitMs)

                    track.play()
                    val chunkFrames = 1024 // ~23 ms low-latency chunks
                    var sampleCursor = ((currentSyncedHostTimeMs() - startHostTimeMs).coerceAtLeast(0L) *
                        SwarmChannelSynthesizer.SAMPLE_RATE) / 1000L

                    while (isActive) {
                        // Gentle clock-drift correction if peer clock updates by > 25 ms
                        val expectedSample = ((currentSyncedHostTimeMs() - startHostTimeMs).coerceAtLeast(0L) *
                            SwarmChannelSynthesizer.SAMPLE_RATE) / 1000L
                        if (abs(expectedSample - sampleCursor) > SwarmChannelSynthesizer.SAMPLE_RATE / 35) {
                            sampleCursor = expectedSample
                        }

                        val currentChannel = _state.value.localChannel
                        val pcm = SwarmChannelSynthesizer.renderStereoChunk(
                            startSampleIndex = sampleCursor,
                            frameCount = chunkFrames,
                            preset = preset,
                            channel = currentChannel,
                        )
                        val written = track.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING)
                        if (written < 0) break
                        sampleCursor += chunkFrames
                    }
                } finally {
                    runCatching { track?.stop() }
                    runCatching { track?.release() }
                }
            }
        }
    }

    private fun currentSyncedHostTimeMs(): Long =
        SystemClock.elapsedRealtime() + _state.value.clockOffsetMs

    private fun startPeerClockSyncLoop(hostId: String) {
        clockSyncJob?.cancel()
        clockSyncJob = scope.launch {
            var burst = 0
            while (isActive && hostEndpointId == hostId) {
                val seq = ++pingSeq
                val t1 = SystemClock.elapsedRealtime()
                val bytes = SwarmWireCodec.encode(SwarmWirePacket.Ping(seq, t1))
                runCatching {
                    connectionsClient?.sendPayload(hostId, Payload.fromBytes(bytes))
                }
                // Fast initial 5-sample convergence, then steady 900 ms drift maintenance
                delay(if (burst < 5) 180L else 900L)
                burst++
            }
        }
    }

    private fun broadcastBytesToPeers(bytes: ByteArray) {
        val ids = _state.value.peers.map { it.endpointId }
        if (ids.isEmpty()) return
        runCatching {
            connectionsClient?.sendPayload(ids, Payload.fromBytes(bytes))
        }
    }

    private fun broadcastFileToPeers(file: File) {
        val ids = _state.value.peers.map { it.endpointId }
        if (ids.isEmpty() || !file.exists()) return
        runCatching {
            val payload = Payload.fromFile(file)
            connectionsClient?.sendPayload(ids, payload)
        }
    }

    private val endpointDiscoveryCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            if (hostEndpointId != null) return
            val label = info.endpointName
            pendingEndpointNames[endpointId] = label
            _state.update { it.copy(statusMessage = "Found Swarm host (${label.substringBefore("|")}) • Syncing…") }
            connectionsClient?.requestConnection(
                _state.value.localHandle,
                endpointId,
                connectionLifecycleCallback,
            )
        }

        override fun onEndpointLost(endpointId: String) {
            pendingEndpointNames.remove(endpointId)
        }
    }

    private val connectionLifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            pendingEndpointNames[endpointId] = info.endpointName
            connectionsClient?.acceptConnection(endpointId, payloadCallback)
        }

        override fun onConnectionResult(endpointId: String, result: ConnectionResolution) {
            if (result.status.statusCode != ConnectionsStatusCodes.STATUS_OK) {
                pendingEndpointNames.remove(endpointId)
                return
            }

            val peerName = pendingEndpointNames[endpointId]?.substringBefore("|").orEmpty().ifBlank { "Friend" }
            if (_state.value.role == SwarmRole.HOST) {
                val existing = _state.value.peers
                if (existing.size >= 9) {
                    // Max 10 phones in swarm (host + 9 peers)
                    connectionsClient?.disconnectFromEndpoint(endpointId)
                    return
                }
                val assignedChannel = SwarmSpeakerChannel.forSlotIndex(existing.size + 1)
                val newNode = SwarmPeerNode(
                    endpointId = endpointId,
                    handle = peerName,
                    channel = assignedChannel,
                )
                val updatedPeers = existing.filterNot { it.endpointId == endpointId } + newNode
                _state.update {
                    it.copy(
                        peers = updatedPeers,
                        statusMessage = "${updatedPeers.size + 1} phones linked • @$peerName → ${assignedChannel.displayName}",
                    )
                }
                // Notify peer of its assigned spatial speaker channel
                val assignBytes = SwarmWireCodec.encode(
                    SwarmWirePacket.AssignChannel(
                        targetEndpointId = endpointId,
                        channel = assignedChannel,
                        totalNodes = updatedPeers.size + 1,
                    ),
                )
                runCatching { connectionsClient?.sendPayload(endpointId, Payload.fromBytes(assignBytes)) }

                // If host is already playing, immediately sync the late joiner
                if (_state.value.beatFrame.isPlaying) {
                    activeCustomAudioFile?.let { file ->
                        runCatching { connectionsClient?.sendPayload(endpointId, Payload.fromFile(file)) }
                    }
                    val playPacket = SwarmWirePacket.PlayCommand(
                        trackId = _state.value.selectedPreset.id,
                        customFileName = _state.value.customTrackName.orEmpty(),
                        bpm = activeBpm,
                        startHostTimeMs = activeStartHostMs,
                        lightMode = _state.value.lightMode,
                        ledEnabled = _state.value.ledFlashEnabled,
                    )
                    runCatching { connectionsClient?.sendPayload(endpointId, Payload.fromBytes(SwarmWireCodec.encode(playPacket))) }
                }
            } else if (_state.value.role == SwarmRole.PEER) {
                hostEndpointId = endpointId
                runCatching { connectionsClient?.stopDiscovery() }
                val hostNode = SwarmPeerNode(
                    endpointId = endpointId,
                    handle = peerName,
                    channel = SwarmSpeakerChannel.CENTER_SUB,
                )
                _state.update {
                    it.copy(
                        isScanningOrHosting = false,
                        peers = listOf(hostNode),
                        statusMessage = "Connected to @$peerName • Locking millisecond clock…",
                    )
                }
                startPeerClockSyncLoop(endpointId)
            }
        }

        override fun onDisconnected(endpointId: String) {
            pendingEndpointNames.remove(endpointId)
            if (hostEndpointId == endpointId) {
                hostEndpointId = null
                clockSyncJob?.cancel()
                stopLocalPlaybackOnly()
                _state.update {
                    it.copy(
                        peers = emptyList(),
                        statusMessage = "Host ended the Swarm session.",
                    )
                }
            } else {
                _state.update {
                    it.copy(peers = it.peers.filterNot { p -> p.endpointId == endpointId })
                }
            }
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            when (payload.type) {
                Payload.Type.BYTES -> {
                    val bytes = payload.asBytes() ?: return
                    handleWirePacket(endpointId, SwarmWireCodec.decode(bytes) ?: return)
                }
                Payload.Type.FILE -> {
                    incomingFilePayloads[payload.id] = payload
                }
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {
            if (update.status == PayloadTransferUpdate.Status.SUCCESS) {
                val filePayload = incomingFilePayloads.remove(update.payloadId) ?: return
                scope.launch(Dispatchers.IO) {
                    runCatching {
                        val pfd = filePayload.asFile()?.asParcelFileDescriptor() ?: return@runCatching
                        val dir = File(appContext.cacheDir, "swarm_tracks").apply { mkdirs() }
                        val out = File(dir, "synced_${update.payloadId}.mp3")
                        android.os.ParcelFileDescriptor.AutoCloseInputStream(pfd).use { input ->
                            FileOutputStream(out).use { output -> input.copyTo(output) }
                        }
                        activeCustomAudioFile = out
                        _state.update { it.copy(customTrackName = out.name) }
                    }
                }
            }
        }
    }

    private fun handleWirePacket(fromEndpointId: String, packet: SwarmWirePacket) {
        when (packet) {
            is SwarmWirePacket.Ping -> {
                val t2 = SystemClock.elapsedRealtime()
                val t3 = SystemClock.elapsedRealtime()
                val pong = SwarmWireCodec.encode(
                    SwarmWirePacket.Pong(packet.seq, packet.t1PeerTx, t2, t3),
                )
                runCatching { connectionsClient?.sendPayload(fromEndpointId, Payload.fromBytes(pong)) }
            }
            is SwarmWirePacket.Pong -> {
                val t4 = SystemClock.elapsedRealtime()
                val sample = SwarmClockSyncMath.computeSample(
                    t1PeerTx = packet.t1PeerTx,
                    t2HostRx = packet.t2HostRx,
                    t3HostTx = packet.t3HostTx,
                    t4PeerRx = t4,
                )
                synchronized(clockSamples) {
                    if (clockSamples.size >= 12) clockSamples.removeFirst()
                    clockSamples.addLast(sample)
                    val stableOffset = SwarmClockSyncMath.estimateStableOffsetMs(clockSamples.toList())
                    val avgRtt = clockSamples.map { it.rttMs }.average().toLong()
                    _state.update {
                        it.copy(
                            clockOffsetMs = stableOffset,
                            averageRttMs = avgRtt,
                            statusMessage = "Clock locked (${avgRtt}ms RTT) • ${it.localChannel.displayName}",
                        )
                    }
                }
            }
            is SwarmWirePacket.AssignChannel -> {
                _state.update {
                    it.copy(
                        localChannel = packet.channel,
                        statusMessage = "Assigned ${packet.channel.displayName} (${packet.totalNodes} phones in Swarm)",
                    )
                }
            }
            is SwarmWirePacket.PlayCommand -> {
                val preset = SwarmTrackPreset.fromId(packet.trackId)
                _state.update {
                    it.copy(
                        selectedPreset = preset,
                        lightMode = packet.lightMode,
                        ledFlashEnabled = packet.ledEnabled && it.hasFlashHardware,
                    )
                }
                launchLocalSyncedPlayback(
                    preset = preset,
                    customFile = activeCustomAudioFile.takeIf { packet.customFileName.isNotBlank() },
                    bpm = packet.bpm,
                    startHostTimeMs = packet.startHostTimeMs,
                    lightMode = packet.lightMode,
                )
            }
            SwarmWirePacket.StopCommand -> {
                stopLocalPlaybackOnly()
            }
        }
    }

    private fun findRearFlashCameraId(): String? {
        val cm = cameraManager ?: return null
        return runCatching {
            cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val isBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                hasFlash && isBack
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    }

    private fun setTorchSafely(enabled: Boolean) {
        val camId = rearFlashCameraId ?: return
        runCatching {
            cameraManager?.setTorchMode(camId, enabled)
            torchCurrentlyOn = enabled
        }.onFailure {
            torchCurrentlyOn = false
        }
    }
}
