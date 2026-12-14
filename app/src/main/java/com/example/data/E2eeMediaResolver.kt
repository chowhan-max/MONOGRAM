package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.domain.E2eeCryptoEngine
import com.example.domain.E2eeEncryptedBlob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Handles on-device AES-256-GCM encryption of chat photos & voice notes before upload,
 * and transparent download + local decryption into a private app-cache directory so
 * Coil (`AsyncImage`) and Media3 (`ExoPlayer`) render/play decrypted media seamlessly.
 */
class E2eeMediaResolver(
    context: Context,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build(),
) {
    private val appContext = context.applicationContext
    private val decryptedDir: File
        get() = File(appContext.cacheDir, "e2ee_decrypted").apply { mkdirs() }
    private val uploadScratchDir: File
        get() = File(appContext.cacheDir, "e2ee_uploads").apply { mkdirs() }

    suspend fun encryptFileForDirectUpload(
        plainFile: File,
        myUserId: String,
        partnerId: String,
        ownPrivateKeyB64: String?,
        peerPublicKeyB64: String?,
    ): Pair<File, E2eeEncryptedBlob> = withContext(Dispatchers.IO) {
        val plainBytes = plainFile.readBytes()
        val blob = E2eeCryptoEngine.encryptDirectMediaBytes(
            plainBytes = plainBytes,
            myUserId = myUserId,
            partnerId = partnerId,
            ownPrivateKeyB64 = ownPrivateKeyB64,
            peerPublicKeyB64 = peerPublicKeyB64,
        )
        val outFile = File(uploadScratchDir, "dm_${UUID.randomUUID()}.mgenc")
        outFile.writeBytes(blob.cipherBytes)
        outFile to blob
    }

    suspend fun encryptFileForGroupUpload(
        plainFile: File,
        groupId: String,
    ): Pair<File, E2eeEncryptedBlob> = withContext(Dispatchers.IO) {
        val plainBytes = plainFile.readBytes()
        val blob = E2eeCryptoEngine.encryptGroupMediaBytes(
            plainBytes = plainBytes,
            groupId = groupId,
        )
        val outFile = File(uploadScratchDir, "grp_${UUID.randomUUID()}.mgenc")
        outFile.writeBytes(blob.cipherBytes)
        outFile to blob
    }

    suspend fun cacheDecryptedMedia(taggedUrl: String, plainBytes: ByteArray): String? =
        withContext(Dispatchers.IO) {
            val tag = E2eeCryptoEngine.parseE2eeMediaFragment(taggedUrl) ?: return@withContext null
            val target = cacheFileFor(taggedUrl, tag.kind)
            runCatching {
                val tmp = File(decryptedDir, "${target.name}.tmp")
                tmp.writeBytes(plainBytes)
                tmp.renameTo(target)
                Uri.fromFile(target).toString()
            }.getOrNull()
        }

    suspend fun resolveDirectMediaUrl(
        rawUrl: String?,
        myUserId: String,
        partnerId: String,
        ownPrivateKeyB64: String?,
        peerPublicKeyB64: String?,
    ): String? {
        if (rawUrl.isNullOrBlank()) return rawUrl
        if (!E2eeCryptoEngine.isEncryptedMediaUrl(rawUrl)) return rawUrl
        val tag = E2eeCryptoEngine.parseE2eeMediaFragment(rawUrl) ?: return rawUrl
        return withContext(Dispatchers.IO) {
            val target = cacheFileFor(rawUrl, tag.kind)
            if (target.exists() && target.length() > 0L) {
                return@withContext Uri.fromFile(target).toString()
            }
            try {
                val cipherBytes = downloadBytes(tag.cleanUrl) ?: return@withContext null
                val plainBytes = E2eeCryptoEngine.decryptDirectMediaBytes(
                    cipherBytes = cipherBytes,
                    tier = tag.tier,
                    ivB64 = tag.ivB64,
                    myUserId = myUserId,
                    partnerId = partnerId,
                    ownPrivateKeyB64 = ownPrivateKeyB64,
                    peerPublicKeyB64 = peerPublicKeyB64,
                )
                val tmp = File(decryptedDir, "${target.name}.${UUID.randomUUID()}.tmp")
                tmp.writeBytes(plainBytes)
                if (!tmp.renameTo(target)) {
                    target.writeBytes(plainBytes)
                    tmp.delete()
                }
                Uri.fromFile(target).toString()
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to decrypt DM media (${tag.cleanUrl}): ${t.message}")
                null
            }
        }
    }

    suspend fun resolveGroupMediaUrl(
        rawUrl: String?,
        groupId: String,
    ): String? {
        if (rawUrl.isNullOrBlank()) return rawUrl
        if (!E2eeCryptoEngine.isEncryptedMediaUrl(rawUrl)) return rawUrl
        val tag = E2eeCryptoEngine.parseE2eeMediaFragment(rawUrl) ?: return rawUrl
        return withContext(Dispatchers.IO) {
            val target = cacheFileFor(rawUrl, tag.kind)
            if (target.exists() && target.length() > 0L) {
                return@withContext Uri.fromFile(target).toString()
            }
            try {
                val cipherBytes = downloadBytes(tag.cleanUrl) ?: return@withContext null
                val plainBytes = E2eeCryptoEngine.decryptGroupMediaBytes(
                    cipherBytes = cipherBytes,
                    ivB64 = tag.ivB64,
                    groupId = groupId,
                )
                val tmp = File(decryptedDir, "${target.name}.${UUID.randomUUID()}.tmp")
                tmp.writeBytes(plainBytes)
                if (!tmp.renameTo(target)) {
                    target.writeBytes(plainBytes)
                    tmp.delete()
                }
                Uri.fromFile(target).toString()
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to decrypt Group media (${tag.cleanUrl}): ${t.message}")
                null
            }
        }
    }

    private fun downloadBytes(url: String): ByteArray? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Monogram-Android/1.0")
            .get()
            .build()
        httpClient.newCall(req).execute().use { res ->
            if (!res.isSuccessful) return null
            return res.body?.bytes()
        }
    }

    private fun cacheFileFor(taggedUrl: String, kind: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(taggedUrl.toByteArray(StandardCharsets.UTF_8))
            .take(16)
            .joinToString("") { "%02x".format(it) }
        val ext = when (kind.lowercase()) {
            "audio", "m4a", "voice" -> "m4a"
            "png" -> "png"
            else -> "jpg"
        }
        return File(decryptedDir, "${digest}.$ext")
    }

    private companion object {
        const val TAG = "E2eeMediaResolver"
    }
}
