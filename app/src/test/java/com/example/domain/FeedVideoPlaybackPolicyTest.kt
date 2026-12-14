package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedVideoPlaybackPolicyTest {

    @Test
    fun `video auto-plays when at least 50 percent visible and pauses when scrolled away`() {
        // Viewport is 0..1000px; card height is 600px
        val wellVisible = FeedVideoCandidate(
            postId = "v1",
            slideIndex = 0,
            mediaUrl = "https://cdn.example.com/v1.mp4",
            offsetPx = 150,
            sizePx = 600,
            isVideo = true,
            isDirectStreamable = true,
        )
        val active = FeedVideoVisibilitySelector.selectActiveVideo(
            candidates = listOf(wellVisible),
            viewportStartPx = 0,
            viewportEndPx = 1000,
        )
        assertEquals("v1", active?.postId)
        assertEquals(1f, active?.visibleFraction ?: 0f, 0.001f)

        // Scrolled away so only 240px / 600px (40%) remains visible -> must pause (return null)
        val scrolledAway = wellVisible.copy(offsetPx = -360)
        val paused = FeedVideoVisibilitySelector.selectActiveVideo(
            candidates = listOf(scrolledAway),
            viewportStartPx = 0,
            viewportEndPx = 1000,
        )
        assertNull(paused)
    }

    @Test
    fun `selects centered video among multiple visible videos and formats carousel playbackKey`() {
        val topVideo = FeedVideoCandidate(
            postId = "v_top",
            slideIndex = 0,
            mediaUrl = "https://cdn.example.com/top.mp4",
            offsetPx = -100,
            sizePx = 500, // visible 400/500 = 80%, center = 150
            isVideo = true,
            isDirectStreamable = true,
        )
        val centerCarouselVideo = FeedVideoCandidate(
            postId = "v_mid",
            slideIndex = 2,
            mediaUrl = "https://cdn.example.com/mid_slide2.mp4",
            offsetPx = 300,
            sizePx = 500, // visible 500/500 = 100%, center = 550 (viewport center = 500)
            isVideo = true,
            isDirectStreamable = true,
        )

        val selected = FeedVideoVisibilitySelector.selectActiveVideo(
            candidates = listOf(topVideo, centerCarouselVideo),
            viewportStartPx = 0,
            viewportEndPx = 1000,
        )
        assertEquals("v_mid", selected?.postId)
        assertEquals("v_mid_2", selected?.playbackKey)
        assertEquals("https://cdn.example.com/mid_slide2.mp4", selected?.mediaUrl)
    }

    @Test
    fun `pauses playback when overlay is active or time capsule is sealed`() {
        val candidate = FeedVideoCandidate(
            postId = "v1",
            slideIndex = 0,
            mediaUrl = "https://cdn.example.com/v1.mp4",
            offsetPx = 200,
            sizePx = 500,
            isVideo = true,
            isDirectStreamable = true,
            isSealedCapsule = false,
        )

        assertNull(
            FeedVideoVisibilitySelector.selectActiveVideo(
                candidates = listOf(candidate),
                viewportStartPx = 0,
                viewportEndPx = 1000,
                isOverlayBlockingPlayback = true,
            ),
        )

        assertNull(
            FeedVideoVisibilitySelector.selectActiveVideo(
                candidates = listOf(candidate.copy(isSealedCapsule = true)),
                viewportStartPx = 0,
                viewportEndPx = 1000,
                isOverlayBlockingPlayback = false,
            ),
        )
    }
}
