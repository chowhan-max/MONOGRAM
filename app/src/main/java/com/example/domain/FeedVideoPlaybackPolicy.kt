package com.example.domain

import kotlin.math.abs

/**
 * Visibility geometry for a single item currently laid out inside the feed LazyColumn.
 */
data class FeedVideoCandidate(
    val postId: String,
    val slideIndex: Int,
    val mediaUrl: String,
    val offsetPx: Int,
    val sizePx: Int,
    val isVideo: Boolean,
    val isDirectStreamable: Boolean,
    val isSealedCapsule: Boolean = false,
)

/**
 * The resolved video slide that should actively play in the feed.
 */
data class ActiveFeedVideoTarget(
    val postId: String,
    val slideIndex: Int,
    val mediaUrl: String,
    val visibleFraction: Float,
) {
    /** Composite key distinguishing slides inside multi-media carousel posts. */
    val playbackKey: String
        get() = if (slideIndex > 0) "${postId}_$slideIndex" else postId
}

/**
 * Deterministic feed video playback visibility selector.
 *
 * Ensures videos auto-play only when sufficiently visible inside the viewport,
 * pause immediately when scrolled past the visibility threshold or obscured by
 * modal sheets/overlays, and never play while sealed inside a Chrono-Vault capsule.
 */
object FeedVideoVisibilitySelector {
    const val DEFAULT_MIN_VISIBLE_FRACTION = 0.50f

    fun computeVisibleFraction(
        itemOffsetPx: Int,
        itemSizePx: Int,
        viewportStartPx: Int,
        viewportEndPx: Int,
    ): Float {
        if (itemSizePx <= 0 || viewportEndPx <= viewportStartPx) return 0f
        val itemStart = itemOffsetPx
        val itemEnd = itemOffsetPx + itemSizePx
        val visibleStart = maxOf(itemStart, viewportStartPx)
        val visibleEnd = minOf(itemEnd, viewportEndPx)
        val visiblePx = (visibleEnd - visibleStart).coerceAtLeast(0)
        return (visiblePx.toFloat() / itemSizePx.toFloat()).coerceIn(0f, 1f)
    }

    fun selectActiveVideo(
        candidates: List<FeedVideoCandidate>,
        viewportStartPx: Int,
        viewportEndPx: Int,
        minVisibleFraction: Float = DEFAULT_MIN_VISIBLE_FRACTION,
        isOverlayBlockingPlayback: Boolean = false,
    ): ActiveFeedVideoTarget? {
        if (isOverlayBlockingPlayback || candidates.isEmpty() || viewportEndPx <= viewportStartPx) {
            return null
        }

        val viewportCenter = (viewportStartPx + viewportEndPx) / 2f
        val threshold = minVisibleFraction.coerceIn(0.1f, 1.0f)

        var bestTarget: ActiveFeedVideoTarget? = null
        var bestDistanceToCenter = Float.MAX_VALUE

        for (candidate in candidates) {
            if (!candidate.isVideo || !candidate.isDirectStreamable || candidate.isSealedCapsule) {
                continue
            }
            if (candidate.mediaUrl.isBlank()) continue

            val fraction = computeVisibleFraction(
                itemOffsetPx = candidate.offsetPx,
                itemSizePx = candidate.sizePx,
                viewportStartPx = viewportStartPx,
                viewportEndPx = viewportEndPx,
            )
            if (fraction < threshold) continue

            val itemCenter = candidate.offsetPx + candidate.sizePx / 2f
            val distance = abs(itemCenter - viewportCenter)

            val isBetter = when {
                bestTarget == null -> true
                distance < bestDistanceToCenter - 12f -> true
                abs(distance - bestDistanceToCenter) <= 12f && fraction > bestTarget.visibleFraction -> true
                else -> false
            }

            if (isBetter) {
                bestTarget = ActiveFeedVideoTarget(
                    postId = candidate.postId,
                    slideIndex = candidate.slideIndex,
                    mediaUrl = candidate.mediaUrl,
                    visibleFraction = fraction,
                )
                bestDistanceToCenter = distance
            }
        }

        return bestTarget
    }
}
