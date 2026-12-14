package com.example.domain

import androidx.compose.runtime.Immutable
import kotlin.math.abs

/**
 * Supported speech & on-device ML Kit translation languages for Voice Notes and Call Captions.
 */
enum class VoiceLanguage(
    val code: String,
    val bcp47: String,
    val shortCode: String,
    val nativeLabel: String,
) {
    ENGLISH("en", "en-US", "EN", "English"),
    KANNADA("kn", "kn-IN", "KN", "ಕನ್ನಡ"),
    HINDI("hi", "hi-IN", "HI", "हिन्दी"),
    TAMIL("ta", "ta-IN", "TA", "தமிழ்"),
    TELUGU("te", "te-IN", "TE", "తెలుగు"),
    SPANISH("es", "es-ES", "ES", "Español"),
    FRENCH("fr", "fr-FR", "FR", "Français"),
    GERMAN("de", "de-DE", "DE", "Deutsch"),
    ARABIC("ar", "ar-SA", "AR", "العربية"),
    JAPANESE("ja", "ja-JP", "JA", "日本語");

    companion object {
        val QuickVoicePills: List<VoiceLanguage> = listOf(
            ENGLISH,
            KANNADA,
            HINDI,
            TAMIL,
            TELUGU,
            SPANISH,
        )

        fun fromCode(code: String?): VoiceLanguage? {
            val clean = code?.trim()?.lowercase()?.substringBefore("-")?.substringBefore("_")
                ?: return null
            return entries.firstOrNull { it.code == clean }
        }
    }
}

@Immutable
data class VoiceSummaryOutput(
    val tldr: String,
    val keyPoints: List<String>,
    val wordCount: Int,
    val isLongVoiceNote: Boolean,
)

@Immutable
data class VoiceNoteTranscript(
    val messageId: String,
    val originalText: String,
    val detectedLanguageCode: String,
    val translationsByLang: Map<String, String> = emptyMap(),
    val summary: VoiceSummaryOutput? = null,
    val translatedSummariesByLang: Map<String, VoiceSummaryOutput> = emptyMap(),
) {
    fun displayTextFor(targetLanguage: VoiceLanguage?): String {
        if (targetLanguage == null || targetLanguage.code == detectedLanguageCode) {
            return originalText
        }
        return translationsByLang[targetLanguage.code] ?: originalText
    }

    fun displaySummaryFor(targetLanguage: VoiceLanguage?): VoiceSummaryOutput? {
        if (targetLanguage == null || targetLanguage.code == detectedLanguageCode) {
            return summary
        }
        return translatedSummariesByLang[targetLanguage.code] ?: summary
    }
}

