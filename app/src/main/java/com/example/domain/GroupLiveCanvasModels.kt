package com.example.domain

import androidx.compose.runtime.Immutable
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Locale
import kotlin.math.max

enum class LiveCanvasMode(val label: String) {
    DRAW("Draw"),
    MUSIC("Music"),
    COUNTDOWN("Timer"),
    GAME("1v1 Game"),
    ;

    companion object {
        fun fromName(raw: String?): LiveCanvasMode {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DRAW
        }
    }
}

@Immutable
data class CanvasPoint(
    val x: Float,
    val y: Float,
)

@Immutable
data class CanvasStroke(
    val id: String,
    val authorId: String,
    val authorUsername: String,
    val colorArgb: Long,
    val strokeWidthNorm: Float = 0.009f,
    val points: List<CanvasPoint>,
)

@Immutable
data class CanvasMusicTrack(
    val id: String,
    val title: String,
    val subtitle: String,
    val bpm: Int,
    val rootHz: Float,
    val chordHz: List<Float>,
    val accentArgb: Long,
) {
    companion object {
        val BuiltInTracks: List<CanvasMusicTrack> = listOf(
            CanvasMusicTrack(
                id = "midnight_glass",
                title = "Midnight Glass",
                subtitle = "Chill Synthwave • 94 BPM",
                bpm = 94,
                rootHz = 220.0f, // A3 minor 9 groove
                chordHz = listOf(220.0f, 261.63f, 329.63f, 392.00f),
                accentArgb = 0xFF38BDF8L,
            ),
            CanvasMusicTrack(
                id = "velvet_lofi",
                title = "Velvet Study Lo-Fi",
                subtitle = "Warm Rhodes • 78 BPM",
                bpm = 78,
                rootHz = 174.61f, // F3 maj7 groove
                chordHz = listOf(174.61f, 220.0f, 261.63f, 329.63f),
                accentArgb = 0xFFC084FCL,
            ),
            CanvasMusicTrack(
                id = "neon_pulse",
                title = "Neon Arcade Pulse",
                subtitle = "Electro House • 122 BPM",
                bpm = 122,
                rootHz = 196.0f, // G3 power octave groove
                chordHz = listOf(196.0f, 246.94f, 293.66f, 392.0f),
                accentArgb = 0xFF10B981L,
            ),
            CanvasMusicTrack(
                id = "solar_drift",
                title = "Solar Horizon",
                subtitle = "Ambient Pad • 68 BPM",
                bpm = 68,
                rootHz = 164.81f, // E3 suspended pad
                chordHz = listOf(164.81f, 246.94f, 293.66f, 369.99f),
                accentArgb = 0xFFF59E0BL,
            ),
        )

        fun findById(id: String?): CanvasMusicTrack {
            return BuiltInTracks.firstOrNull { it.id == id } ?: BuiltInTracks.first()
        }
    }
}

@Immutable
data class LiveMusicState(
    val trackId: String = CanvasMusicTrack.BuiltInTracks.first().id,
    val customTrackTitle: String? = null,
    val customLocalUri: String? = null,
    val isPlaying: Boolean = false,
    val basePositionMs: Long = 0L,
    val updatedAtEpochMs: Long = 0L,
    val djUsername: String? = null,
)

@Immutable
data class LiveCountdownState(
    val label: String = "Squad Sprint",
    val durationMs: Long = 5 * 60_000L,
    val targetEpochMs: Long = 0L,
    val isRunning: Boolean = false,
    val pausedRemainingMs: Long = 5 * 60_000L,
    val creatorUsername: String? = null,
)

@Immutable
data class TicTacToeState(
    val board: List<String> = List(9) { "" },
    val playerXId: String? = null,
    val playerXName: String? = null,
    val playerOId: String? = null,
    val playerOName: String? = null,
    val nextTurn: String = "X",
    val winner: String? = null, // "X", "O", "DRAW", or null
    val winLine: List<Int> = emptyList(),
    val scoreX: Int = 0,
    val scoreO: Int = 0,
    val scoreDraws: Int = 0,
)

@Immutable
data class GroupLiveCanvasState(
    val groupId: String? = null,
    val isExpanded: Boolean = false,
    val hasRemoteActivity: Boolean = false,
    val mode: LiveCanvasMode = LiveCanvasMode.DRAW,
    val strokes: List<CanvasStroke> = emptyList(),
    val lastActiveUsername: String? = null,
    val activePeers: Set<String> = emptySet(),
    val music: LiveMusicState = LiveMusicState(),
    val countdown: LiveCountdownState = LiveCountdownState(),
    val game: TicTacToeState = TicTacToeState(),
)

/**
 * Serializable wire action synchronized over Supabase Realtime Broadcast (`realtime:group_canvas:<groupId>`).
 */
