package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class FeedRankingEngineTest {

    private val basePost = PostItem(
        id = "p1",
        userId = "u1",
        authorUsername = "creator_one",
        authorAvatarUrl = null,
        mediaType = MediaType.IMAGE,
        mediaUrl = "https://example.com/img1.jpg",
        thumbnailUrl = null,
        durationMs = 0L,
        aspectRatio = 1.0f,
        caption = "Test caption",
        createdAt = "2026-12-05T20:00:00Z",
        likeCount = 10,
        commentCount = 2,
        isLikedByMe = false,
    )

    @Test
    fun `close friends boost surfaces close friend post to top`() {
        val regularPost = basePost.copy(id = "p_reg", userId = "u_regular", likeCount = 100)
        val closeFriendPost = basePost.copy(id = "p_cf", userId = "u_close_friend", likeCount = 2)

        val ranked = FeedRankingEngine.rankFeed(
            posts = listOf(regularPost, closeFriendPost),
            preferences = AlgorithmPreferences(
                recencyWeight = 0.2f,
                closeFriendsWeight = 2.0f,
                popularityWeight = 0.1f,
                preset = AlgorithmPreset.CLOSE_FRIENDS_FIRST,
            ),
            closeFriendUserIds = setOf("u_close_friend"),
        )

        assertEquals("p_cf", ranked.first().id)
    }

    @Test
    fun `photo journal preset ranks photo above video`() {
        val videoPost = basePost.copy(id = "p_vid", mediaType = MediaType.VIDEO, likeCount = 20)
        val photoPost = basePost.copy(id = "p_photo", mediaType = MediaType.IMAGE, likeCount = 5)

        val ranked = FeedRankingEngine.rankFeed(
            posts = listOf(videoPost, photoPost),
            preferences = AlgorithmPreferences(
                mediaTypePreference = MediaTypePreference.PHOTOS_ONLY,
                preset = AlgorithmPreset.PHOTO_JOURNAL,
            ),
        )

        assertEquals("p_photo", ranked.first().id)
    }

    @Test
    fun `chronological preset sorts strictly by timestamp descending`() {
        val olderPost = basePost.copy(id = "p_old", createdAt = "2026-12-01T12:00:00Z", likeCount = 1000)
        val newerPost = basePost.copy(id = "p_new", createdAt = "2026-12-05T12:00:00Z", likeCount = 0)

        val ranked = FeedRankingEngine.rankFeed(
            posts = listOf(olderPost, newerPost),
            preferences = AlgorithmPreferences(preset = AlgorithmPreset.CHRONOLOGICAL),
        )

        assertEquals("p_new", ranked.first().id)
        assertEquals("p_old", ranked[1].id)
    }

    @Test
    fun `viral trending preset prioritizes high likes post`() {
        val viralPost = basePost.copy(id = "p_viral", likeCount = 950, commentCount = 120)
        val lowEngagementPost = basePost.copy(id = "p_quiet", likeCount = 1, commentCount = 0)

        val ranked = FeedRankingEngine.rankFeed(
            posts = listOf(lowEngagementPost, viralPost),
            preferences = AlgorithmPreferences(
                popularityWeight = 1.0f,
                recencyWeight = 0.1f,
                closeFriendsWeight = 0.0f,
                preset = AlgorithmPreset.VIRAL_TRENDING,
            ),
        )

        assertEquals("p_viral", ranked.first().id)
    }
}
