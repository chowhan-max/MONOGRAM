package com.example.domain

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Gravity time-decay popularity scoring algorithm for the curated Explore tab.
 *
 * Combines engagement (weighted likes + higher-weight discussion comments) with recency decay
 * so fresh, actively engaged posts naturally rise to the top for all users:
 *
 *   score = ((likes * 1.5 + comments * 3.0 + 1.0) / (ageHours + 2.0)^1.35) * 100.0
 *
 * Also powers `rankPersonalizedDiscovery` which blends recent engagement trends with
 * followed creators, close friends, freshness surges, and personal interaction affinity.
 */
data class TrendingScore(
    val score: Double,
    val displayScore: Int,
    val ageHours: Double,
    val engagementPoints: Double,
)

data class ScoredTrendingPost(
    val post: PostItem,
    val trendingScore: TrendingScore,
)

data class PersonalizedDiscoveryPost(
    val post: PostItem,
    val trendingScore: TrendingScore,
    val discoveryScore: Double,
    val displayScore: Int,
    val isFromFollowed: Boolean,
    val reasonLabel: String?,
)

object TrendingPopularityScorer {
    private const val LIKE_WEIGHT = 1.5
    private const val COMMENT_WEIGHT = 3.0
    private const val BASE_ENGAGEMENT = 1.0
    private const val AGE_SMOOTHING_HOURS = 2.0
    private const val TIME_DECAY_GRAVITY = 1.35
    private const val SCORE_SCALE = 100.0

    fun scorePost(
        post: PostItem,
        nowMillis: Long = System.currentTimeMillis(),
    ): TrendingScore {
        val likes = max(0, post.likeCount)
        val comments = max(0, post.commentCount)
        val ageHours = TimeFormatters.hoursSince(post.createdAt, nowMillis)
        return calculate(
            likeCount = likes,
            commentCount = comments,
            ageHours = ageHours,
        )
    }

    fun calculate(
        likeCount: Int,
        commentCount: Int,
        ageHours: Double,
    ): TrendingScore {
        val safeLikes = max(0, likeCount)
        val safeComments = max(0, commentCount)
        val safeAgeHours = max(0.0, ageHours)
        val engagement = safeLikes * LIKE_WEIGHT + safeComments * COMMENT_WEIGHT + BASE_ENGAGEMENT
        val denominator = (safeAgeHours + AGE_SMOOTHING_HOURS).pow(TIME_DECAY_GRAVITY)
        val rawScore = (engagement / denominator) * SCORE_SCALE
        return TrendingScore(
            score = rawScore,
            displayScore = rawScore.roundToInt().coerceAtLeast(1),
            ageHours = safeAgeHours,
            engagementPoints = engagement,
        )
    }

