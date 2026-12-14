package com.example.data

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.LruCache
import com.example.domain.VoiceLanguage
import com.example.domain.VoiceNoteSummarizer
import com.example.domain.VoiceNoteTranscript
import com.example.domain.VoiceSummaryOutput
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

sealed class TranscriptionOutcome {
    data class Success(val transcript: VoiceNoteTranscript) : TranscriptionOutcome()
    data class Unavailable(val reason: String, val needsNewerAndroidForFile: Boolean = false) : TranscriptionOutcome()
}

/**
 * On-device Speech-to-Text, ML Kit Language Identification, and 1-tap Multilingual Translation
 * engine powering Voice Notes ([VoiceNoteBubble]) and Real-Time Call Captions ([ActiveCallOverlay]).
 */
class VoiceSpeechTranslationEngine(context: Context) {

    private val appContext: Context = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val transcriptCache = LruCache<String, VoiceNoteTranscript>(48)
    private val inFlightTranscriptions = ConcurrentHashMap<String, CompletableDeferred<TranscriptionOutcome>>()
    private val prefs = appContext.getSharedPreferences("monogram_voice_transcripts", Context.MODE_PRIVATE)

    private val languageIdentifier by lazy {
        runCatching { LanguageIdentification.getClient() }.getOrNull()
    }

