package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.SteganographyManager
import com.example.data.StegoExtractedEnvelope
import com.example.domain.StegoDecodeResult
import com.example.domain.TimeFormatters
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.PureWhite
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.sin

val LocalSteganographyManager = staticCompositionLocalOf<SteganographyManager?> { null }

/**
 * Detects a steady two-finger press-and-hold (~240ms without large pinch movement)
 * to open the Liquid-Glass Stego X-Ray scanner without breaking single-tap, double-tap,
 * or pinch-to-zoom gestures.
 */
fun Modifier.detectTwoFingerHold(
    key: Any?,
    holdThresholdMs: Long = 240L,
    onTrigger: () -> Unit,
): Modifier = this.pointerInput(key) {
    val maxMovePx = 22.dp.toPx()
    awaitEachGesture {
        var twoFingerStartMs = -1L
        var initialA: Offset? = null
        var initialB: Offset? = null
        var fired = false

        while (!fired) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val pressed = event.changes.filter { it.pressed }
            if (pressed.size >= 2) {
                val p0 = pressed[0]
                val p1 = pressed[1]
                val now = System.currentTimeMillis()
                if (twoFingerStartMs < 0L) {
                    twoFingerStartMs = now
                    initialA = p0.position
                    initialB = p1.position
                } else {
                    val d0 = initialA?.let { hypot(p0.position.x - it.x, p0.position.y - it.y) } ?: 0f
                    val d1 = initialB?.let { hypot(p1.position.x - it.x, p1.position.y - it.y) } ?: 0f
                    if (d0 > maxMovePx || d1 > maxMovePx) {
                        // User is pinching or panning rather than holding steady
                        twoFingerStartMs = -1L
                        initialA = null
                        initialB = null
                    } else if (now - twoFingerStartMs >= holdThresholdMs) {
                        fired = true
                        event.changes.forEach { it.consume() }
                        onTrigger()
                    }
                }
            } else {
                twoFingerStartMs = -1L
                initialA = null
                initialB = null
                if (pressed.isEmpty()) break
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StegoXRayScannerDialog(
    postKey: String?,
    coverImageUrl: String,
    steganographyManager: SteganographyManager,
    onDismiss: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var isScanning by remember(coverImageUrl) { mutableStateOf(true) }
    var scannedEnvelope by remember(coverImageUrl) { mutableStateOf<StegoExtractedEnvelope?>(null) }
    var decodeResult by remember(coverImageUrl) { mutableStateOf<StegoDecodeResult?>(null) }
    var passphraseInput by remember(coverImageUrl) { mutableStateOf("") }
    var showPassphraseChars by remember { mutableStateOf(false) }
    var wrongKeyError by remember(coverImageUrl) { mutableStateOf<String?>(null) }
    var copiedNotice by remember { mutableStateOf(false) }
    var xrayRevealFraction by remember(coverImageUrl) { mutableFloatStateOf(0.86f) }
    val recentKeys = remember(postKey, coverImageUrl) { steganographyManager.getCandidateKeys(postKey) }

    val voicePlayer = rememberVoiceNotePlayerController()

    LaunchedEffect(coverImageUrl, postKey) {
        isScanning = true
        wrongKeyError = null
        val scan = steganographyManager.scanImageUrl(coverImageUrl).getOrNull()
        scannedEnvelope = scan
        decodeResult = steganographyManager.inspectAndTryAutoUnlock(postKey, coverImageUrl)
        isScanning = false
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    val attemptUnlock: (String) -> Unit by rememberUpdatedState { candidate ->
        val envelope = scannedEnvelope?.encryptedEnvelope ?: return@rememberUpdatedState
        val clean = candidate.trim()
        if (clean.isEmpty()) return@rememberUpdatedState
        scope.launch {
            isScanning = true
            wrongKeyError = null
            val res = steganographyManager.decryptEnvelopeWithPassphrase(postKey, envelope, clean)
            isScanning = false
            if (res is StegoDecodeResult.WrongPassphrase) {
                wrongKeyError = res.message
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            } else {
                decodeResult = res
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "stego_xray_beam")
    val beamPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "xray_beam_phase",
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianCanvas)
                .testTag("stego_xray_scanner_dialog"),
        ) {
            // Base Cover Image + Private Photo X-Ray Reveal Layer (when unlocked photo exists)
            val unlockedPhoto = decodeResult as? StegoDecodeResult.UnlockedPhoto
            val secretBitmap = remember(unlockedPhoto) {
                unlockedPhoto?.let {
                    runCatching {
                        BitmapFactory.decodeByteArray(it.imageBytes, 0, it.imageBytes.size)?.asImageBitmap()
                    }.getOrNull()
                }
            }

            BoxWithConstraints(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            ) {
                MonogramMediaImage(
                    url = coverImageUrl,
                    contentDescription = "Stego cover image",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )

                if (secretBitmap != null) {
                    Image(
                        bitmap = secretBitmap,
                        contentDescription = stringResource(R.string.stego_private_photo_cd),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                val splitY = size.height * xrayRevealFraction
                                clipRect(left = 0f, top = 0f, right = size.width, bottom = splitY) {
                                    this@drawWithContent.drawContent()
                                }
                            },
                    )
                    // Liquid-glass X-ray wipe divider line
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val splitY = size.height * xrayRevealFraction
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(
                                    Color(0xFF38BDF8),
                                    Color(0xFFA78BFA),
                                    Color(0xFF34D399),
                                ),
                            ),
                            start = Offset(0f, splitY),
                            end = Offset(size.width, splitY),
                            strokeWidth = 4.dp.toPx(),
                        )
                    }
                }

                // Liquid-Glass X-Ray Scanline & Pixel Matrix Beam overlay
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val beamY = size.height * beamPhase
                    val bandHalf = size.height * 0.11f

                    // Subtle X-ray cyan tint grid
                    val step = 28.dp.toPx()
                    var x = 0f
                    while (x < size.width) {
                        drawLine(
                            color = Color(0xFF38BDF8).copy(alpha = if (isScanning) 0.08f else 0.03f),
                            start = Offset(x, 0f),
                            end = Offset(x, size.height),
                            strokeWidth = 1f,
                        )
                        x += step
                    }

                    // Sweeping refractive scanner glow band
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFF38BDF8).copy(alpha = if (isScanning) 0.24f else 0.11f),
                                Color(0xFFC084FC).copy(alpha = if (isScanning) 0.34f else 0.14f),
                                Color(0xFF38BDF8).copy(alpha = if (isScanning) 0.24f else 0.11f),
                                Color.Transparent,
                            ),
                            startY = (beamY - bandHalf).coerceAtLeast(0f),
                            endY = (beamY + bandHalf).coerceAtMost(size.height),
                        ),
                        topLeft = Offset(0f, (beamY - bandHalf).coerceAtLeast(0f)),
                        size = Size(size.width, bandHalf * 2f),
                    )
                    drawLine(
                        brush = Brush.horizontalGradient(
                            listOf(
                                Color.Transparent,
                                Color(0xFF7DD3FC),
                                PureWhite,
                                Color(0xFFC084FC),
                                Color.Transparent,
                            ),
                        ),
                        start = Offset(0f, beamY),
                        end = Offset(size.width, beamY),
                        strokeWidth = 2.5.dp.toPx(),
                    )
                }
            }

            // Top X-Ray Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(ObsidianCanvas.copy(alpha = 0.86f), Color.Transparent),
                        ),
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xB809101C),
                    border = BorderStroke(
                        1.dp,
                        Brush.linearGradient(
                            listOf(
                                Color(0xFF38BDF8).copy(alpha = 0.8f),
                                Color(0xFFC084FC).copy(alpha = 0.72f),
                            ),
                        ),
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.QrCodeScanner,
                            contentDescription = null,
                            tint = Color(0xFF7DD3FC),
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.stego_xray_title),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = PureWhite,
                                maxLines = 1,
                            )
                            val subtitleText = when {
                                isScanning -> stringResource(R.string.stego_xray_scanning_pixels)
                                decodeResult is StegoDecodeResult.NoHiddenLayer ->
                                    stringResource(R.string.stego_xray_no_layer_sub)
                                decodeResult is StegoDecodeResult.LockedFound ->
                                    "${(decodeResult as StegoDecodeResult.LockedFound).totalPayloadBytes / 1024.0.let { 1 }} • AES-256-GCM LSB Detected"
                                else -> "2-LSB RGB Decrypted • Invisible Pixel Layer"
                            }
                            Text(
                                text = subtitleText,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = Color(0xFFBAE6FD),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0x990A0D18))
                        .testTag("stego_xray_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.stego_close_cd),
                        tint = PureWhite,
                    )
                }
            }

            // Bottom Liquid-Glass Reveal / Unlock Card
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, ObsidianCanvas.copy(alpha = 0.94f)),
                        ),
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = Color(0xCC0B101D),
                    border = BorderStroke(
                        1.dp,
                        Brush.linearGradient(
                            listOf(
                                Color(0xFF38BDF8).copy(alpha = 0.65f),
                                Color(0xFFC084FC).copy(alpha = 0.55f),
                            ),
                        ),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(16.dp),
                    ) {
                        when (val res = decodeResult) {
                            null -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = Color(0xFF7DD3FC),
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.stego_xray_scanning_pixels),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = PureWhite,
                                    )
                                }
                            }

                            is StegoDecodeResult.NoHiddenLayer -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CenterFocusStrong,
                                        contentDescription = null,
                                        tint = Color(0xFF94A3B8),
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.stego_xray_clear_title),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = PureWhite,
                                        )
                                        Text(
                                            text = stringResource(R.string.stego_xray_clear_body),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = PureWhite.copy(alpha = 0.72f),
                                        )
                                    }
                                }
                            }

                            is StegoDecodeResult.LockedFound, is StegoDecodeResult.WrongPassphrase -> {
                                val sizeKb = ((scannedEnvelope?.payloadBytes ?: 0) / 1024f).coerceAtLeast(0.1f)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = null,
                                        tint = Color(0xFF7DD3FC),
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = String.format("Hidden Pixel Layer Found (%.1f KB)", sizeKb),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PureWhite,
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.stego_unlock_prompt),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PureWhite.copy(alpha = 0.78f),
                                )

                                OutlinedTextField(
                                    value = passphraseInput,
                                    onValueChange = {
                                        passphraseInput = it.take(64)
                                        wrongKeyError = null
                                    },
                                    label = { Text(stringResource(R.string.stego_passphrase_label)) },
                                    placeholder = { Text(stringResource(R.string.stego_passphrase_hint)) },
                                    singleLine = true,
                                    visualTransformation = if (showPassphraseChars) {
                                        VisualTransformation.None
                                    } else {
                                        PasswordVisualTransformation()
                                    },
                                    trailingIcon = {
                                        IconButton(onClick = { showPassphraseChars = !showPassphraseChars }) {
                                            Icon(
                                                imageVector = Icons.Filled.Visibility,
                                                contentDescription = "Toggle key visibility",
                                                tint = Color(0xFF94A3B8),
                                            )
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { attemptUnlock(passphraseInput) }),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = PureWhite,
                                        unfocusedTextColor = PureWhite,
                                        focusedBorderColor = Color(0xFF38BDF8),
                                        unfocusedBorderColor = PureWhite.copy(alpha = 0.28f),
                                        focusedLabelColor = Color(0xFF7DD3FC),
                                        unfocusedLabelColor = PureWhite.copy(alpha = 0.65f),
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("stego_unlock_passphrase_input"),
                                )

                                if (!wrongKeyError.isNullOrBlank()) {
                                    Text(
                                        text = wrongKeyError.orEmpty(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFFCA5A5),
                                    )
                                }

                                if (recentKeys.isNotEmpty()) {
                                    Text(
                                        text = "SAVED FRIEND KEYS",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.5.sp,
                                        color = Color(0xFF94A3B8),
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        recentKeys.take(4).forEach { saved ->
                                            Surface(
                                                onClick = {
                                                    passphraseInput = saved
                                                    attemptUnlock(saved)
                                                },
                                                color = Color(0xFF1E293B),
                                                shape = RoundedCornerShape(999.dp),
                                                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f)),
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Key,
                                                        contentDescription = null,
                                                        tint = Color(0xFF7DD3FC),
                                                        modifier = Modifier.size(12.dp),
                                                    )
                                                    Text(
                                                        text = saved,
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 11.sp,
                                                        color = PureWhite,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                MonogramGlassButton(
                                    onClick = { attemptUnlock(passphraseInput) },
                                    enabled = passphraseInput.trim().isNotEmpty() && !isScanning,
                                    activeBright = true,
                                    cornerRadius = 16.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("stego_unlock_submit_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.LockOpen,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.stego_unlock_cta),
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                }
                            }

                            is StegoDecodeResult.UnlockedMessage -> {
                                StegoUnlockedHeader(
                                    badge = "DECRYPTED SECRET MESSAGE",
                                    accent = Color(0xFF34D399),
                                )
                                Text(
                                    text = res.text,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = PureWhite,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color(0xFF0F172A))
                                        .border(1.dp, Color(0xFF34D399).copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                        .padding(14.dp)
                                        .testTag("stego_unlocked_message_text"),
                                )
                                Row(
                                    horizontalArrangement = Arrangement.End,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    MonogramGlassPill(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(res.text))
                                            copiedNotice = true
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = null,
                                            tint = Color(0xFF7DD3FC),
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = if (copiedNotice) "Copied" else "Copy Secret",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = PureWhite,
                                        )
                                    }
                                }
                            }

                            is StegoDecodeResult.UnlockedVoiceNote -> {
                                StegoUnlockedHeader(
                                    badge = "HIDDEN VOICE LAYER • ${TimeFormatters.formatDuration(res.durationMs)}",
                                    accent = Color(0xFF38BDF8),
                                )
                                val playingThis = voicePlayer.activeMessageId == res.audioUriString && voicePlayer.isPlaying
                                val progress = if (voicePlayer.activeMessageId == res.audioUriString) {
                                    voicePlayer.progress
                                } else {
                                    0f
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color(0xFF0F172A))
                                        .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                        .padding(12.dp)
                                        .testTag("stego_unlocked_voice_card"),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF38BDF8))
                                            .clickable { voicePlayer.toggle(res.audioUriString, res.audioUriString) }
                                            .testTag("stego_voice_play_button"),
                                    ) {
                                        Icon(
                                            imageVector = if (playingThis) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                            contentDescription = if (playingThis) "Pause secret voice note" else "Play secret voice note",
                                            tint = ObsidianCanvas,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.GraphicEq,
                                                contentDescription = null,
                                                tint = Color(0xFF7DD3FC),
                                                modifier = Modifier.size(15.dp),
                                            )
                                            Text(
                                                text = "Hidden AAC Voice Layer",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = PureWhite,
                                            )
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Canvas(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(22.dp),
                                        ) {
                                            val bars = 32
                                            val barW = size.width / (bars * 1.6f)
                                            val gap = barW * 0.6f
                                            for (i in 0 until bars) {
                                                val norm = (i.toFloat() / bars)
                                                val hFrac = (0.28f + 0.68f * kotlin.math.abs(sin(i * 0.72f))).coerceIn(0.2f, 0.96f)
                                                val barH = size.height * hFrac
                                                val xPos = i * (barW + gap)
                                                drawRoundRect(
                                                    color = if (norm <= progress) Color(0xFF38BDF8) else PureWhite.copy(alpha = 0.28f),
                                                    topLeft = Offset(xPos, (size.height - barH) / 2f),
                                                    size = Size(barW, barH),
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            is StegoDecodeResult.UnlockedPhoto -> {
                                StegoUnlockedHeader(
                                    badge = "HIDDEN PRIVATE PHOTO UNLOCKED",
                                    accent = Color(0xFFC084FC),
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Photo,
                                        contentDescription = null,
                                        tint = Color(0xFFC084FC),
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.stego_xray_slider_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = PureWhite.copy(alpha = 0.8f),
                                    )
                                }
                                Slider(
                                    value = xrayRevealFraction,
                                    onValueChange = { xrayRevealFraction = it },
                                    valueRange = 0.08f..1f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color(0xFF38BDF8),
                                        activeTrackColor = Color(0xFFC084FC),
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("stego_photo_xray_slider"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StegoUnlockedHeader(
    badge: String,
    accent: Color,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.LockOpen,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(17.dp),
        )
        Text(
            text = badge,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            color = accent,
        )
    }
}
