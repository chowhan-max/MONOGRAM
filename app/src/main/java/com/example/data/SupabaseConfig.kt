package com.example.data

import com.example.BuildConfig
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object SupabaseConfig {
    private val DASHBOARD_PROJECT_REGEX = Regex(
        pattern = "^https?://(?:www\\.)?supabase\\.com/dashboard/project/([a-z0-9-]+)(?:/.*)?$",
        option = RegexOption.IGNORE_CASE,
    )

    private val rawUrl: String
        get() = BuildConfig.SUPABASE_URL.trim().trim('"', '\'').trim()

    private val rawAnonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim().trim('"', '\'').trim()

    val isConfigured: Boolean
        get() = resolvedOriginUrl != null &&
            !rawUrl.contains("YOUR_PROJECT_REF", ignoreCase = true) &&
            rawAnonKey.length > 20 &&
            !rawAnonKey.contains("YOUR_SUPABASE_ANON_KEY", ignoreCase = true)

    val baseRestUrl: String
        get() = resolvedOriginUrl ?: "https://placeholder.supabase.co/"

    val anonKey: String
        get() = rawAnonKey

    val realtimeWebSocketUrl: String?
        get() {
            if (!isConfigured) return null
            val origin = resolvedOriginUrl ?: return null
            val wsOrigin = origin.replaceFirst(Regex("^https://", RegexOption.IGNORE_CASE), "wss://")
            return "${wsOrigin}realtime/v1/websocket?apikey=${anonKey}&vsn=1.0.0"
        }

    /**
     * Normalizes SUPABASE_URL to its pure HTTPS origin (`https://<ref>.supabase.co/`) so
     * accidentally pasted `/rest/v1` suffixes, trailing paths, quotes, or Supabase dashboard
     * links never produce duplicated `/rest/v1/rest/v1/...` request URLs.
     */
    private val resolvedOriginUrl: String?
        get() {
            val candidate = rawUrl
            if (candidate.isBlank()) return null

            val dashboardMatch = DASHBOARD_PROJECT_REGEX.matchEntire(candidate)
            if (dashboardMatch != null) {
                val ref = dashboardMatch.groupValues[1].lowercase()
                return "https://$ref.supabase.co/"
            }

            val withScheme = when {
                candidate.startsWith("https://", ignoreCase = true) -> candidate
                candidate.startsWith("http://", ignoreCase = true) -> candidate
                else -> "https://$candidate"
            }

            val parsed = withScheme.toHttpUrlOrNull() ?: return null
            if (!parsed.scheme.equals("https", ignoreCase = true)) return null

            val portSuffix = if (parsed.port != 443) ":${parsed.port}" else ""
            return "https://${parsed.host}$portSuffix/"
        }
}