@Immutable
data class LiveCallCaptionLine(
    val id: String,
    val speakerUsername: String,
    val isMine: Boolean,
    val sourceLangCode: String,
    val originalText: String,
    val translatedText: String?,
    val targetLangCode: String,
    val isFinal: Boolean,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Encodes & extracts clean E2EE-safe voice note transcripts carried in message bodies,
 * plus pure-Kotlin extractive AI voice summarization and Unicode script language hints.
 */
object VoiceNoteSummarizer {

    private const val VOICE_BODY_PREFIX = "🎤 "

    fun encodeMessageBody(transcript: String, languageCode: String? = null): String {
        val clean = transcript.trim().replace(Regex("\\s+"), " ")
        if (clean.isBlank()) return ""
        val langTag = languageCode?.trim()?.lowercase()?.takeIf { it.length in 2..5 }
        return if (langTag != null && langTag != "und") {
            "$VOICE_BODY_PREFIX[$langTag] $clean"
        } else {
            "$VOICE_BODY_PREFIX$clean"
        }
    }

    /**
     * Extracts transcript and optional detected language code from an encrypted message body.
     * Returns null if message body contains no embedded voice transcript.
     */
    fun extractTranscript(rawBody: String?): Pair<String, String?>? {
        val trimmed = rawBody?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        val withoutMic = if (trimmed.startsWith(VOICE_BODY_PREFIX)) {
            trimmed.removePrefix(VOICE_BODY_PREFIX).trim()
        } else {
            trimmed
        }
        if (withoutMic.isBlank()) return null

        val match = Regex("^\\[([a-zA-Z]{2,5})]\\s+(.+)$").find(withoutMic)
        return if (match != null) {
            val lang = match.groupValues[1].lowercase()
            val text = match.groupValues[2].trim()
            if (text.isBlank()) null else text to lang
        } else {
            withoutMic to detectScriptLanguageCode(withoutMic)
        }
    }

    /**
     * Fast Unicode script detector for instant offline identification of Indic, Arabic, Japanese, and Latin scripts.
     */
    fun detectScriptLanguageCode(text: String): String {
        var kannada = 0
        var hindi = 0
        var tamil = 0
        var telugu = 0
        var arabic = 0
        var japanese = 0
        var latin = 0

        for (ch in text) {
            val code = ch.code
            when {
                code in 0x0C80..0x0CFF -> kannada++
                code in 0x0900..0x097F -> hindi++
                code in 0x0B80..0x0BFF -> tamil++
                code in 0x0C00..0x0C7F -> telugu++
                code in 0x0600..0x06FF -> arabic++
                code in 0x3040..0x30FF || code in 0x4E00..0x9FFF -> japanese++
                ch.isLetter() -> latin++
            }
        }

        val maxCount = maxOf(kannada, hindi, tamil, telugu, arabic, japanese, latin)
        if (maxCount == 0) return "en"
        return when (maxCount) {
            kannada -> "kn"
            hindi -> "hi"
            tamil -> "ta"
            telugu -> "te"
            arabic -> "ar"
            japanese -> "ja"
            else -> "en"
        }
    }

    /**
     * On-device extractive AI voice-note summarizer:
     * Scores sentences by information density, action verbs, time/date references, question cues,
     * and word frequency to distill long voice notes into an instant 3-second TL;DR + key points.
     */
    fun summarize(transcript: String, durationMs: Long = 0L): VoiceSummaryOutput {
        val clean = transcript.trim().replace(Regex("\\s+"), " ")
        if (clean.isBlank()) {
            return VoiceSummaryOutput(
                tldr = "",
                keyPoints = emptyList(),
                wordCount = 0,
                isLongVoiceNote = false,
            )
        }

        val words = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        val wordCount = words.size
        val isLong = durationMs >= 15_000L || wordCount >= 18

        val sentences = clean
            .split(Regex("(?<=[.!?।॥])\\s+|\\n+"))
            .map { it.trim() }
            .filter { it.length >= 4 }

        if (sentences.size <= 1) {
            val compressed = if (words.size > 16) {
                words.take(16).joinToString(" ") + "…"
            } else {
                clean
            }
            return VoiceSummaryOutput(
                tldr = compressed,
                keyPoints = emptyList(),
                wordCount = wordCount,
                isLongVoiceNote = isLong,
            )
        }

        val stopWords = setOf(
            "the", "and", "for", "that", "this", "with", "have", "from", "they", "been",
            "just", "like", "what", "when", "your", "about", "there", "will", "would", "could",
            "should", "okay", "yeah", "well", "actually", "basically", "really", "very", "also",
        )
        val termFreq = mutableMapOf<String, Int>()
        for (w in words) {
            val norm = w.lowercase().trim(',', '.', '!', '?', ':', ';', '"', '\'')
            if (norm.length >= 3 && norm !in stopWords) {
                termFreq[norm] = (termFreq[norm] ?: 0) + 1
            }
        }

        val actionCues = listOf(
            "need", "meet", "tomorrow", "today", "tonight", "send", "call", "check", "update",
            "please", "bring", "confirm", "schedule", "pm", "am", "deadline", "plan", "let's",
            "ready", "finish", "help", "?",
        )

        val scored = sentences.mapIndexed { index, sentence ->
            val lower = sentence.lowercase()
            val sWords = lower.split(Regex("\\s+")).filter { it.isNotBlank() }
            var score = 0f

            // Keyword salience
            for (sw in sWords) {
                val norm = sw.trim(',', '.', '!', '?', ':', ';')
                score += (termFreq[norm] ?: 0) * 1.3f
            }
            if (sWords.isNotEmpty()) {
                score /= kotlin.math.sqrt(sWords.size.toFloat())
            }

            // Action / scheduling / question cues
            val cueHits = actionCues.count { lower.contains(it) }
            score += cueHits * 2.2f

            // Digits (times, amounts, dates) carry high informational value
            if (sentence.any { it.isDigit() }) {
                score += 1.8f
            }

            // Slight positional bonus for opening & closing takeaways
            if (index == 0) score += 1.4f
            if (index == sentences.lastIndex) score += 1.0f

            Triple(index, sentence, score)
        }

        val topForTldr = scored
            .sortedByDescending { it.third }
            .take(2)
            .sortedBy { it.first }
            .joinToString(" ") { it.second }

        val topKeyPoints = scored
            .sortedByDescending { it.third }
            .take(3)
            .sortedBy { it.first }
            .map { (_, sentence, _) ->
                if (sentence.length > 92) sentence.take(89).trimEnd() + "…" else sentence
            }
            .distinct()

        return VoiceSummaryOutput(
            tldr = topForTldr.ifBlank { clean },
            keyPoints = if (topKeyPoints.size >= 2) topKeyPoints else emptyList(),
            wordCount = wordCount,
            isLongVoiceNote = isLong,
        )
    }

    /**
     * Converts mono/stereo 16-bit PCM samples to 16kHz mono 16-bit PCM using linear interpolation.
     */
    fun resamplePcm16To16kMono(
        pcmShorts: ShortArray,
        sampleCount: Int,
        sourceSampleRateHz: Int,
        channelCount: Int,
    ): ByteArray {
        if (sampleCount <= 0 || sourceSampleRateHz <= 0 || channelCount <= 0) return ByteArray(0)
        val totalFrames = sampleCount / channelCount
        if (totalFrames <= 0) return ByteArray(0)

        // Downmix to mono floats
        val mono = FloatArray(totalFrames)
        for (f in 0 until totalFrames) {
            var acc = 0
            val base = f * channelCount
            for (c in 0 until channelCount) {
                acc += pcmShorts[base + c].toInt()
            }
            mono[f] = acc.toFloat() / channelCount.toFloat()
        }

        val targetRate = 16_000
        val outFrames = ((totalFrames.toLong() * targetRate) / sourceSampleRateHz.toLong())
            .toInt()
            .coerceAtLeast(1)
        val outBytes = ByteArray(outFrames * 2)
        val step = sourceSampleRateHz.toDouble() / targetRate.toDouble()

        for (i in 0 until outFrames) {
            val srcPos = i * step
            val idx0 = srcPos.toInt().coerceIn(0, totalFrames - 1)
            val idx1 = (idx0 + 1).coerceIn(0, totalFrames - 1)
            val frac = (srcPos - idx0).toFloat()
            val sampleVal = mono[idx0] + (mono[idx1] - mono[idx0]) * frac
            val clamped = sampleVal.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            outBytes[i * 2] = (clamped and 0xFF).toByte()
            outBytes[i * 2 + 1] = ((clamped ushr 8) and 0xFF).toByte()
        }
        return outBytes
    }

    fun normalizeMagnitudeCheck(a: Float, b: Float): Boolean = abs(a - b) < 1e-4f
}
