package com.example.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max

object TimeFormatters {
    private val ISO_PATTERNS = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
    )

    fun formatRelativeTime(isoTimestamp: String?): String {
        if (isoTimestamp.isNullOrBlank()) return "now"
        val epochMillis = parseIsoMillis(isoTimestamp) ?: return ""
        val diffSec = max(0L, (System.currentTimeMillis() - epochMillis) / 1000L)
        return when {
            diffSec < 45L -> "just now"
            diffSec < 3600L -> "${diffSec / 60L}m"
            diffSec < 86_400L -> "${diffSec / 3600L}h"
            diffSec < 604_800L -> "${diffSec / 86_400L}d"
            diffSec < 2_592_000L -> "${diffSec / 604_800L}w"
            else -> {
                val out = SimpleDateFormat("MMM d", Locale.US)
                out.format(Date(epochMillis))
            }
        }
    }

    /**
     * Exact local clock time for 1-on-1 chat message bubbles (e.g. "2:45 PM").
     */
    fun formatClockTime(isoTimestamp: String?): String {
        if (isoTimestamp.isNullOrBlank()) return ""
        val epochMillis = parseIsoMillis(isoTimestamp) ?: return ""
        return SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(epochMillis))
    }

    /**
     * Calendar day key in local timezone for grouping chat history with date dividers.
     */
    fun calendarDayKey(isoTimestamp: String?): String {
        val epochMillis = isoTimestamp?.let { parseIsoMillis(it) } ?: return ""
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(epochMillis))
    }

    /**
     * Human-readable chat history day separator ("Today", "Yesterday", "Mon, May 4", or "May 4, 2025").
     */
    fun formatChatDateHeader(isoTimestamp: String?, nowMillis: Long = System.currentTimeMillis()): String {
        val epochMillis = isoTimestamp?.let { parseIsoMillis(it) } ?: return "Today"
        val msgCal = Calendar.getInstance().apply { timeInMillis = epochMillis }
        val nowCal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val yesterdayCal = Calendar.getInstance().apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }
        return when {
            isSameCalendarDay(msgCal, nowCal) -> "Today"
            isSameCalendarDay(msgCal, yesterdayCal) -> "Yesterday"
            msgCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR) ->
                SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date(epochMillis))
            else ->
                SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(epochMillis))
        }
    }

    /**
     * Elapsed age in hours since an ISO timestamp, clamped to >= 0.0.
     */
    fun hoursSince(isoTimestamp: String?, nowMillis: Long = System.currentTimeMillis()): Double {
        if (isoTimestamp.isNullOrBlank()) return 0.0
        val epochMillis = parseIsoMillis(isoTimestamp) ?: return 24.0
        val diffMs = max(0L, nowMillis - epochMillis)
        return diffMs.toDouble() / 3_600_000.0
    }

    fun formatDuration(durationMs: Long): String {
        val totalSeconds = max(0L, (durationMs + 500L) / 1000L)
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }

    fun parseIsoMillis(raw: String): Long? {
        // Normalize Postgres fractional microseconds (e.g. .123456+00:00 -> .123+00:00) for SimpleDateFormat
        val normalized = raw.replace(Regex("(\\.\\d{3})\\d+"), "$1")
            .replace("+00:00", "Z")
            .replace("+00", "Z")
        for (pattern in ISO_PATTERNS) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = sdf.parse(normalized)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Try next pattern
            }
        }
        return null
    }

    private fun isSameCalendarDay(a: Calendar, b: Calendar): Boolean =
        a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
}
