package com.example.ui.components

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.nfc.NfcAdapter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Waves
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.BrandedMediaExporter
import com.example.domain.HandshakeCodec
import com.example.domain.HandshakePayload
import com.example.domain.HandshakeType
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.google.zxing.BinaryBitmap
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

/**
 * Liquid Glass Offline QR & NFC Contact / 24h Event Photo Drop Card Sheet
 * with live CameraX QR scanner + manual link fallback.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HandshakeCardSheet(
    targetId: String,
    displayLabel: String,
    initialType: HandshakeType = HandshakeType.PROFILE,
    publicKeyB64: String? = null,
    safetyFingerprint: String? = null,
    onHandshakeScanned: (HandshakePayload) -> Unit,
    onDismiss: () -> Unit,
    onOpenSilentBeam: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = My Card, 1 = Scan QR
    var cardMode by remember(initialType) { mutableStateOf(initialType) }
    var manualLinkInput by remember { mutableStateOf("") }
    var scanFeedback by remember { mutableStateOf<String?>(null) }

    val expiresAtMs = remember(cardMode) {
        if (cardMode == HandshakeType.GROUP_DROP) {
            System.currentTimeMillis() + 24L * 60L * 60L * 1000L
        } else {
            null
        }
    }

    val payload = remember(cardMode, targetId, displayLabel, expiresAtMs, publicKeyB64) {
        HandshakePayload(
            type = cardMode,
            targetId = targetId,
            label = displayLabel,
            expiresAtMs = expiresAtMs,
            publicKeyB64 = publicKeyB64,
        )
    }

    val payloadUri = remember(payload) { HandshakeCodec.buildUri(payload) }
    val qrBitmap = remember(payloadUri, isLight) {
        runCatching {
            HandshakeCodec.generateQrBitmap(payloadUri, sizePx = 560, darkCard = !isLight)
        }.getOrNull()
    }

    val nfcStatus = remember(context) {
        val adapter = runCatching { NfcAdapter.getDefaultAdapter(context) }.getOrNull()
        when {
            adapter == null -> context.getString(R.string.handshake_nfc_unavailable)
            adapter.isEnabled -> context.getString(R.string.handshake_nfc_ready)
            else -> "Turn on NFC in system settings for tap-to-connect"
        }
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
    }

    fun handleDecodedRaw(raw: String) {
        val parsed = HandshakeCodec.parseUri(raw)
        when {
            parsed == null -> scanFeedback = "Not a valid Monogram Handshake link."
            parsed.isExpired -> scanFeedback = "This 24-hour Event Drop has expired."
            else -> {
                scanFeedback = null
                onHandshakeScanned(parsed)
                onDismiss()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (isLight) Color(0xFFF6F8FC) else Color(0xFF0A0B12),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 6.dp)
                .testTag("handshake_card_sheet"),
        ) {
            // Segmented Tabs: My Card | Scan QR
            ProfileGlassCard(
                cornerRadius = 999.dp,
                thickMul = 0.85f,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(5.dp),
                ) {
                    ProfileGlassPill(
                        activeBright = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("handshake_tab_my_card"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.QrCode2,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.handshake_tab_my_card),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    ProfileGlassPill(
                        activeBright = selectedTab == 1,
                        onClick = {
                            selectedTab = 1
                            if (!hasCameraPermission) {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .testTag("handshake_tab_scan"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.QrCodeScanner,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.handshake_tab_scan),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            if (selectedTab == 0) {
                // Mode Toggle for Profile cards (Follow Profile vs Encrypted Direct Chat)
                if (initialType != HandshakeType.GROUP_DROP) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ProfileGlassPill(
                            activeBright = cardMode == HandshakeType.PROFILE,
                            onClick = { cardMode = HandshakeType.PROFILE },
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.handshake_mode_profile),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        ProfileGlassPill(
                            activeBright = cardMode == HandshakeType.CHAT,
                            onClick = { cardMode = HandshakeType.CHAT },
                            modifier = Modifier
                                .weight(1f)
                                .height(36.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.handshake_mode_chat),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }

                // Glowing Liquid Glass QR Card
                val cardShape = RoundedCornerShape(26.dp)
                val borderBrush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF38BDF8).copy(alpha = 0.70f),
                        Color(0xFFC084FC).copy(alpha = 0.55f),
                        Color(0xFFF472B6).copy(alpha = 0.65f),
                    ),
                )
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .background(
                            if (isLight) Color.White.copy(alpha = 0.82f) else Color(0xFF0E121F),
                        )
                        .border(1.5.dp, borderBrush, cardShape)
                        .padding(20.dp),
                ) {
                    Text(
                        text = when (cardMode) {
                            HandshakeType.GROUP_DROP -> stringResource(R.string.handshake_event_drop_title)
                            HandshakeType.CHAT -> "Encrypted Chat Handshake"
                            HandshakeType.PROFILE -> stringResource(R.string.handshake_card_title)
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF38BDF8),
                    )

                    Text(
                        text = if (cardMode == HandshakeType.GROUP_DROP) {
                            displayLabel
                        } else {
                            "@$displayLabel"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )

                    if (qrBitmap != null) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(220.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
                                .padding(8.dp),
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "Monogram Handshake QR Code",
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }

                    if (cardMode == HandshakeType.GROUP_DROP) {
                        Text(
                            text = stringResource(R.string.handshake_event_drop_subtitle),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    } else if (!safetyFingerprint.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color(0xFF10B981).copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.40f)),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = Color(0xFF10B981),
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "E2EE Key • $safetyFingerprint",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isLight) Color(0xFF047857) else Color(0xFF6EE7B7),
                                )
                            }
                        }
                    }

                    // NFC Status Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Nfc,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = nfcStatus,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                if (onOpenSilentBeam != null) {
                    ProfileGlassPill(
                        activeBright = true,
                        onClick = {
                            onDismiss()
                            onOpenSilentBeam()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("handshake_open_silent_beam_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Waves,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.ultrasonic_launch_pill),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                // Actions: Share QR Card + Copy Link
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    ProfileGlassPill(
                        activeBright = true,
                        onClick = {
                            if (qrBitmap != null) {
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
                                        val out = File(dir, "monogram_qr_${System.currentTimeMillis()}.png")
                                        FileOutputStream(out).use { fos ->
                                            qrBitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
                                        }
                                        out
                                    }
                                    BrandedMediaExporter.shareFileExternally(
                                        context = context,
                                        file = file,
                                        mimeType = "image/png",
                                        caption = "Scan my Monogram Handshake QR or open: $payloadUri",
                                    )
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("handshake_share_qr_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.handshake_share_card),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    ProfileGlassPill(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Monogram Handshake Link", payloadUri))
                            Toast.makeText(context, "Handshake link copied", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .testTag("handshake_copy_link_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Copy Link",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            } else {
                // Live CameraX QR Scanner Tab
                if (hasCameraPermission) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.1f)
                            .clip(RoundedCornerShape(22.dp))
                            .border(
                                1.5.dp,
                                Color(0xFF38BDF8).copy(alpha = 0.6f),
                                RoundedCornerShape(22.dp),
                            ),
                    ) {
                        CameraXQrScannerPreview(
                            onQrDetected = { decoded -> handleDecodedRaw(decoded) },
                            modifier = Modifier.fillMaxSize(),
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(170.dp)
                                .border(2.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(20.dp)),
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.Black.copy(alpha = 0.62f),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp),
                        ) {
                            Text(
                                text = "Point at a Monogram QR Card",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(20.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CameraAlt,
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = stringResource(R.string.handshake_camera_required),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            ProfileGlassPill(
                                activeBright = true,
                                onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                modifier = Modifier.height(40.dp),
                            ) {
                                Text("Enable Camera", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // Manual Link Paste Fallback (works on emulators & copied links too)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    OutlinedTextField(
                        value = manualLinkInput,
                        onValueChange = {
                            manualLinkInput = it
                            scanFeedback = null
                        },
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = "monogram://handshake?...",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.5.sp,
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("handshake_manual_link_input"),
                    )
                    ProfileGlassPill(
                        activeBright = true,
                        onClick = { handleDecodedRaw(manualLinkInput) },
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("handshake_manual_open_button"),
                    ) {
                        Text("Open", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (!scanFeedback.isNullOrBlank()) {
                    Text(
                        text = scanFeedback!!,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun CameraXQrScannerPreview(
    onQrDetected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    var alreadyHandled by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            executor.shutdown()
        }
    }

    AndroidView(
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener(
                {
                    runCatching {
                        val cameraProvider = cameraProviderFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val qrReader = QRCodeReader()
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { analyzerUseCase ->
                                analyzerUseCase.setAnalyzer(executor) { imageProxy ->
                                    decodeQrFromImageProxy(imageProxy, qrReader)?.let { text ->
                                        if (!alreadyHandled) {
                                            alreadyHandled = true
                                            ContextCompat.getMainExecutor(ctx).execute {
                                                onQrDetected(text)
                                            }
                                        }
                                    }
                                }
                            }
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis,
                        )
                    }
                },
                ContextCompat.getMainExecutor(ctx),
            )
            previewView
        },
        modifier = modifier,
    )
}

private fun decodeQrFromImageProxy(
    imageProxy: ImageProxy,
    reader: QRCodeReader,
): String? {
    return try {
        if (imageProxy.format != ImageFormat.YUV_420_888 || imageProxy.planes.isEmpty()) {
            return null
        }
        val plane = imageProxy.planes[0]
        val buffer = plane.buffer
        val data = ByteArray(buffer.remaining())
        buffer.get(data)
        val width = imageProxy.width
        val height = imageProxy.height
        val rowStride = plane.rowStride
        val luminanceBytes = if (rowStride == width) {
            data
        } else {
            ByteArray(width * height).also { out ->
                for (row in 0 until height) {
                    val srcOffset = row * rowStride
                    if (srcOffset + width <= data.size) {
                        System.arraycopy(data, srcOffset, out, row * width, width)
                    }
                }
            }
        }
        val source = PlanarYUVLuminanceSource(
            luminanceBytes,
            width,
            height,
            0,
            0,
            width,
            height,
            false,
        )
        val binaryBitmap = BinaryBitmap(HybridBinarizer(source))
        reader.reset()
        reader.decode(binaryBitmap).text
    } catch (_: Exception) {
        null
    } finally {
        imageProxy.close()
    }
}