    fun isSpeechRecognitionAvailable(): Boolean {
        return runCatching {
            SpeechRecognizer.isRecognitionAvailable(appContext) ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext))
        }.getOrDefault(false)
    }

    fun getCachedTranscript(messageId: String): VoiceNoteTranscript? {
        transcriptCache.get(messageId)?.let { return it }
        val savedText = prefs.getString("tx_$messageId", null)?.takeIf { it.isNotBlank() } ?: return null
        val savedLang = prefs.getString("lang_$messageId", "en") ?: "en"
        val summary = VoiceNoteSummarizer.summarize(savedText)
        return VoiceNoteTranscript(
            messageId = messageId,
            originalText = savedText,
            detectedLanguageCode = savedLang,
            summary = summary,
        ).also { transcriptCache.put(messageId, it) }
    }

    fun seedTranscript(
        messageId: String,
        rawText: String,
        languageCodeHint: String? = null,
        durationMs: Long = 0L,
    ): VoiceNoteTranscript? {
        val clean = rawText.trim()
        if (clean.isBlank()) return null
        val existing = getCachedTranscript(messageId)
        val lang = languageCodeHint?.takeIf { it.isNotBlank() && it != "und" }
            ?: existing?.detectedLanguageCode
            ?: VoiceNoteSummarizer.detectScriptLanguageCode(clean)
        val result = (existing ?: VoiceNoteTranscript(
            messageId = messageId,
            originalText = clean,
            detectedLanguageCode = lang,
        )).copy(
            originalText = clean,
            detectedLanguageCode = lang,
            summary = VoiceNoteSummarizer.summarize(clean, durationMs),
        )
        persistTranscript(result)
        return result
    }

    private fun persistTranscript(transcript: VoiceNoteTranscript) {
        transcriptCache.put(transcript.messageId, transcript)
        prefs.edit()
            .putString("tx_${transcript.messageId}", transcript.originalText)
            .putString("lang_${transcript.messageId}", transcript.detectedLanguageCode)
            .apply()
    }

    /**
     * Transcribes an already-recorded `.m4a` voice file on-device via MediaExtractor + MediaCodec
     * -> 16kHz mono PCM pipe -> Android SpeechRecognizer (`EXTRA_AUDIO_SOURCE`, Android 13+).
     */
    suspend fun transcribeAudioSource(
        messageId: String,
        audioUrlOrPath: String,
        durationMs: Long = 0L,
        preferredLanguageTag: String? = null,
        embeddedTranscriptBody: String? = null,
    ): TranscriptionOutcome {
        VoiceNoteSummarizer.extractTranscript(embeddedTranscriptBody)?.let { (text, lang) ->
            val seeded = seedTranscript(messageId, text, lang, durationMs)
            if (seeded != null) return TranscriptionOutcome.Success(seeded)
        }

        getCachedTranscript(messageId)?.let {
            return TranscriptionOutcome.Success(it)
        }

        val inflightKey = "$messageId|${preferredLanguageTag.orEmpty()}"
        inFlightTranscriptions[inflightKey]?.let { existing ->
            return runCatching { existing.await() }.getOrElse {
                TranscriptionOutcome.Unavailable("Transcription interrupted.")
            }
        }

        val deferred = CompletableDeferred<TranscriptionOutcome>()
        val raced = inFlightTranscriptions.putIfAbsent(inflightKey, deferred)
        if (raced != null) {
            return runCatching { raced.await() }.getOrElse {
                TranscriptionOutcome.Unavailable("Transcription interrupted.")
            }
        }

        return try {
            val outcome = runFileTranscriptionInternal(
                messageId = messageId,
                audioUrlOrPath = audioUrlOrPath,
                durationMs = durationMs,
                preferredLanguageTag = preferredLanguageTag,
            )
            deferred.complete(outcome)
            outcome
        } catch (t: Throwable) {
            val err = TranscriptionOutcome.Unavailable(t.message ?: "Unable to transcribe audio.")
            deferred.complete(err)
            err
        } finally {
            inFlightTranscriptions.remove(inflightKey, deferred)
        }
    }

    private suspend fun runFileTranscriptionInternal(
        messageId: String,
        audioUrlOrPath: String,
        durationMs: Long,
        preferredLanguageTag: String?,
    ): TranscriptionOutcome {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return TranscriptionOutcome.Unavailable(
                reason = "On-device file transcription requires Android 13+. Live call captions work on all Android versions.",
                needsNewerAndroidForFile = true,
            )
        }

        if (!isSpeechRecognitionAvailable()) {
            return TranscriptionOutcome.Unavailable(
                reason = "Speech recognition service is unavailable on this device.",
            )
        }

        val localFile = resolveLocalAudioFile(audioUrlOrPath)
            ?: return TranscriptionOutcome.Unavailable("Audio file not ready locally yet.")

        val pcmBytes = withContext(Dispatchers.IO) {
            decodeAudioFileTo16kMonoPcm(localFile)
        }
        if (pcmBytes.isEmpty()) {
            return TranscriptionOutcome.Unavailable("Could not decode voice note audio track.")
        }

        val recognized = recognizePcmViaPipeApi33(
            pcmBytes = pcmBytes,
            languageTag = preferredLanguageTag,
        )

        if (recognized.isNullOrBlank()) {
            return TranscriptionOutcome.Unavailable("No clear speech detected in this voice note.")
        }

        val detectedLang = detectLanguageCode(recognized)
        val summary = VoiceNoteSummarizer.summarize(recognized, durationMs)
        val result = VoiceNoteTranscript(
            messageId = messageId,
            originalText = recognized,
            detectedLanguageCode = detectedLang,
            summary = summary,
        )
        persistTranscript(result)
        return TranscriptionOutcome.Success(result)
    }

    /**
     * Translates a voice note's transcript and AI summary into [targetLanguage] using ML Kit On-Device Translation.
     */
    suspend fun translateVoiceNote(
        transcript: VoiceNoteTranscript,
        targetLanguage: VoiceLanguage,
    ): Result<VoiceNoteTranscript> {
        if (targetLanguage.code == transcript.detectedLanguageCode) {
            return Result.success(transcript)
        }
        if (transcript.translationsByLang.containsKey(targetLanguage.code)) {
            return Result.success(transcript)
        }

        val translatedBody = translateText(
            text = transcript.originalText,
            sourceLangCode = transcript.detectedLanguageCode,
            targetLang = targetLanguage,
        ).getOrElse { return Result.failure(it) }

        val updatedSummaryMap = transcript.translatedSummariesByLang.toMutableMap()
        val origSummary = transcript.summary
        if (origSummary != null && origSummary.tldr.isNotBlank()) {
            val translatedTldr = translateText(
                text = origSummary.tldr,
                sourceLangCode = transcript.detectedLanguageCode,
                targetLang = targetLanguage,
            ).getOrDefault(origSummary.tldr)

            val translatedPoints = origSummary.keyPoints.map { pt ->
                translateText(
                    text = pt,
                    sourceLangCode = transcript.detectedLanguageCode,
                    targetLang = targetLanguage,
                ).getOrDefault(pt)
            }

            updatedSummaryMap[targetLanguage.code] = VoiceSummaryOutput(
                tldr = translatedTldr,
                keyPoints = translatedPoints,
                wordCount = origSummary.wordCount,
                isLongVoiceNote = origSummary.isLongVoiceNote,
            )
        }

        val updated = transcript.copy(
            translationsByLang = transcript.translationsByLang + (targetLanguage.code to translatedBody),
            translatedSummariesByLang = updatedSummaryMap,
        )
        transcriptCache.put(updated.messageId, updated)
        return Result.success(updated)
    }

    /**
     * Identifies text language using ML Kit Language ID with script-range fallback.
     */
    suspend fun detectLanguageCode(text: String): String {
        val clean = text.trim()
        if (clean.length < 2) return "en"
        val fallback = VoiceNoteSummarizer.detectScriptLanguageCode(clean)
        val client = languageIdentifier ?: return fallback

        return withTimeoutOrNull(900L) {
            suspendCancellableCoroutine { cont ->
                client.identifyLanguage(clean)
                    .addOnSuccessListener { tag ->
                        val norm = tag.trim().lowercase()
                        val resolved = if (norm == "und" || norm.isBlank()) fallback else norm
                        if (cont.isActive) cont.resume(resolved)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(fallback)
                    }
            }
        } ?: fallback
    }

    /**
     * Translates arbitrary text on-device using Google ML Kit Translation (`com.google.mlkit:translate`).
     * Downloads the compact offline language model on first request for the pair.
     */
    suspend fun translateText(
        text: String,
        sourceLangCode: String?,
        targetLang: VoiceLanguage,
    ): Result<String> {
        val clean = text.trim()
        if (clean.isBlank()) return Result.success("")

        val detected = sourceLangCode?.takeIf { it.isNotBlank() && it != "und" }
            ?: detectLanguageCode(clean)
        val mlSource = mapToMlKitLanguage(detected)
        val mlTarget = mapToMlKitLanguage(targetLang.code)

        if (mlSource == mlTarget) {
            return Result.success(clean)
        }

        val translator = runCatching {
            Translation.getClient(
                TranslatorOptions.Builder()
                    .setSourceLanguage(mlSource)
                    .setTargetLanguage(mlTarget)
                    .build(),
            )
        }.getOrElse { return Result.failure(it) }

        return try {
            val conditions = DownloadConditions.Builder().build()
            val ready = withTimeoutOrNull(18_000L) {
                suspendCancellableCoroutine<Boolean> { cont ->
                    translator.downloadModelIfNeeded(conditions)
                        .addOnSuccessListener { if (cont.isActive) cont.resume(true) }
                        .addOnFailureListener { if (cont.isActive) cont.resume(false) }
                }
            } ?: false

            if (!ready) {
                return Result.failure(IllegalStateException("Could not prepare ${targetLang.nativeLabel} offline model."))
            }

            val translated = withTimeoutOrNull(5_000L) {
                suspendCancellableCoroutine<String?> { cont ->
                    translator.translate(clean)
                        .addOnSuccessListener { out -> if (cont.isActive) cont.resume(out) }
                        .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                }
            }
            if (translated.isNullOrBlank()) {
                Result.failure(IllegalStateException("Translation timed out."))
            } else {
                Result.success(translated.trim())
            }
        } finally {
            runCatching { translator.close() }
        }
    }

    /**
     * Creates a continuous real-time microphone speech listener for live Call Captions
     * (restarting cleanly between utterances while unmuted).
     */
    fun createLiveSpeechStream(
        onPartialOrFinal: (text: String, isFinal: Boolean) -> Unit,
        onError: (String) -> Unit,
    ): LiveSpeechSession {
        return LiveSpeechSession(
            context = appContext,
            mainHandler = mainHandler,
            onPartialOrFinal = onPartialOrFinal,
            onError = onError,
        )
    }

    private fun mapToMlKitLanguage(code: String): String {
        return when (code.trim().lowercase().substringBefore("-").substringBefore("_")) {
            "kn" -> TranslateLanguage.KANNADA
            "hi" -> TranslateLanguage.HINDI
            "ta" -> TranslateLanguage.TAMIL
            "te" -> TranslateLanguage.TELUGU
            "mr" -> TranslateLanguage.MARATHI
            "bn" -> TranslateLanguage.BENGALI
            "gu" -> TranslateLanguage.GUJARATI
            "es" -> TranslateLanguage.SPANISH
            "fr" -> TranslateLanguage.FRENCH
            "de" -> TranslateLanguage.GERMAN
            "ar" -> TranslateLanguage.ARABIC
            "ja" -> TranslateLanguage.JAPANESE
            else -> TranslateLanguage.ENGLISH
        }
    }

    private suspend fun resolveLocalAudioFile(audioUrlOrPath: String): File? = withContext(Dispatchers.IO) {
        val clean = audioUrlOrPath.trim()
        if (clean.isBlank()) return@withContext null
        if (clean.startsWith("file://")) {
            val file = File(Uri.parse(clean).path.orEmpty())
            return@withContext file.takeIf { it.exists() && it.length() > 0L }
        }
        if (clean.startsWith("/")) {
            val file = File(clean)
            return@withContext file.takeIf { it.exists() && it.length() > 0L }
        }
        if (clean.startsWith("http://") || clean.startsWith("https://")) {
            val cacheDir = File(appContext.cacheDir, "voice_stt_cache").apply { mkdirs() }
            val cacheKey = clean.hashCode().toUInt().toString(16)
            val cached = File(cacheDir, "audio_$cacheKey.m4a")
            if (cached.exists() && cached.length() > 128L) return@withContext cached
            return@withContext runCatching {
                val req = Request.Builder().url(clean).get().build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@runCatching null
                    val bytes = res.body?.bytes() ?: return@runCatching null
                    val tmp = File(cacheDir, "tmp_${UUID.randomUUID()}.m4a")
                    tmp.writeBytes(bytes)
                    if (!tmp.renameTo(cached)) {
                        cached.writeBytes(bytes)
                        tmp.delete()
                    }
                    cached
                }
            }.getOrNull()
        }
        null
    }

    private fun decodeAudioFileTo16kMonoPcm(file: File): ByteArray {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        val out = ByteArrayOutputStream()
        try {
            extractor.setDataSource(file.absolutePath)
            var audioTrackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    trackFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || trackFormat == null) return ByteArray(0)
            extractor.selectTrack(audioTrackIndex)

            val mime = trackFormat.getString(MediaFormat.KEY_MIME) ?: return ByteArray(0)
            var sampleRate = if (trackFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                trackFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else {
                44_100
            }
            var channelCount = if (trackFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                trackFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else {
                1
            }

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(trackFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            var sawInputEos = false
            var sawOutputEos = false
            val maxDecodedBytes = 16_000 * 2 * 60 // Cap at 60s of speech PCM (~1.9 MB)

            while (!sawOutputEos && out.size() < maxDecodedBytes) {
                if (!sawInputEos) {
                    val inIdx = codec.dequeueInputBuffer(8_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val readSize = extractor.readSampleData(inBuf, 0)
                            if (readSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawInputEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, readSize, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 8_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newFmt = codec.outputFormat
                        if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channelCount = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val shortCount = bufferInfo.size / 2
                            val shorts = ShortArray(shortCount)
                            outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(shorts)
                            val pcm16k = VoiceNoteSummarizer.resamplePcm16To16kMono(
                                pcmShorts = shorts,
                                sampleCount = shortCount,
                                sourceSampleRateHz = sampleRate,
                                channelCount = channelCount,
                            )
                            out.write(pcm16k)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            sawOutputEos = true
                        }
                    }
                }
            }
            return out.toByteArray()
        } catch (_: Throwable) {
            return ByteArray(0)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private suspend fun recognizePcmViaPipeApi33(
        pcmBytes: ByteArray,
        languageTag: String?,
    ): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        val pipe = runCatching { ParcelFileDescriptor.createPipe() }.getOrNull() ?: return null
        val readFd = pipe[0]
        val writeFd = pipe[1]

        return withTimeoutOrNull(14_000L) {
            suspendCancellableCoroutine { cont ->
                var recognizer: SpeechRecognizer? = null
                val latestPartial = StringBuilder()

                mainHandler.post {
                    if (!cont.isActive) {
                        runCatching { readFd.close() }
                        runCatching { writeFd.close() }
                        return@post
                    }
                    recognizer = runCatching {
                        if (SpeechRecognizer.isOnDeviceRecognitionAvailable(appContext)) {
                            SpeechRecognizer.createOnDeviceSpeechRecognizer(appContext)
                        } else {
                            SpeechRecognizer.createSpeechRecognizer(appContext)
                        }
                    }.getOrNull()

                    val rec = recognizer
                    if (rec == null) {
                        runCatching { readFd.close() }
                        runCatching { writeFd.close() }
                        if (cont.isActive) cont.resume(null)
                        return@post
                    }

                    rec.setRecognitionListener(object : RecognitionListener {
                        override fun onReadyForSpeech(params: Bundle?) = Unit
                        override fun onBeginningOfSpeech() = Unit
                        override fun onRmsChanged(rmsdB: Float) = Unit
                        override fun onBufferReceived(buffer: ByteArray?) = Unit
                        override fun onEndOfSpeech() = Unit
                        override fun onEvent(eventType: Int, params: Bundle?) = Unit

                        override fun onPartialResults(partialResults: Bundle?) {
                            val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val first = list?.firstOrNull()?.trim()
                            if (!first.isNullOrBlank()) {
                                latestPartial.clear()
                                latestPartial.append(first)
                            }
                        }

                        override fun onResults(results: Bundle?) {
                            val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            val finalText = list?.firstOrNull()?.trim().orEmpty()
                                .ifBlank { latestPartial.toString().trim() }
                            runCatching { rec.destroy() }
                            runCatching { readFd.close() }
                            if (cont.isActive) cont.resume(finalText.ifBlank { null })
                        }

                        override fun onError(error: Int) {
                            val partial = latestPartial.toString().trim()
                            runCatching { rec.destroy() }
                            runCatching { readFd.close() }
                            if (cont.isActive) cont.resume(partial.ifBlank { null })
                        }
                    })

                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(
                            RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                        )
                        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                        putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, readFd)
                        putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16_000)
                        putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                        putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                        if (!languageTag.isNullOrBlank()) {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                        }
                    }

                    runCatching {
                        rec.startListening(intent)
                    }.onFailure {
                        runCatching { rec.destroy() }
                        runCatching { readFd.close() }
                        runCatching { writeFd.close() }
                        if (cont.isActive) cont.resume(null)
                    }
                }

                // Stream decoded 16kHz PCM bytes into write end of pipe cleanly on IO dispatcher
                kotlinx.coroutines.CoroutineScope(Dispatchers.IO).launch {
                    runCatching {
                        ParcelFileDescriptor.AutoCloseOutputStream(writeFd).use { os ->
                            var offset = 0
                            val chunk = 3_200
                            while (offset < pcmBytes.size && cont.isActive) {
                                val len = minOf(chunk, pcmBytes.size - offset)
                                os.write(pcmBytes, offset, len)
                                offset += len
                            }
                            os.flush()
                        }
                    }.onFailure {
                        runCatching { writeFd.close() }
                    }
                }

                cont.invokeOnCancellation {
                    mainHandler.post { runCatching { recognizer?.destroy() } }
                    runCatching { readFd.close() }
                    runCatching { writeFd.close() }
                }
            }
        }
    }
}