    fun rankPosts(
        posts: List<PostItem>,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<ScoredTrendingPost> {
        return posts
            .map { post ->
                ScoredTrendingPost(
                    post = post,
                    trendingScore = scorePost(post, nowMillis),
                )
            }
            .sortedWith(
                compareByDescending<ScoredTrendingPost> { it.trendingScore.score }
                    .thenByDescending { it.post.likeCount + it.post.commentCount * 2 }
                    .thenByDescending { TimeFormatters.parseIsoMillis(it.post.createdAt) ?: 0L },
            )
    }

    fun rankPersonalizedDiscovery(
        posts: List<PostItem>,
        followedUserIds: Set<String> = emptySet(),
        closeFriendUserIds: Set<String> = emptySet(),
        topEngagedAuthors: List<String> = emptyList(),
        photoAffinityPercent: Int = 50,
        mode: ExploreDiscoveryMode = ExploreDiscoveryMode.FOR_YOU,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<PersonalizedDiscoveryPost> {
        if (posts.isEmpty()) return emptyList()

        val candidates = when (mode) {
            ExploreDiscoveryMode.FOLLOWING -> posts.filter { it.userId in followedUserIds }
            ExploreDiscoveryMode.FOR_YOU,
            ExploreDiscoveryMode.TRENDING,
            -> posts
        }
        if (candidates.isEmpty()) return emptyList()

        val baseScored = candidates.map { it to scorePost(it, nowMillis) }
        if (mode == ExploreDiscoveryMode.TRENDING) {
            return baseScored
                .sortedWith(
                    compareByDescending<Pair<PostItem, TrendingScore>> { it.second.score }
                        .thenByDescending { it.first.likeCount + it.first.commentCount * 2 }
                        .thenByDescending { TimeFormatters.parseIsoMillis(it.first.createdAt) ?: 0L },
                )
                .mapIndexed { idx, (post, trend) ->
                    val isFollowed = post.userId in followedUserIds
                    val reason = when {
                        idx == 0 -> null
                        trend.ageHours <= 12.0 && (post.likeCount + post.commentCount) >= 2 -> "Rising Trend"
                        isFollowed -> "Following"
                        else -> null
                    }
                    PersonalizedDiscoveryPost(
                        post = post,
                        trendingScore = trend,
                        discoveryScore = trend.score,
                        displayScore = trend.displayScore,
                        isFromFollowed = isFollowed,
                        reasonLabel = reason,
                    )
                }
        }

        val maxTrend = baseScored.maxOf { it.second.score }.coerceAtLeast(1.0)
        val sortedTrends = baseScored.map { it.second.score }.sorted()
        val medianTrend = sortedTrends[sortedTrends.size / 2]
        val topQuartileTrend = sortedTrends[((sortedTrends.size - 1) * 3) / 4]
        val authorRanks = topEngagedAuthors
            .mapIndexed { idx, name -> name.lowercase() to idx }
            .toMap()
        val photoBias = (photoAffinityPercent.coerceIn(0, 100) / 100.0)

        return baseScored
            .map { (post, trend) ->
                val normalizedTrend = (ln(1.0 + trend.score) / ln(1.0 + maxTrend)).coerceIn(0.0, 1.0)
                val freshnessBonus = when {
                    trend.ageHours <= 6.0 -> 0.22
                    trend.ageHours <= 24.0 -> 0.12
                    trend.ageHours <= 72.0 -> 0.05
                    else -> 0.0
                }

                val isFollowed = post.userId in followedUserIds
                val isCloseFriend = post.userId in closeFriendUserIds
                val followedBonus = if (isFollowed) 0.36 else 0.0
                val closeFriendBonus = if (isCloseFriend) 0.14 else 0.0

                val authorRank = authorRanks[post.authorUsername.lowercase()]
                val authorAffinityBonus = if (authorRank != null) {
                    (0.16 - authorRank * 0.02).coerceIn(0.04, 0.16)
                } else {
                    0.0
                }

                val mediaAlignment = if (post.mediaType == MediaType.IMAGE) {
                    photoBias * 0.06
                } else {
                    (1.0 - photoBias) * 0.06
                }

                val discoveryScore = when (mode) {
                    ExploreDiscoveryMode.FOLLOWING ->
                        (normalizedTrend * 0.65) + freshnessBonus + closeFriendBonus + authorAffinityBonus + mediaAlignment
                    ExploreDiscoveryMode.FOR_YOU ->
                        (normalizedTrend * 0.54) + freshnessBonus + followedBonus + closeFriendBonus + authorAffinityBonus + mediaAlignment
                    ExploreDiscoveryMode.TRENDING -> trend.score
                }

                val totalInteractions = post.likeCount + post.commentCount
                val reasonLabel = when {
                    isCloseFriend -> "Close Friend"
                    isFollowed && (trend.score >= medianTrend || trend.ageHours <= 24.0) -> "Following · Hot"
                    isFollowed -> "Following"
                    trend.ageHours <= 12.0 && totalInteractions >= 2 -> "Rising Trend"
                    trend.score >= topQuartileTrend && totalInteractions >= 2 -> "Trending"
                    else -> null
                }

                PersonalizedDiscoveryPost(
                    post = post,
                    trendingScore = trend,
                    discoveryScore = discoveryScore,
                    displayScore = (discoveryScore * 100.0).roundToInt().coerceAtLeast(1),
                    isFromFollowed = isFollowed,
                    reasonLabel = reasonLabel,
                )
            }
            .sortedWith(
                compareByDescending<PersonalizedDiscoveryPost> { it.discoveryScore }
                    .thenByDescending { it.trendingScore.score }
                    .thenByDescending { TimeFormatters.parseIsoMillis(it.post.createdAt) ?: 0L },
            )
    }
}
