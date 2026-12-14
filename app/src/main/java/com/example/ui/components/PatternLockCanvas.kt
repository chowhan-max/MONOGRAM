package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalMonogramColors
import kotlin.math.hypot

/**
 * Interactive 3x3 Android-style Pattern Lock Canvas using DrawScope sizing and drag gestures.
 * Automatically bridges skipped middle nodes (e.g., 0 -> 2 includes 1) just like native Android.
 */
@Composable
fun PatternLockCanvas(
    isError: Boolean = false,
    onPatternCompleted: (List<Int>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val extendedColors = LocalMonogramColors.current
    val haptic = LocalHapticFeedback.current
    val currentOnCompleted by rememberUpdatedState(onPatternCompleted)

    var selectedNodes by remember { mutableStateOf<List<Int>>(emptyList()) }
    var activePointer by remember { mutableStateOf<Offset?>(null) }

    val activeColor = if (isError) extendedColors.likeCrimson else MaterialTheme.colorScheme.primary
    val idleDotColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
    val idleRingColor = extendedColors.hairline

    Canvas(
        modifier = modifier
            .widthIn(max = 280.dp)
            .fillMaxWidth()
            .aspectRatio(1f)
            .testTag("pattern_lock_canvas")
            .pointerInput(Unit) {
                fun nodeCenter(index: Int): Offset {
                    val row = index / 3
                    val col = index % 3
                    val cellW = size.width / 3f
                    val cellH = size.height / 3f
                    return Offset(
                        x = cellW * col + cellW / 2f,
                        y = cellH * row + cellH / 2f,
                    )
                }

                fun hitTestNode(point: Offset): Int? {
                    val hitRadius = minOf(size.width, size.height) / 7.2f
                    for (idx in 0..8) {
                        val center = nodeCenter(idx)
                        if (hypot(point.x - center.x, point.y - center.y) <= hitRadius) {
                            return idx
                        }
                    }
                    return null
                }

                fun appendNode(next: Int) {
                    if (next in selectedNodes) return
                    val updated = selectedNodes.toMutableList()
                    val last = updated.lastOrNull()
                    if (last != null) {
                        val mid = intermediateNode(last, next)
                        if (mid != null && mid !in updated) {
                            updated.add(mid)
                        }
                    }
                    updated.add(next)
                    selectedNodes = updated
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }

                detectDragGestures(
                    onDragStart = { startOffset ->
                        selectedNodes = emptyList()
                        activePointer = startOffset
                        hitTestNode(startOffset)?.let { appendNode(it) }
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        activePointer = change.position
                        hitTestNode(change.position)?.let { appendNode(it) }
                    },
                    onDragEnd = {
                        val result = selectedNodes
                        activePointer = null
                        selectedNodes = emptyList()
                        if (result.isNotEmpty()) {
                            currentOnCompleted(result)
                        }
                    },
                    onDragCancel = {
                        activePointer = null
                        selectedNodes = emptyList()
                    },
                )
            },
    ) {
        val cellW = size.width / 3f
        val cellH = size.height / 3f
        val centers = List(9) { idx ->
            val row = idx / 3
            val col = idx % 3
            Offset(cellW * col + cellW / 2f, cellH * row + cellH / 2f)
        }

        val lineStroke = (minOf(size.width, size.height) * 0.022f).coerceAtLeast(4f)
        val dotRadius = minOf(size.width, size.height) * 0.032f
        val outerRingRadius = minOf(size.width, size.height) * 0.095f

        // Connecting lines between selected nodes
        if (selectedNodes.size >= 2) {
            for (i in 0 until selectedNodes.lastIndex) {
                drawLine(
                    color = activeColor.copy(alpha = 0.85f),
                    start = centers[selectedNodes[i]],
                    end = centers[selectedNodes[i + 1]],
                    strokeWidth = lineStroke,
                    cap = StrokeCap.Round,
                )
            }
        }

        // Trailing line to active finger position
        val pointer = activePointer
        if (pointer != null && selectedNodes.isNotEmpty()) {
            drawLine(
                color = activeColor.copy(alpha = 0.55f),
                start = centers[selectedNodes.last()],
                end = pointer,
                strokeWidth = lineStroke,
                cap = StrokeCap.Round,
            )
        }

        // 3x3 nodes
        centers.forEachIndexed { idx, center ->
            val selected = idx in selectedNodes
            if (selected) {
                drawCircle(
                    color = activeColor.copy(alpha = 0.16f),
                    radius = outerRingRadius,
                    center = center,
                )
                drawCircle(
                    color = activeColor,
                    radius = dotRadius * 1.45f,
                    center = center,
                )
            } else {
                drawCircle(
                    color = idleRingColor.copy(alpha = 0.45f),
                    radius = outerRingRadius * 0.72f,
                    center = center,
                )
                drawCircle(
                    color = idleDotColor,
                    radius = dotRadius,
                    center = center,
                )
            }
        }
    }
}

private fun intermediateNode(from: Int, to: Int): Int? {
    val r1 = from / 3
    val c1 = from % 3
    val r2 = to / 3
    val c2 = to % 3
    val dr = r2 - r1
    val dc = c2 - c1
    if (dr % 2 == 0 && dc % 2 == 0 && (dr != 0 || dc != 0)) {
        val mr = (r1 + r2) / 2
        val mc = (c1 + c2) / 2
        return mr * 3 + mc
    }
    return null
}
