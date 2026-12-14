package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.LruCache
import com.example.domain.StegoCryptoEngine
import com.example.domain.StegoDecodeResult
import com.example.domain.StegoLayerInput
import com.example.domain.StegoLayerType
import com.example.domain.StegoPixelCodec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

data class StegoExtractedEnvelope(
    val imageUrl: String,
    val width: Int,
    val height: Int,
    val encryptedEnvelope: ByteArray?,
) {
    val hasHiddenLayer: Boolean
        get() = encryptedEnvelope != null

    val payloadBytes: Int
        get() = encryptedEnvelope?.size ?: 0
}

/**
 * Android hardware/bitmap manager for Feature 12:
 * - Prepares private photos (`480px` JPEG compression) and secret AAC voice notes to fit
 *   invisibly inside lossless PNG pixel LSBs.
 * - Embeds AES-256-GCM encrypted stego payloads into cover bitmaps without visual artifacts.
 * - Fetches raw lossless pixels from post URLs and executes X-ray LSB extraction + decryption.
 * - Persists a lightweight keyring of recently used decryption keys so creators and close friends
 *   can unlock hidden layers effortlessly during two-finger X-ray scans.
 */
class SteganographyManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    // In-memory LRU cache of scanned envelopes so passphrase retries are instantaneous
    private val envelopeCache = LruCache<String, StegoExtractedEnvelope>(12)

    fun rememberKey(postId: String?, passphrase: String) {
        val clean = passphrase.trim()
        if (clean.isEmpty()) return
        if (!postId.isNullOrBlank()) {
            prefs.edit().putString("$KEY_PREFIX_POST$postId", clean).apply()
        }
        val recent = getRecentPassphrases().toMutableList()
        recent.remove(clean)
        recent.add(0, clean)
        val packed = recent.take(10).joinToString(KEY_SEP)
        prefs.edit().putString(KEY_RECENT_LIST, packed).apply()
    }

    fun getCandidateKeys(postId: String?): List<String> {
        val ordered = LinkedHashSet<String>()
        if (!postId.isNullOrBlank()) {
            prefs.getString("$KEY_PREFIX_POST$postId", null)?.trim()?.takeIf { it.isNotEmpty() }?.let {
                ordered.add(it)
            }
        }
        ordered.addAll(getRecentPassphrases())
        return ordered.toList()
    }

    private fun getRecentPassphrases(): List<String> {
        val raw = prefs.getString(KEY_RECENT_LIST, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.split(KEY_SEP).map { it.trim() }.filter { it.isNotEmpty() }
    }

    /**
     * Reads and compacts a secret photo or secret voice note URI into a [StegoLayerInput]
     * ready to fit inside a cover image's 2-LSB RGB channels.
     */
    suspend fun prepareLayerInput(
        layerType: StegoLayerType,
        passphrase: String,
        secretMessage: String = "",
        secretAudioFile: File? = null,
        secretAudioDurationMs: Long = 0L,
        secretPhotoUri: Uri? = null,
    ): StegoLayerInput = withContext(Dispatchers.IO) {
        when (layerType) {
            StegoLayerType.TEXT_MESSAGE -> StegoLayerInput(
                layerType = layerType,
                passphrase = passphrase,
                textMessage = secretMessage,
            )
            StegoLayerType.VOICE_NOTE -> {
                val file = secretAudioFile ?: error("Record a secret voice note first.")
                require(file.exists() && file.length() > 128L) { "Secret voice note file is missing." }
                val bytes = file.readBytes()
                require(bytes.size <= MAX_SECRET_VOICE_BYTES) {
                    "Secret voice note is too large (${bytes.size / 1024} KB). Keep under ${MAX_SECRET_VOICE_BYTES / 1024} KB (~35s)."
                }
                StegoLayerInput(
                    layerType = layerType,
                    passphrase = passphrase,
                    audioBytes = bytes,
                    audioDurationMs = secretAudioDurationMs.coerceAtLeast(400L),
                )
            }
            StegoLayerType.PRIVATE_PHOTO -> {
                val uri = secretPhotoUri ?: error("Select a private photo to hide inside pixels.")
                val compressedBytes = compressSecretPhotoBytes(uri)
                StegoLayerInput(
                    layerType = layerType,
                    passphrase = passphrase,
                    photoBytes = compressedBytes,
                )
            }
        }
    }

    /**
     * Scales cover image if needed and embeds the AES-256-GCM encrypted [layerInput]
     * invisibly inside the least-significant bits of the cover pixels.
     */
    fun embedIntoCoverBitmap(coverBitmap: Bitmap, layerInput: StegoLayerInput): Bitmap {
        val cover = scaleBitmapToMaxEdge(coverBitmap, MAX_STEGO_COVER_EDGE)
        val encrypted = StegoCryptoEngine.encryptLayer(layerInput)

        // If cover is smaller than needed (rare tiny thumbnails), upscale slightly to hold payload
        val requiredPixels = ((encrypted.size + 32) * 8L / 6L).toInt().coerceAtLeast(cover.width * cover.height)
        val working = if (cover.width * cover.height < requiredPixels) {
            val scale = kotlin.math.sqrt(requiredPixels.toDouble() / (cover.width * cover.height).coerceAtLeast(1)).toFloat() * 1.12f
            val nw = (cover.width * scale).roundToInt().coerceAtMost(1440)
            val nh = (cover.height * scale).roundToInt().coerceAtMost(1440)
            Bitmap.createScaledBitmap(cover, nw, nh, true).also {
                if (cover !== coverBitmap) cover.recycle()
            }
        } else {
            cover
        }

        val argbBitmap = if (working.config != Bitmap.Config.ARGB_8888 || !working.isMutable) {
            working.copy(Bitmap.Config.ARGB_8888, false).also {
                if (working !== coverBitmap) working.recycle()
            }
        } else {
            working
        }

        val w = argbBitmap.width
        val h = argbBitmap.height
        val pixels = IntArray(w * h)
        argbBitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        if (argbBitmap !== coverBitmap) argbBitmap.recycle()

        val embeddedPixels = StegoPixelCodec.embed(pixels, encrypted)
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.isPremultiplied = false
        out.setPixels(embeddedPixels, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Downloads raw lossless bytes from [imageUrl] (skipping lossy CDN proxies or scaling),
     * decodes un-premultiplied `ARGB_8888` pixels, and inspects LSBs for an encrypted layer.
     */
    suspend fun scanImageUrl(imageUrl: String): Result<StegoExtractedEnvelope> = withContext(Dispatchers.IO) {
        runCatching {
            val cached = envelopeCache.get(imageUrl)
            if (cached != null) return@runCatching cached

            val rawBytes = fetchRawImageBytes(imageUrl)
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inPremultiplied = false
                inScaled = false
            }
            val bitmap = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
                ?: error("Could not decode image pixels for X-ray scan.")

            try {
                val w = bitmap.width
                val h = bitmap.height
                val pixels = IntArray(w * h)
                bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
                val envelope = StegoPixelCodec.extract(pixels)
                StegoExtractedEnvelope(
                    imageUrl = imageUrl,
                    width = w,
                    height = h,
                    encryptedEnvelope = envelope,
                ).also { extracted ->
                    envelopeCache.put(imageUrl, extracted)
                }
            } finally {
                bitmap.recycle()
            }
        }
    }

    /**
     * Tries candidate saved keys first (creator's own key or previously unlocked friend key),
     * or returns `LockedFound` if a passphrase prompt is needed.
     */
    suspend fun inspectAndTryAutoUnlock(
        postId: String?,
        imageUrl: String,
    ): StegoDecodeResult = withContext(Dispatchers.IO) {
        val scan = scanImageUrl(imageUrl).getOrElse {
            return@withContext StegoDecodeResult.NoHiddenLayer
        }
        val envelope = scan.encryptedEnvelope ?: return@withContext StegoDecodeResult.NoHiddenLayer

        for (candidate in getCandidateKeys(postId)) {
            val unlocked = decryptEnvelopeToResult(postId, envelope, candidate)
            if (unlocked !is StegoDecodeResult.WrongPassphrase) {
                return@withContext unlocked
            }
        }
        StegoDecodeResult.LockedFound(totalPayloadBytes = envelope.size)
    }

    suspend fun decryptEnvelopeWithPassphrase(
        postId: String?,
        envelope: ByteArray,
        passphrase: String,
    ): StegoDecodeResult = withContext(Dispatchers.IO) {
        decryptEnvelopeToResult(postId, envelope, passphrase)
    }

    private fun decryptEnvelopeToResult(
        postId: String?,
        envelope: ByteArray,
        passphrase: String,
    ): StegoDecodeResult {
        val frame = StegoCryptoEngine.decryptLayer(passphrase, envelope)
            ?: return StegoDecodeResult.WrongPassphrase()

        rememberKey(postId, passphrase)
        return when (frame.type) {
            StegoLayerType.TEXT_MESSAGE -> StegoDecodeResult.UnlockedMessage(
                text = frame.contentBytes.toString(Charsets.UTF_8),
                unlockedWithKey = passphrase.trim(),
            )
            StegoLayerType.VOICE_NOTE -> {
                val outDir = File(appContext.cacheDir, "stego_unlocked").apply { mkdirs() }
                val audioFile = File(outDir, "stego_voice_${UUID.randomUUID()}.m4a")
                FileOutputStream(audioFile).use { it.write(frame.contentBytes) }
                StegoDecodeResult.UnlockedVoiceNote(
                    audioBytes = frame.contentBytes,
                    audioUriString = Uri.fromFile(audioFile).toString(),
                    durationMs = frame.metaLong.coerceAtLeast(400L),
                    unlockedWithKey = passphrase.trim(),
                )
            }
            StegoLayerType.PRIVATE_PHOTO -> StegoDecodeResult.UnlockedPhoto(
                imageBytes = frame.contentBytes,
                unlockedWithKey = passphrase.trim(),
            )
        }
    }

    private fun fetchRawImageBytes(url: String): ByteArray {
        if (url.startsWith("content://", ignoreCase = true) || url.startsWith("file://", ignoreCase = true)) {
            val uri = Uri.parse(url)
            return appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Unable to open local image stream.")
        }
        val req = Request.Builder()
            .url(url)
            .header("Accept", "image/png,image/*,*/*")
            .get()
            .build()
        httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) error("Failed to fetch image HTTP ${res.code}")
            return res.body?.bytes() ?: error("Empty image body.")
        }
    }

    private fun compressSecretPhotoBytes(uri: Uri): ByteArray {
        val decoded = decodeSoftwareBitmap(uri)
            ?: error("Could not decode the selected secret photo.")
        val scaled = scaleBitmapToMaxEdge(decoded, MAX_SECRET_PHOTO_EDGE)
        if (scaled !== decoded) decoded.recycle()

        var quality = 74
        val baos = ByteArrayOutputStream()
        while (quality >= 36) {
            baos.reset()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            if (baos.size() <= MAX_SECRET_PHOTO_BYTES) break
            quality -= 12
        }
        scaled.recycle()
        return baos.toByteArray()
    }

    private fun decodeSoftwareBitmap(uri: Uri): Bitmap? {
        val resolver = appContext.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val res = runCatching {
                val src = ImageDecoder.createSource(resolver, uri)
                ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }.getOrNull()
            if (res != null) return res
        }
        return resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            })
        }
    }

    private fun scaleBitmapToMaxEdge(bitmap: Bitmap, maxEdge: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxEdge) return bitmap
        val ratio = maxEdge.toFloat() / longest.toFloat()
        val w = max(1, (bitmap.width * ratio).roundToInt())
        val h = max(1, (bitmap.height * ratio).roundToInt())
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    private companion object {
        const val PREFS_NAME = "monogram_stego_keyring"
        const val KEY_PREFIX_POST = "post_key_"
        const val KEY_RECENT_LIST = "recent_keys"
        const val KEY_SEP = "\u001F"
        const val MAX_STEGO_COVER_EDGE = 1080
        const val MAX_SECRET_PHOTO_EDGE = 560
        const val MAX_SECRET_PHOTO_BYTES = 180 * 1024
        const val MAX_SECRET_VOICE_BYTES = 340 * 1024
    }
}
