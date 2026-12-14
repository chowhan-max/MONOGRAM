package com.example.ui.aistudio

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AiAspectPreset
import com.example.data.AiGeneratedImage
import com.example.data.AiStudioRepository
import com.example.data.AiStylePreset
import com.example.domain.AppResult
import com.example.ui.components.LiquidGlassIconBadge
import com.example.ui.components.LiquidGlassShimmerCard
import com.example.ui.components.MonogramGlassCard
import com.example.ui.components.MonogramGlassPill
import com.example.ui.theme.CrimsonAccent
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.theme.PureWhite
import kotlinx.coroutines.launch

private val CuratedStudioPrompts = listOf(
    "Rain-slicked midnight Tokyo alley reflecting cyan neon signs, Leica 35mm f/1.4",
    "Minimalist brutalist glass pavilion at blue hour overlooking calm obsidian water",
    "Editorial studio portrait backlit with liquid silver rim light and subtle film grain",
    "Futuristic transparent glass headphones floating over dark basalt stone, macro photography",
    "Golden hour coastal cliffs with warm atmospheric mist and crisp cinematic depth",
)

@Composable
fun AiPhotoStudioOverlay(
    aiStudioRepository: AiStudioRepository,
    onDismiss: () -> Unit,
    onImageConfirmed: (AiGeneratedImage) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val extendedColors = LocalMonogramColors.current
    BackHandler(onBack = onDismiss)

    var prompt by remember { mutableStateOf("") }
    var referencePhotoUri by remember { mutableStateOf<Uri?>(null) }
    var showPresetsDrawer by remember { mutableStateOf(false) }
    var inspirationIndex by remember { mutableIntStateOf(0) }
    var selectedStyle by remember { mutableStateOf<AiStylePreset?>(AiStylePreset.CYBER_GLASS) }
    var selectedAspect by remember { mutableStateOf(AiAspectPreset.PORTRAIT) }
    var isGenerating by remember { mutableStateOf(false) }
    var generatedResult by remember { mutableStateOf<AiGeneratedImage?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val refPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            referencePhotoUri = uri
            errorMessage = null
        }
    }

    fun applyNextInspiration() {
        prompt = CuratedStudioPrompts[inspirationIndex % CuratedStudioPrompts.size]
        inspirationIndex += 1
        errorMessage = null
    }

    fun triggerGenerate() {
        val trimmed = prompt.trim()
        if (trimmed.length < 2) {
            errorMessage = "Describe the image you want FLUX 3 Klein to create."
            return
        }
        if (isGenerating) return
        isGenerating = true
        errorMessage = null
        val refUri = referencePhotoUri
        scope.launch {
            val res = if (refUri != null) {
                val editPrompt = selectedStyle?.let { "$trimmed, ${it.promptSuffix}" } ?: trimmed
                aiStudioRepository.editUri(
                    sourceUri = refUri,
                    prompt = editPrompt,
                    steps = 4,
                )
            } else {
                aiStudioRepository.generateImage(
                    prompt = trimmed,
                    style = selectedStyle,
                    aspect = selectedAspect,
                    steps = 4,
                )
            }
            when (res) {
                is AppResult.Success -> {
                    generatedResult = res.data
                }
                is AppResult.Error -> {
                    errorMessage = res.message
                }
            }
            isGenerating = false
        }
    }

    val ambientPrism = extendedColors.liquidCausticCool
    val ambientGlow = extendedColors.glassInnerGlow

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ambientPrism.copy(alpha = if (extendedColors.isDarkTheme) 0.11f else 0.14f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.82f, size.height * 0.16f),
                        radius = size.maxDimension * 0.45f,
                    ),
                    radius = size.maxDimension * 0.45f,
                    center = Offset(size.width * 0.82f, size.height * 0.16f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ambientGlow.copy(alpha = if (extendedColors.isDarkTheme) 0.08f else 0.18f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.18f, size.height * 0.78f),
                        radius = size.maxDimension * 0.48f,
                    ),
                    radius = size.maxDimension * 0.48f,
                    center = Offset(size.width * 0.18f, size.height * 0.78f),
                )
            }
            .testTag("ai_studio_overlay"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            // Top Liquid Glass Studio Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                LiquidGlassIconBadge(
                    icon = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    size = 44.dp,
                    iconSize = 21.dp,
                    selected = true,
                    shape = RoundedCornerShape(15.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.ai_studio_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(R.string.ai_studio_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LiquidGlassIconBadge(
                    icon = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.action_cancel),
                    size = 42.dp,
                    iconSize = 20.dp,
                    shape = CircleShape,
                    onClick = { if (!isGenerating) onDismiss() },
                    modifier = Modifier.testTag("ai_studio_close_button"),
                )
            }

            Box(
                contentAlignment = Alignment.TopCenter,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 560.dp)
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Live Liquid Glass Preview / Shimmer Stage
                    val previewAspect = selectedAspect.ratio.coerceIn(0.68f, 1.6f)
                    when {
                        isGenerating -> {
                            LiquidGlassShimmerCard(
                                shape = RoundedCornerShape(30.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(previewAspect)
                                    .testTag("ai_studio_shimmer_loader"),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier.padding(24.dp),
                                ) {
                                    LiquidGlassIconBadge(
                                        icon = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        size = 58.dp,
                                        iconSize = 28.dp,
                                        selected = true,
                                        shape = CircleShape,
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(26.dp),
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = stringResource(R.string.ai_studio_generating),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }

                        generatedResult != null -> {
                            val result = generatedResult!!
                            MonogramGlassCard(
                                elevated = true,
                                shape = RoundedCornerShape(30.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ai_studio_result_card"),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(result.aspectRatio.coerceIn(0.68f, 1.6f)),
                                ) {
                                    AsyncImage(
                                        model = result.uri,
                                        contentDescription = result.promptUsed,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    MonogramGlassPill(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(12.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AutoAwesome,
                                            contentDescription = null,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = "FLUX 3 Klein",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .align(Alignment.BottomCenter)
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(Color.Transparent, Color(0xCC000000)),
                                                ),
                                            )
                                            .padding(14.dp),
                                    ) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            MonogramGlassPill(
                                                onClick = { triggerGenerate() },
                                                modifier = Modifier.testTag("ai_studio_regenerate_button"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Refresh,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                                Spacer(Modifier.width(5.dp))
                                                Text(
                                                    text = stringResource(R.string.ai_studio_regenerate),
                                                    style = MaterialTheme.typography.labelMedium,
                                                )
                                            }
                                            MonogramGlassPill(
                                                selected = true,
                                                onClick = { onImageConfirmed(result) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(46.dp)
                                                    .testTag("ai_studio_add_to_draft_button"),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.AddPhotoAlternate,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    text = stringResource(R.string.ai_studio_add_to_draft),
                                                    style = MaterialTheme.typography.labelLarge,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            MonogramGlassCard(
                                elevated = true,
                                shape = RoundedCornerShape(30.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1.32f),
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp),
                                ) {
                                    LiquidGlassIconBadge(
                                        icon = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        size = 56.dp,
                                        iconSize = 26.dp,
                                        shape = RoundedCornerShape(20.dp),
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = "Craft studio photography with FLUX 3 Klein",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "Describe lighting, lenses, mood, or attach a photo to remix. Creations drop straight into your draft.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }

                    // Uiverse (Cobp) Glowing AI Prompt Composer
                    AiStudioPromptComposer(
                        prompt = prompt,
                        onPromptChange = {
                            prompt = it.take(500)
                            errorMessage = null
                        },
                        referencePhotoUri = referencePhotoUri,
                        onClearReferencePhoto = { referencePhotoUri = null },
                        selectedStyle = selectedStyle,
                        selectedAspect = selectedAspect,
                        showPresetsDrawer = showPresetsDrawer,
                        isGenerating = isGenerating,
                        onAttachPhoto = {
                            refPhotoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        onTogglePresets = { showPresetsDrawer = !showPresetsDrawer },
                        onInspirePrompt = { applyNextInspiration() },
                        onSubmit = { triggerGenerate() },
                        onSelectStyle = { style ->
                            if (!isGenerating) {
                                selectedStyle = if (selectedStyle == style) null else style
                            }
                        },
                        onSelectAspect = { aspect ->
                            if (!isGenerating) selectedAspect = aspect
                        },
                        onQuickTagCreateImage = {
                            referencePhotoUri = null
                            if (prompt.isBlank()) applyNextInspiration()
                        },
                        onQuickTagStyleRemix = {
                            if (referencePhotoUri == null) {
                                refPhotoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            } else {
                                showPresetsDrawer = true
                            }
                        },
                        onQuickTagMoreIdeas = {
                            showPresetsDrawer = true
                            applyNextInspiration()
                        },
                    )

                    if (!errorMessage.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, CrimsonAccent.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_studio_error_banner"),
                        ) {
                            Text(
                                text = errorMessage.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

/**
 * Native Jetpack Compose recreation of the Uiverse (Cobp) glowing AI prompt composer
 * (`container_chat_bot` -> `container-chat-options` -> `chat` + `options` + `.tags`),
 * seamlessly tailored to Monogram's Clear Liquid Glass obsidian aesthetic.
 */
@Composable
private fun AiStudioPromptComposer(
    prompt: String,
    onPromptChange: (String) -> Unit,
    referencePhotoUri: Uri?,
    onClearReferencePhoto: () -> Unit,
    selectedStyle: AiStylePreset?,
    selectedAspect: AiAspectPreset,
    showPresetsDrawer: Boolean,
    isGenerating: Boolean,
    onAttachPhoto: () -> Unit,
    onTogglePresets: () -> Unit,
    onInspirePrompt: () -> Unit,
    onSubmit: () -> Unit,
    onSelectStyle: (AiStylePreset) -> Unit,
    onSelectAspect: (AiAspectPreset) -> Unit,
    onQuickTagCreateImage: () -> Unit,
    onQuickTagStyleRemix: () -> Unit,
    onQuickTagMoreIdeas: () -> Unit,
) {
    val extendedColors = LocalMonogramColors.current
    val canSubmit = !isGenerating && prompt.trim().length >= 2

    val outerShape = RoundedCornerShape(22.dp)
    val innerShape = RoundedCornerShape(20.5.dp)

    val rimBrush = Brush.linearGradient(
        colors = if (extendedColors.isDarkTheme) {
            listOf(
                Color(0x99E0F2FE),
                Color(0x8838BDF8),
                Color(0x66818CF8),
                Color(0x33FFFFFF),
            )
        } else {
            listOf(
                Color(0xCC38BDF8),
                Color(0x99818CF8),
                Color(0x660F172A),
            )
        },
        start = Offset(0f, 0f),
        end = Offset(720f, 360f),
    )

    val innerWellColor = if (extendedColors.isDarkTheme) {
        Color(0xE6080B12)
    } else {
        Color(0xE6F8FAFC)
    }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_studio_chat_bot_container"),
    ) {
        // Outer luminous rim frame (Uiverse .container-chat-options)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 18.dp,
                    shape = outerShape,
                    ambientColor = Color(0x5538BDF8),
                    spotColor = Color(0x44818CF8),
                )
                .clip(outerShape)
                .background(rimBrush)
                .padding(1.5.dp),
        ) {
            // Inner obsidian glass card (Uiverse .chat)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(innerShape)
                    .background(innerWellColor)
                    .drawBehind {
                        // Top-left luminous sheen matching the Uiverse corner glow
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0x2E38BDF8),
                                    Color(0x14818CF8),
                                    Color.Transparent,
                                ),
                                center = Offset(size.width * 0.12f, 0f),
                                radius = size.width * 0.55f,
                            ),
                            radius = size.width * 0.55f,
                            center = Offset(size.width * 0.12f, 0f),
                        )
                    }
                    .padding(start = 14.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
            ) {
                // Attached Reference Photo Preview Chip (when using paperclip for AI Remix)
                AnimatedVisibility(
                    visible = referencePhotoUri != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    referencePhotoUri?.let { uri ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .padding(bottom = 10.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (extendedColors.isDarkTheme) Color(0x2438BDF8) else Color(0x1A0284C7),
                                )
                                .border(
                                    width = 1.dp,
                                    color = Color(0x6638BDF8),
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("ai_studio_ref_photo_chip"),
                        ) {
                            AsyncImage(
                                model = uri,
                                contentDescription = stringResource(R.string.ai_studio_ref_photo_attached),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(RoundedCornerShape(8.dp)),
                            )
                            Text(
                                text = stringResource(R.string.ai_studio_ref_photo_attached),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = onClearReferencePhoto,
                                modifier = Modifier
                                    .size(28.dp)
                                    .testTag("ai_studio_remove_ref_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.ai_studio_remove_ref_cd),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }

                // Prompt Text Area (Uiverse .chat-bot textarea)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 66.dp, max = 128.dp),
                ) {
                    if (prompt.isEmpty()) {
                        Text(
                            text = stringResource(R.string.ai_studio_imagine_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                        )
                    }
                    BasicTextField(
                        value = prompt,
                        onValueChange = onPromptChange,
                        enabled = !isGenerating,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                        ),
                        cursorBrush = SolidColor(Color(0xFF38BDF8)),
                        maxLines = 5,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_studio_prompt_input"),
                    )
                }

                Spacer(Modifier.height(6.dp))

                // Active style / aspect mini summary chip row
                if (selectedStyle != null) {
                    Text(
                        text = "${selectedStyle.label} • ${selectedAspect.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF38BDF8).copy(alpha = 0.9f),
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }

                // Bottom Options Bar (Uiverse .options -> .btns-add + .btn-submit)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        IconButton(
                            onClick = onAttachPhoto,
                            enabled = !isGenerating,
                            modifier = Modifier.testTag("ai_studio_attach_photo_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AttachFile,
                                contentDescription = stringResource(R.string.ai_studio_attach_cd),
                                tint = if (referencePhotoUri != null) {
                                    Color(0xFF38BDF8)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onTogglePresets,
                            enabled = !isGenerating,
                            modifier = Modifier.testTag("ai_studio_toggle_presets_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DashboardCustomize,
                                contentDescription = stringResource(R.string.ai_studio_presets_cd),
                                tint = if (showPresetsDrawer) {
                                    Color(0xFF38BDF8)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onInspirePrompt,
                            enabled = !isGenerating,
                            modifier = Modifier.testTag("ai_studio_inspire_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Public,
                                contentDescription = stringResource(R.string.ai_studio_inspire_cd),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    // Glowing Submit Button (Uiverse .btn-submit)
                    val submitShape = RoundedCornerShape(13.dp)
                    val submitBg = if (canSubmit) {
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF38BDF8), Color(0xFF6366F1)),
                        )
                    } else {
                        Brush.linearGradient(
                            colors = listOf(
                                extendedColors.glassSurfaceLow,
                                extendedColors.glassSurfaceLow,
                            ),
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(submitShape)
                            .background(submitBg)
                            .border(
                                width = 1.dp,
                                color = if (canSubmit) Color(0xAAFFFFFF) else extendedColors.glassSpecularMid.copy(alpha = 0.35f),
                                shape = submitShape,
                            )
                            .clickable(enabled = canSubmit, onClick = onSubmit)
                            .testTag("ai_studio_generate_button"),
                    ) {
                        if (isGenerating) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = PureWhite,
                                modifier = Modifier.size(18.dp),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.ai_studio_submit_cd),
                                tint = if (canSubmit) PureWhite else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }
            }
        }

        // Quick-Action Tags below composer (Uiverse .tags)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_studio_quick_tags_row"),
        ) {
            item(key = "tag_create_image") {
                MonogramGlassPill(
                    selected = referencePhotoUri == null,
                    onClick = onQuickTagCreateImage,
                    modifier = Modifier.testTag("ai_studio_tag_create"),
                ) {
                    Text(
                        text = stringResource(R.string.ai_studio_tag_create),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            item(key = "tag_style_remix") {
                MonogramGlassPill(
                    selected = referencePhotoUri != null,
                    onClick = onQuickTagStyleRemix,
                    modifier = Modifier.testTag("ai_studio_tag_remix"),
                ) {
                    Text(
                        text = stringResource(R.string.ai_studio_tag_remix),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
            item(key = "tag_more_ideas") {
                MonogramGlassPill(
                    selected = showPresetsDrawer,
                    onClick = onQuickTagMoreIdeas,
                    modifier = Modifier.testTag("ai_studio_tag_more"),
                ) {
                    Text(
                        text = stringResource(R.string.ai_studio_tag_more),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }

        // Collapsible Aesthetic Style & Aspect Ratio Drawer (toggled by grid icon or More Ideas)
        AnimatedVisibility(
            visible = showPresetsDrawer,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            MonogramGlassCard(
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_studio_presets_drawer"),
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(14.dp),
                ) {
                    Text(
                        text = stringResource(R.string.ai_studio_style_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp),
                    ) {
                        items(AiStylePreset.entries, key = { it.name }) { style ->
                            val selected = selectedStyle == style
                            MonogramGlassPill(
                                selected = selected,
                                onClick = { onSelectStyle(style) },
                                modifier = Modifier.testTag("ai_style_${style.name.lowercase()}"),
                            ) {
                                Text(
                                    text = style.label,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }

                    Text(
                        text = stringResource(R.string.ai_studio_aspect_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AiAspectPreset.entries.forEach { aspect ->
                            MonogramGlassPill(
                                selected = selectedAspect == aspect,
                                onClick = { onSelectAspect(aspect) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ai_aspect_${aspect.name.lowercase()}"),
                            ) {
                                Text(
                                    text = aspect.label,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
