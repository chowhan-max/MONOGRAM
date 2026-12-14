package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.VoiceRecorderHelper
import com.example.domain.CreateContentMode
import com.example.domain.MediaType
import com.example.domain.PostItem
import com.example.ui.components.TimeCapsuleConfigCard
import com.example.ui.components.AutoDmConfigCard
import com.example.domain.StegoLayerType
import com.example.domain.ThemeMode
import com.example.domain.TimeFormatters
import com.example.ui.aistudio.AiPhotoStudioOverlay
import com.example.ui.components.AiDirectorOverlay
import com.example.ui.components.LiquidGlassIconBadge
import com.example.ui.components.LiquidThemeModePill
import com.example.ui.components.MonogramGlassButton
import com.example.ui.components.MonogramGlassCard
import com.example.ui.components.MonogramGlassPill
import com.example.ui.components.MonogramGlassTopBar
import com.example.ui.components.ProfileGlassSwitch
import com.example.ui.components.StandaloneVideoPlayer
import com.example.ui.components.VideoOptimizationPanel
import com.example.ui.components.VideoPipelineProgressCard
import com.example.ui.photoeditor.PhotoEditParams
import com.example.ui.photoeditor.PhotoEditorEngine
import com.example.ui.photoeditor.PhotoEditorOverlay
import com.example.ui.photoeditor.PhotoFilterPreset
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.viewmodel.CreatePostViewModel
import java.io.File

private enum class PendingCameraAction {
    NONE,
    PHOTO,
    VIDEO,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePostScreen(
    viewModel: CreatePostViewModel,
    onPostPublished: (PostItem) -> Unit,
    onStoryPublished: () -> Unit,
    modifier: Modifier = Modifier,
    themeMode: ThemeMode = ThemeMode.DARK,
    onToggleTheme: (() -> Unit)? = null,
    onOpenOfflineMesh: (() -> Unit)? = null,
    autoOpenAiDirector: Boolean = false,
    onConsumeAutoOpenAiDirector: () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val directorState by viewModel.aiDirectorState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val extendedColors = LocalMonogramColors.current
    val isLight = themeMode == ThemeMode.LIGHT

    var pendingPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingVideoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraAction by remember { mutableStateOf(PendingCameraAction.NONE) }
    var editingSlideIndex by remember { mutableStateOf<Int?>(null) }
    var isApplyingQuickFilter by remember { mutableStateOf(false) }
    var showAiStudio by remember { mutableStateOf(false) }
    var showAiDirector by remember { mutableStateOf(false) }

    LaunchedEffect(autoOpenAiDirector) {
        if (autoOpenAiDirector) {
            viewModel.prefillAiDirectorFromDraft()
            showAiDirector = true
            onConsumeAutoOpenAiDirector()
        }
    }

    fun createCaptureUri(prefix: String, extension: String): Uri {
        val dir = File(context.cacheDir, "captures").apply { mkdirs() }
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}.$extension")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) viewModel.onMediaSelected(uri)
    }

