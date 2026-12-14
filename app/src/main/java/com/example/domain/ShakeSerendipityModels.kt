package com.example.domain

import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Tunable hardware g-force thresholds for Kinetic Shake-to-Shuffle discovery.
 */
enum class ShakeSensitivity(
    val wireValue: String,
    val label: String,
    val triggerGThreshold: Float,
    val requiredPeaks: Int,
) {
    GENTLE(
        wireValue = "gentle",
        label = "Gentle",
        triggerGThreshold = 1.45f,
        requiredPeaks = 2,
    ),
    BALANCED(
        wireValue = "balanced",
        label = "Balanced",
        triggerGThreshold = 1.95f,
        requiredPeaks = 2,
    ),
    VIGOROUS(
        wireValue = "vigorous",
        label = "Vigorous",
        triggerGThreshold = 2.55f,
        requiredPeaks = 2,
    ),
    ;

    companion object {
        fun fromWire(raw: String?): ShakeSensitivity =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: BALANCED
    }
}

/**
 * Vibe filter pills inside the Motion Serendipity sheet.
 */
enum class SerendipityVibeFilter(val label: String) {
    ALL_VIBES("All Vibes"),
    VISUAL_REELS("Reels"),
    PHOTO_GEMS("Photo Gems"),
    FRESH_VOICES("Fresh Voices"),
}

data class ShakeEvent(
    val peakG: Float,
    val timestampMs: Long,
    val isManualTrigger: Boolean = false,
)

data class ShakeSerendipityState(
    val isEnabled: Boolean = true,
    val sensitivity: ShakeSensitivity = ShakeSensitivity.BALANCED,
    val hasAccelerometer: Boolean = false,
    val currentGForce: Float = 0f,
    val chargeProgress: Float = 0f,
    val shakeCount: Int = 0,
    val lastShakeTimestampMs: Long = 0L,
)

/**
 * Pure, deterministic kinetic shake detector.
 *
 * Uses either linear acceleration (gravity already removed) or raw accelerometer
 * with a low-pass gravity estimator, requiring multiple kinetic peaks inside a
 * tight motion window plus a refractory cooldown so normal walking, pocket movement,
 * or scrolling never false-triggers.
 */
class ShakeGestureDetector(
    private val peakWindowMs: Long = 650L,
    private val minInterPeakGapMs: Long = 75L,
    private val cooldownMs: Long = 1_400L,
) {
    private var gravityX = 0f
    private var gravityY = 0f
    private var gravityZ = GRAVITY_EARTH
    private var hasGravitySeed = false

    private var peakCount = 0
    private var firstPeakMs = 0L
    private var lastPeakMs = 0L
    private var lastTriggerMs = -10_000L
    private var peakWindowMaxG = 0f

    var lastLinearG: Float = 0f
        private set
    var chargeProgress: Float = 0f
        private set

    fun reset() {
        peakCount = 0
        firstPeakMs = 0L
        lastPeakMs = 0L
        peakWindowMaxG = 0f
        lastLinearG = 0f
        chargeProgress = 0f
    }

    fun onRawAccelerometer(
        x: Float,
        y: Float,
        z: Float,
        nowMs: Long,
        sensitivity: ShakeSensitivity,
    ): ShakeEvent? {
        if (!hasGravitySeed) {
            gravityX = x
            gravityY = y
            gravityZ = z
            hasGravitySeed = true
            return null
        }
        val alpha = 0.80f
        gravityX = alpha * gravityX + (1f - alpha) * x
        gravityY = alpha * gravityY + (1f - alpha) * y
        gravityZ = alpha * gravityZ + (1f - alpha) * z
        return onLinearAcceleration(
            ax = x - gravityX,
            ay = y - gravityY,
            az = z - gravityZ,
            nowMs = nowMs,
            sensitivity = sensitivity,
        )
    }

    fun onLinearAcceleration(
        ax: Float,
        ay: Float,
        az: Float,
        nowMs: Long,
        sensitivity: ShakeSensitivity,
    ): ShakeEvent? {
        val magMs2 = sqrt(ax * ax + ay * ay + az * az)
        val linearG = (magMs2 / GRAVITY_EARTH).coerceIn(0f, 12f)
        lastLinearG = linearG

        if (peakCount > 0 && nowMs - firstPeakMs > peakWindowMs) {
            peakCount = 0
            peakWindowMaxG = 0f
        }

        if (nowMs - lastTriggerMs < cooldownMs) {
            chargeProgress = 0f
            return null
        }

        val threshold = sensitivity.triggerGThreshold
        if (linearG >= threshold) {
            val isNewPeak = peakCount == 0 || (nowMs - lastPeakMs >= minInterPeakGapMs)
            if (isNewPeak) {
                if (peakCount == 0) {
                    firstPeakMs = nowMs
                    peakWindowMaxG = linearG
                } else {
                    peakWindowMaxG = maxOf(peakWindowMaxG, linearG)
                }
                peakCount++
                lastPeakMs = nowMs
            }

            chargeProgress = (peakCount.toFloat() / sensitivity.requiredPeaks.toFloat()).coerceIn(0f, 1f)

            if (peakCount >= sensitivity.requiredPeaks) {
                val event = ShakeEvent(
                    peakG = peakWindowMaxG,
                    timestampMs = nowMs,
                    isManualTrigger = false,
                )
                lastTriggerMs = nowMs
                peakCount = 0
                peakWindowMaxG = 0f
                chargeProgress = 1f
                return event
            }
        } else {
            val ratio = (linearG / threshold).coerceIn(0f, 0.92f)
            val peakBase = (peakCount.toFloat() / sensitivity.requiredPeaks.toFloat()) * 0.65f
            chargeProgress = maxOf(peakBase, ratio * 0.55f).coerceIn(0f, 0.95f)
        }
        return null
    }

    companion object {
        const val GRAVITY_EARTH = 9.80665f
    }
}

