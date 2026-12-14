package com.example.domain

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class TimeCapsulePreset(
    val wireValue: String,
    val label: String,
    val hours: Int,
) {
    HOURS_1("1h", "1h", 1),
    HOURS_6("6h", "6h", 6),
    HOURS_24("24h", "24h", 24),
    DAYS_3("3d", "3d", 72),
    DAYS_7("7d", "7d", 168),
    CUSTOM("custom", "Custom", 12),
    ;

    companion object {
        fun fromWire(raw: String?): TimeCapsulePreset =
            entries.firstOrNull { it.wireValue.equals(raw, ignoreCase = true) } ?: HOURS_24
    }
}

data class TimeCapsuleConfig(
    val postId: String = "",
    val enabled: Boolean = false,
    val preset: TimeCapsulePreset = TimeCapsulePreset.HOURS_24,
    val customHours: Int = 12,
    val teaserNote: String = "",
    val sealedAtMs: Long = 0L,
    val unlockAtMs: Long = 0L,
    val unlockedEarly: Boolean = false,
    val updatedAtMs: Long = 0L,
) {
    val durationHours: Int
        get() = if (preset == TimeCapsulePreset.CUSTOM) {
            customHours.coerceIn(1, 168)
        } else {
            preset.hours
        }

    val durationMs: Long
        get() = durationHours.toLong() * 3_600_000L

    fun isCurrentlySealed(nowMs: Long = System.currentTimeMillis()): Boolean =
        enabled && !unlockedEarly && unlockAtMs > nowMs

    fun remainingMs(nowMs: Long = System.currentTimeMillis()): Long =
        if (!isCurrentlySealed(nowMs)) 0L else (unlockAtMs - nowMs).coerceAtLeast(0L)

    fun progressFraction(nowMs: Long = System.currentTimeMillis()): Float {
        if (!enabled) return 0f
        if (unlockedEarly || nowMs >= unlockAtMs) return 1f
        val span = (unlockAtMs - sealedAtMs).coerceAtLeast(1L)
        return ((nowMs - sealedAtMs).toFloat() / span.toFloat()).coerceIn(0.03f, 0.99f)
    }
}

object TimeCapsuleClock {
    const val MIN_CUSTOM_HOURS = 1
    const val MAX_CUSTOM_HOURS = 168

    fun computeUnlockTimestampMs(
        sealedAtMs: Long,
        preset: TimeCapsulePreset,
        customHours: Int = 12,
    ): Long {
        val hours = if (preset == TimeCapsulePreset.CUSTOM) {
            customHours.coerceIn(MIN_CUSTOM_HOURS, MAX_CUSTOM_HOURS)
        } else {
            preset.hours
        }
        return sealedAtMs + hours.toLong() * 3_600_000L
    }

    fun formatCountdown(remainingMs: Long): String {
        if (remainingMs <= 0L) return "UNLOCKED"
        val totalSec = ((remainingMs + 999L) / 1000L).coerceAtLeast(1L)
        val days = totalSec / 86_400L
        val hours = (totalSec % 86_400L) / 3_600L
        val minutes = (totalSec % 3_600L) / 60L
        val seconds = totalSec % 60L
        return if (days > 0L) {
            "${days}d %02d:%02d:%02d".format(Locale.US, hours, minutes, seconds)
        } else {
            "%02d:%02d:%02d".format(Locale.US, hours, minutes, seconds)
        }
    }

    fun formatUnlockSummary(unlockAtMs: Long): String {
        if (unlockAtMs <= 0L) return ""
        val formatter = SimpleDateFormat("MMM d, h:mm a", Locale.US)
        return formatter.format(Date(unlockAtMs))
    }
}
