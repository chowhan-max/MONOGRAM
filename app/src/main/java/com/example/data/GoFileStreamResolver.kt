package com.example.data

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ResolvedMediaStream(
    val directUrl: String,
    val headers: Map<String, String> = emptyMap(),
    val resolutionFailed: Boolean = false,
    val failureHttpCode: Int? = null,
)

/**
 * Transparently resolves GoFile folder links (https://gofile.io/d/<contentId>) AND
 * direct GoFile CDN links (https://store*.gofile.io/download/...) into direct playable
 * media streams with an authenticated guest accountToken Cookie header.
 */
object GoFileStreamResolver {
    private const val TAG = "GoFileStreamResolver"
    private const val DEFAULT_WT = "4fd6sg89d7s6"
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .retryOnConnectionFailure(true)
        .build()

    private val authMutex = Mutex()
    @Volatile
    private var cachedGuestToken: String? = null
    @Volatile
    private var cachedWebsiteToken: String? = null

    private val resolvedCache = ConcurrentHashMap<String, ResolvedMediaStream>()

    fun isGoFilePageUrl(url: String): Boolean {
        return url.contains("gofile.io/d/", ignoreCase = true)
    }

    fun isGoFileHostedUrl(url: String): Boolean {
        return url.contains("gofile.io/", ignoreCase = true)
    }

    fun invalidate(rawUrl: String) {
        resolvedCache.remove(rawUrl)
        cachedGuestToken = null
        cachedWebsiteToken = null
    }

    suspend fun resolveIfNeeded(rawUrl: String, forceRefresh: Boolean = false): ResolvedMediaStream {
        if (!isGoFileHostedUrl(rawUrl)) {
            return ResolvedMediaStream(
                directUrl = rawUrl,
                headers = mapOf(
                    "User-Agent" to USER_AGENT,
                    "Accept" to "*/*",
                ),
            )
        }
        if (forceRefresh) {
            invalidate(rawUrl)
        } else {
            resolvedCache[rawUrl]?.takeIf { !it.resolutionFailed }?.let { return it }
        }

        return withContext(Dispatchers.IO) {
            // Direct storeX.gofile.io/download/... links still require an active accountToken cookie
            if (!isGoFilePageUrl(rawUrl)) {
                return@withContext try {
                    val token = getOrCreateGuestToken()
                    val resolved = ResolvedMediaStream(
                        directUrl = rawUrl,
                        headers = mapOf(
                            "Cookie" to "accountToken=$token",
                            "User-Agent" to USER_AGENT,
                            "Referer" to "https://gofile.io/",
                            "Accept" to "*/*",
                        ),
                    )
                    resolvedCache[rawUrl] = resolved
                    resolved
                } catch (e: Exception) {
                    Log.w(TAG, "Could not fetch GoFile token for direct link: ${e.message}")
                    ResolvedMediaStream(directUrl = rawUrl)
                }
            }

            val contentId = extractContentId(rawUrl)
                ?: return@withContext ResolvedMediaStream(directUrl = rawUrl, resolutionFailed = true)

            try {
                val token = getOrCreateGuestToken()
                val wt = getOrFetchWebsiteToken()
                var lastHttpCode: Int? = null
                var directLink = fetchDirectLink(contentId, token, wt) { lastHttpCode = it }
                if (directLink.isNullOrBlank()) {
                    cachedGuestToken = null
                    cachedWebsiteToken = null
                    val freshToken = getOrCreateGuestToken()
                    val freshWt = getOrFetchWebsiteToken()
                    directLink = fetchDirectLink(contentId, freshToken, freshWt) { lastHttpCode = it }
                }

                if (!directLink.isNullOrBlank()) {
                    val activeToken = cachedGuestToken ?: token
                    val resolved = ResolvedMediaStream(
                        directUrl = directLink,
                        headers = mapOf(
                            "Cookie" to "accountToken=$activeToken",
                            "User-Agent" to USER_AGENT,
                            "Referer" to "https://gofile.io/",
                            "Accept" to "*/*",
                        ),
                    )
                    resolvedCache[rawUrl] = resolved
                    resolved
                } else {
                    ResolvedMediaStream(
                        directUrl = rawUrl,
                        resolutionFailed = true,
                        failureHttpCode = lastHttpCode,
                    )
                }
            } catch (e: Exception) {
                Log.w(TAG, "Could not resolve GoFile stream for $contentId: ${e.message}")
                ResolvedMediaStream(directUrl = rawUrl, resolutionFailed = true)
            }
        }
    }

