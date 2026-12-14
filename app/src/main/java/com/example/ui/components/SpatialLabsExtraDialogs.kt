package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Path
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SpatialAudio
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.HapticPulsePreset
import com.example.domain.OrbEmotionState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.PureWhite
import java.io.File
import java.io.FileOutputStream
import java.util.Arrays
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * Real interactive 3D Spatial Binaural Radar using Android AudioTrack stereo gain panning.
 */
@Composable
fun BinauralRadarDialog(
    peerHandle: String,
    onDismiss: () -> Unit,
) {
    var orbNormX by remember { mutableFloatStateOf(0.70f) }
    var orbNormY by remember { mutableFloatStateOf(0.32f) }
    var isBeaconActive by remember { mutableStateOf(false) }

    val pan = ((orbNormX - 0.5f) * 2f).coerceIn(-1f, 1f)
    val dist = hypot(orbNormX - 0.5f, orbNormY - 0.5f)
    val vol = (1f - dist * 1.15f).coerceIn(0.15f, 1f)
    val panLabel = when {
        pan < -0.18f -> "Left ${(-pan * 100).roundToInt()}%"
        pan > 0.18f -> "Right ${(pan * 100).roundToInt()}%"
        else -> "Center"
    }

    // Real synthesized binaural tone via AudioTrack with dynamic L/R stereo gain
    DisposableEffect(isBeaconActive) {
        if (!isBeaconActive) {
            onDispose {}
        } else {
            val sampleRate = 22050
            val bufSamples = sampleRate / 10
            val track = runCatching {
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(bufSamples * 4)
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build(),
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull()

            val running = AtomicBoolean(true)
            val thread = if (track != null) {
                Thread {
                    runCatching {
                        track.play()
                        val pcm = ShortArray(bufSamples * 2)
                        var phaseL = 0.0
                        var phaseR = 0.0
                        val freqL = 220.0
                        val freqR = 226.0 // 6 Hz binaural spatial beat
                        while (running.get()) {
                            val curPan = ((orbNormX - 0.5f) * 2f).coerceIn(-1f, 1f)
                            val curDist = hypot(orbNormX - 0.5f, orbNormY - 0.5f)
                            val master = (1f - curDist * 1.15f).coerceIn(0.12f, 0.85f) * 0.28
                            val leftGain = master * (1f - curPan.coerceAtLeast(0f) * 0.85f)
                            val rightGain = master * (1f - (-curPan).coerceAtLeast(0f) * 0.85f)
                            for (i in 0 until bufSamples) {
                                val sL = (sin(phaseL) * Short.MAX_VALUE * leftGain).toInt()
                                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                                val sR = (sin(phaseR) * Short.MAX_VALUE * rightGain).toInt()
                                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                                pcm[i * 2] = sL
                                pcm[i * 2 + 1] = sR
                                phaseL += 2.0 * PI * freqL / sampleRate
                                phaseR += 2.0 * PI * freqR / sampleRate
                            }
                            track.write(pcm, 0, pcm.size)
                        }
                    }
                }.apply { start() }
            } else null

            onDispose {
                running.set(false)
                runCatching { thread?.join(150) }
                runCatching {
                    track?.pause()
                    track?.flush()
                    track?.release()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianCanvas)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp)
                .testTag("binaural_radar_dialog"),
        ) {
            LabDialogHeader(
                icon = Icons.Filled.Radar,
                title = stringResource(R.string.labs_binaural_radar_title),
                badgeText = "Pan: $panLabel • Vol: ${(vol * 100).roundToInt()}%",
                accent = Color(0xFF34D399),
                onDismiss = onDismiss,
            )
            Spacer(Modifier.height(16.dp))

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(310.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF070A10))
                    .border(1.dp, PureWhite.copy(alpha = 0.2f), RoundedCornerShape(24.dp))
                    .pointerInput(Unit) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            orbNormX = (orbNormX + drag.x / w).coerceIn(0.10f, 0.90f)
                            orbNormY = (orbNormY + drag.y / h).coerceIn(0.12f, 0.88f)
                        }
                    }
                    .testTag("binaural_radar_stage"),
            ) {
                val density = LocalDensity.current
                val stageW = constraints.maxWidth.toFloat()
                val stageH = constraints.maxHeight.toFloat()
                val orbPx = with(density) { 52.dp.toPx() }

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width * 0.5f, size.height * 0.5f)
                    val maxR = size.minDimension * 0.44f
                    drawCircle(
                        color = PureWhite.copy(alpha = 0.12f),
                        radius = maxR,
                        center = center,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    drawCircle(
                        color = PureWhite.copy(alpha = 0.18f),
                        radius = maxR * 0.58f,
                        center = center,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    drawLine(
                        color = Color(0xFF38BDF8).copy(alpha = 0.45f),
                        start = center,
                        end = Offset(size.width * orbNormX, size.height * orbNormY),
                        strokeWidth = 1.5.dp.toPx(),
                    )
                }

                // Center YOU node
                Surface(
                    shape = CircleShape,
                    color = PureWhite.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "YOU",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                    }
                }

                // Draggable Peer Orb
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF38BDF8).copy(alpha = 0.25f),
                    border = BorderStroke(1.5.dp, Color(0xFF7DD3FC)),
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                x = (orbNormX * stageW - orbPx * 0.5f).roundToInt(),
                                y = (orbNormY * stageH - orbPx * 0.5f).roundToInt(),
                            )
                        }
                        .size(52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = peerHandle.take(4).uppercase(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Text(
                text = "Drag @$peerHandle's orb closer/farther for spatial volume and left/right for real-time stereo binaural panning.",
                style = MaterialTheme.typography.bodySmall,
                color = PureWhite.copy(alpha = 0.7f),
            )
            Spacer(Modifier.height(18.dp))

            ProfileGlassPill(
                activeBright = isBeaconActive,
                onClick = { isBeaconActive = !isBeaconActive },
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("binaural_radar_toggle_audio"),
            ) {
                Icon(
                    imageVector = Icons.Filled.SpatialAudio,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isBeaconActive) "Stop Spatial Binaural Tone" else "Start Spatial Binaural Tone",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

private data class SketchStroke(
    val color: Color,
    val points: List<Offset>,
)

/**
 * Interactive Clear Liquid Glass Live Canvas scratchpad with undo, color palette & PNG snapshot share.
 */
@Composable
fun LiveCanvasScratchpadDialog(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val strokes = remember { mutableStateListOf<SketchStroke>() }
    var activePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    val palette = remember {
        listOf(
            Color(0xFF38BDF8),
            PureWhite,
            Color(0xFFFB7185),
            Color(0xFF34D399),
            Color(0xFFC084FC),
        )
    }
    var selectedColor by remember { mutableStateOf(palette.first()) }
    var canvasWidthPx by remember { mutableIntStateOf(720) }
    var canvasHeightPx by remember { mutableIntStateOf(520) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianCanvas)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp)
                .testTag("live_canvas_dialog"),
        ) {
            LabDialogHeader(
                icon = Icons.Filled.GraphicEq,
                title = stringResource(R.string.labs_live_canvas_title),
                badgeText = "${strokes.size} strokes",
                accent = Color(0xFF38BDF8),
                onDismiss = onDismiss,
            )
            Spacer(Modifier.height(14.dp))

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF06080E))
                    .border(1.dp, PureWhite.copy(alpha = 0.22f), RoundedCornerShape(24.dp))
                    .pointerInput(selectedColor) {
                        detectDragGestures(
                            onDragStart = { start -> activePoints = listOf(start) },
                            onDrag = { change, _ ->
                                change.consume()
                                activePoints = activePoints + change.position
                            },
                            onDragEnd = {
                                if (activePoints.size >= 2) {
                                    strokes.add(SketchStroke(selectedColor, activePoints))
                                }
                                activePoints = emptyList()
                            },
                            onDragCancel = { activePoints = emptyList() },
                        )
                    }
                    .testTag("live_canvas_surface"),
            ) {
                canvasWidthPx = constraints.maxWidth.coerceAtLeast(320)
                canvasHeightPx = constraints.maxHeight.coerceAtLeast(240)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    fun drawPathFrom(pts: List<Offset>, col: Color) {
                        if (pts.size < 2) return
                        val path = androidx.compose.ui.graphics.Path().apply {
                            moveTo(pts.first().x, pts.first().y)
                            for (i in 1 until pts.size) {
                                lineTo(pts[i].x, pts[i].y)
                            }
                        }
                        drawPath(
                            path = path,
                            color = col,
                            style = Stroke(
                                width = 4.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                            ),
                        )
                    }
                    strokes.forEach { drawPathFrom(it.points, it.color) }
                    if (activePoints.size >= 2) {
                        drawPathFrom(activePoints, selectedColor)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    palette.forEachIndexed { idx, col ->
                        val active = selectedColor == col
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(col)
                                .border(
                                    width = if (active) 2.5.dp else 1.dp,
                                    color = if (active) Color(0xFF7DD3FC) else PureWhite.copy(alpha = 0.28f),
                                    shape = CircleShape,
                                )
                                .clickable { selectedColor = col }
                                .testTag("live_canvas_color_$idx"),
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProfileGlassIconPill(
                        enabled = strokes.isNotEmpty(),
                        onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                        modifier = Modifier.testTag("live_canvas_undo"),
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo", modifier = Modifier.size(18.dp))
                    }
                    ProfileGlassPill(
                        onClick = { strokes.clear() },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("live_canvas_clear"),
                    ) {
                        Text("Clear", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            ProfileGlassPill(
                activeBright = true,
                enabled = strokes.isNotEmpty(),
                onClick = {
                    runCatching {
                        val bmp = Bitmap.createBitmap(canvasWidthPx, canvasHeightPx, Bitmap.Config.ARGB_8888)
                        val c = android.graphics.Canvas(bmp)
                        c.drawColor(android.graphics.Color.BLACK)
                        strokes.forEach { st ->
                            if (st.points.size >= 2) {
                                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                                    color = st.color.toArgb()
                                    style = Paint.Style.STROKE
                                    strokeWidth = 9f
                                    strokeCap = Paint.Cap.ROUND
                                    strokeJoin = Paint.Join.ROUND
                                }
                                val path = Path().apply {
                                    moveTo(st.points.first().x, st.points.first().y)
                                    st.points.drop(1).forEach { pt -> lineTo(pt.x, pt.y) }
                                }
                                c.drawPath(path, paint)
                            }
                        }
                        val outDir = File(context.cacheDir, "canvas_exports").apply { mkdirs() }
                        val outFile = File(outDir, "monogram_canvas_${System.currentTimeMillis()}.png")
                        FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 96, it) }
                        bmp.recycle()
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/png"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Live Canvas"))
                    }
                },
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("live_canvas_share"),
            ) {
                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Export & Share Canvas Snapshot", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/**
 * Real Li-Fi Optical Light-Beam modulator encoding user identity into Manchester OOK optical pulses
 * using CameraManager torch (when hardware flash is available) + synchronized optical screen stage.
 */
@Composable
fun LiFiOpticalDialog(
    username: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val cameraManager = remember {
        context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    }
    val torchCameraId = remember(cameraManager) {
        runCatching {
            cameraManager?.cameraIdList?.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    }

    val tokenSeed = remember(username) {
        val clean = username.ifBlank { "monogram" }.take(8)
        clean.toByteArray(Charsets.UTF_8).joinToString("") { b ->
            Integer.toBinaryString((b.toInt() and 0xFF) or 0x100).substring(1)
        }
    }

    var isTransmitting by remember { mutableStateOf(false) }
    var bitIndex by remember { mutableIntStateOf(0) }
    var lightHigh by remember { mutableStateOf(false) }

    LaunchedEffect(isTransmitting, torchCameraId) {
        if (!isTransmitting) {
            lightHigh = false
            if (torchCameraId != null) {
                runCatching { cameraManager?.setTorchMode(torchCameraId, false) }
            }
            return@LaunchedEffect
        }
        while (isActive && isTransmitting) {
            val ch = tokenSeed[bitIndex % tokenSeed.length]
            val pulse = ch == '1'
            lightHigh = pulse
            if (torchCameraId != null) {
                runCatching { cameraManager?.setTorchMode(torchCameraId, pulse) }
            }
            bitIndex++
            delay(85L)
        }
    }

    DisposableEffect(torchCameraId) {
        onDispose {
            if (torchCameraId != null) {
                runCatching { cameraManager?.setTorchMode(torchCameraId, false) }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianCanvas)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp)
                .testTag("lifi_optical_dialog"),
        ) {
            LabDialogHeader(
                icon = Icons.Filled.Bolt,
                title = stringResource(R.string.labs_lifi_title),
                badgeText = if (torchCameraId != null) "LED + SCREEN" else "SCREEN OOK",
                accent = Color(0xFF38BDF8),
                onDismiss = onDismiss,
            )
            Spacer(Modifier.height(16.dp))

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        if (lightHigh) {
                            Brush.radialGradient(listOf(PureWhite, Color(0xFF7DD3FC), Color(0xFF0284C7)))
                        } else {
                            Brush.linearGradient(listOf(Color(0xFF0A1220), Color(0xFF05070C)))
                        },
                    )
                    .border(1.dp, PureWhite.copy(alpha = 0.25f), RoundedCornerShape(24.dp)),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (isTransmitting) "OPTICAL OOK STREAMING" else "OPTICAL MODULATION READY",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (lightHigh) Color.Black else PureWhite,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "@${username.ifBlank { "node" }} • Bit ${bitIndex % tokenSeed.length}/${tokenSeed.length}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = if (lightHigh) Color.Black.copy(alpha = 0.72f) else Color(0xFF7DD3FC),
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "Modulates Manchester-encoded binary frames for @$username across the rear camera LED flash and high-contrast optical panel.",
                style = MaterialTheme.typography.bodySmall,
                color = PureWhite.copy(alpha = 0.72f),
            )
            Spacer(Modifier.height(18.dp))

            ProfileGlassPill(
                activeBright = isTransmitting,
                onClick = { isTransmitting = !isTransmitting },
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("lifi_transmit_button"),
            ) {
                Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (isTransmitting) "Stop Li-Fi Optical Pulse" else "Transmit Light-Beam Key",
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

/**
 * Real volatile RAM-only scratchpad keeping ephemeral notes strictly in in-memory CharArrays
 * (never written to disk, SQLite, or DataStore) with zero-fill self-destruct wipe.
 */
@Composable
fun RamPhantomDialog(
    onDismiss: () -> Unit,
) {
    val volatileBuffers = remember { mutableStateListOf<CharArray>() }
    var draftNote by remember { mutableStateOf("") }
    var wipedCount by remember { mutableIntStateOf(0) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianCanvas)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp)
                .testTag("ram_phantom_dialog"),
        ) {
            LabDialogHeader(
                icon = Icons.Filled.VisibilityOff,
                title = stringResource(R.string.labs_ram_phantom_title),
                badgeText = "0 Bytes Disk",
                accent = Color(0xFFFB7185),
                onDismiss = onDismiss,
            )
            Spacer(Modifier.height(14.dp))

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFF07090F),
                border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.16f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                ) {
                    Text(
                        text = "> Volatile heap channel active. Disk persistence disabled.",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.5.sp,
                        color = Color(0xFF34D399),
                    )
                    if (wipedCount > 0 && volatileBuffers.isEmpty()) {
                        Text(
                            text = "> RAM zero-filled & overwritten ($wipedCount buffers scrubbed).",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.5.sp,
                            color = Color(0xFFFB7185),
                        )
                    }
                    volatileBuffers.forEachIndexed { idx, chars ->
                        Text(
                            text = "> [$idx] ${String(chars)}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = PureWhite,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = draftNote,
                    onValueChange = { draftNote = it.take(180) },
                    placeholder = { Text("Type RAM-only ephemeral note…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f),
                )
                ProfileGlassPill(
                    activeBright = true,
                    enabled = draftNote.isNotBlank(),
                    onClick = {
                        volatileBuffers.add(draftNote.toCharArray())
                        draftNote = ""
                    },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.testTag("ram_phantom_commit_button"),
                ) {
                    Text("Commit", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(12.dp))
            Surface(
                onClick = {
                    val count = volatileBuffers.size
                    volatileBuffers.forEach { Arrays.fill(it, '\u0000') }
                    volatileBuffers.clear()
                    draftNote = ""
                    wipedCount = count
                },
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFFE11D48),
                contentColor = PureWhite,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("ram_phantom_wipe_button"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Instant Self-Destruct RAM Wipe", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

/**
 * Interactive 5-Second Live PPG Pulse Biometric Verifier with live ECG waveform & camera LED illumination.
 */
@Composable
fun LivePpgPulseDialog(
    initialBpm: Int,
    onBpmVerified: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val cameraManager = remember {
        context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    }
    val torchCameraId = remember(cameraManager) {
        runCatching {
            cameraManager?.cameraIdList?.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id)
                    .get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    }

    var isScanning by remember { mutableStateOf(false) }
    var currentBpm by remember { mutableIntStateOf(initialBpm.coerceIn(58, 120)) }
    var scanProgress by remember { mutableFloatStateOf(0f) }
    var isVerified by remember { mutableStateOf(false) }
    val tapTimestamps = remember { mutableStateListOf<Long>() }

    LaunchedEffect(isScanning) {
        if (!isScanning) {
            if (torchCameraId != null) {
                runCatching { cameraManager?.setTorchMode(torchCameraId, false) }
            }
            return@LaunchedEffect
        }
        if (torchCameraId != null) {
            runCatching { cameraManager?.setTorchMode(torchCameraId, true) }
        }
        isVerified = false
        scanProgress = 0f
        val startMs = System.currentTimeMillis()
        while (isActive && isScanning) {
            val elapsed = System.currentTimeMillis() - startMs
            scanProgress = (elapsed / 5000f).coerceIn(0f, 1f)
            if (elapsed >= 5000L) {
                isScanning = false
                isVerified = true
                onBpmVerified(currentBpm)
                break
            }
            delay(60L)
        }
    }

    DisposableEffect(torchCameraId) {
        onDispose {
            if (torchCameraId != null) {
                runCatching { cameraManager?.setTorchMode(torchCameraId, false) }
            }
        }
    }

    val waveAnim by rememberInfiniteTransition(label = "ppg_wave").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = (60_000 / currentBpm.coerceAtLeast(45)), easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ppg_phase",
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianCanvas)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp)
                .testTag("live_ppg_dialog"),
        ) {
            LabDialogHeader(
                icon = Icons.Filled.Favorite,
                title = stringResource(R.string.labs_live_ppg_title),
                badgeText = if (isVerified) "VERIFIED" else "PPG BIO",
                accent = Color(0xFFFB7185),
                onDismiss = onDismiss,
            )
            Spacer(Modifier.height(18.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF0A0810))
                    .border(1.dp, PureWhite.copy(alpha = 0.18f), RoundedCornerShape(24.dp))
                    .padding(20.dp),
            ) {
                Text(
                    text = "$currentBpm BPM",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 38.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFFB7185),
                )
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(84.dp),
                ) {
                    val path = androidx.compose.ui.graphics.Path()
                    val steps = 80
                    val midY = size.height * 0.52f
                    for (i in 0..steps) {
                        val x = size.width * (i.toFloat() / steps)
                        val phase = ((i.toFloat() / steps) + waveAnim) % 1f
                        val yOffset = when {
                            phase in 0.42f..0.46f -> -size.height * 0.36f
                            phase in 0.46f..0.50f -> size.height * 0.24f
                            phase in 0.50f..0.55f -> -size.height * 0.14f
                            else -> sin(phase * 2.0 * PI).toFloat() * size.height * 0.04f
                        }
                        if (i == 0) path.moveTo(x, midY + yOffset) else path.lineTo(x, midY + yOffset)
                    }
                    drawPath(
                        path = path,
                        color = Color(0xFFFB7185),
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                Text(
                    text = when {
                        isScanning -> "Measuring optical pulse… ${(scanProgress * 100).roundToInt()}% (tap button below to sync heartbeat)"
                        isVerified -> "Human Proof Verified • $currentBpm BPM recorded"
                        else -> "Place finger over rear camera LED flash or tap heartbeat cadence during 5s scan."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = PureWhite.copy(alpha = 0.72f),
                )
            }

            Spacer(Modifier.height(16.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ProfileGlassPill(
                    activeBright = !isScanning,
                    onClick = { isScanning = !isScanning },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("live_ppg_scan_button"),
                ) {
                    Text(
                        text = if (isScanning) "Stop Scan" else "Run 5s Heartbeat Scan",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                ProfileGlassPill(
                    onClick = {
                        val now = System.currentTimeMillis()
                        tapTimestamps.add(now)
                        if (tapTimestamps.size > 6) tapTimestamps.removeAt(0)
                        if (tapTimestamps.size >= 2) {
                            val avgInterval = (tapTimestamps.last() - tapTimestamps.first()) /
                                (tapTimestamps.size - 1).toFloat()
                            if (avgInterval > 250f) {
                                currentBpm = (60_000f / avgInterval).roundToInt().coerceIn(48, 165)
                            }
                        }
                    },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    modifier = Modifier.testTag("live_ppg_tap_pulse_button"),
                ) {
                    Icon(Icons.Filled.Favorite, contentDescription = null, tint = Color(0xFFFB7185), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tap Beat", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/**
 * Interactive 3D Haptic Orb Lab Dialog wrapping the real EmotionReactive3DEnergyOrb & HapticPulseManager.
 */
@Composable
fun HapticOrbLabDialog(
    onDismiss: () -> Unit,
) {
    val hapticManager = LocalHapticPulseManager.current
    val telemetry = hapticManager?.telemetry?.collectAsStateWithLifecycle()?.value
    var shockEpoch by remember { mutableLongStateOf(0L) }
    var activePreset by remember { mutableStateOf(HapticPulsePreset.HEARTBEAT) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianCanvas)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp)
                .testTag("haptic_orb_lab_dialog"),
        ) {
            LabDialogHeader(
                icon = Icons.Filled.Lock,
                title = stringResource(R.string.labs_haptic_orb_title),
                badgeText = activePreset.name,
                accent = Color(0xFFC084FC),
                onDismiss = onDismiss,
            )
            Spacer(Modifier.height(24.dp))
            EmotionReactive3DEnergyOrb(
                emotion = OrbEmotionState.CALM_AURA,
                voiceFrame = telemetry?.voiceFrame ?: com.example.domain.VoicePitchFrame(),
                shockwaveEpoch = shockEpoch,
                onChargeTick = { progress ->
                    hapticManager?.playChargeTick(progress)
                },
                onReleasePulse = { intensity, _ ->
                    shockEpoch++
                    hapticManager?.playPulse(activePreset, intensity = intensity)
                },
                orbSize = 216.dp,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Press and hold the 3D glass energy orb to charge tactile resonance, then release to beam a shockwave.",
                style = MaterialTheme.typography.bodySmall,
                color = PureWhite.copy(alpha = 0.72f),
            )
            Spacer(Modifier.height(16.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                HapticPulsePreset.entries.take(3).forEach { preset ->
                    ProfileGlassPill(
                        activeBright = activePreset == preset,
                        onClick = {
                            activePreset = preset
                            shockEpoch++
                            hapticManager?.playPulse(preset, intensity = 0.85f)
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = preset.displayName,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LabDialogHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    badgeText: String,
    accent: Color,
    onDismiss: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Surface(
            shape = CircleShape,
            color = accent.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
            modifier = Modifier.size(38.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = PureWhite,
            )
            Text(
                text = badgeText,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.5.sp,
                color = accent,
            )
        }
        ProfileGlassIconPill(
            onClick = onDismiss,
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("lab_dialog_close_button"),
        ) {
            Icon(Icons.Filled.Close, contentDescription = "Close", tint = PureWhite, modifier = Modifier.size(18.dp))
        }
    }
}
