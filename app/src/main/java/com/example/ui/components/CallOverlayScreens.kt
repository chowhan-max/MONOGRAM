package com.example.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.foundation.clickable
import androidx.compose.material3.Button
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.R
import com.example.call.ScreenShareHub
import com.example.call.ScreenShareService
import com.example.data.CallCaptionBroadcastEvent
import com.example.data.LiveSpeechSession
import com.example.domain.CallScope
import com.example.domain.CallSessionInfo
import com.example.domain.CallSignalEvent
import com.example.domain.CallType
import com.example.domain.HapticPulseCodec
import com.example.domain.HapticPulseMessage
import com.example.domain.LiveCallCaptionLine
import com.example.domain.VoiceLanguage
import com.example.domain.VoiceNoteSummarizer
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.PureWhite
import com.example.ui.viewmodel.CallUiState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.Locale
import kotlin.math.roundToInt

private val CallEmerald = Color(0xFF10B981)
private val CallCrimson = Color(0xFFFF2E54)

@Composable
fun IncomingCallOverlay(
    call: CallSessionInfo,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val requiredPerms = remember(call.callType) {
        if (call.callType == CallType.VIDEO) {
            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        } else {
            arrayOf(Manifest.permission.RECORD_AUDIO)
        }
    }

    var permissionDeniedNote by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        val audioOk = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val camOk = call.callType != CallType.VIDEO ||
            results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (audioOk && camOk) {
            permissionDeniedNote = false
            onAccept()
        } else {
            permissionDeniedNote = true
        }
    }

    // System ringtone and vibration playback while ringing screen is visible
    DisposableEffect(call.callId) {
        var ringtone: Ringtone? = null
        val vibrator: Vibrator? = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.applicationContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.applicationContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
        }.getOrNull()

        runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ringtone = RingtoneManager.getRingtone(context.applicationContext, uri)
            ringtone?.play()
        }
        runCatching {
            if (vibrator?.hasVibrator() == true) {
                val pattern = longArrayOf(0L, 650L, 850L)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createWaveform(pattern, 0))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(pattern, 0)
                }
            }
        }
        onDispose {
            runCatching { ringtone?.stop() }
            runCatching { vibrator?.cancel() }
        }
    }

    BackHandler(onBack = onDecline)

    val infiniteTransition = rememberInfiniteTransition(label = "ring_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse_scale",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A0A0A), ObsidianCanvas, Color(0xFF101010)),
                ),
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("incoming_call_overlay"),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 28.dp, vertical = 48.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                ProfileGlassCard(
                    cornerRadius = 999.dp,
                    thickMul = 0.9f,
                    modifier = Modifier.width(188.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 7.dp),
                    ) {
                        Icon(
                            imageVector = if (call.callType == CallType.VIDEO) Icons.Filled.Videocam else Icons.Filled.Call,
                            contentDescription = null,
                            tint = CallEmerald,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (call.callType == CallType.VIDEO) {
                                stringResource(R.string.call_incoming_video)
                            } else {
                                stringResource(R.string.call_incoming_voice)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = PureWhite,
                        )
                    }
                }

                Spacer(Modifier.height(44.dp))

                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(144.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(CallEmerald.copy(alpha = 0.16f)),
                    )
                    if (call.scope == CallScope.GROUP) {
                        Surface(
                            color = Color(0xFF1A1A1A),
                            shape = CircleShape,
                            border = BorderStroke(2.dp, PureWhite.copy(alpha = 0.3f)),
                            modifier = Modifier.size(110.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Group,
                                    contentDescription = null,
                                    tint = PureWhite,
                                    modifier = Modifier.size(48.dp),
                                )
                            }
                        }
                    } else {
                        MonogramAvatar(
                            username = call.callerUsername,
                            avatarUrl = call.callerAvatarUrl,
                            size = 110.dp,
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))

                Text(
                    text = call.displayTitle,
                    style = MaterialTheme.typography.headlineMedium,
                    color = PureWhite,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = if (call.scope == CallScope.GROUP) {
                        stringResource(R.string.call_incoming_group_from, call.callerUsername)
                    } else {
                        stringResource(R.string.call_ringing_subtitle)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = PureWhite.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center,
                )

                if (permissionDeniedNote) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.call_permissions_needed),
                        style = MaterialTheme.typography.bodySmall,
                        color = CallCrimson,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(56.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 24.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onDecline,
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(CallCrimson)
                            .testTag("incoming_call_decline_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CallEnd,
                            contentDescription = stringResource(R.string.call_decline_cd),
                            tint = PureWhite,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.call_decline_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = PureWhite.copy(alpha = 0.85f),
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = {
                            val allGranted = requiredPerms.all {
                                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
                            }
                            if (allGranted) {
                                onAccept()
                            } else {
                                permissionLauncher.launch(requiredPerms)
                            }
                        },
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(CallEmerald)
                            .testTag("incoming_call_accept_button"),
                    ) {
                        Icon(
                            imageVector = if (call.callType == CallType.VIDEO) Icons.Filled.Videocam else Icons.Filled.Call,
                            contentDescription = stringResource(R.string.call_accept_cd),
                            tint = ObsidianCanvas,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.call_accept_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = PureWhite.copy(alpha = 0.85f),
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ActiveCallOverlay(
    state: CallUiState,
    currentUserId: String,
    incomingSignals: SharedFlow<CallSignalEvent>,
    onSendSignal: (targetId: String?, signalType: String, payload: String) -> Unit,
    onWebViewConnectionState: (String) -> Unit,
    onRemoteVideoCountChanged: (Int) -> Unit = {},
    onCallError: (String) -> Unit = {},
    onToggleMute: () -> Unit,
    onToggleCamera: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onEndCall: () -> Unit,
    onEnterCoWatch: () -> Unit = {},
    currentUsername: String = "You",
    remoteCaptions: SharedFlow<CallCaptionBroadcastEvent>? = null,
    onSendRealtimeCaption: (langCode: String, text: String, isFinal: Boolean, seq: Long) -> Unit = { _, _, _, _ -> },
    modifier: Modifier = Modifier,
) {
    val activeCall = state.activeCall ?: return
    val context = LocalContext.current
    val extendedColors = LocalMonogramColors.current
    val speechEngine = LocalVoiceSpeechEngine.current
    val captionCoroutineScope = rememberCoroutineScope()
    val isVideo = activeCall.callType == CallType.VIDEO
    val isScreenSharing by ScreenShareHub.isSharing.collectAsStateWithLifecycle()

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            ScreenShareService.start(context.applicationContext, result.resultCode, result.data!!)
        }
    }

    fun requestStartScreenShare() {
        val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
        if (manager == null) {
            onCallError("Screen sharing is not supported on this device.")
            return
        }
        screenCaptureLauncher.launch(manager.createScreenCaptureIntent())
    }

    val requiredPerms = remember(isVideo) {
        if (isVideo) {
            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        } else {
            arrayOf(Manifest.permission.RECORD_AUDIO)
        }
    }

    var permissionsGranted by remember(activeCall.callId) {
        mutableStateOf(
            requiredPerms.all {
                ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            },
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { results ->
        permissionsGranted = requiredPerms.all { perm ->
            results[perm] == true ||
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    LaunchedEffect(activeCall.callId) {
        if (!permissionsGranted) {
            permissionLauncher.launch(requiredPerms)
        }
    }

    // Configure Android AudioManager for voice/video call communication mode
    val audioManager = remember {
        context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    DisposableEffect(activeCall.callId) {
        val prevMode = audioManager?.mode ?: AudioManager.MODE_NORMAL
        runCatching {
            audioManager?.mode = AudioManager.MODE_IN_COMMUNICATION
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = state.isSpeakerOn
        }
        onDispose {
            runCatching {
                @Suppress("DEPRECATION")
                audioManager?.isSpeakerphoneOn = false
                audioManager?.mode = prevMode
            }
        }
    }

    LaunchedEffect(state.isSpeakerOn) {
        runCatching {
            @Suppress("DEPRECATION")
            audioManager?.isSpeakerphoneOn = state.isSpeakerOn
        }
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pageReady by remember { mutableStateOf(false) }
    val connectedPeers = remember(activeCall.callId) { mutableSetOf<String>() }

    // Real-Time Multilingual Call Captions state (local STT + peer DataChannel/Realtime translation)
    var captionsEnabled by remember(activeCall.callId) { mutableStateOf(false) }
    var energyOrbEnabled by remember(activeCall.callId) { mutableStateOf(false) }
    var incomingPulseBanner by remember(activeCall.callId) { mutableStateOf<String?>(null) }
    var incomingPulseBannerEpoch by remember(activeCall.callId) { mutableLongStateOf(0L) }
    val hapticPulseManager = LocalHapticPulseManager.current
    var spokenLanguage by remember(activeCall.callId) { mutableStateOf(VoiceLanguage.ENGLISH) }
    var targetSubtitleLanguage by remember(activeCall.callId) { mutableStateOf<VoiceLanguage?>(null) }
    var captionLines by remember(activeCall.callId) { mutableStateOf<List<LiveCallCaptionLine>>(emptyList()) }
    var captionsError by remember(activeCall.callId) { mutableStateOf<String?>(null) }
    var localCaptionSeq by remember(activeCall.callId) { mutableLongStateOf(1L) }
    val seenRemoteCaptionKeys = remember(activeCall.callId) { mutableSetOf<String>() }
    val remoteDataChannelCaptions = remember(activeCall.callId) {
        MutableSharedFlow<CallCaptionBroadcastEvent>(extraBufferCapacity = 32)
    }

    LaunchedEffect(incomingPulseBannerEpoch) {
        if (incomingPulseBannerEpoch > 0L) {
            delay(4_500L)
            incomingPulseBanner = null
        }
    }

    fun sendCallHapticPulse(pulse: HapticPulseMessage) {
        val encoded = HapticPulseCodec.encode(pulse)
        val seq = localCaptionSeq
        localCaptionSeq = seq + 1L
        val qUid = JSONObject.quote(currentUserId)
        val qSpeaker = JSONObject.quote(currentUsername.ifBlank { "you" })
        val qLang = JSONObject.quote("pulse")
        val qText = JSONObject.quote(encoded)
        webViewRef?.evaluateJavascript(
            "window.MonogramRtc && window.MonogramRtc.sendCaption($qUid, $qSpeaker, $qLang, $qText, true, $seq);",
            null,
        )
        onSendRealtimeCaption("pulse", encoded, true, seq)
    }

    fun upsertCaptionLine(line: LiveCallCaptionLine) {
        val idx = captionLines.indexOfFirst { it.id == line.id }
        val next = if (idx >= 0) {
            captionLines.toMutableList().apply { set(idx, line) }
        } else {
            (captionLines + line).takeLast(12)
        }
        captionLines = next
    }

    suspend fun ingestRemoteCaption(evt: CallCaptionBroadcastEvent) {
        val text = evt.text.trim()
        if (text.isBlank()) return
        val dedupeKey = "${evt.senderId}:${evt.seq}:${if (evt.isFinal) 1 else 0}:$text"
        if (!seenRemoteCaptionKeys.add(dedupeKey)) return
        if (seenRemoteCaptionKeys.size > 160) seenRemoteCaptionKeys.clear()

        // Intercept incoming Haptic Pulse shockwaves before caption rendering!
        val remotePulse = HapticPulseCodec.decode(text)
        if (remotePulse != null) {
            val senderHandle = evt.senderUsername.ifBlank { "friend" }
            hapticPulseManager?.playPulse(
                preset = remotePulse.preset,
                intensity = remotePulse.intensity,
                senderLabel = "@$senderHandle",
            )
            val pct = (remotePulse.intensity * 100f).roundToInt()
            incomingPulseBanner = "@$senderHandle sent ${remotePulse.preset.displayName} • $pct%"
            incomingPulseBannerEpoch += 1L
            return
        }

        val sourceLang = evt.langCode.takeIf { it.isNotBlank() && it != "und" }
            ?: speechEngine?.detectLanguageCode(text)
            ?: VoiceNoteSummarizer.detectScriptLanguageCode(text)

        val target = targetSubtitleLanguage
        val translated = if (target != null && target.code != sourceLang && speechEngine != null) {
            speechEngine.translateText(text, sourceLang, target).getOrNull()
        } else {
            null
        }

        upsertCaptionLine(
            LiveCallCaptionLine(
                id = "remote_${evt.senderId}_${evt.seq}",
                speakerUsername = evt.senderUsername.ifBlank { "friend" },
                isMine = false,
                sourceLangCode = sourceLang,
                originalText = text,
                translatedText = translated,
                targetLangCode = target?.code ?: sourceLang,
                isFinal = evt.isFinal,
                timestampMs = evt.sentAtMs,
            ),
        )
    }

    val liveSpeechSession = remember(activeCall.callId, speechEngine) {
        speechEngine?.createLiveSpeechStream(
            onPartialOrFinal = { rawText, isFinal ->
                val clean = rawText.trim()
                if (clean.isBlank()) return@createLiveSpeechStream
                captionsError = null
                val seq = localCaptionSeq
                if (isFinal) {
                    localCaptionSeq = seq + 1L
                }
                val srcLang = spokenLanguage.code
                val lineId = "local_$seq"
                val target = targetSubtitleLanguage
                upsertCaptionLine(
                    LiveCallCaptionLine(
                        id = lineId,
                        speakerUsername = currentUsername.ifBlank { "you" },
                        isMine = true,
                        sourceLangCode = srcLang,
                        originalText = clean,
                        translatedText = null,
                        targetLangCode = target?.code ?: srcLang,
                        isFinal = isFinal,
                    ),
                )

                // Transmit over P2P WebRTC DataChannel & Supabase Realtime Broadcast
                val qUid = JSONObject.quote(currentUserId)
                val qSpeaker = JSONObject.quote(currentUsername.ifBlank { "you" })
                val qLang = JSONObject.quote(srcLang)
                val qText = JSONObject.quote(clean)
                webViewRef?.evaluateJavascript(
                    "window.MonogramRtc && window.MonogramRtc.sendCaption($qUid, $qSpeaker, $qLang, $qText, $isFinal, $seq);",
                    null,
                )
                onSendRealtimeCaption(srcLang, clean, isFinal, seq)

                // Translate locally into target subtitle language if selected
                if (target != null && target.code != srcLang && speechEngine != null) {
                    captionCoroutineScope.launch {
                        val tx = speechEngine.translateText(clean, srcLang, target).getOrNull()
                        if (!tx.isNullOrBlank()) {
                            upsertCaptionLine(
                                LiveCallCaptionLine(
                                    id = lineId,
                                    speakerUsername = currentUsername.ifBlank { "you" },
                                    isMine = true,
                                    sourceLangCode = srcLang,
                                    originalText = clean,
                                    translatedText = tx,
                                    targetLangCode = target.code,
                                    isFinal = isFinal,
                                ),
                            )
                        }
                    }
                }
            },
            onError = { err ->
                captionsError = err
            },
        )
    }

    LaunchedEffect(activeCall.callId, captionsEnabled, permissionsGranted, state.isMuted, spokenLanguage) {
        val session = liveSpeechSession ?: return@LaunchedEffect
        if (captionsEnabled && permissionsGranted && !state.isMuted) {
            captionsError = null
            session.start(spokenLanguage.bcp47)
            session.updateLanguage(spokenLanguage.bcp47)
        } else {
            session.stop()
        }
    }

    DisposableEffect(liveSpeechSession) {
        onDispose {
            liveSpeechSession?.stop()
        }
    }

    LaunchedEffect(activeCall.callId) {
        remoteDataChannelCaptions.collect { evt ->
            ingestRemoteCaption(evt)
        }
    }

    LaunchedEffect(activeCall.callId, remoteCaptions) {
        remoteCaptions?.collect { evt ->
            ingestRemoteCaption(evt)
        }
    }

    LaunchedEffect(targetSubtitleLanguage) {
        val target = targetSubtitleLanguage
        val currentLines = captionLines
        if (currentLines.isEmpty()) return@LaunchedEffect
        if (target == null) {
            captionLines = currentLines.map {
                it.copy(translatedText = null, targetLangCode = it.sourceLangCode)
            }
            return@LaunchedEffect
        }
        val engine = speechEngine ?: return@LaunchedEffect
        val translatedList = currentLines.map { line ->
            if (line.sourceLangCode == target.code) {
                line.copy(translatedText = null, targetLangCode = target.code)
            } else {
                val tx = engine.translateText(line.originalText, line.sourceLangCode, target).getOrNull()
                line.copy(translatedText = tx, targetLangCode = target.code)
            }
        }
        captionLines = translatedList
    }

    // Boot WebRTC engine when WebView page loads and permissions are ready
    LaunchedEffect(pageReady, permissionsGranted, activeCall.callId) {
        if (pageReady && permissionsGranted) {
            val uidQuoted = JSONObject.quote(currentUserId)
            webViewRef?.evaluateJavascript(
                "window.MonogramRtc && window.MonogramRtc.init($uidQuoted, $isVideo);",
                null,
            )
        }
    }

    // Connect to joined participants & disconnect peers who left
    LaunchedEffect(pageReady, permissionsGranted, state.participants) {
        if (!pageReady || !permissionsGranted) return@LaunchedEffect
        val joinedOthers = state.participants.filter { it.userId != currentUserId && it.state == "joined" }
        val joinedIds = joinedOthers.map { it.userId }.toSet()

        val leftIds = connectedPeers.filterNot { it in joinedIds }
        for (leftId in leftIds) {
            connectedPeers.remove(leftId)
            val qId = JSONObject.quote(leftId)
            webViewRef?.evaluateJavascript("window.MonogramRtc && window.MonogramRtc.peerLeft($qId);", null)
        }

        for (peer in joinedOthers) {
            if (peer.userId !in connectedPeers) {
                connectedPeers.add(peer.userId)
                // Deterministic glare-free offerer tie-breaker
                val shouldOffer = currentUserId < peer.userId
                val qId = JSONObject.quote(peer.userId)
                val qName = JSONObject.quote(peer.username)
                webViewRef?.evaluateJavascript(
                    "window.MonogramRtc && window.MonogramRtc.connectToPeer($qId, $qName, $shouldOffer);",
                    null,
                )
            }
        }
    }

    // Forward incoming WebRTC SDP / ICE signals from Supabase to WebView
    LaunchedEffect(activeCall.callId, pageReady) {
        if (!pageReady) return@LaunchedEffect
        incomingSignals.collect { sig ->
            if (sig.senderId != currentUserId) {
                val qSender = JSONObject.quote(sig.senderId)
                val qName = JSONObject.quote(sig.senderUsername)
                val qType = JSONObject.quote(sig.signalType)
                val qPayload = JSONObject.quote(sig.payload)
                webViewRef?.evaluateJavascript(
                    "window.MonogramRtc && window.MonogramRtc.handleSignal($qSender, $qName, $qType, $qPayload);",
                    null,
                )
            }
        }
    }

    // Sync mute & camera toggles into WebView tracks
    LaunchedEffect(pageReady, state.isMuted) {
        if (pageReady) {
            webViewRef?.evaluateJavascript(
                "window.MonogramRtc && window.MonogramRtc.setMuted(${state.isMuted});",
                null,
            )
        }
    }

    LaunchedEffect(pageReady, state.isCameraEnabled) {
        if (pageReady && isVideo) {
            webViewRef?.evaluateJavascript(
                "window.MonogramRtc && window.MonogramRtc.setVideoEnabled(${state.isCameraEnabled});",
                null,
            )
        }
    }

    // Sync ScreenShareService active state into WebRTC engine
    LaunchedEffect(pageReady, isScreenSharing) {
        if (!pageReady) return@LaunchedEffect
        if (isScreenSharing) {
            webViewRef?.evaluateJavascript(
                "window.MonogramRtc && window.MonogramRtc.startScreenShare();",
                null,
            )
        } else {
            webViewRef?.evaluateJavascript(
                "window.MonogramRtc && window.MonogramRtc.stopScreenShare();",
                null,
            )
        }
    }

    // Pipe live screen frames from MediaProjection into WebRTC canvas stream
    LaunchedEffect(activeCall.callId, pageReady, isScreenSharing) {
        if (!pageReady || !isScreenSharing) return@LaunchedEffect
        ScreenShareHub.frames.collect { packet ->
            val qBase64 = JSONObject.quote(packet.base64Jpeg)
            webViewRef?.evaluateJavascript(
                "window.MonogramRtc && window.MonogramRtc.pushScreenFrame($qBase64, ${packet.width}, ${packet.height});",
                null,
            )
        }
    }

    LaunchedEffect(activeCall.callId) {
        ScreenShareHub.errors.collect { err ->
            onCallError(err)
        }
    }

    DisposableEffect(activeCall.callId) {
        onDispose {
            ScreenShareService.stop(context.applicationContext)
            webViewRef?.evaluateJavascript("window.MonogramRtc && window.MonogramRtc.hangUp();", null)
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    BackHandler { /* Keep call active on back press; use End Call button */ }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianCanvas)
            .testTag("active_call_overlay"),
    ) {
        // Real WebRTC WebView Engine (handles both video rendering and audio tracks)
        if (permissionsGranted) {
            val htmlContent = remember {
                context.assets.open("webrtc_call.html").bufferedReader().use { it.readText() }
            }
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.cacheMode = WebSettings.LOAD_NO_CACHE

                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun postSignal(targetId: String, signalType: String, payloadJson: String) {
                                    onSendSignal(targetId.takeIf { it.isNotBlank() }, signalType, payloadJson)
                                }

                                @JavascriptInterface
                                fun onConnectionStateChanged(statusText: String) {
                                    onWebViewConnectionState(statusText)
                                }

                                @JavascriptInterface
                                fun onRemoteVideoCountChanged(count: Int) {
                                    onRemoteVideoCountChanged(count)
                                }

                                @JavascriptInterface
                                fun onRemoteCaption(
                                    senderId: String,
                                    speaker: String,
                                    langCode: String,
                                    text: String,
                                    isFinal: Boolean,
                                    seq: Long,
                                ) {
                                    if (text.isNotBlank() && senderId != currentUserId) {
                                        remoteDataChannelCaptions.tryEmit(
                                            CallCaptionBroadcastEvent(
                                                callId = activeCall.callId,
                                                senderId = senderId,
                                                senderUsername = speaker.ifBlank { "friend" },
                                                langCode = langCode.ifBlank { "en" },
                                                text = text,
                                                isFinal = isFinal,
                                                seq = seq,
                                            ),
                                        )
                                    }
                                }
                            },
                            "MonogramCallBridge",
                        )

                        webChromeClient = object : WebChromeClient() {
                            override fun onPermissionRequest(request: PermissionRequest) {
                                request.grant(request.resources)
                            }
                        }
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                pageReady = true
                            }
                        }

                        loadDataWithBaseURL(
                            "https://monogram.call/",
                            htmlContent,
                            "text/html",
                            "UTF-8",
                            null,
                        )
                        webViewRef = this
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Audio-only center avatar canvas OR permission prompt
        val joinedCount = state.participants.count { it.state == "joined" }.coerceAtLeast(1)
        if (!permissionsGranted) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(32.dp),
            ) {
                Text(
                    text = stringResource(R.string.call_permissions_needed),
                    style = MaterialTheme.typography.titleMedium,
                    color = PureWhite,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { permissionLauncher.launch(requiredPerms) },
                    modifier = Modifier.testTag("call_grant_permissions_button"),
                ) {
                    Text(stringResource(R.string.call_grant_permissions_cta))
                }
            }
        } else if (!state.hasRemoteVideo && (!isVideo || joinedCount <= 1)) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 32.dp),
            ) {
                if (activeCall.scope == CallScope.GROUP) {
                    Surface(
                        color = Color(0xFF161616),
                        shape = CircleShape,
                        border = BorderStroke(1.5.dp, PureWhite.copy(alpha = 0.24f)),
                        modifier = Modifier.size(104.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Group,
                                contentDescription = null,
                                tint = PureWhite,
                                modifier = Modifier.size(44.dp),
                            )
                        }
                    }
                } else {
                    MonogramAvatar(
                        username = activeCall.title.removePrefix("@"),
                        avatarUrl = activeCall.avatarUrl,
                        size = 104.dp,
                    )
                }
                Spacer(Modifier.height(18.dp))
                Text(
                    text = activeCall.title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = PureWhite,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (state.elapsedSeconds > 0L) {
                        formatCallElapsed(state.elapsedSeconds)
                    } else {
                        state.connectionStatus
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = PureWhite.copy(alpha = 0.75f),
                )
            }
        }

        // Top Floating Header Bar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(ObsidianCanvas.copy(alpha = 0.85f), Color.Transparent),
                    ),
                )
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = activeCall.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = PureWhite,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = buildString {
                        append(if (state.elapsedSeconds > 0L) formatCallElapsed(state.elapsedSeconds) else state.connectionStatus)
                        if (activeCall.scope == CallScope.GROUP) {
                            append(" • ")
                            append("$joinedCount in call")
                        }
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = PureWhite.copy(alpha = 0.78f),
                )
            }

            ProfileGlassCard(
                cornerRadius = 999.dp,
                thickMul = 0.85f,
                modifier = Modifier.width(82.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    Icon(
                        imageVector = if (isVideo) Icons.Filled.Videocam else Icons.Filled.Call,
                        contentDescription = null,
                        tint = CallEmerald,
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (isVideo) "Video" else "Voice",
                        style = MaterialTheme.typography.labelSmall,
                        color = PureWhite,
                    )
                }
            }
        }

        if (!state.errorMessage.isNullOrBlank()) {
            Surface(
                color = CallCrimson.copy(alpha = 0.9f),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 112.dp, start = 20.dp, end = 20.dp),
            ) {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = PureWhite,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }

        if (isScreenSharing) {
            Surface(
                color = CallEmerald,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 74.dp)
                    .testTag("call_sharing_screen_banner"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ScreenShare,
                        contentDescription = null,
                        tint = ObsidianCanvas,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.call_sharing_screen_banner),
                        style = MaterialTheme.typography.labelMedium,
                        color = ObsidianCanvas,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.width(10.dp))
                    Surface(
                        color = ObsidianCanvas.copy(alpha = 0.20f),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { ScreenShareService.stop(context.applicationContext) }
                            .testTag("call_stop_screen_share_banner_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.call_stop_screen_share),
                            style = MaterialTheme.typography.labelSmall,
                            color = ObsidianCanvas,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        // Floating 3D Emotion-Reactive Haptic Pulse Energy Orb (above dock)
        if (energyOrbEnabled && hapticPulseManager != null) {
            CallFloatingEnergyOrbOverlay(
                manager = hapticPulseManager,
                incomingPulseBanner = incomingPulseBanner,
                onSendCallPulse = ::sendCallHapticPulse,
                onClose = { energyOrbEnabled = false },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 108.dp),
            )
        } else if (!incomingPulseBanner.isNullOrBlank()) {
            Surface(
                color = Color(0xFFD946EF).copy(alpha = 0.28f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, Color(0xFFF0ABFC).copy(alpha = 0.55f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 108.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { energyOrbEnabled = true }
                    .testTag("call_incoming_pulse_pill"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Vibration,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = incomingPulseBanner.orEmpty(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
        }

        // Floating Real-Time Multilingual Call Captions HUD (above dock)
        CallCaptionsHud(
            visible = captionsEnabled && !energyOrbEnabled,
            lines = captionLines,
            spokenLanguage = spokenLanguage,
            targetSubtitleLanguage = targetSubtitleLanguage,
            isMuted = state.isMuted,
            errorText = captionsError ?: if (speechEngine == null) {
                stringResource(R.string.call_captions_unavailable)
            } else null,
            onSelectSpokenLanguage = { nextLang ->
                spokenLanguage = nextLang
            },
            onSelectTargetSubtitleLanguage = { nextTarget ->
                targetSubtitleLanguage = nextTarget
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 104.dp),
        )

        // Bottom Floating 3D Liquid Glass Control Dock
        ProfileGlassCard(
            cornerRadius = 32.dp,
            thickMul = 1.1f,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 20.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 10.dp),
            ) {
                CallControlCircleButton(
                    icon = if (state.isMuted) Icons.Filled.MicOff else Icons.Filled.Mic,
                    contentDescription = stringResource(R.string.call_toggle_mute_cd),
                    active = state.isMuted,
                    onClick = onToggleMute,
                    tag = "call_mute_button",
                )

                // Live Multilingual Call Captions (CC) toggle button
                CallControlCircleButton(
                    icon = Icons.Filled.ClosedCaption,
                    contentDescription = stringResource(R.string.call_captions_cd),
                    active = captionsEnabled,
                    activeBackground = Color(0xFF7DD3FC),
                    onClick = { captionsEnabled = !captionsEnabled },
                    tag = "call_captions_button",
                )

                // Emotion-Reactive 3D Energy Orb & Live Haptic Pulse toggle
                CallControlCircleButton(
                    icon = Icons.Filled.Vibration,
                    contentDescription = stringResource(R.string.haptic_orb_call_toggle_cd),
                    active = energyOrbEnabled,
                    activeBackground = Color(0xFFD946EF),
                    onClick = { energyOrbEnabled = !energyOrbEnabled },
                    tag = "call_energy_orb_button",
                )

                if (isVideo) {
                    CallControlCircleButton(
                        icon = if (state.isCameraEnabled) Icons.Filled.Videocam else Icons.Filled.VideocamOff,
                        contentDescription = stringResource(R.string.call_toggle_camera_cd),
                        active = !state.isCameraEnabled,
                        onClick = onToggleCamera,
                        tag = "call_camera_button",
                    )
                    CallControlCircleButton(
                        icon = Icons.Filled.Cameraswitch,
                        contentDescription = stringResource(R.string.call_flip_camera_cd),
                        active = false,
                        onClick = {
                            webViewRef?.evaluateJavascript(
                                "window.MonogramRtc && window.MonogramRtc.switchCamera();",
                                null,
                            )
                        },
                        tag = "call_flip_camera_button",
                    )
                }

                // Screen Share button — available in ALL call types (Voice & Video, 1-on-1 & Group)
                CallControlCircleButton(
                    icon = if (isScreenSharing) Icons.Filled.StopScreenShare else Icons.Filled.ScreenShare,
                    contentDescription = stringResource(
                        if (isScreenSharing) R.string.call_stop_screen_share_cd else R.string.call_screen_share_cd,
                    ),
                    active = isScreenSharing,
                    activeBackground = CallEmerald,
                    onClick = {
                        if (isScreenSharing) {
                            ScreenShareService.stop(context.applicationContext)
                        } else {
                            requestStartScreenShare()
                        }
                    },
                    tag = "call_screen_share_button",
                )

                CallControlCircleButton(
                    icon = Icons.Filled.LiveTv,
                    contentDescription = stringResource(R.string.cowatch_start_cta),
                    active = state.isCoWatching,
                    activeBackground = Color(0xFF38BDF8),
                    onClick = onEnterCoWatch,
                    tag = "call_cowatch_button",
                )

                CallControlCircleButton(
                    icon = Icons.Filled.VolumeUp,
                    contentDescription = stringResource(R.string.call_toggle_speaker_cd),
                    active = state.isSpeakerOn,
                    onClick = onToggleSpeaker,
                    tag = "call_speaker_button",
                )

                IconButton(
                    onClick = {
                        liveSpeechSession?.stop()
                        ScreenShareService.stop(context.applicationContext)
                        webViewRef?.evaluateJavascript("window.MonogramRtc && window.MonogramRtc.hangUp();", null)
                        onEndCall()
                    },
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(CallCrimson)
                        .testTag("call_end_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CallEnd,
                        contentDescription = stringResource(R.string.call_end_cd),
                        tint = PureWhite,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun CallControlCircleButton(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    tag: String,
    activeBackground: Color = PureWhite,
) {
    if (active) {
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(activeBackground)
                .testTag(tag),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = ObsidianCanvas,
                modifier = Modifier.size(22.dp),
            )
        }
    } else {
        ProfileGlassIconPill(
            onClick = onClick,
            size = 46.dp,
            modifier = Modifier.testTag(tag),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = PureWhite,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

private fun formatCallElapsed(seconds: Long): String {
    val mins = seconds / 60L
    val secs = seconds % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
