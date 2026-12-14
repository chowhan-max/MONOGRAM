package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.CanvasMusicTrack
import com.example.domain.CanvasPoint
import com.example.domain.CanvasStroke
import com.example.domain.GroupCanvasEngineMath
import com.example.domain.GroupLiveCanvasState
import com.example.domain.LiveCanvasMode
import com.example.domain.LiveCountdownState
import com.example.domain.LiveMusicState
import com.example.domain.TicTacToeState
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalMonogramColors
import com.example.ui.theme.ObsidianCanvas
import com.example.ui.theme.PureWhite
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

private val CanvasPalette: List<Long> = listOf(
    0xFFFFFFFFL,
    0xFF38BDF8L,
    0xFFC084FCL,
    0xFF10B981L,
    0xFFF43F5EL,
    0xFFF59E0BL,
)

private val BrushWidths: List<Pair<String, Float>> = listOf(
    "S" to 0.006f,
    "M" to 0.011f,
    "L" to 0.019f,
)

/**
 * Compact notification strip shown when Live Canvas is minimized or started by another group member.
 */
@Composable
fun GroupLiveCanvasMiniBar(
    state: GroupLiveCanvasState,
    onExpand: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalMonogramColors.current
    Surface(
        color = Color(0xFF0E1320).copy(alpha = 0.88f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.linearGradient(
                listOf(Color(0xFF38BDF8).copy(alpha = 0.55f), Color(0xFFC084FC).copy(alpha = 0.45f)),
            ),
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onExpand)
            .testTag("canvas_mini_bar"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF10B981)),
                )
                Icon(
                    imageVector = iconForMode(state.mode),
                    contentDescription = null,
                    tint = Color(0xFF7DD3FC),
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.canvas_live_banner_active, state.mode.label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = PureWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("canvas_mini_close_button"),
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.canvas_close_cd),
                    tint = PureWhite.copy(alpha = 0.78f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Interactive "Live Canvas" multiplayer dock embedded right inside GroupChatScreen.
 * Supports:
 * 1. Collaborative Real-Time Vector Drawing + PNG Snapshot Posting
 * 2. Synced Group Music Playback (built-in synth grooves or device audio picker)
 * 3. Live Synced Group Countdowns
 * 4. 1v1 Synced Neon Tic-Tac-Toe Mini-Game
 */
@Composable
fun GroupLiveCanvasOverlay(
    state: GroupLiveCanvasState,
    currentUserId: String,
    currentUsername: String,
    onSwitchMode: (LiveCanvasMode) -> Unit,
    onMinimize: () -> Unit,
    onClose: () -> Unit,
    onFinishStroke: (colorArgb: Long, widthNorm: Float, points: List<CanvasPoint>) -> Unit,
    onUndoStroke: () -> Unit,
    onClearStrokes: () -> Unit,
    onPostDrawingSnapshot: () -> Unit,
    onSelectTrack: (trackId: String, customTitle: String?, customLocalUri: String?) -> Unit,
    onToggleMusicPlayPause: () -> Unit,
    onStartCountdown: (label: String, durationMs: Long) -> Unit,
    onToggleCountdownPause: () -> Unit,
    onAddCountdownMinute: () -> Unit,
    onResetCountdown: () -> Unit,
    onJoinGameSide: (side: String) -> Unit,
    onPlayGameCell: (cellIndex: Int) -> Unit,
    onResetGame: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = state.isExpanded,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier,
    ) {
        ProfileGlassCard(
            cornerRadius = 24.dp,
            thickMul = 1.05f,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("group_live_canvas_overlay"),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF07090F).copy(alpha = 0.90f))
                    .padding(12.dp),
            ) {
                // Header Row: LIVE CANVAS badge, peer count, minimize, close
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981)),
                        )
                        Text(
                            text = stringResource(R.string.canvas_title).uppercase(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                        if (!state.lastActiveUsername.isNullOrBlank()) {
                            Text(
                                text = "• @${state.lastActiveUsername}",
                                fontSize = 11.sp,
                                color = Color(0xFF7DD3FC),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onMinimize,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("canvas_minimize_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ExpandLess,
                                contentDescription = stringResource(R.string.canvas_minimize_cd),
                                tint = PureWhite.copy(alpha = 0.85f),
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("canvas_close_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.canvas_close_cd),
                                tint = PureWhite.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                // Mode Switcher Bar: Draw | Music | Timer | 1v1 Game
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(end = 4.dp),
                ) {
                    items(LiveCanvasMode.entries, key = { it.name }) { mode ->
                        val selected = state.mode == mode
                        Surface(
                            onClick = { onSwitchMode(mode) },
                            shape = RoundedCornerShape(999.dp),
                            color = if (selected) Color(0xFF38BDF8).copy(alpha = 0.28f) else PureWhite.copy(alpha = 0.08f),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selected) Color(0xFF7DD3FC) else PureWhite.copy(alpha = 0.18f),
                            ),
                            modifier = Modifier.testTag("canvas_mode_${mode.name}"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                            ) {
                                Icon(
                                    imageVector = iconForMode(mode),
                                    contentDescription = null,
                                    tint = if (selected) Color(0xFF7DD3FC) else PureWhite.copy(alpha = 0.82f),
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = mode.label,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = PureWhite,
                                )
                            }
                        }
                    }
                }

                when (state.mode) {
                    LiveCanvasMode.DRAW -> CollaborativeDrawBoard(
                        strokes = state.strokes,
                        onFinishStroke = onFinishStroke,
                        onUndoStroke = onUndoStroke,
                        onClearStrokes = onClearStrokes,
                        onPostDrawingSnapshot = onPostDrawingSnapshot,
                    )
                    LiveCanvasMode.MUSIC -> SyncedGroupMusicDeck(
                        musicState = state.music,
                        currentUsername = currentUsername,
                        onSelectTrack = onSelectTrack,
                        onTogglePlayPause = onToggleMusicPlayPause,
                    )
                    LiveCanvasMode.COUNTDOWN -> LiveGroupCountdownPanel(
                        countdown = state.countdown,
                        onStartCountdown = onStartCountdown,
                        onTogglePause = onToggleCountdownPause,
                        onAddMinute = onAddCountdownMinute,
                        onReset = onResetCountdown,
                    )
                    LiveCanvasMode.GAME -> NeonTicTacToeBoard(
                        game = state.game,
                        currentUserId = currentUserId,
                        onJoinSide = onJoinGameSide,
                        onPlayCell = onPlayGameCell,
                        onReset = onResetGame,
                    )
                }
            }
        }
    }
}

