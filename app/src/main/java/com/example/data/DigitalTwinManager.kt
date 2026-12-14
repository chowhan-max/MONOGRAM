package com.example.data

import android.content.Context
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.DigitalTwinMath
import com.example.domain.TwinAvatarTurn
import com.example.domain.TwinGroupBriefing
import com.example.domain.TwinGroupMessageSample
import com.example.domain.TwinInferenceBackend
import com.example.domain.TwinNegotiationProposal
import com.example.domain.TwinPersonaProfile
import com.example.domain.TwinScheduleSlot
import com.example.domain.TwinToneStyle
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

private val Context.digitalTwinDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "monogram_digital_twin_prefs",
)

data class DigitalTwinUiState(
    val persona: TwinPersonaProfile = TwinPersonaProfile(),
    val activeBackend: TwinInferenceBackend = TwinInferenceBackend.ON_DEVICE_NEURAL_ENGINE,
    val loadedModelFilename: String? = null,
    val isLoadingModel: Boolean = false,
    val isGenerating: Boolean = false,
    val isSpeaking: Boolean = false,
    val isTtsReady: Boolean = false,
    val latestBriefing: TwinGroupBriefing? = null,
    val latestNegotiation: TwinNegotiationProposal? = null,
    val avatarTurns: List<TwinAvatarTurn> = emptyList(),
    val statusNote: String? = null,
    val errorMessage: String? = null,
)

/**
 * Hardware manager for Feature 8: On-Device Neural "Digital Twin" (Autonomous AI Proxy).
 *
 * - Runs a real quantized local LLM via MediaPipe `LlmInference` whenever a `.task`/`.bin`
 *   model file is present or imported via Android SAF (zero storage permissions needed).
 * - Seamlessly backs every feature with Monogram's 100% offline On-Device Neural Engine
 *   when no model file is imported yet or if hardware memory is constrained.
 * - Speaks 10-second unread group briefings aloud via native Android `TextToSpeech`.
 */