/**
 * Self-restarting live microphone [SpeechRecognizer] session for Real-Time Call Captions.
 */
class LiveSpeechSession(
    private val context: Context,
    private val mainHandler: Handler,
    private val onPartialOrFinal: (text: String, isFinal: Boolean) -> Unit,
    private val onError: (String) -> Unit,
) {
    private var recognizer: SpeechRecognizer? = null
    private var active = false
    private var languageTag: String? = null
    private var consecutiveErrors = 0

    fun start(spokenLanguageTag: String? = null) {
        languageTag = spokenLanguageTag
        if (active) return
        active = true
        consecutiveErrors = 0
        mainHandler.post { startInternal() }
    }

    fun updateLanguage(spokenLanguageTag: String?) {
        languageTag = spokenLanguageTag
        if (active) {
            mainHandler.post {
                runCatching { recognizer?.stopListening() }
                runCatching { recognizer?.destroy() }
                recognizer = null
                startInternal()
            }
        }
    }

    fun stop() {
        active = false
        mainHandler.removeCallbacksAndMessages(null)
        mainHandler.post {
            runCatching { recognizer?.stopListening() }
            runCatching { recognizer?.destroy() }
            recognizer = null
        }
    }

    private fun startInternal() {
        if (!active) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onError("Speech recognition unavailable")
            active = false
            return
        }

        val rec = recognizer ?: runCatching {
            SpeechRecognizer.createSpeechRecognizer(context)
        }.getOrNull()?.also { created ->
            recognizer = created
            created.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    consecutiveErrors = 0
                }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() = Unit
                override fun onEvent(eventType: Int, params: Bundle?) = Unit

                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                    if (!text.isNullOrBlank()) {
                        onPartialOrFinal(text, false)
                    }
                }

                override fun onResults(results: Bundle?) {
                    val text = results
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        ?.trim()
                    if (!text.isNullOrBlank()) {
                        onPartialOrFinal(text, true)
                    }
                    scheduleRestart(delayMs = 180L)
                }

                override fun onError(error: Int) {
                    if (!active) return
                    consecutiveErrors++
                    if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                        onError("Microphone permission required for captions")
                        active = false
                        return
                    }
                    val backoffMs = if (error == SpeechRecognizer.ERROR_NO_MATCH ||
                        error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    ) {
                        220L
                    } else {
                        (500L * consecutiveErrors.coerceAtMost(4))
                    }
                    if (consecutiveErrors > 10 &&
                        error != SpeechRecognizer.ERROR_NO_MATCH &&
                        error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    ) {
                        onError("Live speech recognition paused")
                        active = false
                        return
                    }
                    scheduleRestart(backoffMs)
                }
            })
        }

        if (rec == null) {
            onError("Could not start speech recognizer")
            active = false
            return
        }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            if (!languageTag.isNullOrBlank()) {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            }
        }
        runCatching { rec.startListening(intent) }
    }

    private fun scheduleRestart(delayMs: Long) {
        if (!active) return
        mainHandler.postDelayed({
            if (active) startInternal()
        }, delayMs)
    }
}
