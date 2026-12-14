package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultilingualVoiceTest {

    @Test
    fun `encode and extract embedded E2EE voice note transcript preserves text and language`() {
        val encoded = VoiceNoteSummarizer.encodeMessageBody(
            transcript = "Hey let's meet tomorrow at 6 PM near the coffee shop.",
            languageCode = "en",
        )
        assertTrue(encoded.startsWith("🎤 [en] "))

        val extracted = VoiceNoteSummarizer.extractTranscript(encoded)
        assertNotNull(extracted)
        assertEquals("Hey let's meet tomorrow at 6 PM near the coffee shop.", extracted!!.first)
        assertEquals("en", extracted.second)

        assertNull(VoiceNoteSummarizer.extractTranscript("   "))
        assertNull(VoiceNoteSummarizer.extractTranscript(null))
    }

    @Test
    fun `detectScriptLanguageCode identifies Kannada, Hindi, Tamil, Telugu, Arabic, Japanese, and English`() {
        assertEquals("kn", VoiceNoteSummarizer.detectScriptLanguageCode("ನಮಸ್ಕಾರ, ನಾಳೆ ಸಂಜೆ ಭೇಟಿಯಾಗೋಣ"))
        assertEquals("hi", VoiceNoteSummarizer.detectScriptLanguageCode("नमस्ते, कल शाम को मिलते हैं"))
        assertEquals("ta", VoiceNoteSummarizer.detectScriptLanguageCode("வணக்கம், நாளை மாலை சந்திப்போம்"))
        assertEquals("te", VoiceNoteSummarizer.detectScriptLanguageCode("నమస్కారం, రేపు సాయంత్రం కలుద్దాం"))
        assertEquals("ar", VoiceNoteSummarizer.detectScriptLanguageCode("مرحبا نلتقي غدا مساء"))
        assertEquals("ja", VoiceNoteSummarizer.detectScriptLanguageCode("こんにちは、明日の夕方会いましょう"))
        assertEquals("en", VoiceNoteSummarizer.detectScriptLanguageCode("Hello everyone, see you at 5 PM!"))
    }

    @Test
    fun `summarize produces TLDR and keyPoints for long voice notes`() {
        val longTranscript = (
            "Hey everyone just a quick update on the weekend trip. " +
                "Please pack your bags tonight and check the weather forecast before leaving. " +
                "We need to meet tomorrow at 7 AM sharp at the main station so we catch the early train. " +
                "Also remember to bring your charger and water bottle for the hike!"
            )

        val summary = VoiceNoteSummarizer.summarize(longTranscript, durationMs = 24_000L)
        assertTrue(summary.isLongVoiceNote)
        assertTrue(summary.wordCount >= 35)
        assertTrue(summary.tldr.isNotBlank())
        assertTrue(summary.keyPoints.size >= 2)
        assertTrue(
            summary.keyPoints.any { it.contains("7 AM") } || summary.tldr.contains("7 AM"),
        )
    }

    @Test
    fun `summarize flags short voice notes cleanly`() {
        val shortSummary = VoiceNoteSummarizer.summarize("On my way right now", durationMs = 4_000L)
        assertFalse(shortSummary.isLongVoiceNote)
        assertEquals(5, shortSummary.wordCount)
        assertEquals("On my way right now", shortSummary.tldr)
    }

    @Test
    fun `resamplePcm16To16kMono converts 48kHz stereo PCM to 16kHz mono byte length`() {
        // 4800 stereo frames (9600 shorts = 100ms @ 48kHz stereo) -> 1600 mono frames @ 16kHz = 3200 bytes
        val stereoShorts = ShortArray(9600) { idx ->
            if (idx % 2 == 0) 1000 else -1000
        }
        val resampled = VoiceNoteSummarizer.resamplePcm16To16kMono(
            pcmShorts = stereoShorts,
            sampleCount = stereoShorts.size,
            sourceSampleRateHz = 48_000,
            channelCount = 2,
        )
        assertEquals(3200, resampled.size)
        // Average of +1000 and -1000 channels should cancel close to zero
        val firstSample = (resampled[0].toInt() and 0xFF) or (resampled[1].toInt() shl 8)
        assertEquals(0, firstSample)
    }

    @Test
    fun `VoiceNoteTranscript display helpers return original or cached translation cleanly`() {
        val tx = VoiceNoteTranscript(
            messageId = "msg-1",
            originalText = "Hello friend",
            detectedLanguageCode = "en",
            translationsByLang = mapOf("kn" to "ಹಲೋ ಸ್ನೇಹಿತ"),
        )
        assertEquals("Hello friend", tx.displayTextFor(null))
        assertEquals("Hello friend", tx.displayTextFor(VoiceLanguage.ENGLISH))
        assertEquals("ಹಲೋ ಸ್ನೇಹಿತ", tx.displayTextFor(VoiceLanguage.KANNADA))
        assertEquals("Hello friend", tx.displayTextFor(VoiceLanguage.HINDI))
    }
}