@Composable
private fun CollaborativeDrawBoard(
    strokes: List<CanvasStroke>,
    onFinishStroke: (colorArgb: Long, widthNorm: Float, points: List<CanvasPoint>) -> Unit,
    onUndoStroke: () -> Unit,
    onClearStrokes: () -> Unit,
    onPostDrawingSnapshot: () -> Unit,
) {
    var selectedColor by remember { mutableLongStateOf(CanvasPalette[1]) }
    var selectedWidth by remember { mutableFloatStateOf(BrushWidths[1].second) }
    var canvasIntSize by remember { mutableStateOf(IntSize(1, 1)) }
    val activeDraftPoints = remember { mutableStateListOf<CanvasPoint>() }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianCanvas.copy(alpha = 0.85f))
                .onSizeChanged { canvasIntSize = it }
                .pointerInput(selectedColor, selectedWidth) {
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            activeDraftPoints.clear()
                            val w = canvasIntSize.width.coerceAtLeast(1).toFloat()
                            val h = canvasIntSize.height.coerceAtLeast(1).toFloat()
                            activeDraftPoints.add(
                                CanvasPoint(
                                    x = (startOffset.x / w).coerceIn(0f, 1f),
                                    y = (startOffset.y / h).coerceIn(0f, 1f),
                                ),
                            )
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val w = canvasIntSize.width.coerceAtLeast(1).toFloat()
                            val h = canvasIntSize.height.coerceAtLeast(1).toFloat()
                            val nextPt = CanvasPoint(
                                x = (change.position.x / w).coerceIn(0f, 1f),
                                y = (change.position.y / h).coerceIn(0f, 1f),
                            )
                            val prev = activeDraftPoints.lastOrNull()
                            val distSq = if (prev != null) {
                                val dx = nextPt.x - prev.x
                                val dy = nextPt.y - prev.y
                                dx * dx + dy * dy
                            } else {
                                1f
                            }
                            if (distSq > 0.00004f && activeDraftPoints.size < 180) {
                                activeDraftPoints.add(nextPt)
                            }
                        },
                        onDragEnd = {
                            if (activeDraftPoints.isNotEmpty()) {
                                onFinishStroke(selectedColor, selectedWidth, activeDraftPoints.toList())
                                activeDraftPoints.clear()
                            }
                        },
                        onDragCancel = {
                            activeDraftPoints.clear()
                        },
                    )
                }
                .testTag("canvas_draw_surface"),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Subtle architectural studio grid
                val cols = 6
                val rows = 4
                val gridColor = Color.White.copy(alpha = 0.06f)
                for (c in 1 until cols) {
                    val x = size.width * (c.toFloat() / cols.toFloat())
                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                }
                for (r in 1 until rows) {
                    val y = size.height * (r.toFloat() / rows.toFloat())
                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                }

                // Render committed collaborative strokes
                strokes.forEach { stroke ->
                    drawNormalizedStroke(
                        points = stroke.points,
                        color = Color(stroke.colorArgb),
                        strokePx = (stroke.strokeWidthNorm * size.minDimension).coerceIn(3f, 30f),
                    )
                }

                // Render live stroke currently under finger
                if (activeDraftPoints.isNotEmpty()) {
                    drawNormalizedStroke(
                        points = activeDraftPoints,
                        color = Color(selectedColor),
                        strokePx = (selectedWidth * size.minDimension).coerceIn(3f, 30f),
                    )
                }
            }

            if (strokes.isEmpty() && activeDraftPoints.isEmpty()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.align(Alignment.Center),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Brush,
                        contentDescription = null,
                        tint = PureWhite.copy(alpha = 0.42f),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.canvas_draw_hint),
                        fontSize = 12.sp,
                        color = PureWhite.copy(alpha = 0.48f),
                    )
                }
            }
        }

        // Color Palette + Brush Width + Undo/Clear/Snapshot toolbar
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CanvasPalette.forEach { argb ->
                    val isSelected = selectedColor == argb
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .clickable { selectedColor = argb }
                            .padding(2.dp),
                    ) {
                        if (isSelected) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(Color.Transparent)
                                    .padding(2.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .align(Alignment.Center)
                                        .clip(CircleShape)
                                        .background(ObsidianCanvas.copy(alpha = 0.72f)),
                                )
                            }
                        }
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BrushWidths.forEach { (label, norm) ->
                    val active = abs(selectedWidth - norm) < 0.001f
                    Surface(
                        onClick = { selectedWidth = norm },
                        shape = RoundedCornerShape(8.dp),
                        color = if (active) PureWhite.copy(alpha = 0.24f) else PureWhite.copy(alpha = 0.08f),
                    ) {
                        Text(
                            text = label,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = onUndoStroke,
                    enabled = strokes.isNotEmpty(),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("canvas_undo_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = stringResource(R.string.canvas_undo_cd),
                        tint = if (strokes.isNotEmpty()) PureWhite else PureWhite.copy(alpha = 0.35f),
                        modifier = Modifier.size(19.dp),
                    )
                }
                IconButton(
                    onClick = onClearStrokes,
                    enabled = strokes.isNotEmpty(),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("canvas_clear_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteSweep,
                        contentDescription = stringResource(R.string.canvas_clear_cd),
                        tint = if (strokes.isNotEmpty()) Color(0xFFF43F5E) else PureWhite.copy(alpha = 0.35f),
                        modifier = Modifier.size(19.dp),
                    )
                }
            }

            Surface(
                onClick = { if (strokes.isNotEmpty()) onPostDrawingSnapshot() },
                shape = RoundedCornerShape(999.dp),
                color = if (strokes.isNotEmpty()) Color(0xFF38BDF8).copy(alpha = 0.24f) else PureWhite.copy(alpha = 0.07f),
                border = BorderStroke(
                    1.dp,
                    if (strokes.isNotEmpty()) Color(0xFF7DD3FC).copy(alpha = 0.65f) else PureWhite.copy(alpha = 0.14f),
                ),
                modifier = Modifier.testTag("canvas_drop_snapshot_button"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = null,
                        tint = PureWhite,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.canvas_drop_to_chat),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PureWhite,
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncedGroupMusicDeck(
    musicState: LiveMusicState,
    currentUsername: String,
    onSelectTrack: (trackId: String, customTitle: String?, customLocalUri: String?) -> Unit,
    onTogglePlayPause: () -> Unit,
) {
    val activeTrack = CanvasMusicTrack.findById(musicState.trackId)
    var visualizerTickMs by remember { mutableLongStateOf(0L) }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri != null) {
            val fileName = uri.lastPathSegment?.substringAfterLast('/')?.take(28).orEmpty()
                .ifBlank { "Custom Audio" }
            onSelectTrack("custom_local", fileName, uri.toString())
        }
    }

    LaunchedEffect(musicState.isPlaying) {
        while (musicState.isPlaying) {
            visualizerTickMs = System.currentTimeMillis()
            delay(85L)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            color = Color(activeTrack.accentArgb).copy(alpha = 0.14f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, Color(activeTrack.accentArgb).copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(12.dp),
            ) {
                IconButton(
                    onClick = onTogglePlayPause,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(activeTrack.accentArgb))
                        .testTag("canvas_music_play_pause_button"),
                ) {
                    Icon(
                        imageVector = if (musicState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = ObsidianCanvas,
                        modifier = Modifier.size(24.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = musicState.customTrackTitle?.takeIf { it.isNotBlank() } ?: activeTrack.title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = PureWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (!musicState.djUsername.isNullOrBlank()) {
                            stringResource(R.string.canvas_music_dj_by, musicState.djUsername)
                        } else {
                            activeTrack.subtitle
                        },
                        fontSize = 11.sp,
                        color = PureWhite.copy(alpha = 0.74f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(6.dp))
                    // Real-time BPM Visualizer Equalizer Bars
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier.height(18.dp),
                    ) {
                        repeat(14) { idx ->
                            val frac = if (musicState.isPlaying) {
                                val phase = (visualizerTickMs / 1000.0) * (activeTrack.bpm / 60.0) * PI + idx * 0.65
                                (0.22f + 0.78f * abs(sin(phase)).toFloat()).coerceIn(0.2f, 1f)
                            } else {
                                0.22f
                            }
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height((frac * 18f).dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(Color(activeTrack.accentArgb)),
                            )
                        }
                    }
                }

                Surface(
                    onClick = { audioPicker.launch(arrayOf("audio/*")) },
                    shape = RoundedCornerShape(999.dp),
                    color = PureWhite.copy(alpha = 0.12f),
                    modifier = Modifier.testTag("canvas_music_pick_audio_button"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = null,
                            tint = PureWhite,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.canvas_music_pick_audio),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PureWhite,
                        )
                    }
                }
            }
        }

        // Synced Built-In Lo-Fi / Synth Presets
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(end = 4.dp),
        ) {
            items(CanvasMusicTrack.BuiltInTracks, key = { it.id }) { track ->
                val isCurrent = musicState.trackId == track.id && musicState.customTrackTitle == null
                Surface(
                    onClick = { onSelectTrack(track.id, null, null) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isCurrent) Color(track.accentArgb).copy(alpha = 0.24f) else PureWhite.copy(alpha = 0.08f),
                    border = BorderStroke(
                        1.dp,
                        if (isCurrent) Color(track.accentArgb) else PureWhite.copy(alpha = 0.16f),
                    ),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                        Text(
                            text = track.title,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PureWhite,
                        )
                        Text(
                            text = "${track.bpm} BPM",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.5.sp,
                            color = PureWhite.copy(alpha = 0.68f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveGroupCountdownPanel(
    countdown: LiveCountdownState,
    onStartCountdown: (label: String, durationMs: Long) -> Unit,
    onTogglePause: () -> Unit,
    onAddMinute: () -> Unit,
    onReset: () -> Unit,
) {
    var draftLabel by remember(countdown.label) { mutableStateOf(countdown.label) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(countdown.isRunning, countdown.targetEpochMs) {
        while (countdown.isRunning) {
            nowMs = System.currentTimeMillis()
            delay(250L)
        }
        nowMs = System.currentTimeMillis()
    }

    val remainingMs = GroupCanvasEngineMath.computeCountdownRemainingMs(countdown, nowMs)
    val formatted = GroupCanvasEngineMath.formatCountdownRemaining(remainingMs)
    val finished = countdown.isRunning && remainingMs <= 0L

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(PureWhite.copy(alpha = 0.07f))
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (finished) "TIME'S UP!" else countdown.label,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (finished) Color(0xFF10B981) else Color(0xFF7DD3FC),
                )
                Text(
                    text = formatted,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = PureWhite,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onTogglePause,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF38BDF8))
                        .testTag("canvas_timer_toggle_button"),
                ) {
                    Icon(
                        imageVector = if (countdown.isRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = null,
                        tint = ObsidianCanvas,
                    )
                }

                Surface(
                    onClick = onAddMinute,
                    shape = RoundedCornerShape(999.dp),
                    color = PureWhite.copy(alpha = 0.14f),
                    modifier = Modifier.testTag("canvas_timer_add_min_button"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, tint = PureWhite, modifier = Modifier.size(14.dp))
                        Text(
                            text = "1m",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                    }
                }

                IconButton(
                    onClick = onReset,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("canvas_timer_reset_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = stringResource(R.string.canvas_timer_reset),
                        tint = PureWhite.copy(alpha = 0.85f),
                    )
                }
            }
        }

        // Quick preset durations + label
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            listOf(
                1 to "1m",
                5 to "5m",
                15 to "15m",
                30 to "30m",
            ).forEach { (mins, title) ->
                Surface(
                    onClick = { onStartCountdown(draftLabel.ifBlank { "Squad Sprint" }, mins * 60_000L) },
                    shape = RoundedCornerShape(999.dp),
                    color = PureWhite.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.2f)),
                ) {
                    Text(
                        text = title,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = PureWhite,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }

            OutlinedTextField(
                value = draftLabel,
                onValueChange = { draftLabel = it.take(24) },
                singleLine = true,
                placeholder = { Text("Event title…", fontSize = 11.sp) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun NeonTicTacToeBoard(
    game: TicTacToeState,
    currentUserId: String,
    onJoinSide: (String) -> Unit,
    onPlayCell: (Int) -> Unit,
    onReset: () -> Unit,
) {
    val statusHeadline = when (game.winner) {
        "X" -> stringResource(R.string.canvas_game_winner, game.playerXName ?: "X")
        "O" -> stringResource(R.string.canvas_game_winner, game.playerOName ?: "O")
        "DRAW" -> stringResource(R.string.canvas_game_draw)
        else -> {
            val activeName = if (game.nextTurn == "X") {
                game.playerXName?.let { "@$it (X)" } ?: "X"
            } else {
                game.playerOName?.let { "@$it (O)" } ?: "O"
            }
            stringResource(R.string.canvas_game_turn, activeName)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Player Roster & Scoreboard
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Surface(
                onClick = { onJoinSide("X") },
                shape = RoundedCornerShape(999.dp),
                color = if (game.playerXId == currentUserId) Color(0xFF38BDF8).copy(alpha = 0.28f) else PureWhite.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, Color(0xFF38BDF8).copy(alpha = 0.6f)),
                modifier = Modifier.testTag("canvas_game_join_x"),
            ) {
                Text(
                    text = game.playerXName?.let { "X: @$it (${game.scoreX})" }
                        ?: "${stringResource(R.string.canvas_game_join_x)} (${game.scoreX})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF7DD3FC),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }

            Text(
                text = statusHeadline,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (game.winner != null) Color(0xFF10B981) else PureWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Surface(
                onClick = { onJoinSide("O") },
                shape = RoundedCornerShape(999.dp),
                color = if (game.playerOId == currentUserId) Color(0xFFC084FC).copy(alpha = 0.28f) else PureWhite.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, Color(0xFFC084FC).copy(alpha = 0.6f)),
                modifier = Modifier.testTag("canvas_game_join_o"),
            ) {
                Text(
                    text = game.playerOName?.let { "O: @$it (${game.scoreO})" }
                        ?: "${stringResource(R.string.canvas_game_join_o)} (${game.scoreO})",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFE9D5FF),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }

        // 3x3 Neon Glass Grid + Rematch Button
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.size(168.dp),
            ) {
                for (row in 0 until 3) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        for (col in 0 until 3) {
                            val idx = row * 3 + col
                            val mark = game.board.getOrElse(idx) { "" }
                            val isWinCell = idx in game.winLine
                            Surface(
                                onClick = { onPlayCell(idx) },
                                shape = RoundedCornerShape(12.dp),
                                color = when {
                                    isWinCell -> Color(0xFF10B981).copy(alpha = 0.28f)
                                    mark.isNotBlank() -> PureWhite.copy(alpha = 0.12f)
                                    else -> PureWhite.copy(alpha = 0.06f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isWinCell) Color(0xFF10B981) else PureWhite.copy(alpha = 0.22f),
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .testTag("canvas_game_cell_$idx"),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = mark,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = when (mark) {
                                            "X" -> Color(0xFF7DD3FC)
                                            "O" -> Color(0xFFC084FC)
                                            else -> PureWhite
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.Start,
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    text = "Draws: ${game.scoreDraws}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = PureWhite.copy(alpha = 0.72f),
                )
                Surface(
                    onClick = onReset,
                    shape = RoundedCornerShape(999.dp),
                    color = PureWhite.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.28f)),
                    modifier = Modifier.testTag("canvas_game_rematch_button"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = null, tint = PureWhite, modifier = Modifier.size(15.dp))
                        Text(
                            text = stringResource(R.string.canvas_game_rematch),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = PureWhite,
                        )
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawNormalizedStroke(
    points: List<CanvasPoint>,
    color: Color,
    strokePx: Float,
) {
    if (points.isEmpty()) return
    if (points.size == 1) {
        val p = points.first()
        drawCircle(
            color = color,
            radius = strokePx / 2f,
            center = Offset(p.x * size.width, p.y * size.height),
        )
        return
    }
    val path = Path().apply {
        val first = points.first()
        moveTo(first.x * size.width, first.y * size.height)
        for (i in 1 until points.size) {
            val pt = points[i]
            lineTo(pt.x * size.width, pt.y * size.height)
        }
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(
            width = strokePx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        ),
    )
}

private fun iconForMode(mode: LiveCanvasMode): ImageVector {
    return when (mode) {
        LiveCanvasMode.DRAW -> Icons.Filled.Brush
        LiveCanvasMode.MUSIC -> Icons.Filled.MusicNote
        LiveCanvasMode.COUNTDOWN -> Icons.Filled.Timer
        LiveCanvasMode.GAME -> Icons.Filled.SportsEsports
    }
}
