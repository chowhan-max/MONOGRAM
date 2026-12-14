package com.example.domain

import java.time.Instant
import java.time.format.DateTimeParseException
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max

object FeedRankingEngine {

    /**
     * Maps the continuous 0..3 interactive Algorithm Dial in HomeFeedScreen to live
     * FeedRankingEngine weights:
     * - 0.0f: 100% Chronological Friends (pure recency + close friends)
     * - 1.0f: Local / Campus Buzz (strong location/campus boost)
     * - 2.0f: High-Engagement Viral (likes & comments boost)
     * - 3.0f: Fresh Creators (unseen / non-top-engaged authors boost)
     */
    fun preferencesForDialPosition(
        base: AlgorithmPreferences,
        dialPos: Float,
    ): AlgorithmPreferences {
        val d = dialPos.coerceIn(0f, 3f)
        val friendsW = (1f - d).coerceIn(0f, 1f)
        val localW = (1f - abs(d - 1f)).coerceIn(0f, 1f)
        val viralW = (1f - abs(d - 2f)).coerceIn(0f, 1f)
        val freshW = (1f - abs(d - 3f)).coerceIn(0f, 1f)

        val preset = when {
            d <= 0.15f -> AlgorithmPreset.CHRONOLOGICAL
            d in 1.75f..2.25f -> AlgorithmPreset.VIRAL_TRENDING
            else -> AlgorithmPreset.BALANCED
        }

        return base.copy(
            preset = preset,
            recencyWeight = (0.35f + 0.65f * friendsW + 0.25f * freshW).coerceIn(0f, 1f),
            closeFriendsWeight = (0.4f + 1.6f * friendsW).coerceIn(0f, 2f),
            popularityWeight = (0.15f + 0.85f * viralW).coerceIn(0f, 1f),
            localBuzzWeight = localW,
            freshCreatorsWeight = freshW,
            dialPosition = d,
        )
    }

    fun rankFeed(
        posts: List<PostItem>,
        preferences: AlgorithmPreferences,
        closeFriendUserIds: Set<String> = emptySet(),
        topEngagedAuthors: List<String> = emptyList(),
        localLocationHint: String = DeviceInfoProvider.current().locationLabel,
    ): List<PostItem> {
        if (posts.isEmpty()) return emptyList()

        if (preferences.preset == AlgorithmPreset.CHRONOLOGICAL) {
            return posts.sortedByDescending { parseTimestampToEpochMs(it.createdAt) }
        }

        val nowMs = System.currentTimeMillis()
        val authorRanks = topEngagedAuthors.withIndex().associate { it.value.lowercase() to it.index }
        val localTokens = localLocationHint
            .lowercase()
            .split(',', '/', '-', ' ', '_')
            .map { it.trim() }
            .filter { it.length >= 3 && it != "android" && it != "utc" }
            .toSet()

        return posts
            .mapIndexed { index, post ->
                val score = computePostScore(
                    post = post,
                    preferences = preferences,
                    closeFriendUserIds = closeFriendUserIds,
                    authorRanks = authorRanks,
                    localTokens = localTokens,
                    nowMs = nowMs,
                )
                ScoredPost(post = post, score = score, originalIndex = index)
            }
            .sortedWith(
                compareByDescending<ScoredPost> { it.score }
                    .thenBy { it.originalIndex },
            )
            .map { it.post }
    }

    private fun computePostScore(
        post: PostItem,
        preferences: AlgorithmPreferences,
        closeFriendUserIds: Set<String>,
        authorRanks: Map<String, Int>,
        localTokens: Set<String>,
        nowMs: Long,
    ): Float {
        // 1. Recency Decay (0.0 to 1.0)
        val postEpoch = parseTimestampToEpochMs(post.createdAt)
        val ageHours = max(0.0, (nowMs - postEpoch) / (1000.0 * 60.0 * 60.0))
        val recencyScore = (1.0 / (1.0 + (ageHours / 24.0))).toFloat()

        // 2. Close Friends Boost (0.0 or 1.0)
        val isCloseFriend = closeFriendUserIds.contains(post.userId)
        val closeFriendsScore = if (isCloseFriend) 1.0f else 0.0f

        // 3. Likes & Engagement (0.0 to 1.0)
        val rawEngagement = post.likeCount + (post.commentCount * 2)
        val popularityScore = (ln(1.0 + rawEngagement) / ln(100.0)).toFloat().coerceIn(0.0f, 1.0f)

        // 4. Media Format Bias (0.0 to 1.0)
        val isVideo = post.mediaType == MediaType.VIDEO
        val mediaScore = when (preferences.mediaTypePreference) {
            MediaTypePreference.PHOTOS_ONLY -> if (!isVideo) 1.0f else 0.15f
            MediaTypePreference.REELS_ONLY -> if (isVideo) 1.0f else 0.15f
            MediaTypePreference.AUTO -> {
                val ratio = preferences.mediaTypeRatio.coerceIn(0.0f, 1.0f)
                if (isVideo) ratio else (1.0f - ratio)
            }
        }

        // 5. Author Affinity (0.0 to 1.0)
        val authorRank = authorRanks[post.authorUsername.lowercase()]
        val authorScore = if (authorRank != null) {
            (1.0f - (authorRank.toFloat() * 0.06f)).coerceIn(0.1f, 1.0f)
        } else {
            0.0f
        }

        // 6. Local / Campus Buzz (0.0 to 1.0)
        val locLower = post.location.trim().lowercase()
        val capLower = post.caption.lowercase()
        val localBuzzScore = when {
            locLower.isNotBlank() && localTokens.any { token -> locLower.contains(token) } -> 1.0f
            locLower.isNotBlank() && (
                locLower.contains("campus") ||
                    locLower.contains("univ") ||
                    locLower.contains("college") ||
                    locLower.contains("downtown") ||
                    locLower.contains("local")
                ) -> 0.85f
            locLower.isNotBlank() -> 0.65f
            capLower.contains("#campus") || capLower.contains("#local") -> 0.55f
            else -> 0.0f
        }

        // 7. Fresh Creators (0.0 to 1.0) — boosts creators outside topEngagedAuthors
        val freshCreatorScore = if (authorRank == null) {
            if (rawEngagement < 25) 1.0f else 0.72f
        } else {
            0.05f
        }

        val wRec = preferences.recencyWeight
        val wCf = preferences.closeFriendsWeight
        val wPop = preferences.popularityWeight
        val wLocal = preferences.localBuzzWeight * 1.45f
        val wFresh = preferences.freshCreatorsWeight * 1.45f
        val wMedia = 0.5f
        val wAuthor = 0.4f * (1f - preferences.freshCreatorsWeight * 0.85f).coerceAtLeast(0.05f)

        return (wRec * recencyScore) +
            (wCf * closeFriendsScore) +
            (wPop * popularityScore) +
            (wLocal * localBuzzScore) +
            (wFresh * freshCreatorScore) +
            (wMedia * mediaScore) +
            (wAuthor * authorScore)
    }

    private fun parseTimestampToEpochMs(timestamp: String): Long {
        if (timestamp.isBlank()) return 0L
        return try {
            Instant.parse(timestamp).toEpochMilli()
        } catch (_: DateTimeParseException) {
            try {
                Instant.parse("${timestamp}Z").toEpochMilli()
            } catch (_: Exception) {
                0L
            }
        } catch (_: Exception) {
            0L
        }
    }

    private data class ScoredPost(
        val post: PostItem,
        val score: Float,
        val originalIndex: Int,
    )
}
