package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.domain.CanvasMusicTrack
import com.example.domain.CanvasStroke
import com.example.domain.GroupCanvasEngineMath
import com.example.domain.LiveMusicState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Synced Group Music playback engine + Drawing snapshot exporter for Group Live Canvas.
 *
 * - For built-in procedural grooves (`Midnight Glass`, `Velvet Lo-Fi`, `Neon Pulse`, `Solar Horizon`),
 *   synthesizes real stereo/mono 16-bit PCM in real time via [AudioTrack] anchored to UTC clock phase
 *   so multiple phones in a group stay rhythmically locked together with zero dead network URLs.
 * - For device-picked local audio files (`customLocalUri`), plays cleanly via [ExoPlayer] and
 *   resyncs position when peers seek/play/pause.
 */
class GroupCanvasSyncEngine(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var synthJob: Job? = null
    private var exoPlayer: ExoPlayer? = null
    private var activeSignature: String = ""

    fun syncPlayback(musicState: LiveMusicState) {
        val signature = buildString {
            append(musicState.isPlaying)
            append('|')
            append(musicState.trackId)
            append('|')
            append(musicState.customLocalUri.orEmpty())
            append('|')
            append(musicState.basePositionMs)
            append('|')
            append(musicState.updatedAtEpochMs)
        }
        if (signature == activeSignature) return
        activeSignature = signature

        if (!musicState.isPlaying) {
            stopAudioOnly()
            return
        }

        val customUri = musicState.customLocalUri
        if (!customUri.isNullOrBlank()) {
            stopSynthOnly()
            playCustomUriWithExoPlayer(customUri, musicState)
        } else {
            stopExoPlayerOnly()
            startProceduralSynth(musicState)
        }
    }

    private fun startProceduralSynth(musicState: LiveMusicState) {
        stopSynthOnly()
        val track = CanvasMusicTrack.findById(musicState.trackId)
        synthJob = scope.launch {
            val sampleRate = 22_050
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(sampleRate / 5 * 2)

            val trackPlayer = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@launch

            val samplesPerChunk = sampleRate / 10 // 100ms chunks
            val pcm = ShortArray(samplesPerChunk)
            val startPosMs = GroupCanvasEngineMath.computeSyncedTrackPositionMs(musicState)
            var sampleCursor = (startPosMs * sampleRate) / 1000L
            val beatSamples = ((60.0 / track.bpm.toDouble()) * sampleRate).toLong().coerceAtLeast(1L)

            try {
                trackPlayer.play()
                while (isActive) {
                    for (i in 0 until samplesPerChunk) {
                        val s = sampleCursor + i
                        val tSec = s.toDouble() / sampleRate.toDouble()
                        val beatIndex = (s / beatSamples).toInt()
                        val beatPhase = (s % beatSamples).toFloat() / beatSamples.toFloat()

                        // Warm chord pad + bass pulse + subtle soft-knee hi-hat shimmer
                        val padA = sin(2.0 * PI * track.chordHz[0] * tSec) * 0.20
                        val padB = sin(2.0 * PI * track.chordHz[beatIndex % track.chordHz.size] * tSec) * 0.16
                        val padC = sin(2.0 * PI * track.chordHz[2] * tSec) * 0.12

                        // Soft kick-like sub envelope on beat start
                        val kickEnv = if (beatPhase < 0.18f) (1f - beatPhase / 0.18f) else 0f
                        val kickFreq = 58.0 + 42.0 * kickEnv
                        val kick = sin(2.0 * PI * kickFreq * tSec) * kickEnv * 0.34

                        // Gentle melodic arp plucks every half beat
                        val arpPhase = ((s % (beatSamples / 2L)).toFloat() / (beatSamples / 2f))
                        val arpEnv = (1f - arpPhase).coerceIn(0f, 1f)
                        val arpNote = track.chordHz[(beatIndex + (i % 2)) % track.chordHz.size] * 2.0
                        val arp = sin(2.0 * PI * arpNote * tSec) * arpEnv * arpEnv * 0.14

                        val mixed = (padA + padB + padC + kick + arp).coerceIn(-0.92, 0.92)
                        pcm[i] = (mixed * 20_000.0).toInt().toShort()
                    }
                    sampleCursor += samplesPerChunk
                    val written = trackPlayer.write(pcm, 0, pcm.size)
                    if (written < 0) break
                }
            } catch (_: Throwable) {
                // Clean exit when cancelled or audio focus lost
            } finally {
                runCatching { trackPlayer.pause() }
                runCatching { trackPlayer.flush() }
                runCatching { trackPlayer.release() }
            }
        }
    }

    private fun playCustomUriWithExoPlayer(uriStr: String, musicState: LiveMusicState) {
        scope.launch(Dispatchers.Main) {
            val player = exoPlayer ?: ExoPlayer.Builder(appContext).build().also {
                it.repeatMode = Player.REPEAT_MODE_ONE
                exoPlayer = it
            }
            val syncedPos = GroupCanvasEngineMath.computeSyncedTrackPositionMs(musicState)
            player.setMediaItem(MediaItem.fromUri(Uri.parse(uriStr)))
            player.prepare()
            if (syncedPos > 500L) {
                player.seekTo(syncedPos)
            }
            player.playWhenReady = true
        }
    }

    private fun stopSynthOnly() {
        synthJob?.cancel()
        synthJob = null
    }

    private fun stopExoPlayerOnly() {
        val current = exoPlayer ?: return
        scope.launch(Dispatchers.Main) {
            runCatching {
                current.pause()
                current.stop()
                current.clearMediaItems()
            }
        }
    }

    fun stopAudioOnly() {
        activeSignature = ""
        stopSynthOnly()
        stopExoPlayerOnly()
    }

    fun release() {
        stopSynthOnly()
        activeSignature = ""
        val current = exoPlayer
        exoPlayer = null
        if (current != null) {
            scope.launch(Dispatchers.Main) {
                runCatching { current.release() }
            }
        }
    }

    /**
     * Renders current collaborative [strokes] onto a crisp 1080x1080 PNG so users can drop
     * their group drawing right into the E2EE group chat thread as a photo.
     */
    suspend fun exportStrokesToPngUri(strokes: List<CanvasStroke>): Uri? = withContext(Dispatchers.IO) {
        if (strokes.isEmpty()) return@withContext null
        val sizePx = 1080
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(0xFF07080D.toInt())

        // Subtle studio grid backdrop
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x16FFFFFF
            strokeWidth = 1.5f
        }
        val step = sizePx / 8f
        for (i in 1 until 8) {
            val offset = i * step
            canvas.drawLine(offset, 0f, offset, sizePx.toFloat(), gridPaint)
            canvas.drawLine(0f, offset, sizePx.toFloat(), offset, gridPaint)
        }

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            strokePaint.color = stroke.colorArgb.toInt()
            strokePaint.strokeWidth = (stroke.strokeWidthNorm * sizePx).coerceIn(4f, 48f)
            if (stroke.points.size == 1) {
                val pt = stroke.points.first()
                canvas.drawPoint(pt.x * sizePx, pt.y * sizePx, strokePaint)
            } else {
                val path = Path()
                val first = stroke.points.first()
                path.moveTo(first.x * sizePx, first.y * sizePx)
                for (i in 1 until stroke.points.size) {
                    val p = stroke.points[i]
                    path.lineTo(p.x * sizePx, p.y * sizePx)
                }
                canvas.drawPath(path, strokePaint)
            }
        }

        val dir = File(appContext.cacheDir, "canvas_exports").apply { mkdirs() }
        val file = File(dir, "live_canvas_${System.currentTimeMillis()}.png")
        runCatching {
            FileOutputStream(file).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 95, out)
            }
            Uri.fromFile(file)
        }.getOrNull().also {
            runCatching { bmp.recycle() }
        }
    }

    /**
     * Deterministic equalizer bar level in [0.15f..1f] for the Liquid Glass Music visualizer.
     */
    fun sampleVisualizerBar(barIndex: Int, bpm: Int, phaseTimeMs: Long): Float {
        val beatsPerSec = bpm / 60.0
        val phase = (phaseTimeMs / 1000.0) * beatsPerSec * PI + barIndex * 0.75
        return (0.25f + 0.75f * abs(sin(phase)).toFloat()).coerceIn(0.18f, 1f)
    }
}
