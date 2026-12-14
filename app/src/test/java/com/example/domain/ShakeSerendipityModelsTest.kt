package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ShakeSerendipityModelsTest {

    @Test
    fun `ShakeGestureDetector ignores gentle walking noise and triggers on sharp double kinetic peak`() {
        val detector = ShakeGestureDetector(
            peakWindowMs = 650L,
            minInterPeakGapMs = 75L,
            cooldownMs = 1_400L,
        )
        val g = ShakeGestureDetector.GRAVITY_EARTH

        // Light walking bumps (~0.6g) should never trigger BALANCED (1.95g)
        assertNull(detector.onLinearAcceleration(0.6f * g, 0f, 0f, 1000L, ShakeSensitivity.BALANCED))
        assertNull(detector.onLinearAcceleration(-0.7f * g, 0f, 0f, 1150L, ShakeSensitivity.BALANCED))

        // First strong peak (2.3g) charges detector without firing yet
        assertNull(detector.onLinearAcceleration(2.3f * g, 0f, 0f, 2000L, ShakeSensitivity.BALANCED))
        assertTrue(detector.chargeProgress >= 0.45f)

        // Second strong peak 120ms later completes kinetic shake
        val event = detector.onLinearAcceleration(-2.4f * g, 0f, 0f, 2120L, ShakeSensitivity.BALANCED)
        assertNotNull(event)
        assertTrue((event?.peakG ?: 0f) >= 2.3f)

        // Cooldown prevents double trigger immediately afterward
        assertNull(detector.onLinearAcceleration(2.8f * g, 0f, 0f, 2400L, ShakeSensitivity.BALANCED))
        assertNull(detector.onLinearAcceleration(-2.8f * g, 0f, 0f, 2550L, ShakeSensitivity.BALANCED))

        // After cooldown elapses (2120 + 1400 = 3520ms), a fresh double shake triggers again
        assertNull(detector.onLinearAcceleration(2.2f * g, 0f, 0f, 4000L, ShakeSensitivity.BALANCED))
        val second = detector.onLinearAcceleration(-2.2f * g, 0f, 0f, 4120L, ShakeSensitivity.BALANCED)
        assertNotNull(second)
    }

    @Test
    fun `ShakeSensitivity fromWire parses all modes with BALANCED default`() {
        assertEquals(ShakeSensitivity.GENTLE, ShakeSensitivity.fromWire("gentle"))
        assertEquals(ShakeSensitivity.BALANCED, ShakeSensitivity.fromWire("BALANCED"))
        assertEquals(ShakeSensitivity.VIGOROUS, ShakeSensitivity.fromWire("vigorous"))
        assertEquals(ShakeSensitivity.BALANCED, ShakeSensitivity.fromWire("invalid"))
        assertEquals(ShakeSensitivity.BALANCED, ShakeSensitivity.fromWire(null))
    }

    @Test
    fun `SerendipityShuffleEngine filters sealed capsules, respects vibe filter, avoids repeats, and shuffles feed`() {
        val now = 1_700_000_000_000L
        val posts = listOf(
            samplePost(id = "p_photo", mediaType = MediaType.IMAGE, likes = 40),
            samplePost(id = "p_video", mediaType = MediaType.VIDEO, likes = 12),
            samplePost(
                id = "p_sealed",
                mediaType = MediaType.IMAGE,
                likes = 100,
                capsule = TimeCapsuleConfig(
                    postId = "p_sealed",
                    enabled = true,
                    sealedAtMs = now - 10_000L,
                    unlockAtMs = now + 3_600_000L,
                ),
            ),
        )

        val reelsOnly = SerendipityShuffleEngine.filterCandidates(posts, SerendipityVibeFilter.VISUAL_REELS, now)
        assertEquals(listOf("p_video"), reelsOnly.map { it.id })

        val photosOnly = SerendipityShuffleEngine.filterCandidates(posts, SerendipityVibeFilter.PHOTO_GEMS, now)
        assertEquals(listOf("p_photo"), photosOnly.map { it.id })

        // Excluding p_photo forces picking p_video under ALL_VIBES (and never sealed p_sealed)
        val picked = SerendipityShuffleEngine.pickSpotlightPost(
            posts = posts,
            vibe = SerendipityVibeFilter.ALL_VIBES,
            recentlyShownIds = setOf("p_photo"),
            nowMs = now,
            random = Random(42),
        )
        assertEquals("p_video", picked?.id)

        // Kinetic shuffle pins requested spotlight at index 0 and keeps all posts intact
        val shuffled = SerendipityShuffleEngine.kineticShuffleFeed(
            posts = posts,
            spotlightPostId = "p_video",
            random = Random(7),
        )
        assertEquals(posts.size, shuffled.size)
        assertEquals("p_video", shuffled.first().id)

        val unpinnedShuffle = SerendipityShuffleEngine.kineticShuffleFeed(
            posts = posts,
            spotlightPostId = null,
            random = Random(1),
        )
        assertNotEquals(posts.map { it.id }, unpinnedShuffle.map { it.id })
    }

    private fun samplePost(
        id: String,
        mediaType: MediaType,
        likes: Int,
        capsule: TimeCapsuleConfig? = null,
    ): PostItem = PostItem(
        id = id,
        userId = "u_$id",
        authorUsername = "creator_$id",
        authorAvatarUrl = null,
        mediaUrl = "https://cdn.example.com/$id",
        thumbnailUrl = null,
        mediaType = mediaType,
        caption = "Caption $id",
        location = "",
        aspectRatio = 1f,
        durationMs = if (mediaType == MediaType.VIDEO) 12_000L else 0L,
        createdAt = "2026-12-12T00:00:00Z",
        likeCount = likes,
        commentCount = 2,
        isLikedByMe = false,
        isSavedByMe = false,
        timeCapsule = capsule,
    )
}