class DigitalTwinManager(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val modelsDir: File = File(appContext.filesDir, "digital_twin_models").apply { mkdirs() }

    private val _state = MutableStateFlow(DigitalTwinUiState())
    val state: StateFlow<DigitalTwinUiState> = _state.asStateFlow()

    @Volatile
    private var llmInference: LlmInference? = null

    @Volatile
    private var tts: TextToSpeech? = null

    private object Keys {
        fun toneStyle(uid: String) = stringPreferencesKey("twin_tone_$uid")
        fun busyNote(uid: String) = stringPreferencesKey("twin_busy_$uid")
        fun autoNegotiate(uid: String) = booleanPreferencesKey("twin_auto_neg_$uid")
        fun scheduleEncoded(uid: String) = stringPreferencesKey("twin_sched_$uid")
        fun phrasesEncoded(uid: String) = stringPreferencesKey("twin_phrases_$uid")
        val MODEL_PATH = stringPreferencesKey("twin_local_model_path")
    }

    init {
        initTextToSpeech()
        scope.launch {
            autoLoadPersistedOrBundledModel()
        }
    }

    private fun initTextToSpeech() {
        runCatching {
            tts = TextToSpeech(appContext) { status ->
                val ready = status == TextToSpeech.SUCCESS
                if (ready) {
                    runCatching {
                        tts?.language = Locale.getDefault()
                        tts?.setSpeechRate(1.06f)
                        tts?.setOnUtteranceProgressListener(
                            object : UtteranceProgressListener() {
                                override fun onStart(utteranceId: String?) {
                                    _state.update { it.copy(isSpeaking = true) }
                                }

                                override fun onDone(utteranceId: String?) {
                                    _state.update { it.copy(isSpeaking = false) }
                                }

                                @Deprecated("Deprecated in Java")
                                override fun onError(utteranceId: String?) {
                                    _state.update { it.copy(isSpeaking = false) }
                                }
                            },
                        )
                    }
                }
                _state.update { it.copy(isTtsReady = ready) }
            }
        }
    }

    suspend fun loadPersonaForUser(
        userId: String,
        handle: String,
        bio: String,
        recentUserMessages: List<String> = emptyList(),
    ) = withContext(Dispatchers.IO) {
        val prefs = appContext.digitalTwinDataStore.data.first()
        val storedTone = prefs[Keys.toneStyle(userId)]
        val storedBusy = prefs[Keys.busyNote(userId)]
        val storedAutoNeg = prefs[Keys.autoNegotiate(userId)] ?: true
        val storedSlots = decodeSlots(prefs[Keys.scheduleEncoded(userId)])
        val storedPhrases = prefs[Keys.phrasesEncoded(userId)]
            ?.split("|")
            ?.filter { it.isNotBlank() }
            .orEmpty()

        val learned = if (recentUserMessages.isNotEmpty()) {
            DigitalTwinMath.learnToneFromMessages(
                sentMessages = recentUserMessages,
                fallbackStyle = TwinToneStyle.fromNameOrDefault(storedTone),
            )
        } else {
            null
        }

        val effectiveTone = if (storedTone != null) {
            TwinToneStyle.fromNameOrDefault(storedTone)
        } else {
            learned?.inferredStyle ?: TwinToneStyle.WARM_CASUAL
        }

        val profile = TwinPersonaProfile(
            userId = userId,
            ownerHandle = handle.ifBlank { "you" },
            bio = bio,
            toneStyle = effectiveTone,
            learnedPhrases = (learned?.signatureWords.orEmpty() + storedPhrases).distinct().take(6),
            avgWordsPerMessage = learned?.avgWords ?: 9,
            emojiAffinity = learned?.emojiAffinity ?: 0.25f,
            busyStatusNote = storedBusy ?: TwinPersonaProfile().busyStatusNote,
            autoNegotiateEnabled = storedAutoNeg,
            scheduleSlots = storedSlots.ifEmpty { TwinPersonaProfile.defaultScheduleSlots() },
            importedModelName = _state.value.loadedModelFilename,
        )

        _state.update { it.copy(persona = profile, errorMessage = null) }
    }

    fun updateToneStyle(style: TwinToneStyle) {
        val current = _state.value.persona
        val updated = current.copy(toneStyle = style)
        _state.update { it.copy(persona = updated, statusNote = "Twin tone set to ${style.label}") }
        if (current.userId.isNotBlank()) {
            scope.launch {
                appContext.digitalTwinDataStore.edit { prefs ->
                    prefs[Keys.toneStyle(current.userId)] = style.name
                }
            }
        }
    }

    fun updateBusyNote(note: String) {
        val current = _state.value.persona
        val updated = current.copy(busyStatusNote = note.trim())
        _state.update { it.copy(persona = updated) }
        if (current.userId.isNotBlank()) {
            scope.launch {
                appContext.digitalTwinDataStore.edit { prefs ->
                    prefs[Keys.busyNote(current.userId)] = updated.busyStatusNote
                }
            }
        }
    }

    fun toggleScheduleSlotFree(slotId: String) {
        val current = _state.value.persona
        val updatedSlots = current.scheduleSlots.map { slot ->
            if (slot.id == slotId) slot.copy(isFree = !slot.isFree) else slot
        }
        val updated = current.copy(scheduleSlots = updatedSlots)
        _state.update { it.copy(persona = updated) }
        if (current.userId.isNotBlank()) {
            scope.launch {
                appContext.digitalTwinDataStore.edit { prefs ->
                    prefs[Keys.scheduleEncoded(current.userId)] = encodeSlots(updatedSlots)
                }
            }
        }
    }

    fun toggleAutoNegotiate(enabled: Boolean) {
        val current = _state.value.persona
        _state.update { it.copy(persona = current.copy(autoNegotiateEnabled = enabled)) }
        if (current.userId.isNotBlank()) {
            scope.launch {
                appContext.digitalTwinDataStore.edit { prefs ->
                    prefs[Keys.autoNegotiate(current.userId)] = enabled
                }
            }
        }
    }

    fun learnToneNow(sentMessages: List<String>) {
        val current = _state.value.persona
        val learned = DigitalTwinMath.learnToneFromMessages(sentMessages, current.toneStyle)
        val updated = current.copy(
            toneStyle = learned.inferredStyle,
            avgWordsPerMessage = learned.avgWords,
            emojiAffinity = learned.emojiAffinity,
            learnedPhrases = learned.signatureWords,
        )
        _state.update {
            it.copy(
                persona = updated,
                statusNote = "Calibrated from ${sentMessages.size} sent messages → ${learned.inferredStyle.label}",
            )
        }
        if (current.userId.isNotBlank()) {
            scope.launch {
                appContext.digitalTwinDataStore.edit { prefs ->
                    prefs[Keys.toneStyle(current.userId)] = learned.inferredStyle.name
                    prefs[Keys.phrasesEncoded(current.userId)] = learned.signatureWords.joinToString("|")
                }
            }
        }
    }

    /**
     * Imports a user-supplied quantized MediaPipe LLM file (`.task` or `.bin`) using
     * zero-permission Android SAF and initializes MediaPipe `LlmInference` on device.
     */
    fun importLocalQuantizedModel(uri: Uri) {
        scope.launch {
            _state.update {
                it.copy(
                    isLoadingModel = true,
                    statusNote = "Importing quantized local LLM weights…",
                    errorMessage = null,
                )
            }
            try {
                val safeName = "twin_model_${System.currentTimeMillis()}.task"
                val destFile = File(modelsDir, safeName)
                appContext.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                    }
                } ?: error("Unable to open selected model file.")

                if (destFile.length() < 1024L) {
                    destFile.delete()
                    error("Selected file is too small to be a valid quantized LLM model (.task / .bin).")
                }

                // Clean older imported models to conserve device storage
                modelsDir.listFiles()?.forEach { existing ->
                    if (existing.absolutePath != destFile.absolutePath) {
                        runCatching { existing.delete() }
                    }
                }

                val loaded = initializeMediaPipeModel(destFile)
                if (loaded) {
                    appContext.digitalTwinDataStore.edit { prefs ->
                        prefs[Keys.MODEL_PATH] = destFile.absolutePath
                    }
                } else {
                    destFile.delete()
                    _state.update {
                        it.copy(
                            isLoadingModel = false,
                            activeBackend = TwinInferenceBackend.ON_DEVICE_NEURAL_ENGINE,
                            errorMessage = "Model could not be initialized on this device's RAM/GPU. Staying on fast On-Device Neural Engine.",
                        )
                    }
                }
            } catch (t: Throwable) {
                _state.update {
                    it.copy(
                        isLoadingModel = false,
                        errorMessage = t.message ?: "Failed to import local LLM model.",
                    )
                }
            }
        }
    }

    private suspend fun autoLoadPersistedOrBundledModel() {
        val prefs = runCatching { appContext.digitalTwinDataStore.data.first() }.getOrNull()
        val savedPath = prefs?.get(Keys.MODEL_PATH)
        val candidate = savedPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 1024L }
            ?: modelsDir.listFiles()?.firstOrNull {
                (it.name.endsWith(".task", true) || it.name.endsWith(".bin", true)) && it.length() > 1024L
            }
        if (candidate != null) {
            initializeMediaPipeModel(candidate)
        }
    }

    private fun initializeMediaPipeModel(modelFile: File): Boolean {
        return runCatching {
            val options = LlmInference.LlmInferenceOptions.builder()
                .setModelPath(modelFile.absolutePath)
                .setMaxTokens(512)
                .build()
            val instance = LlmInference.createFromOptions(appContext, options)
            llmInference?.let { runCatching { it.close() } }
            llmInference = instance
            _state.update {
                it.copy(
                    isLoadingModel = false,
                    activeBackend = TwinInferenceBackend.MEDIAPIPE_LOCAL_LLM,
                    loadedModelFilename = modelFile.name,
                    persona = it.persona.copy(importedModelName = modelFile.name),
                    statusNote = "MediaPipe Local LLM ready (${modelFile.name})",
                    errorMessage = null,
                )
            }
            true
        }.getOrDefault(false)
    }

    /**
     * Generates a 10-second spoken group briefing (using MediaPipe local LLM when loaded,
     * backed by deterministic on-device TF-IDF distillation).
     */
    fun generateGroupBriefing(
        groupName: String,
        messages: List<TwinGroupMessageSample>,
        autoSpeak: Boolean = false,
    ) {
        scope.launch {
            _state.update { it.copy(isGenerating = true, errorMessage = null) }
            val persona = _state.value.persona
            val baseBriefing = DigitalTwinMath.summarizeGroupThread(
                groupName = groupName,
                messages = messages,
                ownerHandle = persona.ownerHandle,
                persona = persona,
                backend = _state.value.activeBackend,
            )

            val llm = llmInference
            val finalBriefing = if (llm != null && messages.isNotEmpty()) {
                val prompt = DigitalTwinMath.buildLocalLlmBriefingPrompt(groupName, messages, persona)
                val generated = runCatching { llm.generateResponse(prompt)?.trim() }.getOrNull()
                if (!generated.isNullOrBlank()) {
                    baseBriefing.copy(
                        spokenScript = generated.take(260),
                        backend = TwinInferenceBackend.MEDIAPIPE_LOCAL_LLM,
                    )
                } else {
                    baseBriefing
                }
            } else {
                baseBriefing
            }

            _state.update {
                it.copy(
                    isGenerating = false,
                    latestBriefing = finalBriefing,
                    statusNote = "Distilled ${finalBriefing.totalMessagesAnalyzed} messages (~${finalBriefing.estimatedSpeechSeconds}s audio)",
                )
            }

            if (autoSpeak) {
                speakText(finalBriefing.spokenScript)
            }
        }
    }

    /**
     * Runs autonomous Twin-to-Twin hangout schedule negotiation with a friend's Twin.
     */
    fun runHangoutNegotiation(
        friendHandle: String,
        activityHint: String,
        friendOpenWindowPreset: Int, // 0 = Today Eve + Sat, 1 = Tomorrow Eve + Sat, 2 = Weekday Lunch
    ) {
        scope.launch {
            _state.update { it.copy(isGenerating = true, errorMessage = null) }
            val persona = _state.value.persona
            val friendSlots = when (friendOpenWindowPreset) {
                1 -> listOf(
                    TwinScheduleSlot("f_tmrw_eve", "Tomorrow", 19, 22, true, "Free evening"),
                    TwinScheduleSlot("f_sat", "Sat", 16, 19, true, "Weekend free"),
                )
                2 -> listOf(
                    TwinScheduleSlot("f_tmrw_aft", "Tomorrow", 13, 15, true, "Lunch break"),
                    TwinScheduleSlot("f_fri_aft", "Fri", 12, 14, true, "Lunch break"),
                )
                else -> listOf(
                    TwinScheduleSlot("f_today_eve", "Today", 18, 21, true, "Evening free"),
                    TwinScheduleSlot("f_sat", "Sat", 15, 19, true, "Saturday afternoon"),
                )
            }

            val proposal = DigitalTwinMath.negotiateHangoutSlot(
                mySlots = persona.scheduleSlots,
                friendSlots = friendSlots,
                myHandle = persona.ownerHandle,
                friendHandle = friendHandle,
                activityHint = activityHint,
                toneStyle = persona.toneStyle,
                backend = _state.value.activeBackend,
            )

            _state.update {
                it.copy(
                    isGenerating = false,
                    latestNegotiation = proposal,
                    statusNote = proposal.agreedSummary,
                )
            }
        }
    }

    /**
     * Interactive 3D Profile Avatar Q&A: answers a follower's question strictly on-device.
     */
    fun askProfileAvatar(
        targetHandle: String,
        bio: String,
        recentCaptions: List<String>,
        question: String,
        speakReply: Boolean = false,
    ) {
        val cleanQ = question.trim()
        if (cleanQ.isBlank()) return

        val visitorTurn = TwinAvatarTurn(
            id = UUID.randomUUID().toString(),
            isFromVisitor = true,
            text = cleanQ,
        )
        _state.update {
            it.copy(
                avatarTurns = it.avatarTurns + visitorTurn,
                isGenerating = true,
                errorMessage = null,
            )
        }

        scope.launch {
            val persona = _state.value.persona
            val llm = llmInference
            var backendUsed = TwinInferenceBackend.ON_DEVICE_NEURAL_ENGINE
            val replyText = if (llm != null) {
                val prompt = DigitalTwinMath.buildLocalLlmAvatarPrompt(
                    targetHandle = targetHandle,
                    bio = bio,
                    recentCaptions = recentCaptions,
                    persona = persona,
                    visitorQuestion = cleanQ,
                )
                val llmOut = runCatching { llm.generateResponse(prompt)?.trim() }.getOrNull()
                if (!llmOut.isNullOrBlank()) {
                    backendUsed = TwinInferenceBackend.MEDIAPIPE_LOCAL_LLM
                    llmOut.take(360)
                } else {
                    DigitalTwinMath.answerProfileQuestionOffline(targetHandle, bio, recentCaptions, persona, cleanQ)
                }
            } else {
                DigitalTwinMath.answerProfileQuestionOffline(targetHandle, bio, recentCaptions, persona, cleanQ)
            }

            val avatarTurn = TwinAvatarTurn(
                id = UUID.randomUUID().toString(),
                isFromVisitor = false,
                text = replyText,
                backend = backendUsed,
            )
            _state.update {
                it.copy(
                    isGenerating = false,
                    avatarTurns = it.avatarTurns + avatarTurn,
                )
            }
            if (speakReply) {
                speakText(replyText)
            }
        }
    }

    fun resetAvatarConversation() {
        stopSpeaking()
        _state.update { it.copy(avatarTurns = emptyList()) }
    }

    fun speakText(text: String) {
        val clean = text.trim()
        if (clean.isBlank()) return
        val engine = tts ?: return
        runCatching {
            engine.speak(clean, TextToSpeech.QUEUE_FLUSH, null, "twin_brief_${System.currentTimeMillis()}")
            _state.update { it.copy(isSpeaking = true) }
        }
    }

    fun stopSpeaking() {
        runCatching { tts?.stop() }
        _state.update { it.copy(isSpeaking = false) }
    }

    private fun encodeSlots(slots: List<TwinScheduleSlot>): String =
        slots.joinToString(";") { s ->
            "${s.id}|${s.dayLabel}|${s.startHour}|${s.endHour}|${if (s.isFree) 1 else 0}|${s.label.replace("|", " ").replace(";", " ")}"
        }

    private fun decodeSlots(raw: String?): List<TwinScheduleSlot> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(";").mapNotNull { entry ->
            val parts = entry.split("|")
            if (parts.size < 6) return@mapNotNull null
            val start = parts[2].toIntOrNull() ?: return@mapNotNull null
            val end = parts[3].toIntOrNull() ?: return@mapNotNull null
            TwinScheduleSlot(
                id = parts[0],
                dayLabel = parts[1],
                startHour = start,
                endHour = end,
                isFree = parts[4] == "1",
                label = parts[5],
            )
        }
    }
}