    private fun extractContentId(url: String): String? {
        val after = url.substringAfter("/d/", missingDelimiterValue = "")
            .substringBefore("?")
            .substringBefore("#")
            .trim('/')
        return after.takeIf { it.matches(Regex("^[A-Za-z0-9_-]{4,32}$")) }
    }

    private suspend fun getOrCreateGuestToken(): String = authMutex.withLock {
        cachedGuestToken?.let { return it }
        val req = Request.Builder()
            .url("https://api.gofile.io/accounts")
            .header("User-Agent", USER_AGENT)
            .post(ByteArray(0).toRequestBody(null))
            .build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("GoFile guest account HTTP ${res.code}")
            val json = JSONObject(res.body?.string().orEmpty())
            val token = json.optJSONObject("data")?.optString("token")?.trim().orEmpty()
            if (token.isBlank()) throw IllegalStateException("GoFile guest token missing")
            cachedGuestToken = token
            token
        }
    }

    private suspend fun getOrFetchWebsiteToken(): String = authMutex.withLock {
        cachedWebsiteToken?.let { return it }
        val candidateUrls = listOf(
            "https://gofile.io/dist/js/config.js",
            "https://gofile.io/dist/js/global.js",
        )
        var fetched: String? = null
        for (url in candidateUrls) {
            fetched = runCatching {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", USER_AGENT)
                    .get()
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@runCatching null
                    val body = res.body?.string().orEmpty()
                    val match = Regex("""wt["']?\s*[:=]\s*["']([A-Za-z0-9]{6,32})["']""").find(body)
                    match?.groupValues?.getOrNull(1)
                }
            }.getOrNull()
            if (!fetched.isNullOrBlank()) break
        }
        val wt = fetched?.takeIf { it.isNotBlank() } ?: DEFAULT_WT
        cachedWebsiteToken = wt
        wt
    }

    private fun fetchDirectLink(
        contentId: String,
        token: String,
        wt: String,
        onHttpStatus: (Int) -> Unit,
    ): String? {
        val req = Request.Builder()
            .url("https://api.gofile.io/contents/$contentId?wt=$wt")
            .header("Authorization", "Bearer $token")
            .header("X-Website-Token", wt)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()

        client.newCall(req).execute().use { res ->
            onHttpStatus(res.code)
            if (!res.isSuccessful) return null
            val json = JSONObject(res.body?.string().orEmpty())
            val status = json.optString("status")
            if (!status.equals("ok", ignoreCase = true)) {
                if (status.contains("notFound", ignoreCase = true)) {
                    onHttpStatus(404)
                }
                return null
            }
            val data = json.optJSONObject("data") ?: return null
            return extractBestLinkFromNode(data)
        }
    }

    private fun extractBestLinkFromNode(node: JSONObject): String? {
        val selfLink = node.optString("link").trim().ifBlank { node.optString("directLink").trim() }
        if (selfLink.startsWith("https://")) return selfLink

        var fallbackLink: String? = null
        val childrenObj = node.optJSONObject("children")
        if (childrenObj != null) {
            val keys = childrenObj.keys()
            while (keys.hasNext()) {
                val child = childrenObj.optJSONObject(keys.next()) ?: continue
                val link = child.optString("link").trim().ifBlank { child.optString("directLink").trim() }
                if (link.startsWith("https://")) {
                    val mime = child.optString("mimetype").lowercase()
                    if (mime.startsWith("video/")) return link
                    if (fallbackLink == null) fallbackLink = link
                } else if (child.optString("type").equals("folder", ignoreCase = true)) {
                    val nested = extractBestLinkFromNode(child)
                    if (!nested.isNullOrBlank()) return nested
                }
            }
        }
        if (fallbackLink != null) return fallbackLink

        val childrenArr = node.optJSONArray("children")
        if (childrenArr != null) {
            for (i in 0 until childrenArr.length()) {
                val child = childrenArr.optJSONObject(i) ?: continue
                val link = child.optString("link").trim().ifBlank { child.optString("directLink").trim() }
                if (link.startsWith("https://")) {
                    val mime = child.optString("mimetype").lowercase()
                    if (mime.startsWith("video/")) return link
                    if (fallbackLink == null) fallbackLink = link
                } else if (child.optString("type").equals("folder", ignoreCase = true)) {
                    val nested = extractBestLinkFromNode(child)
                    if (!nested.isNullOrBlank()) return nested
                }
            }
        }
        return fallbackLink
    }
}