/**
 * Pure serendipity post picker & kinetic feed shuffler.
 */
object SerendipityShuffleEngine {

    fun filterCandidates(
        posts: List<PostItem>,
        vibe: SerendipityVibeFilter,
        nowMs: Long = System.currentTimeMillis(),
    ): List<PostItem> {
        val unsealed = posts.filter { post ->
            post.timeCapsule?.isCurrentlySealed(nowMs) != true
        }
        if (unsealed.isEmpty()) return emptyList()

        val filtered = when (vibe) {
            SerendipityVibeFilter.ALL_VIBES -> unsealed
            SerendipityVibeFilter.VISUAL_REELS -> unsealed.filter { it.hasVideo }
            SerendipityVibeFilter.PHOTO_GEMS -> unsealed.filter { !it.hasVideo }
            SerendipityVibeFilter.FRESH_VOICES -> {
                val sortedByQuiet = unsealed.sortedBy { it.likeCount + it.commentCount }
                sortedByQuiet.take(maxOf(1, (sortedByQuiet.size + 1) / 2))
            }
        }
        return filtered.ifEmpty { unsealed }
    }

    fun pickSpotlightPost(
        posts: List<PostItem>,
        vibe: SerendipityVibeFilter,
        recentlyShownIds: Set<String> = emptySet(),
        nowMs: Long = System.currentTimeMillis(),
        random: Random = Random.Default,
    ): PostItem? {
        val pool = filterCandidates(posts, vibe, nowMs)
        if (pool.isEmpty()) return null
        val freshPool = pool.filterNot { it.id in recentlyShownIds }
        val targetPool = freshPool.ifEmpty { pool }
        return targetPool[random.nextInt(targetPool.size)]
    }

    fun kineticShuffleFeed(
        posts: List<PostItem>,
        spotlightPostId: String? = null,
        random: Random = Random.Default,
    ): List<PostItem> {
        if (posts.size <= 1) return posts
        val mutable = posts.toMutableList()
        val spotlight = spotlightPostId?.let { id ->
            val idx = mutable.indexOfFirst { it.id == id }
            if (idx >= 0) mutable.removeAt(idx) else null
        }
        mutable.shuffle(random)
        // Avoid returning identical order when > 1 items exist and no spotlight pinned
        if (spotlight == null && mutable.map { it.id } == posts.map { it.id }) {
            val first = mutable.removeAt(0)
            mutable.add(first)
        }
        return if (spotlight != null) listOf(spotlight) + mutable else mutable
    }
}