    val multiMediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.onMultipleMediaSelected(uris, append = true)
        }
    }
    val coroutineScope = rememberCoroutineScope()

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingPhotoUri
        if (success && uri != null) {
            viewModel.onMediaSelected(uri)
        }
    }

    val captureVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = result.data?.data ?: pendingVideoUri
            if (uri != null) {
                viewModel.onMediaSelected(uri)
            }
        }
    }

    fun launchCameraPhoto() {
        val uri = createCaptureUri("photo", "jpg")
        pendingPhotoUri = uri
        takePictureLauncher.launch(uri)
    }

    fun launchCameraVideo() {
        val uri = createCaptureUri("video", "mp4")
        pendingVideoUri = uri
        val intent = Intent(MediaStore.ACTION_VIDEO_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_DURATION_LIMIT, 60)
            putExtra(MediaStore.EXTRA_VIDEO_QUALITY, 1)
            putExtra(MediaStore.EXTRA_OUTPUT, uri)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        captureVideoLauncher.launch(intent)
    }

    val cameraDeniedMsg = stringResource(R.string.create_camera_permission_denied)
    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            when (pendingCameraAction) {
                PendingCameraAction.PHOTO -> launchCameraPhoto()
                PendingCameraAction.VIDEO -> launchCameraVideo()
                PendingCameraAction.NONE -> Unit
            }
        } else {
            viewModel.setError(cameraDeniedMsg)
        }
        pendingCameraAction = PendingCameraAction.NONE
    }

    fun requestCameraAndRun(action: PendingCameraAction) {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPermission) {
            when (action) {
                PendingCameraAction.PHOTO -> launchCameraPhoto()
                PendingCameraAction.VIDEO -> launchCameraVideo()
                PendingCameraAction.NONE -> Unit
            }
        } else {
            pendingCameraAction = action
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Feature 12: Steganographic "Hidden Layer" helpers (Secret Photo Picker + Secret AAC Voice Recorder)
    val stegoVoiceRecorder = remember(context) { VoiceRecorderHelper(context) }
    var isRecordingStegoVoice by remember { mutableStateOf(false) }

    DisposableEffect(stegoVoiceRecorder) {
        onDispose { stegoVoiceRecorder.cancel() }
    }

    val stegoSecretPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            viewModel.setStegoSecretPhoto(uri)
        }
    }

    val stegoMicPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            stegoVoiceRecorder.start()
                .onSuccess { isRecordingStegoVoice = true }
                .onFailure { viewModel.setError(it.message ?: "Could not start secret voice recorder.") }
        } else {
            viewModel.setError("Microphone permission is required to record a secret voice note.")
        }
    }

    fun toggleStegoVoiceRecording() {
        if (isRecordingStegoVoice) {
            stegoVoiceRecorder.stop()
                .onSuccess { (file, durMs) ->
                    isRecordingStegoVoice = false
                    viewModel.setStegoSecretAudio(file, durMs)
                }
                .onFailure {
                    isRecordingStegoVoice = false
                    viewModel.setError(it.message ?: "Secret voice note was too short.")
                }
        } else {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) {
                stegoVoiceRecorder.start()
                    .onSuccess { isRecordingStegoVoice = true }
                    .onFailure { viewModel.setError(it.message ?: "Could not start secret voice recorder.") }
            } else {
                stegoMicPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }

    Column(
        modifier = modifier.fillMaxSize(),
    ) {
        MonogramGlassTopBar(
            title = {
                Text(
                    text = stringResource(R.string.create_title),
                    style = MaterialTheme.typography.headlineMedium,
                )
            },
            actions = {
                if (onToggleTheme != null) {
                    LiquidThemeModePill(
                        isLight = isLight,
                        onClick = onToggleTheme,
                        showIcon = false,
                        modifier = Modifier.testTag("create_theme_toggle_button"),
                    )
                }
                MonogramGlassPill(
                    onClick = { if (!state.isUploading) showAiStudio = true },
                    modifier = Modifier.testTag("create_topbar_ai_studio_pill"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = stringResource(R.string.ai_studio_cta),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
                MonogramGlassPill(
                    onClick = { if (!state.isUploading) showAiDirector = true },
                    modifier = Modifier.testTag("create_topbar_ai_director_pill"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MovieCreation,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.create_ai_cut_pill),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                }
                MonogramGlassPill(
                    activeBright = state.canSubmit,
                    enabled = state.canSubmit,
                    onClick = { viewModel.publish(onPostPublished, onStoryPublished) },
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .testTag("create_topbar_publish_button"),
                ) {
                    Text(
                        text = stringResource(R.string.create_topbar_publish),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            },
        )

        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 16.dp, vertical = 16.dp),
            ) {
                // 3D Liquid Glass Mode Selector: Post / Reel / Story (online_viewer_net (2).html)
                val modes = listOf(
                    CreateContentMode.POST to stringResource(R.string.create_mode_post),
                    CreateContentMode.REEL to stringResource(R.string.create_mode_reel),
                    CreateContentMode.STORY to stringResource(R.string.create_mode_story),
                )
                MonogramGlassCard(
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_mode_selector"),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                    ) {
                        modes.forEach { (mode, label) ->
                            val isSelected = state.contentMode == mode
                            MonogramGlassPill(
                                activeBright = isSelected,
                                enabled = !state.isUploading,
                                onClick = { viewModel.setContentMode(mode) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .testTag("create_mode_${mode.name.lowercase()}"),
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                )
                            }
                        }
                        if (onOpenOfflineMesh != null) {
                            MonogramGlassPill(
                                activeBright = false,
                                enabled = !state.isUploading,
                                onClick = onOpenOfflineMesh,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .testTag("create_mode_mesh_button"),
                            ) {
                                Text(
                                    text = stringResource(R.string.create_mode_mesh),
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Preview Canvas or Media Picker Placeholder
                val selectedItems = state.selectedItems
                val stageModeBadgeLabel = when (state.contentMode) {
                    CreateContentMode.REEL -> "Reel • 60fps"
                    CreateContentMode.STORY -> "24h Story • Depth Ready"
                    CreateContentMode.POST -> stringResource(R.string.create_stage_depth_badge)
                }
                if (selectedItems.isEmpty()) {
                    MonogramGlassCard(
                        elevated = true,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.1f),
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(24.dp),
                            ) {
                                Icon(
                                    imageVector = if (state.contentMode == CreateContentMode.REEL) {
                                        Icons.Filled.Videocam
                                    } else {
                                        Icons.Filled.PhotoLibrary
                                    },
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(44.dp),
                                )
                                Spacer(Modifier.height(14.dp))
                                Text(
                                    text = when (state.contentMode) {
                                        CreateContentMode.REEL -> "Choose or record a vertical video clip for Reels."
                                        CreateContentMode.STORY -> "Pick a photo or short video to share to your 24-hour Story."
                                        CreateContentMode.POST -> "Pick one or multiple photos & videos to combine into a single post."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.create_video_limit_note),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }

                            MonogramGlassPill(
                                onClick = {},
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(12.dp)
                                    .testTag("create_stage_mode_badge"),
                            ) {
                                Text(
                                    text = stageModeBadgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            MonogramGlassPill(
                                activeBright = true,
                                onClick = {
                                    val pickerType = if (state.contentMode == CreateContentMode.REEL) {
                                        ActivityResultContracts.PickVisualMedia.VideoOnly
                                    } else {
                                        ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                    }
                                    if (state.contentMode == CreateContentMode.POST) {
                                        multiMediaPickerLauncher.launch(PickVisualMediaRequest(pickerType))
                                    } else {
                                        photoPickerLauncher.launch(PickVisualMediaRequest(pickerType))
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(12.dp)
                                    .testTag("create_stage_upload_pill"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Upload,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = stringResource(R.string.create_stage_upload_pill),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                } else {
                    val previewAspect = when (state.contentMode) {
                        CreateContentMode.STORY, CreateContentMode.REEL -> 0.72f
                        CreateContentMode.POST -> state.aspectRatio.coerceIn(0.75f, 1.45f)
                    }
                    val previewPagerState = rememberPagerState(pageCount = { selectedItems.size })

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(previewAspect)
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        HorizontalPager(
                            state = previewPagerState,
                            key = { idx -> "${selectedItems[idx].uri}_$idx" },
                            modifier = Modifier.fillMaxSize(),
                        ) { page ->
                            val slide = selectedItems[page]
                            Box(modifier = Modifier.fillMaxSize()) {
                                if (slide.mediaType == MediaType.VIDEO) {
                                    StandaloneVideoPlayer(
                                        mediaUri = slide.uri,
                                        showControls = false,
                                        initiallyMuted = true,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    if (slide.durationMs > 0L) {
                                        Surface(
                                            color = extendedColors.badgeBg,
                                            contentColor = extendedColors.badgeFg,
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .align(Alignment.TopStart)
                                                .padding(12.dp),
                                        ) {
                                            Text(
                                                text = TimeFormatters.formatDuration(slide.durationMs),
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                } else {
                                    AsyncImage(
                                        model = slide.uri,
                                        contentDescription = "Selected photo ${page + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }

                        if (selectedItems.size > 1) {
                            Surface(
                                color = extendedColors.badgeBg,
                                contentColor = extendedColors.badgeFg,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(12.dp)
                                    .testTag("create_carousel_counter"),
                            ) {
                                Text(
                                    text = "${previewPagerState.currentPage + 1} / ${selectedItems.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }

                        val activeIndex = previewPagerState.currentPage.coerceIn(0, selectedItems.lastIndex)
                        val activeSlide = selectedItems[activeIndex]
                        if (activeSlide.mediaType == MediaType.IMAGE && !state.isUploading) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(10.dp),
                            ) {
                                if (activeSlide.isEdited) {
                                    MonogramGlassPill(
                                        onClick = { viewModel.revertPhotoEdit(activeIndex) },
                                        modifier = Modifier.testTag("create_revert_photo_button"),
                                    ) {
                                        Text(
                                            text = stringResource(R.string.photo_editor_revert_cta),
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                }
                                MonogramGlassPill(
                                    onClick = { editingSlideIndex = activeIndex },
                                    modifier = Modifier.testTag("create_edit_photo_button"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoFixHigh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (activeSlide.isEdited) {
                                            stringResource(R.string.photo_editor_edited_badge)
                                        } else {
                                            stringResource(R.string.photo_editor_edit_cta)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                }
                            }
                        }

                        if (state.gyroDepthEnabled && activeSlide.mediaType == MediaType.IMAGE) {
                            MonogramGlassPill(
                                onClick = {},
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 5.dp),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(12.dp)
                                    .testTag("create_stage_mode_badge"),
                            ) {
                                Text(
                                    text = stageModeBadgeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }

                        if (!state.isUploading) {
                            IconButton(
                                onClick = {
                                    if (selectedItems.size == 1) {
                                        viewModel.clearSelectedMedia()
                                    } else {
                                        viewModel.removeMediaAt(previewPagerState.currentPage)
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(8.dp)
                                    .background(extendedColors.badgeBg, RoundedCornerShape(24.dp))
                                    .testTag("create_clear_media_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Remove selected media",
                                    tint = extendedColors.badgeFg,
                                )
                            }
                        }
                    }

                    // Inline Quick Filter Pills (Original / Obsidian / Neon / Crystal / Noir)
                    val activeSlideForFilters = selectedItems.getOrNull(previewPagerState.currentPage)
                    if (activeSlideForFilters?.mediaType == MediaType.IMAGE && !state.isUploading) {
                        val activeSlideIdx = previewPagerState.currentPage.coerceIn(0, selectedItems.lastIndex)
                        val activeFilterPreset = activeSlideForFilters.editParams?.filterPreset ?: PhotoFilterPreset.ORIGINAL
                        val quickFilters = listOf(
                            PhotoFilterPreset.ORIGINAL to "Original",
                            PhotoFilterPreset.OBSIDIAN to "Obsidian",
                            PhotoFilterPreset.VIVID to "Neon",
                            PhotoFilterPreset.CHROME to "Crystal",
                            PhotoFilterPreset.NOIR to "Noir",
                        )
                        Spacer(Modifier.height(10.dp))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("create_quick_filters_row"),
                        ) {
                            items(quickFilters.size) { i ->
                                val (preset, displayLabel) = quickFilters[i]
                                val selected = activeFilterPreset == preset
                                MonogramGlassPill(
                                    activeBright = selected,
                                    enabled = !isApplyingQuickFilter,
                                    onClick = {
                                        val currentParams = activeSlideForFilters.editParams ?: PhotoEditParams()
                                        val nextParams = currentParams.copy(filterPreset = preset)
                                        if (!nextParams.hasAnyEdits) {
                                            viewModel.revertPhotoEdit(activeSlideIdx)
                                        } else {
                                            coroutineScope.launch {
                                                isApplyingQuickFilter = true
                                                runCatching {
                                                    PhotoEditorEngine.renderEditedBitmapToCache(
                                                        context = context,
                                                        sourceUri = activeSlideForFilters.originalUri,
                                                        params = nextParams,
                                                    )
                                                }.onSuccess { baked ->
                                                    viewModel.applyPhotoEdit(
                                                        index = activeSlideIdx,
                                                        editedUri = baked.uri,
                                                        params = nextParams,
                                                        updatedAspectRatio = baked.aspectRatio,
                                                    )
                                                }
                                                isApplyingQuickFilter = false
                                            }
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 13.dp, vertical = 7.dp),
                                    modifier = Modifier.testTag("create_quick_filter_${preset.name.lowercase()}"),
                                ) {
                                    Text(
                                        text = displayLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    )
                                }
                            }
                        }
                    }

                    // Multi-media carousel management strip (reorder / remove / add more)
                    if (state.contentMode == CreateContentMode.POST && !state.isUploading) {
                        Spacer(Modifier.height(10.dp))
                        val currentSlideIndex = previewPagerState.currentPage.coerceIn(0, selectedItems.lastIndex)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "${selectedItems.size} item${if (selectedItems.size == 1) "" else "s"} selected",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (selectedItems.size > 1) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(
                                        onClick = {
                                            if (currentSlideIndex > 0) {
                                                viewModel.moveMediaItem(currentSlideIndex, currentSlideIndex - 1)
                                                coroutineScope.launch {
                                                    previewPagerState.animateScrollToPage(currentSlideIndex - 1)
                                                }
                                            }
                                        },
                                        enabled = currentSlideIndex > 0,
                                        modifier = Modifier.testTag("create_move_slide_left"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Move slide left",
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            if (currentSlideIndex < selectedItems.lastIndex) {
                                                viewModel.moveMediaItem(currentSlideIndex, currentSlideIndex + 1)
                                                coroutineScope.launch {
                                                    previewPagerState.animateScrollToPage(currentSlideIndex + 1)
                                                }
                                            }
                                        },
                                        enabled = currentSlideIndex < selectedItems.lastIndex,
                                        modifier = Modifier.testTag("create_move_slide_right"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                            contentDescription = "Move slide right",
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 4.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("create_media_strip"),
                        ) {
                            itemsIndexed(selectedItems) { index, slide ->
                                val isSelected = index == previewPagerState.currentPage
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            width = if (isSelected) 2.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else extendedColors.hairline,
                                            shape = RoundedCornerShape(10.dp),
                                        )
                                        .clickable {
                                            coroutineScope.launch { previewPagerState.animateScrollToPage(index) }
                                        },
                                ) {
                                    AsyncImage(
                                        model = if (slide.mediaType == MediaType.VIDEO) {
                                            slide.thumbnailPreviewFile ?: slide.uri
                                        } else {
                                            slide.uri
                                        },
                                        contentDescription = "Slide ${index + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    if (slide.mediaType == MediaType.VIDEO) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(3.dp)
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(extendedColors.badgeBg),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.PlayArrow,
                                                contentDescription = null,
                                                tint = extendedColors.badgeFg,
                                                modifier = Modifier.size(12.dp),
                                            )
                                        }
                                    }
                                    Surface(
                                        color = extendedColors.badgeBg,
                                        contentColor = extendedColors.badgeFg,
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(3.dp)
                                            .size(18.dp)
                                            .clickable { viewModel.removeMediaAt(index) },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Remove item ${index + 1}",
                                                modifier = Modifier.size(11.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            item(key = "add_more_slide_tile") {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, extendedColors.hairline),
                                    onClick = {
                                        multiMediaPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                                        )
                                    },
                                    modifier = Modifier
                                        .size(64.dp)
                                        .testTag("create_add_more_media_tile"),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = "Add more photos or videos",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Media Selection Actions (Zero-permission Android Photo Picker + Camera)
                val pickerMediaType = if (state.contentMode == CreateContentMode.REEL) {
                    ActivityResultContracts.PickVisualMedia.VideoOnly
                } else {
                    ActivityResultContracts.PickVisualMedia.ImageAndVideo
                }
                MonogramGlassButton(
                    onClick = {
                        if (state.contentMode == CreateContentMode.POST) {
                            multiMediaPickerLauncher.launch(PickVisualMediaRequest(pickerMediaType))
                        } else {
                            photoPickerLauncher.launch(PickVisualMediaRequest(pickerMediaType))
                        }
                    },
                    enabled = !state.isUploading,
                    cornerRadius = 18.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("create_pick_gallery_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.PhotoLibrary,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when {
                            state.contentMode == CreateContentMode.POST && selectedItems.isEmpty() ->
                                "Pick Photos & Videos (Multiple)"
                            state.contentMode == CreateContentMode.POST ->
                                "Add More Photos or Videos"
                            selectedItems.isEmpty() && state.contentMode == CreateContentMode.REEL ->
                                "Pick Video from Gallery"
                            selectedItems.isEmpty() ->
                                stringResource(R.string.create_pick_gallery)
                            else ->
                                stringResource(R.string.create_change_media)
                        },
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                    )
                }

                Spacer(Modifier.height(10.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (state.contentMode != CreateContentMode.REEL) {
                        MonogramGlassButton(
                            onClick = { requestCameraAndRun(PendingCameraAction.PHOTO) },
                            enabled = !state.isUploading,
                            cornerRadius = 18.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("create_take_photo_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CameraAlt,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.create_take_photo),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        }
                    }

                    MonogramGlassButton(
                        onClick = { requestCameraAndRun(PendingCameraAction.VIDEO) },
                        enabled = !state.isUploading,
                        cornerRadius = 18.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("create_record_video_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Videocam,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.create_record_video),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Liquid Glass FLUX AI Photo Studio Card
                MonogramGlassCard(
                    elevated = true,
                    shape = RoundedCornerShape(26.dp),
                    onClick = { if (!state.isUploading) showAiStudio = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_open_ai_studio_card"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        LiquidGlassIconBadge(
                            icon = Icons.Filled.AutoAwesome,
                            contentDescription = null,
                            size = 46.dp,
                            iconSize = 22.dp,
                            selected = true,
                            shape = RoundedCornerShape(16.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ai_studio_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Generate new images with FLUX 3 Klein directly into your draft",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // One-Tap AI Director for Reels Card (Drop 3-6 raw clips -> Beat Sync, Dead-Air Trim & Color Grade)
                MonogramGlassCard(
                    elevated = state.contentMode == CreateContentMode.REEL,
                    shape = RoundedCornerShape(26.dp),
                    onClick = {
                        if (!state.isUploading) {
                            viewModel.prefillAiDirectorFromDraft()
                            showAiDirector = true
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_open_ai_director_card"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        LiquidGlassIconBadge(
                            icon = Icons.Filled.MovieCreation,
                            contentDescription = null,
                            size = 46.dp,
                            iconSize = 22.dp,
                            selected = state.contentMode == CreateContentMode.REEL,
                            shape = RoundedCornerShape(16.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${stringResource(R.string.ai_director_title)} • ${stringResource(R.string.ai_director_card_cta)}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.ai_director_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                val activeVideoEntry = selectedItems.withIndex()
                    .firstOrNull { it.value.mediaType == MediaType.VIDEO }
                if (activeVideoEntry != null) {
                    Spacer(Modifier.height(14.dp))
                    VideoOptimizationPanel(
                        videoSlide = activeVideoEntry.value,
                        selectedProfile = state.videoExportProfile,
                        isUpdatingCover = state.isUpdatingCoverFrame,
                        enabled = !state.isUploading,
                        onSelectProfile = viewModel::setVideoExportProfile,
                        onCoverTimestampChange = { tsMs ->
                            viewModel.updateVideoCoverTimestamp(activeVideoEntry.index, tsMs)
                        },
                    )
                }

                // 3D Gyroscope Depth Layer toggle + Feature 12: Steganographic "Hidden Layer" Posts
                if (state.hasSelectedImage) {
                    Spacer(Modifier.height(12.dp))
                    MonogramGlassCard(
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ViewInAr,
                                contentDescription = null,
                                tint = Color(0xFF7DD3FC),
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.create_gyro_depth_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.create_gyro_depth_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            ProfileGlassSwitch(
                                checked = state.gyroDepthEnabled,
                                onCheckedChange = { if (!state.isUploading) viewModel.toggleGyroDepthEnabled(it) },
                                modifier = Modifier.testTag("create_gyro_depth_switch"),
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    StegoHiddenLayerCard(
                        stegoState = state.stego,
                        enabled = !state.isUploading,
                        isRecordingVoice = isRecordingStegoVoice,
                        onToggleEnabled = viewModel::toggleStegoEnabled,
                        onSelectLayerType = viewModel::setStegoLayerType,
                        onPassphraseChange = viewModel::onStegoPassphraseChanged,
                        onSecretMessageChange = viewModel::onStegoSecretMessageChanged,
                        onPickSecretPhoto = {
                            stegoSecretPhotoPicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        onToggleVoiceRecording = { toggleStegoVoiceRecording() },
                        onClearSecretAudio = viewModel::clearStegoSecretAudio,
                    )
                }

                // Auto DM on Comment (Posts & Reels)
                if (state.contentMode != CreateContentMode.STORY) {
                    Spacer(Modifier.height(12.dp))
                    AutoDmConfigCard(
                        rule = state.autoDmRule,
                        creatorHandle = state.creatorUsername,
                        enabled = !state.isUploading,
                        onToggleEnabled = viewModel::toggleAutoDmEnabled,
                        onTriggerModeChange = viewModel::setAutoDmTriggerMode,
                        onKeywordsChange = viewModel::onAutoDmKeywordsChanged,
                        onDmMessageChange = viewModel::onAutoDmMessageChanged,
                        onCtaLabelChange = viewModel::onAutoDmCtaLabelChanged,
                        onCtaUrlChange = viewModel::onAutoDmCtaUrlChanged,
                        onRequireFollowerChange = viewModel::toggleAutoDmRequireFollower,
                        onPublicReplyEnabledChange = viewModel::toggleAutoDmPublicReplyEnabled,
                        onPublicReplyTextChange = viewModel::onAutoDmPublicReplyTextChanged,
                    )

                    // Feature 13: Chrono-Vault Time Capsules
                    Spacer(Modifier.height(12.dp))
                    TimeCapsuleConfigCard(
                        config = state.timeCapsule,
                        enabled = !state.isUploading,
                        onToggleEnabled = viewModel::toggleTimeCapsuleEnabled,
                        onPresetSelected = viewModel::setTimeCapsulePreset,
                        onCustomHoursChanged = viewModel::setTimeCapsuleCustomHours,
                        onTeaserNoteChanged = viewModel::onTimeCapsuleTeaserChanged,
                    )
                }

                Spacer(Modifier.height(16.dp))

                // Caption Input
                OutlinedTextField(
                    value = state.caption,
                    onValueChange = viewModel::onCaptionChanged,
                    label = {
                        Text(
                            if (state.contentMode == CreateContentMode.STORY) {
                                "Story Text Overlay (Optional)"
                            } else {
                                stringResource(R.string.create_caption_label)
                            },
                        )
                    },
                    placeholder = { Text(stringResource(R.string.create_caption_placeholder)) },
                    enabled = !state.isUploading,
                    minLines = if (state.contentMode == CreateContentMode.STORY) 2 else 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_caption_input"),
                )

                // Optional Location Field + Visibility Selector (Post & Reel) OR Story Audience Selector (Everyone / Close Friends / Private)
                if (state.contentMode != CreateContentMode.STORY) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = state.location,
                        onValueChange = viewModel::onLocationChanged,
                        label = { Text(stringResource(R.string.create_location_label)) },
                        placeholder = { Text(stringResource(R.string.create_location_placeholder)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.LocationOn,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        enabled = !state.isUploading,
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_location_input"),
                    )

                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.create_visibility_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val publicSelected = !state.isPrivate
                        MonogramGlassPill(
                            activeBright = publicSelected,
                            enabled = !state.isUploading,
                            onClick = { viewModel.setPrivate(false) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("create_visibility_public"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Public,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.create_visibility_public),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        }

                        val privateSelected = state.isPrivate
                        MonogramGlassPill(
                            activeBright = privateSelected,
                            enabled = !state.isUploading,
                            onClick = { viewModel.setPrivate(true) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("create_visibility_private"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.create_visibility_private),
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1,
                            )
                        }
                    }
                    if (state.isPrivate) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.create_visibility_private_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = stringResource(R.string.story_audience_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        val everyoneSelected = !state.isCloseFriendsStory && !state.isPrivate
                        MonogramGlassPill(
                            activeBright = everyoneSelected,
                            enabled = !state.isUploading,
                            onClick = {
                                viewModel.setCloseFriendsStory(false)
                                viewModel.setPrivate(false)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("story_audience_everyone"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Public,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.story_audience_everyone),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }

                        val cfSelected = state.isCloseFriendsStory && !state.isPrivate
                        MonogramGlassPill(
                            elevated = cfSelected,
                            accentTint = if (cfSelected) extendedColors.closeFriendsGreen.copy(alpha = 0.28f) else androidx.compose.ui.graphics.Color.Transparent,
                            enabled = !state.isUploading,
                            onClick = { viewModel.setCloseFriendsStory(true) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .height(46.dp)
                                .testTag("story_audience_close_friends"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = null,
                                tint = extendedColors.closeFriendsGreen,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.story_audience_close_friends),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }

                        val privateStorySelected = state.isPrivate
                        MonogramGlassPill(
                            activeBright = privateStorySelected,
                            enabled = !state.isUploading,
                            onClick = { viewModel.setPrivate(true) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(0.95f)
                                .height(46.dp)
                                .testTag("story_audience_private"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.create_visibility_private),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    }
                    if (state.isPrivate) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.create_visibility_private_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = state.errorMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        )
                    }
                }

                // Live Upload Progress Bar (Thumbnail -> 720p H.264/AAC -> FastStart MP4 -> Upload)
                if (state.isUploading) {
                    Spacer(Modifier.height(16.dp))
                    VideoPipelineProgressCard(
                        progress = state.uploadProgress,
                        isVideoPipeline = state.hasSelectedVideo,
                    )
                }

                Spacer(Modifier.height(20.dp))

                val ctaLabel = when (state.contentMode) {
                    CreateContentMode.POST -> stringResource(R.string.create_post_cta)
                    CreateContentMode.REEL -> stringResource(R.string.create_reel_cta)
                    CreateContentMode.STORY -> stringResource(R.string.create_story_cta)
                }

                MonogramGlassButton(
                    onClick = { viewModel.publish(onPostPublished, onStoryPublished) },
                    enabled = state.canSubmit,
                    activeBright = true,
                    cornerRadius = 18.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("create_publish_button"),
                ) {
                    if (state.isInspecting || state.isUploading) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        text = if (state.isUploading) {
                            "${state.uploadProgress.percent}% • Working…"
                        } else {
                            ctaLabel
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                }

                Spacer(Modifier.height(124.dp))
            }
        }
    }

    val activeEditIdx = editingSlideIndex
    val activeEditSlide = activeEditIdx?.let { state.selectedItems.getOrNull(it) }
    if (activeEditIdx != null && activeEditSlide != null && activeEditSlide.mediaType == MediaType.IMAGE) {
        Dialog(
            onDismissRequest = { editingSlideIndex = null },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                dialogWindow?.let { win ->
                    win.setDimAmount(0f)
                    win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    WindowCompat.setDecorFitsSystemWindows(win, false)
                    win.statusBarColor = android.graphics.Color.TRANSPARENT
                    win.navigationBarColor = android.graphics.Color.BLACK
                }
            }
            PhotoEditorOverlay(
                sourceUri = activeEditSlide.originalUri,
                initialParams = activeEditSlide.editParams,
                aiStudioRepository = viewModel.aiStudioRepository,
                onDismiss = { editingSlideIndex = null },
                onApply = { baked, appliedParams ->
                    viewModel.applyPhotoEdit(
                        index = activeEditIdx,
                        editedUri = baked.uri,
                        params = appliedParams,
                        updatedAspectRatio = baked.aspectRatio,
                    )
                    editingSlideIndex = null
                },
            )
        }
    }

    if (showAiStudio) {
        Dialog(
            onDismissRequest = { showAiStudio = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                dialogWindow?.let { win ->
                    win.setDimAmount(0f)
                    win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    WindowCompat.setDecorFitsSystemWindows(win, false)
                    win.statusBarColor = android.graphics.Color.TRANSPARENT
                    win.navigationBarColor = android.graphics.Color.BLACK
                }
            }
            AiPhotoStudioOverlay(
                aiStudioRepository = viewModel.aiStudioRepository,
                onDismiss = { showAiStudio = false },
                onImageConfirmed = { generated ->
                    viewModel.addGeneratedImage(
                        uri = generated.uri,
                        aspectRatio = generated.aspectRatio,
                    )
                    showAiStudio = false
                },
            )
        }
    }

    if (showAiDirector) {
        Dialog(
            onDismissRequest = { if (!directorState.isWorking) showAiDirector = false },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            val dialogWindow = (LocalView.current.parent as? DialogWindowProvider)?.window
            SideEffect {
                dialogWindow?.let { win ->
                    win.setDimAmount(0f)
                    win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                    WindowCompat.setDecorFitsSystemWindows(win, false)
                    win.statusBarColor = android.graphics.Color.TRANSPARENT
                    win.navigationBarColor = android.graphics.Color.BLACK
                }
            }
            AiDirectorOverlay(
                state = directorState,
                onAddClips = viewModel::addDirectorClips,
                onRemoveClip = viewModel::removeDirectorClip,
                onMoveClip = viewModel::moveDirectorClip,
                onSelectVibe = viewModel::setDirectorVibe,
                onSelectAudioPreset = viewModel::setDirectorAudioPreset,
                onSelectCustomAudio = viewModel::setCustomDirectorAudio,
                onClearCustomAudio = viewModel::clearCustomDirectorAudio,
                onRunDirector = viewModel::runAiDirector,
                onUseRenderedReel = { renderedUri ->
                    viewModel.applyDirectedReelToPost(renderedUri)
                    showAiDirector = false
                },
                onDismiss = { if (!directorState.isWorking) showAiDirector = false },
            )
        }
    }
}

@Composable
private fun StegoHiddenLayerCard(
    stegoState: com.example.ui.viewmodel.StegoDraftUiState,
    enabled: Boolean,
    isRecordingVoice: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectLayerType: (StegoLayerType) -> Unit,
    onPassphraseChange: (String) -> Unit,
    onSecretMessageChange: (String) -> Unit,
    onPickSecretPhoto: () -> Unit,
    onToggleVoiceRecording: () -> Unit,
    onClearSecretAudio: () -> Unit,
) {
    var showPassphrase by remember { mutableStateOf(false) }

    MonogramGlassCard(
        elevated = stegoState.enabled,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("create_stego_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { onToggleEnabled(!stegoState.enabled) },
            ) {
                LiquidGlassIconBadge(
                    icon = Icons.Filled.QrCodeScanner,
                    contentDescription = null,
                    size = 42.dp,
                    iconSize = 20.dp,
                    selected = stegoState.enabled,
                    shape = RoundedCornerShape(14.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.stego_card_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.stego_card_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = stegoState.enabled,
                    onCheckedChange = onToggleEnabled,
                    enabled = enabled,
                    modifier = Modifier.testTag("create_stego_toggle"),
                )
            }

            if (stegoState.enabled) {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.stego_lossless_badge),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF38BDF8),
                )
                Spacer(Modifier.height(10.dp))

                // Layer Type Selector: Message / Voice Note / Private Photo
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    val types = listOf(
                        Triple(StegoLayerType.TEXT_MESSAGE, Icons.Filled.TextFields, "Message"),
                        Triple(StegoLayerType.VOICE_NOTE, Icons.Filled.GraphicEq, "Voice"),
                        Triple(StegoLayerType.PRIVATE_PHOTO, Icons.Filled.Image, "Photo"),
                    )
                    types.forEach { (type, icon, shortLabel) ->
                        val active = stegoState.layerType == type
                        MonogramGlassPill(
                            activeBright = active,
                            enabled = enabled,
                            onClick = { onSelectLayerType(type) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .testTag("create_stego_type_${type.name.lowercase()}"),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = shortLabel,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Decryption Key Input
                OutlinedTextField(
                    value = stegoState.passphrase,
                    onValueChange = onPassphraseChange,
                    label = { Text(stringResource(R.string.stego_passphrase_label)) },
                    placeholder = { Text(stringResource(R.string.stego_passphrase_hint)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Key,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    trailingIcon = {
                        IconButton(onClick = { showPassphrase = !showPassphrase }) {
                            Icon(
                                imageVector = Icons.Filled.Visibility,
                                contentDescription = "Toggle passphrase visibility",
                            )
                        }
                    },
                    visualTransformation = if (showPassphrase) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    singleLine = true,
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_stego_passphrase_input"),
                )

                Spacer(Modifier.height(10.dp))

                when (stegoState.layerType) {
                    StegoLayerType.TEXT_MESSAGE -> {
                        OutlinedTextField(
                            value = stegoState.secretMessage,
                            onValueChange = onSecretMessageChange,
                            label = { Text(stringResource(R.string.stego_secret_message_label)) },
                            placeholder = { Text(stringResource(R.string.stego_secret_message_hint)) },
                            minLines = 2,
                            maxLines = 4,
                            enabled = enabled,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("create_stego_message_input"),
                        )
                    }

                    StegoLayerType.VOICE_NOTE -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            MonogramGlassButton(
                                onClick = onToggleVoiceRecording,
                                enabled = enabled,
                                activeBright = isRecordingVoice,
                                cornerRadius = 14.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("create_stego_voice_record_button"),
                            ) {
                                Icon(
                                    imageVector = if (isRecordingVoice) Icons.Filled.Stop else Icons.Filled.Mic,
                                    contentDescription = null,
                                    tint = if (isRecordingVoice) Color(0xFFF87171) else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isRecordingVoice) {
                                        stringResource(R.string.stego_stop_voice_layer)
                                    } else {
                                        stringResource(R.string.stego_record_voice_layer)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                            if (stegoState.secretAudioFile != null) {
                                Surface(
                                    color = Color(0x3338BDF8),
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    ) {
                                        Text(
                                            text = TimeFormatters.formatDuration(stegoState.secretAudioDurationMs),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        IconButton(
                                            onClick = onClearSecretAudio,
                                            modifier = Modifier.size(22.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.DeleteOutline,
                                                contentDescription = "Remove secret voice note",
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    StegoLayerType.PRIVATE_PHOTO -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            MonogramGlassButton(
                                onClick = onPickSecretPhoto,
                                enabled = enabled,
                                cornerRadius = 14.dp,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .testTag("create_stego_pick_photo_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (stegoState.secretPhotoUri == null) {
                                        stringResource(R.string.stego_pick_private_photo)
                                    } else {
                                        stringResource(R.string.stego_change_private_photo)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }
                            if (stegoState.secretPhotoUri != null) {
                                AsyncImage(
                                    model = stegoState.secretPhotoUri,
                                    contentDescription = "Selected hidden photo preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, Color(0xFFC084FC), RoundedCornerShape(10.dp)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
