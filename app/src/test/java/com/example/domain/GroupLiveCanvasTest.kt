package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupLiveCanvasTest {

    @Test
    fun `GroupCanvasCodec round-trips strokes and flattened points accurately`() {
        val points = listOf(
            CanvasPoint(0.125f, 0.25f),
            CanvasPoint(0.50f, 0.75f),
            CanvasPoint(0.95f, 0.10f),
        )
        val wire = GroupCanvasWireAction(
            action = "stroke_add",
            strokeId = "stroke-99",
            colorArgb = 0xFF38BDF8L,
            strokeWidthNorm = 0.011f,
            points = GroupCanvasCodec.flattenPoints(points),
        )
        val json = GroupCanvasCodec.encodeAction(wire)
        val decoded = GroupCanvasCodec.decodeAction(json)

        assertNotNull(decoded)
        assertEquals("stroke_add", decoded!!.action)
        assertEquals("stroke-99", decoded.strokeId)
        assertEquals(0xFF38BDF8L, decoded.colorArgb)
        val restoredPts = GroupCanvasCodec.unflattenPoints(decoded.points)
        assertEquals(3, restoredPts.size)
        assertEquals(0.125f, restoredPts[0].x, 0.002f)
        assertEquals(0.75f, restoredPts[1].y, 0.002f)
    }

    @Test
    fun `evaluateTicTacToeWinner detects row, column, diagonal, draw, and in-progress boards`() {
        val xRowWin = listOf("X", "X", "X", "O", "O", "", "", "", "")
        val (wRow, lineRow) = GroupCanvasEngineMath.evaluateTicTacToeWinner(xRowWin)
        assertEquals("X", wRow)
        assertEquals(listOf(0, 1, 2), lineRow)

        val oDiagWin = listOf("O", "X", "", "X", "O", "", "", "X", "O")
        val (wDiag, lineDiag) = GroupCanvasEngineMath.evaluateTicTacToeWinner(oDiagWin)
        assertEquals("O", wDiag)
        assertEquals(listOf(0, 4, 8), lineDiag)

        val drawBoard = listOf("X", "O", "X", "X", "O", "O", "O", "X", "X")
        val (wDraw, lineDraw) = GroupCanvasEngineMath.evaluateTicTacToeWinner(drawBoard)
        assertEquals("DRAW", wDraw)
        assertTrue(lineDraw.isEmpty())

        val inProgress = listOf("X", "", "", "", "O", "", "", "", "")
        val (wNone, lineNone) = GroupCanvasEngineMath.evaluateTicTacToeWinner(inProgress)
        assertNull(wNone)
        assertTrue(lineNone.isEmpty())
    }

    @Test
    fun `computeSyncedTrackPositionMs advances cleanly when playing and freezes when paused`() {
        val paused = LiveMusicState(
            trackId = "midnight_glass",
            isPlaying = false,
            basePositionMs = 12_500L,
            updatedAtEpochMs = 1_000_000L,
        )
        assertEquals(12_500L, GroupCanvasEngineMath.computeSyncedTrackPositionMs(paused, nowEpochMs = 1_005_000L))

        val playing = paused.copy(isPlaying = true)
        assertEquals(17_500L, GroupCanvasEngineMath.computeSyncedTrackPositionMs(playing, nowEpochMs = 1_005_000L))
    }

    @Test
    fun `countdown calculation and formatting handle running, paused, and expired states`() {
        val running = LiveCountdownState(
            label = "Drop",
            durationMs = 120_000L,
            targetEpochMs = 2_065_000L,
            isRunning = true,
            pausedRemainingMs = 120_000L,
        )
        val rem = GroupCanvasEngineMath.computeCountdownRemainingMs(running, nowEpochMs = 2_000_000L)
        assertEquals(65_000L, rem)
        assertEquals("01:05", GroupCanvasEngineMath.formatCountdownRemaining(rem))
        assertEquals("00:00", GroupCanvasEngineMath.formatCountdownRemaining(0L))
        assertEquals("1:01:05", GroupCanvasEngineMath.formatCountdownRemaining(3_665_000L))
    }
}
