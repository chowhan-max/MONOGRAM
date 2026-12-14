package com.example.ui.photoeditor

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AiEditPreset
import com.example.data.AiStudioRepository
import com.example.domain.AppResult
import com.example.ui.components.LiquidGlassIconBadge
import com.example.ui.components.LiquidGlassShimmerCard
import com.example.ui.components.MonogramGlassCard
import com.example.ui.components.MonogramGlassPill
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.roundToInt

private val EditorInkPalette = listOf(
    0xFFFFFFFFL,
    0xFF000000L,
    0xFFFF3B5CL,
    0xFF22C55EL,
    0xFFF59E0BL,
    0xFF38BDF8L,
    0xFFA855F7L,
)

@Composable
fun PhotoEditorOverlay(
    sourceUri: Uri,
    initialParams: PhotoEditParams?,
    onDismiss: () -> Unit,
    onApply: (BakedPhotoResult, PhotoEditParams) -> Unit,
    aiStudioRepository: AiStudioRepository? = null,
    currentUsername: String = "monogram",
    remixSourceUsername: String? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val extendedColors = LocalMonogramColors.current

    BackHandler(onBack = onDismiss)

    var originalBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var aiEditedBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var isLoadingBitmap by remember(sourceUri) { mutableStateOf(true) }
    var isSaving by remember { mutableStateOf(false) }
    var isRunningAiEdit by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var aiPromptDraft by remember(sourceUri) { mutableStateOf(initialParams?.aiEditPrompt.orEmpty()) }

    var params by remember(sourceUri) { mutableStateOf(initialParams ?: PhotoEditParams()) }
    val undoStack = remember { mutableStateListOf<PhotoEditParams>() }
    val redoStack = remember { mutableStateListOf<PhotoEditParams>() }

    var activeTool by remember { mutableStateOf(PhotoEditorTool.FILTERS) }
    var selectedMetric by remember { mutableStateOf(AdjustMetric.BRIGHTNESS) }
    var isComparingOriginal by remember { mutableStateOf(false) }

    // Markup states
    var markupSubModeIsText by remember { mutableStateOf(false) }
    var selectedInkColor by remember { mutableStateOf(EditorInkPalette.first()) }
    var brushWidthFraction by remember { mutableFloatStateOf(0.012f) }
    var activeStrokePoints by remember { mutableStateOf<List<NormalizedPoint>>(emptyList()) }
    var showAddTextDialog by remember { mutableStateOf(false) }
    var newTextDraft by remember { mutableStateOf("") }
    var newTextStyle by remember { mutableStateOf(StickerStyle.GLASS_PILL) }
    var selectedStickerId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(sourceUri) {
        isLoadingBitmap = true
        originalBitmap = PhotoEditorEngine.loadOrientedBitmap(context, sourceUri, maxDimension = 1280)
        isLoadingBitmap = false
    }

    LaunchedEffect(params.aiEditedBaseUriString) {
        val aiUriStr = params.aiEditedBaseUriString
        aiEditedBitmap = if (!aiUriStr.isNullOrBlank()) {
            PhotoEditorEngine.loadOrientedBitmap(context, Uri.parse(aiUriStr), maxDimension = 1280)
        } else {
            null
        }
    }

    val previewBitmap: Bitmap? = if (isComparingOriginal) {
        originalBitmap
    } else {
        aiEditedBitmap ?: originalBitmap
    }

    fun commitParams(next: PhotoEditParams, recordUndo: Boolean = true) {
        if (next == params) return
        if (recordUndo) {
            undoStack.add(params)
            if (undoStack.size > 30) undoStack.removeAt(0)
            redoStack.clear()
        }
        params = next
    }

    fun performUndo() {
        val last = undoStack.removeLastOrNull() ?: return
        redoStack.add(params)
        params = last
    }

    fun performRedo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.add(params)
        params = next
    }

    fun performReset() {
        if (params == PhotoEditParams()) return
        undoStack.add(params)
        redoStack.clear()
        params = PhotoEditParams()
        selectedStickerId = null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianCanvas)
            .testTag("photo_editor_overlay"),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Clear Liquid Glass Studio Header Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x2E06080E))
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                IconButton(
                    onClick = onDismiss,
                    enabled = !isSaving,
                    modifier = Modifier.testTag("editor_cancel_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_cancel),
                        tint = PureWhite,
                    )
                }

                IconButton(
                    onClick = ::performUndo,
                    enabled = undoStack.isNotEmpty() && !isSaving,
                    modifier = Modifier.testTag("editor_undo_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = stringResource(R.string.photo_editor_undo_cd),
                        tint = if (undoStack.isNotEmpty()) PureWhite else PureWhite.copy(alpha = 0.3f),
                    )
                }

                IconButton(
                    onClick = ::performRedo,
                    enabled = redoStack.isNotEmpty() && !isSaving,
                    modifier = Modifier.testTag("editor_redo_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Redo,
                        contentDescription = stringResource(R.string.photo_editor_redo_cd),
                        tint = if (redoStack.isNotEmpty()) PureWhite else PureWhite.copy(alpha = 0.3f),
                    )
                }

                Spacer(Modifier.weight(1f))

                // Hold-to-Compare Before / After button
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(if (isComparingOriginal) PureWhite else Color(0x33FFFFFF))
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    isComparingOriginal = true
                                    tryAwaitRelease()
                                    isComparingOriginal = false
                                },
                            )
                        }
                        .padding(10.dp)
                        .testTag("editor_compare_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Compare,
                        contentDescription = stringResource(R.string.photo_editor_compare_cd),
                        tint = if (isComparingOriginal) ObsidianCanvas else PureWhite,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Spacer(Modifier.width(4.dp))

                IconButton(
                    onClick = {
                        if (isSaving || isRunningAiEdit || isLoadingBitmap) return@IconButton
                        isSaving = true
                        saveError = null
                        scope.launch {
                            try {
                                val effectiveSourceUri = params.aiEditedBaseUriString
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { Uri.parse(it) }
                                    ?: sourceUri
                                val baked = PhotoEditorEngine.renderEditedBitmapToCache(
                                    context = context,
                                    sourceUri = effectiveSourceUri,
                                    params = params,
                                )
                                val exported = com.example.data.BrandedMediaExporter.exportWatermarkedPhoto(
                                    context = context,
                                    imageSource = baked.uri.toString(),
                                    username = currentUsername,
                                    includeWatermark = true,
                                )
                                exported.onSuccess { file ->
                                    com.example.data.BrandedMediaExporter.shareFileExternally(
                                        context = context,
                                        file = file,
                                        mimeType = "image/jpeg",
                                        caption = "Edited on Monogram • @$currentUsername",
                                    )
                                }.onFailure { err ->
                                    saveError = err.message ?: "Could not share watermarked photo."
                                }
                            } catch (e: Exception) {
                                saveError = e.message ?: "Could not share photo."
                            } finally {
                                isSaving = false
                            }
                        }
                    },
                    enabled = !isSaving && !isLoadingBitmap && !isRunningAiEdit,
                    modifier = Modifier.testTag("editor_share_watermarked_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Share,
                        contentDescription = stringResource(R.string.photo_editor_share_cta),
                        tint = PureWhite,
                    )
                }

                IconButton(
                    onClick = ::performReset,
                    enabled = params.hasAnyEdits && !isSaving,
                    modifier = Modifier.testTag("editor_reset_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.photo_editor_reset),
                        tint = if (params.hasAnyEdits) PureWhite else PureWhite.copy(alpha = 0.3f),
                    )
                }

                Spacer(Modifier.width(4.dp))

                val canApply = !isSaving && !isLoadingBitmap && !isRunningAiEdit
                Surface(
                    onClick = {
                        if (isSaving || isRunningAiEdit) return@Surface
                        isSaving = true
                        saveError = null
                        scope.launch {
                            try {
                                val effectiveSourceUri = params.aiEditedBaseUriString
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { Uri.parse(it) }
                                    ?: sourceUri
                                val baked = PhotoEditorEngine.renderEditedBitmapToCache(
                                    context = context,
                                    sourceUri = effectiveSourceUri,
                                    params = params,
                                )
                                onApply(baked, params)
                            } catch (e: Exception) {
                                saveError = e.message ?: "Failed to render edited photo."
                            } finally {
                                isSaving = false
                            }
                        }
                    },
                    enabled = canApply,
                    shape = RoundedCornerShape(999.dp),
                    color = if (canApply) Color(0x36FFFFFF) else Color(0x16FFFFFF),
                    contentColor = if (canApply) PureWhite else PureWhite.copy(alpha = 0.45f),
                    border = BorderStroke(
                        width = 1.25.dp,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                PureWhite.copy(alpha = 0.88f),
                                extendedColors.liquidCausticCool,
                                PureWhite.copy(alpha = 0.56f),
                            ),
                        ),
                    ),
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("editor_apply_button"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = PureWhite,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.photo_editor_apply),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            // Center Interactive Live Preview Canvas
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                val bmp = previewBitmap
                when {
                    isLoadingBitmap -> {
                        CircularProgressIndicator(strokeWidth = 2.dp, color = PureWhite)
                    }

                    bmp == null -> {
                        Text(
                            text = "Unable to load photo preview.",
                            color = PureWhite.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }

                    else -> {
                        val effectiveParams = if (isComparingOriginal) PhotoEditParams() else params
                        val colorMatrixValues = remember(effectiveParams) {
                            PhotoEditorEngine.buildColorMatrixValues(effectiveParams)
                        }
                        val orientedPreviewBmp = remember(
                            bmp,
                            effectiveParams.rotationSteps90,
                            effectiveParams.flipHorizontal,
                        ) {
                            val rot = (effectiveParams.rotationSteps90 % 4) * 90f
                            val flip = effectiveParams.flipHorizontal
                            if (rot == 0f && !flip) {
                                bmp
                            } else {
                                val m = android.graphics.Matrix().apply {
                                    if (flip) postScale(-1f, 1f, bmp.width / 2f, bmp.height / 2f)
                                    if (rot != 0f) postRotate(rot, bmp.width / 2f, bmp.height / 2f)
                                }
                                Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
                            }
                        }
                        val displayAspect = remember(orientedPreviewBmp) {
                            (orientedPreviewBmp.width.toFloat() / orientedPreviewBmp.height.toFloat())
                                .coerceIn(0.45f, 2.2f)
                        }

                        BoxWithConstraints(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(displayAspect, matchHeightConstraintsFirst = true)
                                .clip(RoundedCornerShape(18.dp))
                                .border(
                                    width = 1.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.25f),
                                            Color.White.copy(alpha = 0.06f),
                                        ),
                                    ),
                                    shape = RoundedCornerShape(18.dp),
                                )
                                .background(Color(0xFF07070A))
                                .clipToBounds(),
                        ) {
                            val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                            val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                            val density = LocalDensity.current

                            // Live GPU-filtered Bitmap Preview
                            Image(
                                bitmap = orientedPreviewBmp.asImageBitmap(),
                                contentDescription = "Photo preview",
                                contentScale = ContentScale.Fit,
                                colorFilter = ColorFilter.colorMatrix(ColorMatrix(colorMatrixValues)),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        rotationZ = effectiveParams.straightenDegrees
                                    },
                            )

                            // Live Vignette + Markup Strokes + Crop Overlay Canvas
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (activeTool == PhotoEditorTool.MARKUP && !markupSubModeIsText && !isComparingOriginal) {
                                            Modifier.pointerInput(selectedInkColor, brushWidthFraction, params) {
                                                detectDragGestures(
                                                    onDragStart = { start ->
                                                        activeStrokePoints = listOf(
                                                            NormalizedPoint(
                                                                (start.x / canvasW).coerceIn(0f, 1f),
                                                                (start.y / canvasH).coerceIn(0f, 1f),
                                                            ),
                                                        )
                                                    },
                                                    onDrag = { change, _ ->
                                                        change.consume()
                                                        activeStrokePoints = activeStrokePoints + NormalizedPoint(
                                                            (change.position.x / canvasW).coerceIn(0f, 1f),
                                                            (change.position.y / canvasH).coerceIn(0f, 1f),
                                                        )
                                                    },
                                                    onDragEnd = {
                                                        if (activeStrokePoints.size >= 2) {
                                                            val added = MarkupStroke(
                                                                points = activeStrokePoints,
                                                                colorArgb = selectedInkColor,
                                                                strokeWidthFraction = brushWidthFraction,
                                                            )
                                                            commitParams(params.copy(strokes = params.strokes + added))
                                                        }
                                                        activeStrokePoints = emptyList()
                                                    },
                                                    onDragCancel = {
                                                        activeStrokePoints = emptyList()
                                                    },
                                                )
                                            }
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                // Vignette overlay
                                if (effectiveParams.vignette > 0.01f) {
                                    drawRect(
                                        brush = Brush.radialGradient(
                                            colorStops = arrayOf(
                                                0.45f to Color.Transparent,
                                                1f to Color.Black.copy(alpha = effectiveParams.vignette.coerceIn(0f, 0.9f)),
                                            ),
                                            center = Offset(size.width / 2f, size.height / 2f),
                                            radius = maxOf(size.width, size.height) * 0.72f,
                                        ),
                                    )
                                }

                                // Existing strokes + active stroke
                                val allStrokes = effectiveParams.strokes + if (activeStrokePoints.isNotEmpty()) {
                                    listOf(
                                        MarkupStroke(
                                            points = activeStrokePoints,
                                            colorArgb = selectedInkColor,
                                            strokeWidthFraction = brushWidthFraction,
                                        ),
                                    )
                                } else {
                                    emptyList()
                                }
                                val minDim = minOf(size.width, size.height)
                                for (stroke in allStrokes) {
                                    if (stroke.points.isEmpty()) continue
                                    val path = Path()
                                    val first = stroke.points.first()
                                    path.moveTo(first.x * size.width, first.y * size.height)
                                    for (i in 1 until stroke.points.size) {
                                        val p = stroke.points[i]
                                        path.lineTo(p.x * size.width, p.y * size.height)
                                    }
                                    drawPath(
                                        path = path,
                                        color = Color(stroke.colorArgb),
                                        style = Stroke(
                                            width = (stroke.strokeWidthFraction * minDim).coerceAtLeast(3f),
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round,
                                        ),
                                    )
                                }

                                // Crop frame mask & rule-of-thirds grid
                                val crop = effectiveParams.cropRect
                                if (!crop.isFull || activeTool == PhotoEditorTool.CROP) {
                                    val l = crop.left * size.width
                                    val t = crop.top * size.height
                                    val r = crop.right * size.width
                                    val b = crop.bottom * size.height
                                    val maskAlpha = if (activeTool == PhotoEditorTool.CROP) 0.58f else 0.78f

                                    // Dim regions outside active crop rect
                                    drawRect(Color.Black.copy(alpha = maskAlpha), Offset.Zero, Size(size.width, t))
                                    drawRect(Color.Black.copy(alpha = maskAlpha), Offset(0f, b), Size(size.width, size.height - b))
                                    drawRect(Color.Black.copy(alpha = maskAlpha), Offset(0f, t), Size(l, b - t))
                                    drawRect(Color.Black.copy(alpha = maskAlpha), Offset(r, t), Size(size.width - r, b - t))

                                    if (activeTool == PhotoEditorTool.CROP) {
                                        drawRect(
                                            color = PureWhite,
                                            topLeft = Offset(l, t),
                                            size = Size(r - l, b - t),
                                            style = Stroke(width = 2.dp.toPx()),
                                        )
                                        // Rule-of-thirds hairlines
                                        val thirdW = (r - l) / 3f
                                        val thirdH = (b - t) / 3f
                                        for (i in 1..2) {
                                            drawLine(
                                                color = PureWhite.copy(alpha = 0.4f),
                                                start = Offset(l + thirdW * i, t),
                                                end = Offset(l + thirdW * i, b),
                                                strokeWidth = 1.dp.toPx(),
                                            )
                                            drawLine(
                                                color = PureWhite.copy(alpha = 0.4f),
                                                start = Offset(l, t + thirdH * i),
                                                end = Offset(r, t + thirdH * i),
                                                strokeWidth = 1.dp.toPx(),
                                            )
                                        }
                                    }
                                }
                            }

                            // Draggable Text Stickers Overlay
                            if (!isComparingOriginal) {
                                effectiveParams.textOverlays.forEach { sticker ->
                                    val isSelected = selectedStickerId == sticker.id
                                    val pxX = (sticker.x * canvasW).roundToInt()
                                    val pxY = (sticker.y * canvasH).roundToInt()
                                    val stickerTextSize = with(density) { (18f * sticker.scale).sp }

                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .offset { IntOffset(pxX, pxY) }
                                            .graphicsLayer {
                                                translationX = -size.width / 2f
                                                translationY = -size.height / 2f
                                            }
                                            .pointerInput(sticker.id, params.textOverlays) {
                                                detectDragGestures { change, dragAmount ->
                                                    change.consume()
                                                    selectedStickerId = sticker.id
                                                    val updated = params.textOverlays.map { item ->
                                                        if (item.id == sticker.id) {
                                                            item.copy(
                                                                x = (item.x + dragAmount.x / canvasW).coerceIn(0.08f, 0.92f),
                                                                y = (item.y + dragAmount.y / canvasH).coerceIn(0.08f, 0.92f),
                                                            )
                                                        } else {
                                                            item
                                                        }
                                                    }
                                                    params = params.copy(textOverlays = updated)
                                                }
                                            }
                                            .clickable {
                                                selectedStickerId = if (isSelected) null else sticker.id
                                            },
                                    ) {
                                        val bgColor = when (sticker.style) {
                                            StickerStyle.GLASS_PILL -> Color(0xBF0E0E14)
                                            StickerStyle.MONO_BOLD -> Color(0xEB000000)
                                            StickerStyle.MINIMAL_SHADOW -> Color.Transparent
                                        }
                                        val pillShape = if (sticker.style == StickerStyle.GLASS_PILL) {
                                            RoundedCornerShape(999.dp)
                                        } else {
                                            RoundedCornerShape(8.dp)
                                        }
                                        Surface(
                                            color = bgColor,
                                            shape = pillShape,
                                            border = when {
                                                isSelected -> BorderStroke(1.5.dp, CrimsonAccent)
                                                sticker.style != StickerStyle.MINIMAL_SHADOW ->
                                                    BorderStroke(1.dp, Color.White.copy(alpha = 0.4f))
                                                else -> null
                                            },
                                        ) {
                                            Text(
                                                text = sticker.text,
                                                color = Color(sticker.colorArgb),
                                                fontSize = stickerTextSize,
                                                fontFamily = SpaceGroteskFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            if (isComparingOriginal) {
                                Surface(
                                    color = Color(0xCC000000),
                                    contentColor = PureWhite,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = 12.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.photo_editor_original_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    )
                                }
                            } else if (!params.aiEditedBaseUriString.isNullOrBlank()) {
                                MonogramGlassPill(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(10.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoFixHigh,
                                        contentDescription = null,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.photo_editor_ai_badge),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }

                            if (isRunningAiEdit) {
                                LiquidGlassShimmerCard(
                                    shape = RoundedCornerShape(18.dp),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .testTag("editor_ai_loading_overlay"),
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(20.dp),
                                    ) {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = PureWhite,
                                            modifier = Modifier.size(28.dp),
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        Text(
                                            text = stringResource(R.string.photo_editor_ai_working),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = PureWhite,
                                            textAlign = TextAlign.Center,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!saveError.isNullOrBlank()) {
                Text(
                    text = saveError.orEmpty(),
                    color = CrimsonAccent,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            // Bottom Clear Liquid Glass Studio Tool Dock (extends cleanly under system navigation bar)
            MonogramGlassCard(
                elevated = true,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                shadowElevation = 20.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(top = 14.dp, bottom = 12.dp),
                ) {
                    // Active Tool Panel
                    AnimatedContent(
                        targetState = activeTool,
                        label = "editorToolPanel",
                    ) { tool ->
                        when (tool) {
                            PhotoEditorTool.FILTERS -> {
                                FiltersToolPanel(
                                    previewBitmap = previewBitmap,
                                    params = params,
                                    onSelectFilter = { preset ->
                                        commitParams(params.copy(filterPreset = preset))
                                    },
                                    onIntensityChange = { intensity ->
                                        params = params.copy(filterIntensity = intensity)
                                    },
                                )
                            }

                            PhotoEditorTool.ADJUST -> {
                                AdjustToolPanel(
                                    params = params,
                                    selectedMetric = selectedMetric,
                                    onSelectMetric = { selectedMetric = it },
                                    onValueChange = { metric, value ->
                                        params = params.withMetricValue(metric, value)
                                    },
                                    onValueCommit = {
                                        // Undo snapshot already safe via reset or previous value
                                    },
                                )
                            }

                            PhotoEditorTool.CROP -> {
                                CropToolPanel(
                                    params = params,
                                    imageWidth = previewBitmap?.width ?: 1000,
                                    imageHeight = previewBitmap?.height ?: 1000,
                                    onRotateLeft = {
                                        commitParams(
                                            params.copy(rotationSteps90 = (params.rotationSteps90 + 3) % 4),
                                        )
                                    },
                                    onRotateRight = {
                                        commitParams(
                                            params.copy(rotationSteps90 = (params.rotationSteps90 + 1) % 4),
                                        )
                                    },
                                    onFlipHorizontal = {
                                        commitParams(params.copy(flipHorizontal = !params.flipHorizontal))
                                    },
                                    onSelectAspect = { aspect ->
                                        val rect = PhotoEditorEngine.computeAspectCropRect(
                                            imageWidth = previewBitmap?.width ?: 1000,
                                            imageHeight = previewBitmap?.height ?: 1000,
                                            rotationSteps90 = params.rotationSteps90,
                                            targetAspect = aspect.ratio,
                                        )
                                        commitParams(
                                            params.copy(aspectPreset = aspect, cropRect = rect),
                                        )
                                    },
                                    onStraightenChange = { deg ->
                                        params = params.copy(straightenDegrees = deg)
                                    },
                                )
                            }

                            PhotoEditorTool.MARKUP -> {
                                MarkupToolPanel(
                                    isTextMode = markupSubModeIsText,
                                    selectedInkColor = selectedInkColor,
                                    brushWidthFraction = brushWidthFraction,
                                    hasStrokes = params.strokes.isNotEmpty(),
                                    selectedSticker = params.textOverlays.firstOrNull { it.id == selectedStickerId },
                                    onToggleTextMode = { markupSubModeIsText = it },
                                    onSelectInkColor = { selectedInkColor = it },
                                    onBrushWidthChange = { brushWidthFraction = it },
                                    onUndoStroke = {
                                        if (params.strokes.isNotEmpty()) {
                                            commitParams(params.copy(strokes = params.strokes.dropLast(1)))
                                        }
                                    },
                                    onAddTextClick = {
                                        newTextDraft = ""
                                        showAddTextDialog = true
                                    },
                                    onDeleteSelectedSticker = {
                                        val targetId = selectedStickerId ?: return@MarkupToolPanel
                                        commitParams(
                                            params.copy(
                                                textOverlays = params.textOverlays.filterNot { it.id == targetId },
                                            ),
                                        )
                                        selectedStickerId = null
                                    },
                                )
                            }

                            PhotoEditorTool.AI_EDIT -> {
                                AiEditToolPanel(
                                    prompt = aiPromptDraft,
                                    isBusy = isRunningAiEdit,
                                    canRun = aiStudioRepository != null && previewBitmap != null,
                                    onPromptChanged = {
                                        aiPromptDraft = it.take(400)
                                        saveError = null
                                    },
                                    onSelectPreset = { preset ->
                                        aiPromptDraft = preset.instruction
                                        saveError = null
                                    },
                                    onRunAiEdit = {
                                        val repo = aiStudioRepository ?: return@AiEditToolPanel
                                        val targetBmp = aiEditedBitmap ?: originalBitmap ?: return@AiEditToolPanel
                                        val cleanPrompt = aiPromptDraft.trim()
                                        if (cleanPrompt.length < 2) {
                                            saveError = "Describe your AI edit or pick a preset first."
                                            return@AiEditToolPanel
                                        }
                                        if (isRunningAiEdit) return@AiEditToolPanel
                                        isRunningAiEdit = true
                                        saveError = null
                                        scope.launch {
                                            when (
                                                val res = repo.editBitmap(
                                                    sourceBitmap = targetBmp,
                                                    prompt = cleanPrompt,
                                                    steps = 4,
                                                )
                                            ) {
                                                is AppResult.Success -> {
                                                    commitParams(
                                                        params.copy(
                                                            aiEditedBaseUriString = res.data.uri.toString(),
                                                            aiEditPrompt = cleanPrompt,
                                                        ),
                                                    )
                                                }
                                                is AppResult.Error -> {
                                                    saveError = res.message
                                                }
                                            }
                                            isRunningAiEdit = false
                                        }
                                    },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // Bottom 5-Tab Liquid Glass Switcher
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                    ) {
                        EditorToolTab(
                            icon = Icons.Filled.AutoAwesome,
                            label = stringResource(R.string.photo_editor_tab_filters),
                            selected = activeTool == PhotoEditorTool.FILTERS,
                            onClick = { activeTool = PhotoEditorTool.FILTERS },
                            testTag = "editor_tab_filters",
                        )
                        EditorToolTab(
                            icon = Icons.Filled.Tune,
                            label = stringResource(R.string.photo_editor_tab_adjust),
                            selected = activeTool == PhotoEditorTool.ADJUST,
                            onClick = { activeTool = PhotoEditorTool.ADJUST },
                            testTag = "editor_tab_adjust",
                        )
                        EditorToolTab(
                            icon = Icons.Filled.Crop,
                            label = stringResource(R.string.photo_editor_tab_crop),
                            selected = activeTool == PhotoEditorTool.CROP,
                            onClick = { activeTool = PhotoEditorTool.CROP },
                            testTag = "editor_tab_crop",
                        )
                        EditorToolTab(
                            icon = Icons.Filled.Brush,
                            label = stringResource(R.string.photo_editor_tab_markup),
                            selected = activeTool == PhotoEditorTool.MARKUP,
                            onClick = { activeTool = PhotoEditorTool.MARKUP },
                            testTag = "editor_tab_markup",
                        )
                        if (aiStudioRepository != null) {
                            EditorToolTab(
                                icon = Icons.Filled.AutoFixHigh,
                                label = stringResource(R.string.photo_editor_tab_ai_edit),
                                selected = activeTool == PhotoEditorTool.AI_EDIT,
                                onClick = { activeTool = PhotoEditorTool.AI_EDIT },
                                testTag = "editor_tab_ai_edit",
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddTextDialog) {
        AlertDialog(
            onDismissRequest = { showAddTextDialog = false },
            title = { Text(stringResource(R.string.photo_editor_add_text)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = newTextDraft,
                        onValueChange = { newTextDraft = it.take(40) },
                        label = { Text("Sticker text") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("editor_text_sticker_input"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StickerStyle.entries.forEach { style ->
                            MonogramGlassPill(
                                selected = newTextStyle == style,
                                onClick = { newTextStyle = style },
                            ) {
                                Text(style.label, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = newTextDraft.trim()
                        if (cleaned.isNotEmpty()) {
                            val sticker = TextOverlayItem(
                                id = UUID.randomUUID().toString(),
                                text = cleaned,
                                colorArgb = selectedInkColor,
                                style = newTextStyle,
                            )
                            commitParams(params.copy(textOverlays = params.textOverlays + sticker))
                            selectedStickerId = sticker.id
                        }
                        showAddTextDialog = false
                    },
                    modifier = Modifier.testTag("editor_text_sticker_confirm"),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddTextDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun FiltersToolPanel(
    previewBitmap: Bitmap?,
    params: PhotoEditParams,
    onSelectFilter: (PhotoFilterPreset) -> Unit,
    onIntensityChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(PhotoFilterPreset.entries, key = { it.name }) { preset ->
                val selected = params.filterPreset == preset
                val filterValues = remember(preset) {
                    PhotoEditorEngine.buildColorMatrixValues(
                        params = PhotoEditParams(filterPreset = preset, filterIntensity = 1f),
                        overridePreset = preset,
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectFilter(preset) }
                        .padding(vertical = 2.dp)
                        .testTag("editor_filter_${preset.name.lowercase()}"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) PureWhite else Color.White.copy(alpha = 0.2f),
                                shape = RoundedCornerShape(12.dp),
                            )
                            .background(Color(0xFF14141B)),
                    ) {
                        if (previewBitmap != null) {
                            Image(
                                bitmap = previewBitmap.asImageBitmap(),
                                contentDescription = preset.label,
                                contentScale = ContentScale.Crop,
                                colorFilter = ColorFilter.colorMatrix(ColorMatrix(filterValues)),
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) PureWhite else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        if (params.filterPreset != PhotoFilterPreset.ORIGINAL) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(R.string.photo_editor_intensity),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                Slider(
                    value = params.filterIntensity,
                    onValueChange = onIntensityChange,
                    valueRange = 0f..1f,
                    colors = SliderDefaults.colors(
                        thumbColor = PureWhite,
                        activeTrackColor = PureWhite,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "${(params.filterIntensity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = PureWhite,
                )
            }
        }
    }
}

@Composable
private fun AdjustToolPanel(
    params: PhotoEditParams,
    selectedMetric: AdjustMetric,
    onSelectMetric: (AdjustMetric) -> Unit,
    onValueChange: (AdjustMetric, Float) -> Unit,
    onValueCommit: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(AdjustMetric.entries, key = { it.name }) { metric ->
                val active = selectedMetric == metric
                val currentVal = params.metricValue(metric)
                val changed = kotlin.math.abs(currentVal - metric.defaultValue) > 0.01f
                MonogramGlassPill(
                    selected = active,
                    onClick = { onSelectMetric(metric) },
                    modifier = Modifier.testTag("editor_adjust_${metric.name.lowercase()}"),
                ) {
                    Text(
                        text = if (changed) "${metric.label} •" else metric.label,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        val currentVal = params.metricValue(selectedMetric)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = selectedMetric.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.width(82.dp),
            )
            Slider(
                value = currentVal,
                onValueChange = { onValueChange(selectedMetric, it) },
                onValueChangeFinished = onValueCommit,
                valueRange = selectedMetric.min..selectedMetric.max,
                colors = SliderDefaults.colors(
                    thumbColor = PureWhite,
                    activeTrackColor = PureWhite,
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatMetricValue(selectedMetric, currentVal),
                style = MaterialTheme.typography.labelSmall,
                color = PureWhite,
                modifier = Modifier.width(44.dp),
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
private fun CropToolPanel(
    params: PhotoEditParams,
    imageWidth: Int,
    imageHeight: Int,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onFlipHorizontal: () -> Unit,
    onSelectAspect: (CropAspectPreset) -> Unit,
    onStraightenChange: (Float) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(CropAspectPreset.entries, key = { it.name }) { preset ->
                MonogramGlassPill(
                    selected = params.aspectPreset == preset,
                    onClick = { onSelectAspect(preset) },
                    modifier = Modifier.testTag("editor_crop_${preset.name.lowercase()}"),
                ) {
                    Text(preset.label, style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            MonogramGlassPill(
                onClick = onRotateLeft,
                modifier = Modifier.testTag("editor_rotate_left"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.RotateLeft,
                    contentDescription = stringResource(R.string.photo_editor_rotate_left_cd),
                    modifier = Modifier.size(18.dp),
                )
            }
            MonogramGlassPill(
                onClick = onRotateRight,
                modifier = Modifier.testTag("editor_rotate_right"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.RotateRight,
                    contentDescription = stringResource(R.string.photo_editor_rotate_right_cd),
                    modifier = Modifier.size(18.dp),
                )
            }
            MonogramGlassPill(
                selected = params.flipHorizontal,
                onClick = onFlipHorizontal,
                modifier = Modifier.testTag("editor_flip_horizontal"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Flip,
                    contentDescription = stringResource(R.string.photo_editor_flip_cd),
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(4.dp))
            Slider(
                value = params.straightenDegrees,
                onValueChange = onStraightenChange,
                valueRange = -45f..45f,
                colors = SliderDefaults.colors(
                    thumbColor = PureWhite,
                    activeTrackColor = PureWhite,
                ),
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "${params.straightenDegrees.roundToInt()}°",
                style = MaterialTheme.typography.labelSmall,
                color = PureWhite,
                modifier = Modifier.width(34.dp),
                textAlign = TextAlign.End,
            )
        }
    }
}

@Composable
private fun MarkupToolPanel(
    isTextMode: Boolean,
    selectedInkColor: Long,
    brushWidthFraction: Float,
    hasStrokes: Boolean,
    selectedSticker: TextOverlayItem?,
    onToggleTextMode: (Boolean) -> Unit,
    onSelectInkColor: (Long) -> Unit,
    onBrushWidthChange: (Float) -> Unit,
    onUndoStroke: () -> Unit,
    onAddTextClick: () -> Unit,
    onDeleteSelectedSticker: () -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            MonogramGlassPill(
                selected = !isTextMode,
                onClick = { onToggleTextMode(false) },
                modifier = Modifier.testTag("editor_markup_draw_mode"),
            ) {
                Icon(Icons.Filled.Brush, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(stringResource(R.string.photo_editor_draw_mode), style = MaterialTheme.typography.labelMedium)
            }
            MonogramGlassPill(
                selected = isTextMode,
                onClick = { onToggleTextMode(true) },
                modifier = Modifier.testTag("editor_markup_text_mode"),
            ) {
                Icon(Icons.Filled.TextFields, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(5.dp))
                Text(stringResource(R.string.photo_editor_text_mode), style = MaterialTheme.typography.labelMedium)
            }

            Spacer(Modifier.weight(1f))

            if (!isTextMode && hasStrokes) {
                MonogramGlassPill(
                    onClick = onUndoStroke,
                    modifier = Modifier.testTag("editor_undo_stroke_button"),
                ) {
                    Text(stringResource(R.string.photo_editor_undo_stroke), style = MaterialTheme.typography.labelSmall)
                }
            } else if (isTextMode) {
                MonogramGlassPill(
                    onClick = onAddTextClick,
                    modifier = Modifier.testTag("editor_add_text_button"),
                ) {
                    Text(stringResource(R.string.photo_editor_add_text), style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // Ink color palette row + Brush size or sticker delete
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            EditorInkPalette.forEach { argb ->
                val selected = selectedInkColor == argb
                Box(
                    modifier = Modifier
                        .size(if (selected) 28.dp else 24.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) PureWhite else Color.White.copy(alpha = 0.4f),
                            shape = CircleShape,
                        )
                        .clickable { onSelectInkColor(argb) },
                )
            }

            Spacer(Modifier.weight(1f))

            if (!isTextMode) {
                Slider(
                    value = brushWidthFraction,
                    onValueChange = onBrushWidthChange,
                    valueRange = 0.005f..0.03f,
                    colors = SliderDefaults.colors(
                        thumbColor = PureWhite,
                        activeTrackColor = PureWhite,
                    ),
                    modifier = Modifier.width(108.dp),
                )
            } else if (selectedSticker != null) {
                MonogramGlassPill(
                    onClick = onDeleteSelectedSticker,
                    accentColor = CrimsonAccent,
                    selected = true,
                    modifier = Modifier.testTag("editor_delete_sticker_button"),
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete sticker", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

@Composable
private fun AiEditToolPanel(
    prompt: String,
    isBusy: Boolean,
    canRun: Boolean,
    onPromptChanged: (String) -> Unit,
    onSelectPreset: (AiEditPreset) -> Unit,
    onRunAiEdit: () -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp),
    ) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
        ) {
            items(AiEditPreset.entries, key = { it.name }) { preset ->
                MonogramGlassPill(
                    selected = prompt == preset.instruction,
                    onClick = { if (!isBusy) onSelectPreset(preset) },
                    modifier = Modifier.testTag("editor_ai_preset_${preset.name.lowercase()}"),
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            OutlinedTextField(
                value = prompt,
                onValueChange = onPromptChanged,
                placeholder = {
                    Text(
                        text = stringResource(R.string.photo_editor_ai_prompt_hint),
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                enabled = !isBusy,
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("editor_ai_prompt_input"),
            )

            val canClickRun = canRun && !isBusy && prompt.trim().length >= 2
            val extendedColors = LocalMonogramColors.current
            Surface(
                onClick = onRunAiEdit,
                enabled = canClickRun,
                shape = RoundedCornerShape(999.dp),
                color = if (canClickRun) Color(0x36FFFFFF) else Color(0x16FFFFFF),
                contentColor = if (canClickRun) PureWhite else PureWhite.copy(alpha = 0.45f),
                border = BorderStroke(
                    width = if (canClickRun) 1.3.dp else 1.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            PureWhite.copy(alpha = if (canClickRun) 0.90f else 0.30f),
                            extendedColors.liquidCausticCool,
                            PureWhite.copy(alpha = if (canClickRun) 0.60f else 0.20f),
                        ),
                    ),
                ),
                modifier = Modifier
                    .height(52.dp)
                    .testTag("editor_ai_run_button"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = PureWhite,
                            modifier = Modifier.size(16.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AutoFixHigh,
                            contentDescription = null,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.photo_editor_ai_run_cta),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorToolTab(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    val tint = if (selected) PureWhite else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .testTag(testTag),
    ) {
        LiquidGlassIconBadge(
            icon = icon,
            contentDescription = label,
            size = 38.dp,
            iconSize = 18.dp,
            selected = selected,
            shape = RoundedCornerShape(13.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

private fun formatMetricValue(metric: AdjustMetric, value: Float): String = when (metric) {
    AdjustMetric.BRIGHTNESS -> "${(value * 100).roundToInt()}"
    AdjustMetric.CONTRAST, AdjustMetric.SATURATION -> "${((value - 1f) * 100).roundToInt()}"
    AdjustMetric.WARMTH, AdjustMetric.FADE, AdjustMetric.VIGNETTE -> "${(value * 100).roundToInt()}"
}
