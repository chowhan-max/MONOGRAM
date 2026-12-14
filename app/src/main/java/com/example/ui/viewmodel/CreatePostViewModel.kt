package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AiDirectorEngine
import com.example.data.MediaProcessor
import com.example.data.MonogramRepository
import com.example.data.SteganographyManager
import com.example.data.VideoExportProfile
import com.example.domain.AiDirectorStage
import com.example.domain.AiDirectorUiState
import com.example.domain.AppResult
import com.example.domain.AutoDmRule
import com.example.domain.AutoDmTriggerMode
import com.example.domain.CreateContentMode
import com.example.domain.DirectorAudioPreset
import com.example.domain.DirectorClipInput
import com.example.domain.DirectorVibe
import com.example.domain.MediaType
import com.example.domain.PostItem
import com.example.domain.StegoLayerInput
import com.example.domain.StegoLayerType
import com.example.domain.TimeCapsuleClock
import com.example.domain.TimeCapsuleConfig
import com.example.domain.TimeCapsulePreset
import com.example.domain.UploadProgress
import com.example.domain.UploadStage
import com.example.ui.photoeditor.PhotoEditParams
import com.example.ui.photoeditor.RemixStyleHelper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class SelectedMediaSlide(
    val uri: Uri,
    val mediaType: MediaType,
    val durationMs: Long = 0L,
    val aspectRatio: Float = 1f,
    val originalUri: Uri = uri,
    val editParams: PhotoEditParams? = null,
    val sourceWidth: Int = 0,
    val sourceHeight: Int = 0,
    val sourceSizeBytes: Long = 0L,
    val thumbnailPreviewFile: File? = null,
    val thumbnailTimestampMs: Long? = null,
) {
    val isEdited: Boolean
        get() = editParams?.hasAnyEdits == true
}

data class StegoDraftUiState(
    val enabled: Boolean = false,
    val layerType: StegoLayerType = StegoLayerType.TEXT_MESSAGE,
    val passphrase: String = "",
    val secretMessage: String = "",
    val secretPhotoUri: Uri? = null,
    val secretAudioFile: File? = null,
    val secretAudioDurationMs: Long = 0L,
) {
    val isConfigured: Boolean
        get() = enabled && passphrase.trim().isNotEmpty() && when (layerType) {
            StegoLayerType.TEXT_MESSAGE -> secretMessage.trim().isNotEmpty()
            StegoLayerType.VOICE_NOTE -> secretAudioFile?.exists() == true
            StegoLayerType.PRIVATE_PHOTO -> secretPhotoUri != null
        }
}

data class CreatePostUiState(
    val contentMode: CreateContentMode = CreateContentMode.POST,
    val selectedItems: List<SelectedMediaSlide> = emptyList(),
    val videoExportProfile: VideoExportProfile = VideoExportProfile.STANDARD_720P,
    val isUpdatingCoverFrame: Boolean = false,
    val caption: String = "",
    val location: String = "",
    val isCloseFriendsStory: Boolean = false,
    val isPrivate: Boolean = false,
    val gyroDepthEnabled: Boolean = true,
    val stego: StegoDraftUiState = StegoDraftUiState(),
    val autoDmRule: AutoDmRule = AutoDmRule(),
    val timeCapsule: TimeCapsuleConfig = TimeCapsuleConfig(),
    val creatorUsername: String = "you",
    val isInspecting: Boolean = false,
    val uploadProgress: UploadProgress = UploadProgress(),
    val errorMessage: String? = null,
) {
    val selectedUri: Uri?
        get() = selectedItems.firstOrNull()?.uri

    val mediaType: MediaType
        get() = selectedItems.firstOrNull()?.mediaType ?: MediaType.IMAGE

    val durationMs: Long
        get() = selectedItems.firstOrNull()?.durationMs ?: 0L

    val aspectRatio: Float
        get() = selectedItems.firstOrNull()?.aspectRatio ?: 1f

    val hasSelectedVideo: Boolean
        get() = selectedItems.any { it.mediaType == MediaType.VIDEO }

    val hasSelectedImage: Boolean
        get() = selectedItems.any { it.mediaType == MediaType.IMAGE }

    val isUploading: Boolean
        get() = uploadProgress.stage != UploadStage.IDLE && uploadProgress.stage != UploadStage.DONE

    val canSubmit: Boolean
        get() = selectedItems.isNotEmpty() && !isInspecting && !isUploading
}

