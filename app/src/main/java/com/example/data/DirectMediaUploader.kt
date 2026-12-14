package com.example.data

import android.util.Log
import com.example.domain.StorageProfile
import com.example.domain.UploadProvider
import com.example.domain.UploadResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Smart zero-bucket + managed storage pool media uploader:
 * - 24h Stories: Tries Litterbox 24h auto-expiring direct CDN first (0 MB permanent storage).
 * - Photos / Avatars / Thumbnails: Tries Freeimage.host direct CDN first (0 MB Supabase storage).
 * - Videos & Pool Failover: Iterates developer-configured `storage_profiles` from Supabase
 *   (Cloudinary unsigned presets, additional Supabase Storage projects, Catbox userhashes, etc.).
 *   If any profile hits quota/storage-full, automatically flags it full and rolls over to the next
 *   profile or provider with zero setup required from end users.
 * - Unlimited keyless direct-stream fallbacks: Catbox -> qu.ax -> Primary Supabase Storage -> GoFile.
 */
class DirectMediaUploader {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    suspend fun uploadMedia(
        file: File,
        mimeType: String,
        storageProfiles: List<StorageProfile> = emptyList(),
        isTemporaryStory: Boolean = false,
        preserveLosslessBytes: Boolean = false,
        onProviderSwitch: (UploadProvider) -> Unit = {},
        onProgress: (Int) -> Unit = {},
        onProfileQuotaReached: suspend (profileId: String, reason: String) -> Unit = { _, _ -> },
    ): UploadResult = withContext(Dispatchers.IO) {
        require(file.exists() && file.length() > 0L) { "Media file is empty or missing." }

        val fileSize = file.length()
        val isImage = mimeType.startsWith("image/", ignoreCase = true)
        val errors = mutableListOf<String>()

        // 0. 24-Hour Stories -> Litterbox 24h auto-expiring direct CDN (0 MB permanent storage used)
        if (isTemporaryStory) {
            try {
                onProviderSwitch(UploadProvider.LITTERBOX)
                onProgress(0)
                val directUrl = uploadToLitterbox24h(file, mimeType, onProgress)
                return@withContext UploadResult(
                    url = directUrl,
                    provider = UploadProvider.LITTERBOX,
                    uploadedBytes = fileSize,
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Litterbox 24h attempt failed (${t.message}); continuing to standard hosts")
                errors.add("Litterbox: ${t.message}")
            }
        }

        // 1. Photos / Avatars / Thumbnails -> Freeimage.host unlimited direct CDN first (0 MB Supabase Storage)
        // Skip Freeimage when preserving exact lossless PNG pixel LSBs for steganographic layers.
        if (isImage && !preserveLosslessBytes) {
            try {
                onProviderSwitch(UploadProvider.FREEIMAGE)
                onProgress(0)
                val directUrl = uploadToFreeImage(file, mimeType, onProgress)
                return@withContext UploadResult(
                    url = directUrl,
                    provider = UploadProvider.FREEIMAGE,
                    uploadedBytes = fileSize,
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Freeimage CDN attempt failed (${t.message}); trying managed pool")
                errors.add("Freeimage: ${t.message}")
            }
        }

        // 2. Managed Central Storage Pool (Developer-configured profiles; auto-rotates when full)
        for (profile in storageProfiles) {
            val rawProv = profile.provider.lowercase()
            if (preserveLosslessBytes && (rawProv == "freeimage" || rawProv == "cloudinary")) {
                continue
            }
            val providerEnum = mapProvider(profile.provider)
            try {
                onProviderSwitch(providerEnum)
                onProgress(0)
                val directUrl = uploadViaStorageProfile(profile, file, mimeType, onProgress)
                return@withContext UploadResult(
                    url = directUrl,
                    provider = providerEnum,
                    storageProfileId = profile.id,
                    uploadedBytes = fileSize,
                )
            } catch (q: QuotaExceededException) {
                Log.w(TAG, "Storage profile '${profile.label}' hit quota (${q.message}); marking full and switching")
                errors.add("${profile.label}: quota reached")
                runCatching { onProfileQuotaReached(profile.id, q.message ?: "Quota reached") }
            } catch (t: Throwable) {
                Log.w(TAG, "Storage profile '${profile.label}' failed (${t.message}); trying next profile")
                errors.add("${profile.label}: ${t.message}")
            }
        }

        // 3. Keyless Unlimited Direct-Stream Host: Catbox (direct .mp4 / .jpg)
        try {
            onProviderSwitch(UploadProvider.CATBOX)
            onProgress(0)
            val directUrl = uploadToCatbox(file, mimeType, userHash = null, onProgress = onProgress)
            return@withContext UploadResult(
                url = directUrl,
                provider = UploadProvider.CATBOX,
                uploadedBytes = fileSize,
            )
        } catch (t: Throwable) {
            Log.w(TAG, "Catbox attempt failed (${t.message}); trying qu.ax")
            errors.add("Catbox: ${t.message}")
        }

        // 4. Keyless Unlimited Direct-Stream Host: qu.ax (direct .mp4 / .jpg)
        try {
            onProviderSwitch(UploadProvider.QUAX)
            onProgress(0)
            val directUrl = uploadToQuAx(file, mimeType, onProgress)
            return@withContext UploadResult(
                url = directUrl,
                provider = UploadProvider.QUAX,
                uploadedBytes = fileSize,
            )
        } catch (t: Throwable) {
            Log.w(TAG, "qu.ax attempt failed (${t.message}); trying Supabase Storage backup")
            errors.add("qu.ax: ${t.message}")
        }

        // 5. Primary Supabase Storage public 'media' bucket (used only as backup so 1 GB free cap is preserved)
        if (SupabaseConfig.isConfigured) {
            try {
                onProviderSwitch(UploadProvider.SUPABASE)
                onProgress(0)
                val directUrl = uploadToSupabaseStorage(
                    baseOrigin = SupabaseConfig.baseRestUrl,
                    bucket = "media",
                    publicKey = SupabaseConfig.anonKey,
                    file = file,
                    mimeType = mimeType,
                    onProgress = onProgress,
                )
                return@withContext UploadResult(
                    url = directUrl,
                    provider = UploadProvider.SUPABASE,
                    uploadedBytes = fileSize,
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Primary Supabase Storage backup failed (${t.message}); trying GoFile")
                errors.add("Supabase: ${t.message}")
            }
        }

        // 6. Final safety fallback: GoFile
        try {
            onProviderSwitch(UploadProvider.GOFILE)
            onProgress(0)
            val goFileUrl = uploadToGoFile(file, mimeType, onProgress)
            return@withContext UploadResult(
                url = goFileUrl,
                provider = UploadProvider.GOFILE,
                uploadedBytes = fileSize,
            )
        } catch (t: Throwable) {
            Log.e(TAG, "All media upload tiers failed: ${errors.joinToString("; ")}", t)
            throw IOException("Upload failed. Check your connection and try again.", t)
        }
    }

    /**
     * Reclaims space in the primary Supabase Storage bucket when a post or story is deleted.
     */
    suspend fun deleteFromSupabaseStorageIfOwned(mediaUrl: String?) = withContext(Dispatchers.IO) {
        if (mediaUrl.isNullOrBlank() || !SupabaseConfig.isConfigured) return@withContext
        val publicPrefix = "${SupabaseConfig.baseRestUrl}storage/v1/object/public/media/"
        if (!mediaUrl.startsWith(publicPrefix, ignoreCase = true)) return@withContext

        val objectPath = mediaUrl.substring(publicPrefix.length).substringBefore("?").trimStart('/')
        if (objectPath.isBlank()) return@withContext

        val deleteUrl = "${SupabaseConfig.baseRestUrl}storage/v1/object/media/$objectPath"
        val reqBuilder = Request.Builder()
            .url(deleteUrl)
            .delete()
        if (SupabaseConfig.anonKey.isNotBlank()) {
            reqBuilder.header("apikey", SupabaseConfig.anonKey)
            reqBuilder.header("Authorization", "Bearer ${SupabaseConfig.anonKey}")
        }
        runCatching {
            httpClient.newCall(reqBuilder.build()).execute().use { res ->
                if (!res.isSuccessful) {
                    Log.w(TAG, "Storage cleanup HTTP ${res.code} for $objectPath")
                }
            }
        }
    }

    private fun uploadViaStorageProfile(
        profile: StorageProfile,
        file: File,
        mimeType: String,
        onProgress: (Int) -> Unit,
    ): String = when (profile.provider.lowercase()) {
        "cloudinary" -> uploadToCloudinary(
            cloudName = profile.endpointUrl.trim(),
            uploadPreset = profile.uploadPreset.trim(),
            file = file,
            mimeType = mimeType,
            onProgress = onProgress,
        )
        "supabase_storage" -> uploadToSupabaseStorage(
            baseOrigin = normalizeOrigin(profile.endpointUrl),
            bucket = profile.uploadPreset.trim().ifBlank { "media" },
            publicKey = profile.publicKey.trim(),
            file = file,
            mimeType = mimeType,
            onProgress = onProgress,
        )
        "catbox" -> uploadToCatbox(
            file = file,
            mimeType = mimeType,
            userHash = profile.uploadPreset.trim().takeIf { it.isNotBlank() },
            onProgress = onProgress,
        )
        "freeimage" -> uploadToFreeImage(file, mimeType, onProgress)
        "quax" -> uploadToQuAx(file, mimeType, onProgress)
        else -> throw IOException("Unsupported storage profile provider: ${profile.provider}")
    }

    private fun uploadToCloudinary(
        cloudName: String,
        uploadPreset: String,
        file: File,
        mimeType: String,
        onProgress: (Int) -> Unit,
    ): String {
        if (cloudName.isBlank() || uploadPreset.isBlank()) {
            throw IOException("Cloudinary profile missing cloud_name or upload_preset")
        }
        val resourceType = if (
            mimeType.startsWith("video/", ignoreCase = true) ||
            mimeType.startsWith("audio/", ignoreCase = true)
        ) "video" else "auto"
        val endpoint = "https://api.cloudinary.com/v1_1/$cloudName/$resourceType/upload"

        val progressBody = ProgressFileRequestBody(
            file = file,
            contentType = mimeType.toMediaTypeOrNull(),
            onProgress = onProgress,
        )
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("upload_preset", uploadPreset)
            .addFormDataPart("file", file.name, progressBody)
            .build()

        val request = Request.Builder()
            .url(endpoint)
            .header("User-Agent", USER_AGENT)
            .post(multipart)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                if (isQuotaError(response.code, raw)) {
                    throw QuotaExceededException("Cloudinary HTTP ${response.code}: ${raw.take(140)}")
                }
                throw IOException("Cloudinary HTTP ${response.code}: ${raw.take(140)}")
            }
            val json = JSONObject(raw)
            val secureUrl = json.optString("secure_url").trim()
            if (!isSafeHttpsUrl(secureUrl)) {
                throw IOException("Cloudinary did not return a valid secure_url")
            }
            onProgress(100)
            return secureUrl
        }
    }

    private fun uploadToSupabaseStorage(
        baseOrigin: String,
        bucket: String,
        publicKey: String,
        file: File,
        mimeType: String,
        onProgress: (Int) -> Unit,
    ): String {
        if (baseOrigin.isBlank() || publicKey.isBlank()) {
            throw IOException("Supabase Storage profile missing URL or key")
        }
        val ext = when {
            mimeType.contains("octet-stream", ignoreCase = true) || file.name.endsWith(".mgenc", ignoreCase = true) -> "bin"
            mimeType.contains("audio", ignoreCase = true) || file.name.endsWith(".m4a", ignoreCase = true) -> "m4a"
            mimeType.contains("video", ignoreCase = true) || file.name.endsWith(".mp4", ignoreCase = true) -> "mp4"
            mimeType.contains("png", ignoreCase = true) || file.name.endsWith(".png", ignoreCase = true) -> "png"
            mimeType.contains("webp", ignoreCase = true) -> "webp"
            else -> "jpg"
        }
        val folder = when (ext) {
            "bin" -> "e2ee"
            "m4a" -> "voice"
            else -> "posts"
        }
        val objectName = "$folder/${UUID.randomUUID()}.$ext"
        val uploadUrl = "${baseOrigin}storage/v1/object/$bucket/$objectName"

        val progressBody = ProgressFileRequestBody(
            file = file,
            contentType = mimeType.toMediaTypeOrNull(),
            onProgress = onProgress,
        )

        val reqBuilder = Request.Builder()
            .url(uploadUrl)
            .header("Content-Type", mimeType)
            .header("x-upsert", "true")
            .header("apikey", publicKey)
            .header("Authorization", "Bearer $publicKey")
            .post(progressBody)

        httpClient.newCall(reqBuilder.build()).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                if (isQuotaError(response.code, body)) {
                    throw QuotaExceededException("Supabase Storage full HTTP ${response.code}: ${body.take(140)}")
                }
                throw IOException("HTTP ${response.code}: ${body.take(140)}")
            }
            onProgress(100)
            return "${baseOrigin}storage/v1/object/public/$bucket/$objectName"
        }
    }

    private fun uploadToLitterbox24h(
        file: File,
        mimeType: String,
        onProgress: (Int) -> Unit,
    ): String {
        val progressBody = ProgressFileRequestBody(
            file = file,
            contentType = mimeType.toMediaTypeOrNull(),
            onProgress = onProgress,
        )
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("reqtype", "fileupload")
            .addFormDataPart("time", "24h")
            .addFormDataPart("fileToUpload", file.name, progressBody)
            .build()

        val request = Request.Builder()
            .url(LITTERBOX_UPLOAD_URL)
            .header("User-Agent", USER_AGENT)
            .post(multipart)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string()?.trim().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Litterbox HTTP ${response.code}: ${rawBody.take(120)}")
            }
            if (!isSafeHttpsUrl(rawBody)) {
                throw IOException("Litterbox returned unexpected payload: ${rawBody.take(120)}")
            }
            onProgress(100)
            return rawBody
        }
    }

    private fun uploadToFreeImage(
        file: File,
        mimeType: String,
        onProgress: (Int) -> Unit,
    ): String {
        val progressBody = ProgressFileRequestBody(
            file = file,
            contentType = mimeType.toMediaTypeOrNull(),
            onProgress = onProgress,
        )
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("action", "upload")
            .addFormDataPart("source", file.name, progressBody)
            .build()

        val request = Request.Builder()
            .url(FREEIMAGE_UPLOAD_URL)
            .header("User-Agent", USER_AGENT)
            .post(multipart)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Freeimage HTTP ${response.code}")
            }
            val json = JSONObject(raw)
            val statusCode = json.optInt("status_code", 0)
            if (statusCode != 200) {
                throw IOException("Freeimage status $statusCode")
            }
            val directUrl = json.optJSONObject("image")?.optString("url")?.trim().orEmpty()
            if (!isSafeHttpsUrl(directUrl)) {
                throw IOException("Freeimage returned invalid image URL")
            }
            onProgress(100)
            return directUrl
        }
    }

    private fun uploadToCatbox(
        file: File,
        mimeType: String,
        userHash: String?,
        onProgress: (Int) -> Unit,
    ): String {
        val progressBody = ProgressFileRequestBody(
            file = file,
            contentType = mimeType.toMediaTypeOrNull(),
            onProgress = onProgress,
        )
        val multipartBuilder = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("reqtype", "fileupload")
        if (!userHash.isNullOrBlank()) {
            multipartBuilder.addFormDataPart("userhash", userHash)
        }
        multipartBuilder.addFormDataPart("fileToUpload", file.name, progressBody)

        val request = Request.Builder()
            .url(CATBOX_UPLOAD_URL)
            .header("User-Agent", USER_AGENT)
            .post(multipartBuilder.build())
            .build()

        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string()?.trim().orEmpty()
            if (!response.isSuccessful) {
                if (isQuotaError(response.code, rawBody)) {
                    throw QuotaExceededException("Catbox HTTP ${response.code}: ${rawBody.take(120)}")
                }
                throw IOException("Catbox HTTP ${response.code}: ${rawBody.take(120)}")
            }
            if (!isSafeHttpsUrl(rawBody)) {
                throw IOException("Catbox returned unexpected payload: ${rawBody.take(120)}")
            }
            onProgress(100)
            return rawBody
        }
    }

    private fun uploadToQuAx(
        file: File,
        mimeType: String,
        onProgress: (Int) -> Unit,
    ): String {
        val progressBody = ProgressFileRequestBody(
            file = file,
            contentType = mimeType.toMediaTypeOrNull(),
            onProgress = onProgress,
        )
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("files[]", file.name, progressBody)
            .build()

        val request = Request.Builder()
            .url(QUAX_UPLOAD_URL)
            .header("User-Agent", USER_AGENT)
            .post(multipart)
            .build()

        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string()?.trim().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("qu.ax HTTP ${response.code}: ${rawBody.take(120)}")
            }
            val json = JSONObject(rawBody)
            if (!json.optBoolean("success", false)) {
                throw IOException("qu.ax error: ${json.optString("description", "upload failed")}")
            }
            val files = json.optJSONArray("files")
            val directUrl = if (files != null && files.length() > 0) {
                files.optJSONObject(0)?.optString("url")?.trim().orEmpty()
            } else {
                ""
            }
            if (!isSafeHttpsUrl(directUrl)) {
                throw IOException("qu.ax did not return a valid direct URL")
            }
            onProgress(100)
            return directUrl
        }
    }

    private fun uploadToGoFile(
        file: File,
        mimeType: String,
        onProgress: (Int) -> Unit,
    ): String {
        val endpoints = buildList {
            add(GOFILE_GLOBAL_UPLOAD_URL)
            discoverGoFileServer()?.let { server ->
                add("https://$server.gofile.io/uploadfile")
            }
        }

        var lastException: Exception? = null
        for (endpoint in endpoints) {
            try {
                val progressBody = ProgressFileRequestBody(
                    file = file,
                    contentType = mimeType.toMediaTypeOrNull(),
                    onProgress = onProgress,
                )
                val multipart = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("file", file.name, progressBody)
                    .build()

                val request = Request.Builder()
                    .url(endpoint)
                    .header("User-Agent", USER_AGENT)
                    .post(multipart)
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string()?.trim().orEmpty()
                    if (!response.isSuccessful) {
                        throw IOException("GoFile HTTP ${response.code}")
                    }
                    val json = JSONObject(rawBody)
                    if (!json.optString("status").equals("ok", ignoreCase = true)) {
                        throw IOException("GoFile status=${json.optString("status")}")
                    }
                    val data = json.optJSONObject("data")
                        ?: throw IOException("GoFile response missing data object")

                    val directLink = data.optString("directLink").trim()
                    val downloadPage = data.optString("downloadPage").trim()
                    val resolvedUrl = when {
                        isSafeHttpsUrl(directLink) -> directLink
                        isSafeHttpsUrl(downloadPage) -> downloadPage
                        else -> throw IOException("GoFile did not return a valid HTTPS URL")
                    }
                    onProgress(100)
                    return resolvedUrl
                }
            } catch (e: Exception) {
                lastException = e
                Log.w(TAG, "GoFile attempt to $endpoint failed: ${e.message}")
            }
        }
        throw lastException ?: IOException("GoFile upload failed.")
    }

    private fun discoverGoFileServer(): String? {
        return try {
            val req = Request.Builder()
                .url(GOFILE_SERVERS_URL)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            httpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return null
                val json = JSONObject(res.body?.string().orEmpty())
                val servers = json.optJSONObject("data")?.optJSONArray("servers") ?: return null
                if (servers.length() == 0) return null
                val name = servers.optJSONObject(0)?.optString("name")?.trim().orEmpty()
                if (name.matches(Regex("^[a-z0-9-]+$"))) name else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun mapProvider(raw: String): UploadProvider = when (raw.lowercase()) {
        "cloudinary" -> UploadProvider.CLOUDINARY
        "supabase_storage" -> UploadProvider.SUPABASE
        "catbox" -> UploadProvider.CATBOX
        "freeimage" -> UploadProvider.FREEIMAGE
        "quax" -> UploadProvider.QUAX
        else -> UploadProvider.SUPABASE
    }

    private fun normalizeOrigin(raw: String): String {
        val clean = raw.trim().trimEnd('/')
        if (clean.isBlank()) return ""
        val withScheme = if (clean.startsWith("https://", ignoreCase = true)) clean else "https://$clean"
        return "$withScheme/"
    }

    private fun isQuotaError(httpCode: Int, body: String): Boolean {
        if (httpCode in setOf(402, 413, 420, 429, 507)) return true
        val lower = body.lowercase()
        return lower.contains("quota") ||
            lower.contains("storage limit") ||
            lower.contains("exceeded") ||
            lower.contains("insufficient storage") ||
            lower.contains("bandwidth") ||
            lower.contains("plan limit") ||
            lower.contains("credit")
    }

    private fun isSafeHttpsUrl(candidate: String): Boolean {
        return candidate.startsWith("https://") &&
            candidate.length <= 2048 &&
            !candidate.any { it.isWhitespace() }
    }

    private class QuotaExceededException(message: String) : IOException(message)

    private class ProgressFileRequestBody(
        private val file: File,
        private val contentType: MediaType?,
        private val onProgress: (Int) -> Unit,
    ) : RequestBody() {
        override fun contentType(): MediaType? = contentType
        override fun contentLength(): Long = file.length()

        override fun writeTo(sink: BufferedSink) {
            val totalBytes = contentLength().coerceAtLeast(1L)
            var uploadedBytes = 0L
            var lastReportedPercent = -1

            file.source().use { source ->
                val buffer = okio.Buffer()
                var bytesRead: Long
                while (source.read(buffer, CHUNK_SIZE).also { bytesRead = it } != -1L) {
                    sink.write(buffer, bytesRead)
                    uploadedBytes += bytesRead
                    val percent = ((uploadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 99)
                    if (percent != lastReportedPercent) {
                        lastReportedPercent = percent
                        onProgress(percent)
                    }
                }
            }
        }

        private companion object {
            const val CHUNK_SIZE = 8192L
        }
    }

    private companion object {
        const val TAG = "DirectMediaUploader"
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
        const val FREEIMAGE_UPLOAD_URL = "https://freeimage.host/api/1/upload?key=6d207e02198a847aa98d0a2a901485a5"
        const val LITTERBOX_UPLOAD_URL = "https://litterbox.catbox.moe/resources/internals/api.php"
        const val CATBOX_UPLOAD_URL = "https://catbox.moe/user/api.php"
        const val QUAX_UPLOAD_URL = "https://qu.ax/upload.php"
        const val GOFILE_GLOBAL_UPLOAD_URL = "https://upload.gofile.io/uploadfile"
        const val GOFILE_SERVERS_URL = "https://api.gofile.io/servers"
    }
}
