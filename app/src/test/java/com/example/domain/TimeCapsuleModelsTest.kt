package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeCapsuleModelsTest {

    @Test
    fun `computeUnlockTimestampMs matches preset hours and custom bounds`() {
        val base = 1_700_000_000_000L
        assertEquals(base + 3_600_000L, TimeCapsuleClock.computeUnlockTimestampMs(base, TimeCapsulePreset.HOURS_1))
        assertEquals(base + 24L * 3_600_000L, TimeCapsuleClock.computeUnlockTimestampMs(base, TimeCapsulePreset.HOURS_24))
        assertEquals(base + 72L * 3_600_000L, TimeCapsuleClock.computeUnlockTimestampMs(base, TimeCapsulePreset.DAYS_3))
        assertEquals(base + 168L * 3_600_000L, TimeCapsuleClock.computeUnlockTimestampMs(base, TimeCapsulePreset.DAYS_7))
        assertEquals(base + 12L * 3_600_000L, TimeCapsuleClock.computeUnlockTimestampMs(base, TimeCapsulePreset.CUSTOM, 12))
        assertEquals(base + 1L * 3_600_000L, TimeCapsuleClock.computeUnlockTimestampMs(base, TimeCapsulePreset.CUSTOM, -5))
        assertEquals(base + 168L * 3_600_000L, TimeCapsuleClock.computeUnlockTimestampMs(base, TimeCapsulePreset.CUSTOM, 999))
    }

    @Test
    fun `formatCountdown formats sub-day and multi-day spans accurately`() {
        assertEquals("UNLOCKED", TimeCapsuleClock.formatCountdown(0L))
        assertEquals("UNLOCKED", TimeCapsuleClock.formatCountdown(-1_000L))
        assertEquals("00:00:01", TimeCapsuleClock.formatCountdown(500L))
        assertEquals("01:00:00", TimeCapsuleClock.formatCountdown(3_600_000L))
        assertEquals("2d 03:04:05", TimeCapsuleClock.formatCountdown(((2L * 86_400L) + (3L * 3_600L) + (4L * 60L) + 5L) * 1_000L))
    }

    @Test
    fun `isCurrentlySealed and unlockedEarly control seal lifecycle and progress`() {
        val sealedAt = 1_700_000_000_000L
        val unlockAt = sealedAt + 10L * 3_600_000L
        val capsule = TimeCapsuleConfig(
            postId = "post-1",
            enabled = true,
            preset = TimeCapsulePreset.CUSTOM,
            customHours = 10,
            sealedAtMs = sealedAt,
            unlockAtMs = unlockAt,
            unlockedEarly = false,
        )

        val halfway = sealedAt + 5L * 3_600_000L
        assertTrue(capsule.isCurrentlySealed(halfway))
        assertEquals(5L * 3_600_000L, capsule.remainingMs(halfway))
        assertEquals(0.5f, capsule.progressFraction(halfway), 0.01f)

        assertFalse(capsule.isCurrentlySealed(unlockAt))
        assertEquals(0L, capsule.remainingMs(unlockAt))
        assertEquals(1f, capsule.progressFraction(unlockAt), 0.001f)

        val unlocked = capsule.copy(unlockedEarly = true)
        assertFalse(unlocked.isCurrentlySealed(halfway))
        assertEquals(0L, unlocked.remainingMs(halfway))
        assertEquals(1f, unlocked.progressFraction(halfway), 0.001f)
    }
}