class CreatePostViewModel(
    private val repository: MonogramRepository,
    private val mediaProcessor: MediaProcessor,
    val aiStudioRepository: com.example.data.AiStudioRepository,
    private val aiDirectorEngine: AiDirectorEngine? = null,
    private val steganographyManager: SteganographyManager? = null,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CreatePostUiState())
    val uiState: StateFlow<CreatePostUiState> = _uiState.asStateFlow()

    private val _aiDirectorState = MutableStateFlow(AiDirectorUiState())
    val aiDirectorState: StateFlow<AiDirectorUiState> = _aiDirectorState.asStateFlow()

    private var coverExtractJob: Job? = null
    private var directorRenderJob: Job? = null

    init {
        viewModelScope.launch {
            repository.sessionFlow.collect { session ->
                if (session != null) {
                    _uiState.update { it.copy(creatorUsername = session.username.ifBlank { "you" }) }
                }
            }
        }
    }

    fun setContentMode(mode: CreateContentMode) {
        if (_uiState.value.isUploading) return
        _uiState.update { current ->
            val filtered = when (mode) {
                CreateContentMode.REEL -> current.selectedItems.filter { it.mediaType == MediaType.VIDEO }.take(1)
                CreateContentMode.STORY -> current.selectedItems.take(1)
                CreateContentMode.POST -> current.selectedItems
            }
            val removed = current.selectedItems.filterNot { it in filtered }
            removed.forEach { runCatching { it.thumbnailPreviewFile?.delete() } }
            current.copy(
                contentMode = mode,
                selectedItems = filtered,
                errorMessage = null,
            )
        }
    }

    fun setVideoExportProfile(profile: VideoExportProfile) {
        if (_uiState.value.isUploading) return
        _uiState.update { it.copy(videoExportProfile = profile) }
    }

    fun updateVideoCoverTimestamp(index: Int, timestampMs: Long) {
        val current = _uiState.value
        if (current.isUploading) return
        val slide = current.selectedItems.getOrNull(index) ?: return
        if (slide.mediaType != MediaType.VIDEO) return

        val clampedMs = timestampMs.coerceIn(0L, slide.durationMs.coerceAtLeast(0L))
        _uiState.update { state ->
            val mutable = state.selectedItems.toMutableList()
            if (index in mutable.indices) {
                mutable[index] = mutable[index].copy(thumbnailTimestampMs = clampedMs)
            }
            state.copy(selectedItems = mutable, isUpdatingCoverFrame = true)
        }

        coverExtractJob?.cancel()
        coverExtractJob = viewModelScope.launch {
            delay(180L)
            val thumbFile = mediaProcessor.extractVideoCoverPreview(
                uri = slide.uri,
                timestampMs = clampedMs,
                durationMs = slide.durationMs,
            )
            _uiState.update { state ->
                val mutable = state.selectedItems.toMutableList()
                val target = mutable.getOrNull(index)
                if (target != null && target.uri == slide.uri && thumbFile != null) {
                    val previous = target.thumbnailPreviewFile
                    mutable[index] = target.copy(
                        thumbnailPreviewFile = thumbFile,
                        thumbnailTimestampMs = clampedMs,
                    )
                    if (previous != null && previous != thumbFile) {
                        runCatching { previous.delete() }
                    }
                } else if (thumbFile != null) {
                    runCatching { thumbFile.delete() }
                }
                state.copy(selectedItems = mutable, isUpdatingCoverFrame = false)
            }
        }
    }

    fun addGeneratedImage(uri: Uri, aspectRatio: Float) {
        if (_uiState.value.isUploading) return
        _uiState.update { current ->
            val targetMode = if (current.contentMode == CreateContentMode.REEL) {
                CreateContentMode.POST
            } else {
                current.contentMode
            }
            val slide = SelectedMediaSlide(
                uri = uri,
                mediaType = MediaType.IMAGE,
                durationMs = 0L,
                aspectRatio = aspectRatio.coerceIn(0.45f, 2.2f),
                originalUri = uri,
            )
            val nextItems = if (targetMode == CreateContentMode.POST) {
                current.selectedItems + slide
            } else {
                listOf(slide)
            }
            current.copy(
                contentMode = targetMode,
                selectedItems = nextItems,
                errorMessage = null,
            )
        }
    }

    fun applyRemixedPhoto(
        bakedUri: Uri,
        originalUri: Uri,
        aspectRatio: Float,
        editParams: PhotoEditParams,
        sourceUsername: String,
    ) {
        if (_uiState.value.isUploading) return
        val slide = SelectedMediaSlide(
            uri = bakedUri,
            mediaType = MediaType.IMAGE,
            durationMs = 0L,
            aspectRatio = aspectRatio.coerceIn(0.45f, 2.2f),
            originalUri = originalUri,
            editParams = editParams,
        )
        _uiState.update { current ->
            current.copy(
                contentMode = CreateContentMode.POST,
                selectedItems = listOf(slide),
                caption = if (current.caption.isBlank() && sourceUsername.isNotBlank()) {
                    "Remixed @$sourceUsername's look ✨"
                } else {
                    current.caption
                },
                errorMessage = null,
            )
        }
    }

    fun onMediaSelected(uri: Uri) {
        onMultipleMediaSelected(listOf(uri), append = _uiState.value.contentMode == CreateContentMode.POST)
    }

    fun onMultipleMediaSelected(uris: List<Uri>, append: Boolean = true) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isInspecting = true, errorMessage = null) }
            val mode = _uiState.value.contentMode
            val accepted = mutableListOf<SelectedMediaSlide>()
            var skippedMessage: String? = null

            for (uri in uris) {
                try {
                    val inspected = mediaProcessor.inspectUri(uri)
                    if (mode == CreateContentMode.REEL && inspected.mediaType != MediaType.VIDEO) {
                        runCatching { inspected.previewThumbnailFile?.delete() }
                        skippedMessage = "Reels require a video clip (up to 60 seconds)."
                        continue
                    }
                    if (inspected.mediaType == MediaType.VIDEO && inspected.durationMs > 61_500L) {
                        runCatching { inspected.previewThumbnailFile?.delete() }
                        skippedMessage = "Skipped a video longer than 60 seconds."
                        continue
                    }
                    accepted += SelectedMediaSlide(
                        uri = inspected.uri,
                        mediaType = inspected.mediaType,
                        durationMs = inspected.durationMs,
                        aspectRatio = inspected.aspectRatio,
                        sourceWidth = inspected.width,
                        sourceHeight = inspected.height,
                        sourceSizeBytes = inspected.sizeBytes,
                        thumbnailPreviewFile = inspected.previewThumbnailFile,
                    )
                } catch (e: Exception) {
                    skippedMessage = e.message ?: "Could not read one of the selected media items."
                }
            }

            _uiState.update { current ->
                val nextItems = when {
                    accepted.isEmpty() -> current.selectedItems
                    mode == CreateContentMode.POST && append -> current.selectedItems + accepted
                    mode == CreateContentMode.POST -> accepted
                    else -> accepted.take(1)
                }
                current.copy(
                    selectedItems = nextItems,
                    isInspecting = false,
                    errorMessage = skippedMessage,
                )
            }
        }
    }

    fun removeMediaAt(index: Int) {
        if (_uiState.value.isUploading) return
        _uiState.update { current ->
            if (index !in current.selectedItems.indices) return@update current
            val mutable = current.selectedItems.toMutableList()
            val removed = mutable.removeAt(index)
            runCatching { removed.thumbnailPreviewFile?.delete() }
            current.copy(selectedItems = mutable, errorMessage = null)
        }
    }

    fun moveMediaItem(fromIndex: Int, toIndex: Int) {
        if (_uiState.value.isUploading) return
        _uiState.update { current ->
            if (fromIndex !in current.selectedItems.indices || toIndex !in current.selectedItems.indices) {
                return@update current
            }
            val mutable = current.selectedItems.toMutableList()
            val item = mutable.removeAt(fromIndex)
            mutable.add(toIndex, item)
            current.copy(selectedItems = mutable)
        }
    }

    fun applyPhotoEdit(
        index: Int,
        editedUri: Uri,
        params: PhotoEditParams,
        updatedAspectRatio: Float,
    ) {
        if (_uiState.value.isUploading) return
        _uiState.update { current ->
            if (index !in current.selectedItems.indices) return@update current
            val mutable = current.selectedItems.toMutableList()
            val target = mutable[index]
            mutable[index] = target.copy(
                uri = if (params.hasAnyEdits) editedUri else target.originalUri,
                aspectRatio = updatedAspectRatio,
                editParams = params.takeIf { it.hasAnyEdits },
            )
            current.copy(selectedItems = mutable, errorMessage = null)
        }
    }

    fun revertPhotoEdit(index: Int) {
        if (_uiState.value.isUploading) return
        _uiState.update { current ->
            if (index !in current.selectedItems.indices) return@update current
            val mutable = current.selectedItems.toMutableList()
            val target = mutable[index]
            mutable[index] = target.copy(
                uri = target.originalUri,
                editParams = null,
            )
            current.copy(selectedItems = mutable, errorMessage = null)
        }
    }

    fun onCaptionChanged(value: String) {
        _uiState.update { it.copy(caption = value.take(1000), errorMessage = null) }
    }

    fun onLocationChanged(value: String) {
        _uiState.update { it.copy(location = value.take(80), errorMessage = null) }
    }

    fun setCloseFriendsStory(enabled: Boolean) {
        if (_uiState.value.isUploading) return
        _uiState.update {
            it.copy(
                isCloseFriendsStory = enabled,
                isPrivate = if (enabled) false else it.isPrivate,
            )
        }
    }

    fun setPrivate(enabled: Boolean) {
        if (_uiState.value.isUploading) return
        _uiState.update {
            it.copy(
                isPrivate = enabled,
                isCloseFriendsStory = if (enabled) false else it.isCloseFriendsStory,
            )
        }
    }

    fun toggleGyroDepthEnabled(enabled: Boolean) {
        if (_uiState.value.isUploading) return
        _uiState.update { it.copy(gyroDepthEnabled = enabled) }
    }

    fun clearSelectedMedia() {
        if (_uiState.value.isUploading) return
        _uiState.value.selectedItems.forEach { runCatching { it.thumbnailPreviewFile?.delete() } }
        _uiState.update {
            it.copy(
                selectedItems = emptyList(),
                errorMessage = null,
                uploadProgress = UploadProgress(),
            )
        }
    }

    fun setError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    // ---- Feature 12: Steganographic "Hidden Layer" Draft Actions ----

    fun toggleStegoEnabled(enabled: Boolean) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                stego = state.stego.copy(enabled = enabled),
                errorMessage = null,
            )
        }
    }

    fun setStegoLayerType(layerType: StegoLayerType) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                stego = state.stego.copy(layerType = layerType),
                errorMessage = null,
            )
        }
    }

    fun onStegoPassphraseChanged(value: String) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                stego = state.stego.copy(passphrase = value.take(64)),
                errorMessage = null,
            )
        }
    }

    fun onStegoSecretMessageChanged(value: String) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                stego = state.stego.copy(secretMessage = value.take(2000)),
                errorMessage = null,
            )
        }
    }

    fun setStegoSecretPhoto(uri: Uri?) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                stego = state.stego.copy(
                    enabled = uri != null || state.stego.enabled,
                    layerType = if (uri != null) StegoLayerType.PRIVATE_PHOTO else state.stego.layerType,
                    secretPhotoUri = uri,
                ),
                errorMessage = null,
            )
        }
    }

    fun setStegoSecretAudio(file: File, durationMs: Long) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            val old = state.stego.secretAudioFile
            if (old != null && old != file) {
                runCatching { old.delete() }
            }
            state.copy(
                stego = state.stego.copy(
                    enabled = true,
                    layerType = StegoLayerType.VOICE_NOTE,
                    secretAudioFile = file,
                    secretAudioDurationMs = durationMs,
                ),
                errorMessage = null,
            )
        }
    }

    fun clearStegoSecretAudio() {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            runCatching { state.stego.secretAudioFile?.delete() }
            state.copy(
                stego = state.stego.copy(
                    secretAudioFile = null,
                    secretAudioDurationMs = 0L,
                ),
            )
        }
    }

    // ---- Auto DM on Comment Draft Actions ----

    fun toggleAutoDmEnabled(enabled: Boolean) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                autoDmRule = state.autoDmRule.copy(enabled = enabled),
                errorMessage = null,
            )
        }
    }

    fun setAutoDmTriggerMode(mode: AutoDmTriggerMode) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                autoDmRule = state.autoDmRule.copy(triggerMode = mode),
                errorMessage = null,
            )
        }
    }

    fun onAutoDmKeywordsChanged(value: String) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                autoDmRule = state.autoDmRule.copy(keywords = value.take(140)),
                errorMessage = null,
            )
        }
    }

    fun onAutoDmMessageChanged(value: String) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                autoDmRule = state.autoDmRule.copy(dmMessage = value.take(500)),
                errorMessage = null,
            )
        }
    }

    fun onAutoDmCtaLabelChanged(value: String) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                autoDmRule = state.autoDmRule.copy(ctaLabel = value.take(40)),
                errorMessage = null,
            )
        }
    }

    fun onAutoDmCtaUrlChanged(value: String) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                autoDmRule = state.autoDmRule.copy(ctaUrl = value.take(280)),
                errorMessage = null,
            )
        }
    }

    fun toggleAutoDmRequireFollower(requireFollower: Boolean) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                autoDmRule = state.autoDmRule.copy(requireFollower = requireFollower),
                errorMessage = null,
            )
        }
    }

    fun toggleAutoDmPublicReplyEnabled(enabled: Boolean) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                autoDmRule = state.autoDmRule.copy(publicReplyEnabled = enabled),
                errorMessage = null,
            )
        }
    }

    fun onAutoDmPublicReplyTextChanged(value: String) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                autoDmRule = state.autoDmRule.copy(publicReplyText = value.take(140)),
                errorMessage = null,
            )
        }
    }

    fun toggleTimeCapsuleEnabled(enabled: Boolean) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                timeCapsule = state.timeCapsule.copy(enabled = enabled),
                errorMessage = null,
            )
        }
    }

    fun setTimeCapsulePreset(preset: TimeCapsulePreset) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                timeCapsule = state.timeCapsule.copy(preset = preset),
                errorMessage = null,
            )
        }
    }

    fun setTimeCapsuleCustomHours(hours: Int) {
        if (_uiState.value.isUploading) return
        val clamped = hours.coerceIn(TimeCapsuleClock.MIN_CUSTOM_HOURS, TimeCapsuleClock.MAX_CUSTOM_HOURS)
        _uiState.update { state ->
            state.copy(
                timeCapsule = state.timeCapsule.copy(
                    preset = TimeCapsulePreset.CUSTOM,
                    customHours = clamped,
                ),
                errorMessage = null,
            )
        }
    }

    fun onTimeCapsuleTeaserChanged(note: String) {
        if (_uiState.value.isUploading) return
        _uiState.update { state ->
            state.copy(
                timeCapsule = state.timeCapsule.copy(teaserNote = note.take(140)),
                errorMessage = null,
            )
        }
    }

    fun publish(
        onPostPublished: (PostItem) -> Unit,
        onStoryPublished: () -> Unit,
    ) {
        val state = _uiState.value
        val items = state.selectedItems
        if (items.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Choose a photo or video before sharing.") }
            return
        }
        if (state.isUploading) return

        val pendingAutoDmRule = if (state.contentMode != CreateContentMode.STORY && state.autoDmRule.enabled) {
            val rule = state.autoDmRule
            if (rule.triggerMode == AutoDmTriggerMode.SPECIFIC_KEYWORD && rule.parsedKeywords.isEmpty()) {
                _uiState.update {
                    it.copy(errorMessage = "Enter at least one trigger keyword (e.g. LINK, GUIDE) or switch to Any Comment.")
                }
                return
            }
            if (rule.dmMessage.trim().isEmpty() && rule.normalizedCtaUrl.isEmpty()) {
                _uiState.update {
                    it.copy(errorMessage = "Enter an Auto DM message or an Action URL before publishing.")
                }
                return
            }
            if (rule.ctaUrl.trim().isNotEmpty() && rule.normalizedCtaUrl.isEmpty()) {
                _uiState.update {
                    it.copy(errorMessage = "Enter a valid website URL for the Auto DM action button.")
                }
                return
            }
            rule
        } else {
            null
        }

        viewModelScope.launch {
            _uiState.update { it.copy(errorMessage = null) }

            val preparedStegoLayer: StegoLayerInput? = if (state.stego.enabled && state.hasSelectedImage) {
                val mgr = steganographyManager
                if (mgr == null) {
                    _uiState.update { it.copy(errorMessage = "Steganography engine unavailable.") }
                    return@launch
                }
                val pass = state.stego.passphrase.trim()
                if (pass.isEmpty()) {
                    _uiState.update { it.copy(errorMessage = "Enter a secret decryption key to embed the hidden layer.") }
                    return@launch
                }
                try {
                    mgr.prepareLayerInput(
                        layerType = state.stego.layerType,
                        passphrase = pass,
                        secretMessage = state.stego.secretMessage,
                        secretAudioFile = state.stego.secretAudioFile,
                        secretAudioDurationMs = state.stego.secretAudioDurationMs,
                        secretPhotoUri = state.stego.secretPhotoUri,
                    )
                } catch (t: Throwable) {
                    _uiState.update { it.copy(errorMessage = t.message ?: "Could not prepare hidden pixel layer.") }
                    return@launch
                }
            } else {
                null
            }

            if (state.contentMode == CreateContentMode.STORY) {
                val first = items.first()
                val res = repository.publishStory(
                    uri = first.uri,
                    mediaType = first.mediaType,
                    caption = state.caption,
                    isCloseFriends = state.isCloseFriendsStory,
                    isPrivate = state.isPrivate,
                    videoProfile = state.videoExportProfile,
                    thumbnailTimestampMs = first.thumbnailTimestampMs,
                    stegoLayer = if (first.mediaType == MediaType.IMAGE) preparedStegoLayer else null,
                    onProgress = { progress -> _uiState.update { it.copy(uploadProgress = progress) } },
                )
                when (res) {
                    is AppResult.Success -> {
                        if (preparedStegoLayer != null) {
                            steganographyManager?.rememberKey(res.data.id, preparedStegoLayer.passphrase)
                        }
                        runCatching { state.stego.secretAudioFile?.delete() }
                        items.forEach { runCatching { it.thumbnailPreviewFile?.delete() } }
                        _uiState.value = CreatePostUiState(creatorUsername = state.creatorUsername)
                        onStoryPublished()
                    }
                    is AppResult.Error -> {
                        _uiState.update {
                            it.copy(uploadProgress = UploadProgress(), errorMessage = res.message)
                        }
                    }
                }
            } else {
                val thumbMap = items.mapIndexedNotNull { idx, slide ->
                    slide.thumbnailTimestampMs?.let { idx to it }
                }.toMap()
                val stegoMap = if (preparedStegoLayer != null) {
                    val targetImageIdx = items.indexOfFirst { it.mediaType == MediaType.IMAGE }
                    if (targetImageIdx >= 0) mapOf(targetImageIdx to preparedStegoLayer) else emptyMap()
                } else {
                    emptyMap()
                }
                val res = repository.publishCarouselPost(
                    items = items.map { it.uri to it.mediaType },
                    caption = state.caption,
                    location = state.location,
                    isPrivate = state.isPrivate,
                    videoProfile = state.videoExportProfile,
                    thumbnailTimestampsByIndex = thumbMap,
                    stegoLayersByIndex = stegoMap,
                    autoDmRule = pendingAutoDmRule,
                    timeCapsule = state.timeCapsule.takeIf { it.enabled },
                    onProgress = { progress -> _uiState.update { it.copy(uploadProgress = progress) } },
                )
                when (res) {
                    is AppResult.Success -> {
                        if (preparedStegoLayer != null) {
                            steganographyManager?.rememberKey(res.data.id, preparedStegoLayer.passphrase)
                        }
                        val firstEdited = items.firstOrNull { it.editParams != null }?.editParams
                        if (firstEdited != null) {
                            val recipe = RemixStyleHelper.fromEditParams(
                                postId = res.data.id,
                                authorUsername = res.data.authorUsername,
                                params = firstEdited,
                            )
                            repository.saveRemixRecipe(recipe)
                        }
                        runCatching { state.stego.secretAudioFile?.delete() }
                        items.forEach { runCatching { it.thumbnailPreviewFile?.delete() } }
                        _uiState.value = CreatePostUiState(creatorUsername = state.creatorUsername)
                        onPostPublished(res.data)
                    }
                    is AppResult.Error -> {
                        _uiState.update {
                            it.copy(uploadProgress = UploadProgress(), errorMessage = res.message)
                        }
                    }
                }
            }
        }
    }

    // ---- Feature 5: One-Tap AI Director for Reels ----

    fun prefillAiDirectorFromDraft() {
        val currentDirector = _aiDirectorState.value
        if (currentDirector.clips.isNotEmpty() || currentDirector.isWorking) return
        val seedSlides = _uiState.value.selectedItems.take(6)
        if (seedSlides.isEmpty()) return
        val engine = aiDirectorEngine ?: return
        viewModelScope.launch {
            val inspected = seedSlides.mapNotNull { slide ->
                runCatching { engine.inspectAndTrimClip(slide.uri) }.getOrNull()
            }
            if (inspected.isNotEmpty()) {
                _aiDirectorState.update { it.copy(clips = inspected, errorMessage = null) }
            }
        }
    }

    fun addDirectorClips(uris: List<Uri>) {
        if (uris.isEmpty() || _aiDirectorState.value.isWorking) return
        val engine = aiDirectorEngine ?: return
        viewModelScope.launch {
            _aiDirectorState.update {
                it.copy(
                    stage = AiDirectorStage.TRIMMING_DEAD_AIR,
                    progressPercent = 18,
                    statusDetail = "Inspecting clips & trimming dead air…",
                    errorMessage = null,
                )
            }
            val currentCount = _aiDirectorState.value.clips.size
            val slotsLeft = (6 - currentCount).coerceAtLeast(0)
            val added = mutableListOf<DirectorClipInput>()
            for (uri in uris.take(slotsLeft)) {
                runCatching { engine.inspectAndTrimClip(uri) }
                    .onSuccess { added += it }
            }
            _aiDirectorState.update { state ->
                val combined = (state.clips + added).take(6)
                state.copy(
                    clips = combined,
                    stage = AiDirectorStage.IDLE,
                    progressPercent = 0,
                    statusDetail = "",
                    renderedReelUri = null,
                    errorMessage = if (added.isEmpty() && uris.isNotEmpty()) {
                        "Could not read the selected clips."
                    } else null,
                )
            }
        }
    }

    fun removeDirectorClip(index: Int) {
        if (_aiDirectorState.value.isWorking) return
        _aiDirectorState.update { state ->
            if (index !in state.clips.indices) return@update state
            val next = state.clips.toMutableList().apply { removeAt(index) }
            state.copy(clips = next, renderedReelUri = null, errorMessage = null)
        }
    }

    fun moveDirectorClip(fromIndex: Int, toIndex: Int) {
        if (_aiDirectorState.value.isWorking) return
        _aiDirectorState.update { state ->
            if (fromIndex !in state.clips.indices || toIndex !in state.clips.indices) return@update state
            val next = state.clips.toMutableList()
            val item = next.removeAt(fromIndex)
            next.add(toIndex, item)
            state.copy(clips = next, renderedReelUri = null)
        }
    }

    fun setDirectorVibe(vibe: DirectorVibe) {
        if (_aiDirectorState.value.isWorking) return
        _aiDirectorState.update { it.copy(selectedVibe = vibe, errorMessage = null) }
    }

    fun setDirectorAudioPreset(preset: DirectorAudioPreset) {
        if (_aiDirectorState.value.isWorking) return
        _aiDirectorState.update {
            it.copy(
                selectedAudioPreset = preset,
                customAudioUri = null,
                customAudioLabel = null,
                errorMessage = null,
            )
        }
    }

    fun setCustomDirectorAudio(uri: Uri, label: String) {
        if (_aiDirectorState.value.isWorking) return
        _aiDirectorState.update {
            it.copy(customAudioUri = uri, customAudioLabel = label, errorMessage = null)
        }
    }

    fun clearCustomDirectorAudio() {
        if (_aiDirectorState.value.isWorking) return
        _aiDirectorState.update {
            it.copy(customAudioUri = null, customAudioLabel = null)
        }
    }

    fun runAiDirector() {
        val current = _aiDirectorState.value
        val engine = aiDirectorEngine ?: return
        if (!current.canDirect) return

        directorRenderJob?.cancel()
        directorRenderJob = viewModelScope.launch {
            _aiDirectorState.update {
                it.copy(
                    stage = AiDirectorStage.ANALYZING_BEATS,
                    progressPercent = 6,
                    statusDetail = "Initializing AI Director…",
                    renderedReelUri = null,
                    errorMessage = null,
                )
            }
            try {
                val result = engine.renderBeatSyncedReel(
                    clips = current.clips,
                    vibe = current.selectedVibe,
                    preset = current.selectedAudioPreset,
                    customAudioUri = current.customAudioUri,
                    customAudioLabel = current.customAudioLabel,
                    onProgress = { stage, pct, detail, grid, plan ->
                        _aiDirectorState.update { state ->
                            state.copy(
                                stage = stage,
                                progressPercent = pct,
                                statusDetail = detail,
                                beatGrid = grid ?: state.beatGrid,
                                cutPlan = plan ?: state.cutPlan,
                            )
                        }
                    },
                )
                _aiDirectorState.update {
                    it.copy(
                        stage = AiDirectorStage.READY,
                        progressPercent = 100,
                        renderedReelUri = result.outputUri,
                        cutPlan = result.cutPlan,
                        beatGrid = result.cutPlan.beatGrid,
                        errorMessage = null,
                    )
                }
            } catch (e: Exception) {
                _aiDirectorState.update {
                    it.copy(
                        stage = AiDirectorStage.ERROR,
                        progressPercent = 0,
                        statusDetail = "",
                        errorMessage = e.message ?: "AI Director failed to render Reel.",
                    )
                }
            }
        }
    }

    fun applyDirectedReelToPost(renderedUri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isInspecting = true, errorMessage = null) }
            runCatching { mediaProcessor.inspectUri(renderedUri) }
                .onSuccess { inspected ->
                    val slide = SelectedMediaSlide(
                        uri = inspected.uri,
                        mediaType = MediaType.VIDEO,
                        durationMs = inspected.durationMs,
                        aspectRatio = 9f / 16f,
                        sourceWidth = inspected.width,
                        sourceHeight = inspected.height,
                        sourceSizeBytes = inspected.sizeBytes,
                        thumbnailPreviewFile = inspected.previewThumbnailFile,
                    )
                    _uiState.update { current ->
                        current.selectedItems.forEach { runCatching { it.thumbnailPreviewFile?.delete() } }
                        current.copy(
                            contentMode = CreateContentMode.REEL,
                            selectedItems = listOf(slide),
                            isInspecting = false,
                            errorMessage = null,
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isInspecting = false,
                            errorMessage = err.message ?: "Could not load directed Reel.",
                        )
                    }
                }
        }
    }

    override fun onCleared() {
        coverExtractJob?.cancel()
        directorRenderJob?.cancel()
        runCatching { _uiState.value.stego.secretAudioFile?.delete() }
        _uiState.value.selectedItems.forEach { runCatching { it.thumbnailPreviewFile?.delete() } }
        super.onCleared()
    }

    class Factory(
        private val repository: MonogramRepository,
        private val mediaProcessor: MediaProcessor,
        private val aiStudioRepository: com.example.data.AiStudioRepository,
        private val aiDirectorEngine: AiDirectorEngine? = null,
        private val steganographyManager: SteganographyManager? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            CreatePostViewModel(
                repository = repository,
                mediaProcessor = mediaProcessor,
                aiStudioRepository = aiStudioRepository,
                aiDirectorEngine = aiDirectorEngine,
                steganographyManager = steganographyManager,
            ) as T
    }
}
