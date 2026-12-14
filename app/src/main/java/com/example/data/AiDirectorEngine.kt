package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Contrast
import androidx.media3.effect.HslAdjustment
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.Presentation
import androidx.media3.effect.RgbAdjustment
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.domain.AiDirectorBeatMath
import com.example.domain.AiDirectorStage
import com.example.domain.DetectedBeatGrid
import com.example.domain.DirectorAudioPreset
import com.example.domain.DirectorClipInput
import com.example.domain.DirectorCutPlan
import com.example.domain.DirectorVibe
import com.example.domain.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class DirectorRenderResult(
    val outputUri: Uri,
    val outputFile: File,
    val thumbnailFile: File?,
    val cutPlan: DirectorCutPlan,
)

class AiDirectorEngine(
    private val context: Context,
    private val mediaProcessor: MediaProcessor,
) {
    private val workDir: File
        get() = File(context.cacheDir, "ai_director").apply { mkdirs() }

    /**
     * Inspects a raw gallery clip or photo and computes its dead-air trim window
     * using real audio RMS envelope analysis (when an audio track exists) combined
     * with keyframe visual luminance/contrast activity scanning.
     */
    suspend fun inspectAndTrimClip(uri: Uri): DirectorClipInput = withContext(Dispatchers.IO) {
        val inspected = mediaProcessor.inspectUri(uri)
        if (inspected.mediaType == MediaType.IMAGE) {
            return@withContext DirectorClipInput(
                uriString = uri.toString(),
                mediaType = MediaType.IMAGE,
                durationMs = 2_400L,
                width = inspected.width.coerceAtLeast(720),
                height = inspected.height.coerceAtLeast(1280),
                activeStartMs = 0L,
                activeEndMs = 2_400L,
                thumbnailPath = uri.toString(),
            )
        }

        val totalMs = inspected.durationMs.coerceAtLeast(1_500L)
        val (trimStartMs, trimEndMs) = scanVideoDeadAirBounds(uri, totalMs)
        DirectorClipInput(
            uriString = uri.toString(),
            mediaType = MediaType.VIDEO,
            durationMs = totalMs,
            width = inspected.width.coerceAtLeast(720),
            height = inspected.height.coerceAtLeast(1280),
            activeStartMs = trimStartMs,
            activeEndMs = trimEndMs,
            thumbnailPath = inspected.previewThumbnailFile?.absolutePath,
        )
    }

    /**
     * Produces a real beat grid + playable WAV/audio URI for either a user-selected audio file
     * (decoded via MediaExtractor + MediaCodec) or a procedural studio beat groove synthesized to WAV.
     */
    suspend fun prepareAudioAndDetectBeats(
        customAudioUri: Uri?,
        customAudioLabel: String?,
        preset: DirectorAudioPreset,
        targetDurationMs: Long,
    ): Pair<Uri, DetectedBeatGrid> = withContext(Dispatchers.IO) {
        if (customAudioUri != null) {
            val label = customAudioLabel?.takeIf { it.isNotBlank() } ?: queryDisplayName(customAudioUri)
            val decoded = runCatching { decodeAudioToMonoPcm(customAudioUri, maxSeconds = 40) }.getOrNull()
            val beatGrid = if (decoded != null && decoded.first.isNotEmpty()) {
                AiDirectorBeatMath.detectBeatsFromPcm(
                    samples = decoded.first,
                    sampleRateHz = decoded.second,
                    fallbackBpm = preset.bpm,
                    sourceLabel = label,
                )
            } else {
                AiDirectorBeatMath.synthesizeFallbackBeatGrid(
                    bpm = preset.bpm,
                    durationMs = targetDurationMs.coerceAtLeast(15_000L),
                    sourceLabel = label,
                )
            }
            return@withContext customAudioUri to beatGrid
        }

        val synthDurationMs = targetDurationMs.coerceIn(16_000L, 32_000L)
        val (wavFile, samples, sampleRate) = synthesizeGrooveWav(preset, synthDurationMs)
        val beatGrid = AiDirectorBeatMath.detectBeatsFromPcm(
            samples = samples,
            sampleRateHz = sampleRate,
            fallbackBpm = preset.bpm,
            sourceLabel = preset.title,
        )
        Uri.fromFile(wavFile) to beatGrid
    }

    /**
     * Builds and renders the final beat-synced, color-graded 9:16 H.264/AAC FastStart Reel MP4
     * using Jetpack Media3 Transformer.
     */
    @OptIn(UnstableApi::class)
    suspend fun renderBeatSyncedReel(
        clips: List<DirectorClipInput>,
        vibe: DirectorVibe,
        preset: DirectorAudioPreset,
        customAudioUri: Uri?,
        customAudioLabel: String?,
        onProgress: (stage: AiDirectorStage, percent: Int, detail: String, beatGrid: DetectedBeatGrid?, plan: DirectorCutPlan?) -> Unit,
    ): DirectorRenderResult {
        require(clips.isNotEmpty()) { "Select at least 1 clip (3–6 recommended) to run AI Director." }
        cleanupOldFiles()

        onProgress(
            AiDirectorStage.ANALYZING_BEATS,
            10,
            "Detecting audio beats & tempo…",
            null,
            null,
        )
        val rawTotalHint = clips.sumOf { it.durationMs.coerceAtLeast(1_500L) }.coerceIn(10_000L, 30_000L)
        val (audioUri, beatGrid) = prepareAudioAndDetectBeats(
            customAudioUri = customAudioUri,
            customAudioLabel = customAudioLabel,
            preset = preset,
            targetDurationMs = rawTotalHint,
        )

        onProgress(
            AiDirectorStage.TRIMMING_DEAD_AIR,
            26,
            "Trimming silent frames & dead air…",
            beatGrid,
            null,
        )
        val reEvaluatedClips = withContext(Dispatchers.IO) {
            clips.map { clip ->
                if (clip.mediaType == MediaType.VIDEO && clip.activeStartMs == 0L && clip.activeEndMs == clip.durationMs) {
                    val (s, e) = scanVideoDeadAirBounds(clip.uri, clip.durationMs)
                    clip.copy(activeStartMs = s, activeEndMs = e)
                } else {
                    clip
                }
            }
        }

        onProgress(
            AiDirectorStage.SYNCING_TIMELINE,
            38,
            "Syncing ${reEvaluatedClips.size} cuts to ${beatGrid.bpm} BPM…",
            beatGrid,
            null,
        )
        val cutPlan = AiDirectorBeatMath.buildBeatSyncedTimeline(
            clips = reEvaluatedClips,
            beatGrid = beatGrid,
            vibe = vibe,
            maxReelDurationMs = 30_000L,
        )

        onProgress(
            AiDirectorStage.RENDERING_REEL,
            44,
            "Color grading & encoding ${vibe.displayName} Reel…",
            beatGrid,
            cutPlan,
        )

        val rawMp4 = File(workDir, "reel_raw_${UUID.randomUUID()}.mp4")
        val renderedOk = tryRenderComposition(
            plan = cutPlan,
            audioUri = audioUri,
            outputFile = rawMp4,
            enableRichEffects = true,
            toneMapHdr = true,
            onPct = { pct ->
                val mapped = 44 + ((pct * 48) / 100)
                onProgress(
                    AiDirectorStage.RENDERING_REEL,
                    mapped.coerceIn(44, 92),
                    "Rendering beat-synced Reel ($pct%)…",
                    beatGrid,
                    cutPlan,
                )
            },
        ) || run {
            Log.w(TAG, "Primary multi-clip render failed; retrying with safe-mode Transformer config.")
            runCatching { rawMp4.delete() }
            tryRenderComposition(
                plan = cutPlan,
                audioUri = audioUri,
                outputFile = rawMp4,
                enableRichEffects = false,
                toneMapHdr = false,
                onPct = { pct ->
                    val mapped = 44 + ((pct * 48) / 100)
                    onProgress(
                        AiDirectorStage.RENDERING_REEL,
                        mapped.coerceIn(44, 92),
                        "Rendering Reel compatibility pass ($pct%)…",
                        beatGrid,
                        cutPlan,
                    )
                },
            )
        }

        if (!renderedOk || !rawMp4.exists() || rawMp4.length() == 0L) {
            runCatching { rawMp4.delete() }
            throw IllegalStateException("Media3 could not render this clip combination on your device.")
        }

        onProgress(
            AiDirectorStage.RENDERING_REEL,
            95,
            "Optimizing MP4 FastStart stream…",
            beatGrid,
            cutPlan,
        )

        val fastStartOut = File(workDir, "reel_directed_${UUID.randomUUID()}.mp4")
        val finalFile = withContext(Dispatchers.IO) {
            when (val opt = Mp4FastStartOptimizer.optimize(rawMp4, fastStartOut)) {
                is FastStartResult.Relocated -> {
                    runCatching { rawMp4.delete() }
                    opt.outputFile
                }
                else -> {
                    runCatching { fastStartOut.delete() }
                    rawMp4
                }
            }
        }

        val thumb = mediaProcessor.videoPipeline.extractThumbnail(
            uri = Uri.fromFile(finalFile),
            durationHintMs = cutPlan.totalDurationMs,
            maxEdgePx = 480,
        )

        onProgress(
            AiDirectorStage.READY,
            100,
            "Directed ${cutPlan.segments.size} cuts • ${beatGrid.bpm} BPM ready!",
            beatGrid,
            cutPlan,
        )

        return DirectorRenderResult(
            outputUri = Uri.fromFile(finalFile),
            outputFile = finalFile,
            thumbnailFile = thumb,
            cutPlan = cutPlan,
        )
    }

    @OptIn(UnstableApi::class)
    private suspend fun tryRenderComposition(
        plan: DirectorCutPlan,
        audioUri: Uri,
        outputFile: File,
        enableRichEffects: Boolean,
        toneMapHdr: Boolean,
        onPct: (Int) -> Unit,
    ): Boolean {
        return try {
            executeMedia3Composition(
                plan = plan,
                audioUri = audioUri,
                outputFile = outputFile,
                enableRichEffects = enableRichEffects,
                toneMapHdr = toneMapHdr,
                onPct = onPct,
            )
            outputFile.exists() && outputFile.length() > 1024L
        } catch (e: Exception) {
            Log.w(TAG, "Director render failed (rich=$enableRichEffects): ${e.message}")
            runCatching { outputFile.delete() }
            false
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun executeMedia3Composition(
        plan: DirectorCutPlan,
        audioUri: Uri,
        outputFile: File,
        enableRichEffects: Boolean,
        toneMapHdr: Boolean,
        onPct: (Int) -> Unit,
    ) = withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { continuation ->
            val mainHandler = Handler(Looper.getMainLooper())
            val progressHolder = ProgressHolder()
            var finished = false

            val listener = object : Transformer.Listener {
                override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                    if (!finished) {
                        finished = true
                        onPct(100)
                        if (continuation.isActive) continuation.resume(Unit)
                    }
                }

                override fun onError(
                    composition: Composition,
                    exportResult: ExportResult,
                    exportException: ExportException,
                ) {
                    if (!finished) {
                        finished = true
                        if (continuation.isActive) continuation.resumeWithException(exportException)
                    }
                }
            }

            val encoderFactory = DefaultEncoderFactory.Builder(context)
                .setEnableFallback(true)
                .setRequestedVideoEncoderSettings(
                    VideoEncoderSettings.Builder()
                        .setBitrate(3_200_000)
                        .build(),
                )
                .build()

            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAudioMimeType(MimeTypes.AUDIO_AAC)
                .setEncoderFactory(encoderFactory)
                .addListener(listener)
                .build()

            val vibe = plan.vibe
            val editedVideoItems = plan.segments.mapIndexed { segIndex, seg ->
                val videoEffects = mutableListOf<Effect>()
                // Normalize output to crisp 720x1280 9:16 vertical Reel frame
                videoEffects += Presentation.createForAspectRatio(
                    9f / 16f,
                    Presentation.LAYOUT_SCALE_TO_FIT_WITH_CROP,
                )
                videoEffects += Presentation.createForHeight(1280)

                if (enableRichEffects) {
                    videoEffects += Contrast(vibe.contrast)
                    videoEffects += RgbAdjustment.Builder()
                        .setRedScale(vibe.redGain)
                        .setGreenScale(vibe.greenGain)
                        .setBlueScale(vibe.blueGain)
                        .build()
                    videoEffects += HslAdjustment.Builder()
                        .adjustHue(vibe.hueAdjust)
                        .adjustSaturation(vibe.saturationAdjust)
                        .build()

                    // Beat-synced kinetic zoom punch transition at cut entry
                    val zoomAmount = vibe.pulseZoomAmount
                    val alternateDir = if (segIndex % 2 == 0) 1f else -1f
                    videoEffects += MatrixTransformation { presentationTimeUs ->
                        val tSec = (presentationTimeUs / 1_000_000f).coerceAtLeast(0f)
                        val punchEnvelope = exp(-tSec * 9.5f)
                        val drift = (tSec * 0.015f).coerceAtMost(0.03f)
                        val scale = 1f + (zoomAmount * punchEnvelope) + drift
                        val panX = alternateDir * (0.035f * punchEnvelope)
                        Matrix().apply {
                            setScale(scale, scale)
                            postTranslate(panX, 0f)
                        }
                    }
                }

                val mediaItem = if (seg.mediaType == MediaType.IMAGE) {
                    MediaItem.Builder()
                        .setUri(seg.uri)
                        .setImageDurationMs(seg.clipDurationMs.coerceAtLeast(800L))
                        .build()
                } else {
                    MediaItem.Builder()
                        .setUri(seg.uri)
                        .setClippingConfiguration(
                            MediaItem.ClippingConfiguration.Builder()
                                .setStartPositionMs(seg.trimStartMs.coerceAtLeast(0L))
                                .setEndPositionMs(seg.trimEndMs.coerceAtLeast(seg.trimStartMs + 450L))
                                .build(),
                        )
                        .build()
                }

                val builder = EditedMediaItem.Builder(mediaItem)
                    .setRemoveAudio(true)
                    .setEffects(Effects(emptyList(), videoEffects))
                if (seg.mediaType == MediaType.IMAGE) {
                    builder.setFrameRate(30)
                }
                builder.build()
            }

            val videoSequence = EditedMediaItemSequence.Builder(editedVideoItems).build()

            val clippedAudioItem = MediaItem.Builder()
                .setUri(audioUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(0L)
                        .setEndPositionMs(plan.totalDurationMs.coerceAtLeast(1500L))
                        .build(),
                )
                .build()
            val editedAudio = EditedMediaItem.Builder(clippedAudioItem)
                .setRemoveVideo(true)
                .build()
            val audioSequence = EditedMediaItemSequence.Builder(listOf(editedAudio))
                .setIsLooping(true)
                .build()

            val compositionBuilder = Composition.Builder(videoSequence, audioSequence)
            if (toneMapHdr) {
                compositionBuilder.setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            }
            transformer.start(compositionBuilder.build(), outputFile.absolutePath)

            val poller = object : Runnable {
                override fun run() {
                    if (finished) return
                    val state = transformer.getProgress(progressHolder)
                    if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                        onPct(progressHolder.progress.coerceIn(0, 99))
                    }
                    if (!finished && state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                        mainHandler.postDelayed(this, 180L)
                    }
                }
            }
            mainHandler.postDelayed(poller, 180L)

            continuation.invokeOnCancellation {
                finished = true
                mainHandler.removeCallbacks(poller)
                runCatching { transformer.cancel() }
                runCatching { outputFile.delete() }
            }
        }
    }

    /**
     * Evaluates audio loudness envelope + keyframe visual energy across 10 windows
     * to detect and trim leading/trailing dead air from raw camera clips.
     */
    private fun scanVideoDeadAirBounds(uri: Uri, totalDurationMs: Long): Pair<Long, Long> {
        if (totalDurationMs < 2_200L) return 0L to totalDurationMs

        val slots = 10
        val visualScores = FloatArray(slots)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            for (i in 0 until slots) {
                val tsUs = (((i + 0.5) / slots.toDouble()) * totalDurationMs * 1000.0).toLong()
                    .coerceIn(0L, (totalDurationMs - 80L).coerceAtLeast(0L) * 1000L)
                val bmp = runCatching {
                    retriever.getFrameAtTime(tsUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }.getOrNull()
                if (bmp != null) {
                    visualScores[i] = computeFrameVisualActivity(bmp)
                    bmp.recycle()
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Dead-air visual scan fallback: ${e.message}")
        } finally {
            runCatching { retriever.release() }
        }

        // Also check audio RMS envelope if the video contains an audio stream
        val audioDecoded = runCatching { decodeAudioToMonoPcm(uri, maxSeconds = 25) }.getOrNull()
        val combinedScores = if (audioDecoded != null && audioDecoded.first.isNotEmpty()) {
            val samples = audioDecoded.first
            val audioSlots = FloatArray(slots)
            var maxRms = 1e-5f
            for (i in 0 until slots) {
                val from = (i * samples.size) / slots
                val to = max(from + 1, ((i + 1) * samples.size) / slots).coerceAtMost(samples.size)
                var sumSq = 0.0
                for (k in from until to) {
                    val v = samples[k] / 32768.0
                    sumSq += v * v
                }
                val rms = sqrt(sumSq / (to - from).coerceAtLeast(1)).toFloat()
                audioSlots[i] = rms
                if (rms > maxRms) maxRms = rms
            }
            val maxVis = visualScores.maxOrNull()?.coerceAtLeast(1e-4f) ?: 1f
            FloatArray(slots) { i ->
                0.55f * (audioSlots[i] / maxRms) + 0.45f * (visualScores[i] / maxVis)
            }
        } else {
            visualScores
        }

        return AiDirectorBeatMath.trimDeadAirFromActivityEnvelope(
            activityScores = combinedScores,
            totalDurationMs = totalDurationMs,
            minKeepMs = 1_100L,
            activityThreshold = 0.24f,
        )
    }

    private fun computeFrameVisualActivity(bitmap: Bitmap): Float {
        val sample = Bitmap.createScaledBitmap(bitmap, 24, 24, false)
        return try {
            val pixels = IntArray(24 * 24)
            sample.getPixels(pixels, 0, 24, 0, 0, 24, 24)
            var sum = 0.0
            var sumSq = 0.0
            for (px in pixels) {
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val luma = 0.299 * r + 0.587 * g + 0.114 * b
                sum += luma
                sumSq += luma * luma
            }
            val n = pixels.size.toDouble()
            val mean = sum / n
            val variance = (sumSq / n) - (mean * mean)
            val lumaGate = if (mean < 14.0) 0.12f else 1.0f
            sqrt(variance.coerceAtLeast(0.0)).toFloat() * lumaGate
        } finally {
            if (sample !== bitmap) sample.recycle()
        }
    }

    private fun decodeAudioToMonoPcm(uri: Uri, maxSeconds: Int): Pair<ShortArray, Int>? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return null

            extractor.selectTrack(audioTrackIndex)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return null
            val sampleRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                44100
            }
            var channelCount = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else {
                1
            }

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()

            val maxSamples = sampleRate * maxSeconds
            val outShorts = ArrayList<Short>(min(maxSamples, sampleRate * 10))
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var iterations = 0

            while (!outputDone && outShorts.size < maxSamples && iterations < 4000) {
                iterations++
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(4_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val size = extractor.readSampleData(inBuf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(
                                    inIdx,
                                    0,
                                    0,
                                    0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM,
                                )
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, size, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 4_000L)
                when {
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val totalShortCount = shortBuf.remaining()
                            var s = 0
                            while (s + channelCount <= totalShortCount && outShorts.size < maxSamples) {
                                var sum = 0
                                for (c in 0 until channelCount) {
                                    sum += shortBuf.get(s + c).toInt()
                                }
                                outShorts.add((sum / channelCount).toShort())
                                s += channelCount
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newFmt = codec.outputFormat
                        if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                    }
                }
            }
            return outShorts.toShortArray() to sampleRate
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Generates a clean, punchy 16-bit PCM WAV track in cache for built-in AI Director vibes
     * so beat detection AND Media3 Transformer audio muxing operate on real PCM audio.
     */
    private fun synthesizeGrooveWav(
        preset: DirectorAudioPreset,
        durationMs: Long,
    ): Triple<File, ShortArray, Int> {
        val sampleRate = 22_050
        val totalSamples = ((sampleRate * durationMs) / 1000L).toInt().coerceAtLeast(sampleRate * 4)
        val samples = ShortArray(totalSamples)

        val beatSamples = (sampleRate * 60.0) / preset.bpm.toDouble()
        val bassRootHz = when (preset) {
            DirectorAudioPreset.MIDNIGHT_BASS -> 55.0
            DirectorAudioPreset.SOLAR_CHORD -> 65.4
            DirectorAudioPreset.HYPER_SNAP -> 61.7
            DirectorAudioPreset.STUDIO_LOFI -> 73.4
        }
        val chordMultipliers = doubleArrayOf(1.0, 1.5, 2.0, 2.38)

        for (i in 0 until totalSamples) {
            val tSec = i.toDouble() / sampleRate.toDouble()
            val beatIdx = (i / beatSamples).toInt()
            val beatPhaseSamples = i - (beatIdx * beatSamples)
            val beatProgressSec = beatPhaseSamples / sampleRate.toDouble()

            // Punchy sub-kick on every beat (sharp transient envelope)
            val kickEnv = exp(-beatProgressSec * 16.0)
            val kickFreq = 46.0 + 105.0 * exp(-beatProgressSec * 28.0)
            val kick = sin(2.0 * PI * kickFreq * beatProgressSec) * kickEnv * 0.56

            // Crisp snare / clap snap on beats 2 & 4
            val isBackbeat = beatIdx % 2 == 1
            val snare = if (isBackbeat && beatProgressSec < 0.16) {
                val env = exp(-beatProgressSec * 22.0)
                val pseudoNoise = sin(i * 1.37) * sin(i * 2.91)
                pseudoNoise * env * 0.28
            } else {
                0.0
            }

            // Warm off-beat synth pad / chord shimmer
            val barIdx = (beatIdx / 4) % chordMultipliers.size
            val rootHz = bassRootHz * chordMultipliers[barIdx]
            val chordTone = (
                sin(2.0 * PI * rootHz * tSec) * 0.18 +
                    sin(2.0 * PI * (rootHz * 1.498) * tSec) * 0.10 +
                    sin(2.0 * PI * (rootHz * 2.378) * tSec) * 0.06
                ) * (0.65 + 0.35 * sin(2.0 * PI * (preset.bpm / 120.0) * tSec))

            val mixed = (kick + snare + chordTone).coerceIn(-0.95, 0.95)
            samples[i] = (mixed * 32000.0).toInt().toShort()
        }

        val wavFile = File(workDir, "groove_${preset.name.lowercase()}_${UUID.randomUUID()}.wav")
        writeMono16BitWav(wavFile, samples, sampleRate)
        return Triple(wavFile, samples, sampleRate)
    }

    private fun writeMono16BitWav(file: File, samples: ShortArray, sampleRate: Int) {
        val dataSize = samples.size * 2
        val byteBuf = ByteArrayOutputStream(44 + dataSize)
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16) // PCM chunk size
        header.putShort(1) // PCM format
        header.putShort(1) // Mono
        header.putInt(sampleRate)
        header.putInt(sampleRate * 2)
        header.putShort(2)
        header.putShort(16)
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        byteBuf.write(header.array())

        val pcmBuf = ByteBuffer.allocate(dataSize).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) pcmBuf.putShort(s)
        byteBuf.write(pcmBuf.array())

        FileOutputStream(file).use { it.write(byteBuf.toByteArray()) }
    }

    private fun queryDisplayName(uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) c.getString(idx) else null
                } else null
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Custom Track"
    }

    private fun cleanupOldFiles() {
        runCatching {
            val cutoff = System.currentTimeMillis() - 90L * 60L * 1000L
            workDir.listFiles()?.forEach { f ->
                if (f.isFile && f.lastModified() < cutoff) f.delete()
            }
        }
    }

    private companion object {
        const val TAG = "AiDirectorEngine"
    }
}