data class GroupCanvasWireAction(
    val action: String, // "mode_switch" | "stroke_add" | "stroke_undo" | "stroke_clear" | "music_sync" | "countdown_sync" | "game_claim" | "game_move" | "game_reset"
    val mode: String? = null,
    val strokeId: String? = null,
    val colorArgb: Long? = null,
    val strokeWidthNorm: Float? = null,
    val points: List<Float>? = null, // flattened [x0, y0, x1, y1, ...] for ultra-compact frames
    val trackId: String? = null,
    val customTrackTitle: String? = null,
    val isPlaying: Boolean? = null,
    val basePositionMs: Long? = null,
    val updatedAtEpochMs: Long? = null,
    val countdownLabel: String? = null,
    val countdownDurationMs: Long? = null,
    val countdownTargetEpochMs: Long? = null,
    val countdownIsRunning: Boolean? = null,
    val countdownPausedRemainingMs: Long? = null,
    val gameSide: String? = null,
    val gameCellIndex: Int? = null,
)

object GroupCanvasCodec {

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val actionAdapter = moshi.adapter(GroupCanvasWireAction::class.java)

    fun encodeAction(action: GroupCanvasWireAction): String = actionAdapter.toJson(action)

    fun decodeAction(rawJson: String): GroupCanvasWireAction? {
        return runCatching { actionAdapter.fromJson(rawJson) }.getOrNull()
    }

    fun flattenPoints(points: List<CanvasPoint>): List<Float> {
        val flat = ArrayList<Float>(points.size * 2)
        for (p in points) {
            flat.add(((p.x * 1000f).toInt() / 1000f).coerceIn(0f, 1f))
            flat.add(((p.y * 1000f).toInt() / 1000f).coerceIn(0f, 1f))
        }
        return flat
    }

    fun unflattenPoints(flat: List<Float>?): List<CanvasPoint> {
        if (flat.isNullOrEmpty()) return emptyList()
        val out = ArrayList<CanvasPoint>(flat.size / 2)
        var i = 0
        while (i + 1 < flat.size) {
            out.add(CanvasPoint(flat[i].coerceIn(0f, 1f), flat[i + 1].coerceIn(0f, 1f)))
            i += 2
        }
        return out
    }
}

object GroupCanvasEngineMath {

    private val WIN_LINES = listOf(
        listOf(0, 1, 2),
        listOf(3, 4, 5),
        listOf(6, 7, 8),
        listOf(0, 3, 6),
        listOf(1, 4, 7),
        listOf(2, 5, 8),
        listOf(0, 4, 8),
        listOf(2, 4, 6),
    )

    /**
     * Evaluates a 9-cell Tic-Tac-Toe board ("X", "O", or "").
     * Returns Pair(winner ("X" | "O" | "DRAW" | null), winningIndices).
     */
    fun evaluateTicTacToeWinner(board: List<String>): Pair<String?, List<Int>> {
        if (board.size != 9) return null to emptyList()
        for (line in WIN_LINES) {
            val a = board[line[0]]
            val b = board[line[1]]
            val c = board[line[2]]
            if (a.isNotBlank() && a == b && b == c) {
                return a to line
            }
        }
        if (board.all { it.isNotBlank() }) {
            return "DRAW" to emptyList()
        }
        return null to emptyList()
    }

    /**
     * Computes drift-compensated track playback position across phones using shared UTC wall clock.
     */
    fun computeSyncedTrackPositionMs(
        music: LiveMusicState,
        nowEpochMs: Long = System.currentTimeMillis(),
        trackDurationMs: Long = 180_000L,
    ): Long {
        if (!music.isPlaying || music.updatedAtEpochMs <= 0L) {
            return music.basePositionMs.coerceAtLeast(0L)
        }
        val elapsed = max(0L, nowEpochMs - music.updatedAtEpochMs)
        val raw = music.basePositionMs + elapsed
        return if (trackDurationMs > 0L) raw % trackDurationMs else raw
    }

    /**
     * Computes remaining countdown milliseconds and formats as `MM:SS` or `HH:MM:SS`.
     */
    fun computeCountdownRemainingMs(
        countdown: LiveCountdownState,
        nowEpochMs: Long = System.currentTimeMillis(),
    ): Long {
        return if (countdown.isRunning && countdown.targetEpochMs > 0L) {
            max(0L, countdown.targetEpochMs - nowEpochMs)
        } else {
            max(0L, countdown.pausedRemainingMs)
        }
    }

    fun formatCountdownRemaining(remainingMs: Long): String {
        val totalSeconds = ((remainingMs + 999L) / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val mins = (totalSeconds % 3600L) / 60L
        val secs = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }
}
