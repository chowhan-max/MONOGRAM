package com.example.data

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.io.File
import java.util.UUID

/**
 * Lightweight AAC (.m4a) voice-note recorder for Direct Messages.
 * Always call [cancel] in DisposableEffect onDispose to release microphone hardware cleanly.
 */
class VoiceRecorderHelper(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startElapsedMs: Long = 0L

    val isRecording: Boolean
        get() = recorder != null

    fun start(): Result<Unit> = runCatching {
        cancel()
        val file = File(context.cacheDir, "voice_${UUID.randomUUID()}.m4a")
        val mediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        mediaRecorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(64_000)
            setAudioSamplingRate(44_100)
            setAudioChannels(1)
            setMaxDuration(120_000)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }

        recorder = mediaRecorder
        outputFile = file
        startElapsedMs = SystemClock.elapsedRealtime()
    }.onFailure {
        cancel()
    }

    fun currentAmplitudeNormalized(): Float {
        val amp = runCatching { recorder?.maxAmplitude ?: 0 }.getOrDefault(0)
        return (amp / 16_000f).coerceIn(0.12f, 1f)
    }

    fun stop(): Result<Pair<File, Long>> = runCatching {
        val activeRecorder = recorder ?: error("Not recording")
        val file = outputFile ?: error("Missing audio file")
        val durationMs = (SystemClock.elapsedRealtime() - startElapsedMs).coerceAtLeast(400L)

        try {
            activeRecorder.stop()
        } catch (t: Throwable) {
            file.delete()
            throw t
        } finally {
            runCatching { activeRecorder.reset() }
            runCatching { activeRecorder.release() }
            recorder = null
            outputFile = null
            startElapsedMs = 0L
        }

        require(file.exists() && file.length() > 256L) {
            file.delete()
            "Voice note was too short."
        }
        file to durationMs
    }

    fun cancel() {
        val activeRecorder = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        startElapsedMs = 0L
        if (activeRecorder != null) {
            runCatching { activeRecorder.stop() }
            runCatching { activeRecorder.reset() }
            runCatching { activeRecorder.release() }
        }
        runCatching { file?.delete() }
    }
}
