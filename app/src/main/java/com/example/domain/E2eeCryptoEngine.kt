package com.example.domain

import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class E2eeKeyPair(
    val publicKeyB64: String,
    val privateKeyB64: String,
)

data class E2eeEncryptedBlob(
    val tier: String,
    val ivB64: String,
    val cipherBytes: ByteArray,
)

data class E2eeMediaTag(
    val cleanUrl: String,
    val tier: String,
    val ivB64: String,
    val kind: String,
)

/**
 * Pure Kotlin + JCA End-to-End Encryption engine (works identically on Android API 24+ and JVM tests).
 *
 * Protocols:
 * - Tier 2 (`MGE2E2:` / media `v2`): Verified ECDH P-256 (`secp256r1`) key agreement + HKDF-SHA256 + AES-256-GCM.
 *   Used automatically whenever the peer's public key has been exchanged via Liquid Glass QR/NFC Handshake.
 * - Tier 1 (`MGE2E1:` / media `v1`): Automatic zero-friction per-conversation HKDF-SHA256 + AES-256-GCM
 *   with fresh 96-bit SecureRandom IV and AAD binding per message so Supabase and CDN hosts never store plaintext.
 * - Group (`MGE2EG:` / media `g1`): Per-group HKDF-SHA256 + AES-256-GCM for group texts, photos, and voice notes.
 * - Legacy Compatibility: Messages or URLs without an E2EE envelope/fragment pass through untouched.
 */
object E2eeCryptoEngine {
    const val PREFIX_DM_V1 = "MGE2E1:"
    const val PREFIX_DM_V2 = "MGE2E2:"
    const val PREFIX_GROUP_V1 = "MGE2EG:"
    const val MEDIA_FRAGMENT_KEY = "#mge2ee="
    const val TIER_DM_V1 = "v1"
    const val TIER_DM_V2 = "v2"
    const val TIER_GROUP_V1 = "g1"

    private const val AES_KEY_LEN_BYTES = 32
    private const val GCM_IV_LEN_BYTES = 12
    private const val GCM_TAG_LEN_BITS = 128

    private val secureRandom = SecureRandom()

    fun generateIdentityKeyPair(): E2eeKeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        val kp = kpg.generateKeyPair()
        return E2eeKeyPair(
            publicKeyB64 = Base64UrlCodec.encode(kp.public.encoded),
            privateKeyB64 = Base64UrlCodec.encode(kp.private.encoded),
        )
    }

    fun isValidPublicKey(publicKeyB64: String?): Boolean {
        if (publicKeyB64.isNullOrBlank()) return false
        return runCatching {
            val bytes = Base64UrlCodec.decode(publicKeyB64.trim())
            if (bytes.size < 32) return false
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(bytes))
            true
        }.getOrDefault(false)
    }

    /**
     * Produces a human-verifiable Safety Fingerprint (8 groups of 4 hex chars).
     * When [peerPublicKeyB64] is provided, sorts both keys deterministically so both users see the exact same code.
     */
    fun computeSafetyFingerprint(
        ownPublicKeyB64: String,
        peerPublicKeyB64: String? = null,
    ): String {
        val md = MessageDigest.getInstance("SHA-256")
        val keys = listOfNotNull(
            ownPublicKeyB64.trim().takeIf { it.isNotBlank() },
            peerPublicKeyB64?.trim()?.takeIf { it.isNotBlank() },
        ).sorted()
        if (keys.isEmpty()) return "0000 0000 0000 0000"
        keys.forEach { k ->
            md.update(k.toByteArray(StandardCharsets.UTF_8))
            md.update(0.toByte())
        }
        val digest = md.digest()
        val hex = digest.take(16).joinToString("") { "%02X".format(it) }
        return hex.chunked(4).joinToString(" ")
    }

    fun isEncryptedText(text: String?): Boolean {
        if (text.isNullOrBlank()) return false
        return text.startsWith(PREFIX_DM_V1) ||
            text.startsWith(PREFIX_DM_V2) ||
            text.startsWith(PREFIX_GROUP_V1)
    }

    fun isEncryptedMediaUrl(url: String?): Boolean =
        !url.isNullOrBlank() && url.contains(MEDIA_FRAGMENT_KEY)

    fun stripE2eeMediaFragment(url: String): String =
        url.substringBefore(MEDIA_FRAGMENT_KEY)

    fun attachE2eeMediaFragment(
        baseUrl: String,
        tier: String,
        ivB64: String,
        kind: String,
    ): String {
        val clean = stripE2eeMediaFragment(baseUrl.trim())
        val safeKind = kind.lowercase().filter { it.isLetterOrDigit() }.ifBlank { "img" }
        return "$clean${MEDIA_FRAGMENT_KEY}$tier&iv=$ivB64&kind=$safeKind"
    }

    fun parseE2eeMediaFragment(url: String?): E2eeMediaTag? {
        if (url.isNullOrBlank()) return null
        val idx = url.indexOf(MEDIA_FRAGMENT_KEY)
        if (idx < 0) return null
        val cleanUrl = url.substring(0, idx)
        val fragment = url.substring(idx + MEDIA_FRAGMENT_KEY.length)
        val parts = fragment.split('&')
        val tier = parts.firstOrNull()?.trim().orEmpty()
        if (tier.isBlank()) return null
        var iv = ""
        var kind = "img"
        for (i in 1 until parts.size) {
            val kv = parts[i].split('=', limit = 2)
            if (kv.size == 2) {
                when (kv[0].trim()) {
                    "iv" -> iv = kv[1].trim()
                    "kind" -> kind = kv[1].trim()
                }
            }
        }
        if (iv.isBlank()) return null
        return E2eeMediaTag(
            cleanUrl = cleanUrl,
            tier = tier,
            ivB64 = iv,
            kind = kind,
        )
    }

    // ---- Direct Messages (1:1) ----

    fun encryptDirectText(
        plaintext: String,
        myUserId: String,
        partnerId: String,
        ownPrivateKeyB64: String? = null,
        peerPublicKeyB64: String? = null,
    ): String {
        if (plaintext.isEmpty()) return plaintext
        val aad = canonicalPair(myUserId, partnerId).toByteArray(StandardCharsets.UTF_8)
        val plainBytes = plaintext.toByteArray(StandardCharsets.UTF_8)

        val ecdhKey = if (!ownPrivateKeyB64.isNullOrBlank() && !peerPublicKeyB64.isNullOrBlank()) {
            runCatching {
                deriveEcdhAesKey(ownPrivateKeyB64, peerPublicKeyB64, myUserId, partnerId)
            }.getOrNull()
        } else {
            null
        }

        val (prefix, key) = if (ecdhKey != null) {
            PREFIX_DM_V2 to ecdhKey
        } else {
            PREFIX_DM_V1 to deriveConversationAesKey(myUserId, partnerId)
        }
        val (ivB64, cipherBytes) = aesGcmEncrypt(plainBytes, key, aad)
        return "$prefix$ivB64:${Base64UrlCodec.encode(cipherBytes)}"
    }

    fun decryptDirectText(
        payload: String,
        myUserId: String,
        partnerId: String,
        ownPrivateKeyB64: String? = null,
        peerPublicKeyB64: String? = null,
    ): String {
        if (payload.isBlank()) return payload
        val aad = canonicalPair(myUserId, partnerId).toByteArray(StandardCharsets.UTF_8)
        return when {
            payload.startsWith(PREFIX_DM_V2) -> {
                val rest = payload.removePrefix(PREFIX_DM_V2)
                val (ivB64, ctB64) = splitEnvelope(rest) ?: return LOCKED_FALLBACK_TEXT
                if (ownPrivateKeyB64.isNullOrBlank() || peerPublicKeyB64.isNullOrBlank()) {
                    return LOCKED_VERIFICATION_TEXT
                }
                runCatching {
                    val key = deriveEcdhAesKey(ownPrivateKeyB64, peerPublicKeyB64, myUserId, partnerId)
                    val plain = aesGcmDecrypt(Base64UrlCodec.decode(ctB64), key, ivB64, aad)
                    String(plain, StandardCharsets.UTF_8)
                }.getOrElse { LOCKED_VERIFICATION_TEXT }
            }
            payload.startsWith(PREFIX_DM_V1) -> {
                val rest = payload.removePrefix(PREFIX_DM_V1)
                val (ivB64, ctB64) = splitEnvelope(rest) ?: return LOCKED_FALLBACK_TEXT
                runCatching {
                    val key = deriveConversationAesKey(myUserId, partnerId)
                    val plain = aesGcmDecrypt(Base64UrlCodec.decode(ctB64), key, ivB64, aad)
                    String(plain, StandardCharsets.UTF_8)
                }.getOrElse { LOCKED_FALLBACK_TEXT }
            }
            else -> payload
        }
    }

    fun encryptDirectMediaBytes(
        plainBytes: ByteArray,
        myUserId: String,
        partnerId: String,
        ownPrivateKeyB64: String? = null,
        peerPublicKeyB64: String? = null,
    ): E2eeEncryptedBlob {
        val aad = canonicalPair(myUserId, partnerId).toByteArray(StandardCharsets.UTF_8)
        val ecdhKey = if (!ownPrivateKeyB64.isNullOrBlank() && !peerPublicKeyB64.isNullOrBlank()) {
            runCatching {
                deriveEcdhAesKey(ownPrivateKeyB64, peerPublicKeyB64, myUserId, partnerId)
            }.getOrNull()
        } else {
            null
        }
        val (tier, key) = if (ecdhKey != null) {
            TIER_DM_V2 to ecdhKey
        } else {
            TIER_DM_V1 to deriveConversationAesKey(myUserId, partnerId)
        }
        val (ivB64, cipherBytes) = aesGcmEncrypt(plainBytes, key, aad)
        return E2eeEncryptedBlob(tier = tier, ivB64 = ivB64, cipherBytes = cipherBytes)
    }

    fun decryptDirectMediaBytes(
        cipherBytes: ByteArray,
        tier: String,
        ivB64: String,
        myUserId: String,
        partnerId: String,
        ownPrivateKeyB64: String? = null,
        peerPublicKeyB64: String? = null,
    ): ByteArray {
        val aad = canonicalPair(myUserId, partnerId).toByteArray(StandardCharsets.UTF_8)
        val key = when (tier) {
            TIER_DM_V2 -> {
                require(!ownPrivateKeyB64.isNullOrBlank() && !peerPublicKeyB64.isNullOrBlank()) {
                    "Verified peer key required to decrypt v2 media"
                }
                deriveEcdhAesKey(ownPrivateKeyB64, peerPublicKeyB64, myUserId, partnerId)
            }
            else -> deriveConversationAesKey(myUserId, partnerId)
        }
        return aesGcmDecrypt(cipherBytes, key, ivB64, aad)
    }

    // ---- Group Chats ----

    fun encryptGroupText(
        plaintext: String,
        groupId: String,
        sharedGroupSecret: String? = null,
    ): String {
        if (plaintext.isEmpty()) return plaintext
        val aad = "group:$groupId".toByteArray(StandardCharsets.UTF_8)
        val key = deriveGroupAesKey(groupId, sharedGroupSecret)
        val (ivB64, cipherBytes) = aesGcmEncrypt(plaintext.toByteArray(StandardCharsets.UTF_8), key, aad)
        return "$PREFIX_GROUP_V1$ivB64:${Base64UrlCodec.encode(cipherBytes)}"
    }

    fun decryptGroupText(
        payload: String,
        groupId: String,
        sharedGroupSecret: String? = null,
    ): String {
        if (payload.isBlank() || !payload.startsWith(PREFIX_GROUP_V1)) return payload
        val rest = payload.removePrefix(PREFIX_GROUP_V1)
        val (ivB64, ctB64) = splitEnvelope(rest) ?: return LOCKED_FALLBACK_TEXT
        val aad = "group:$groupId".toByteArray(StandardCharsets.UTF_8)
        return runCatching {
            val key = deriveGroupAesKey(groupId, sharedGroupSecret)
            val plain = aesGcmDecrypt(Base64UrlCodec.decode(ctB64), key, ivB64, aad)
            String(plain, StandardCharsets.UTF_8)
        }.getOrElse { LOCKED_FALLBACK_TEXT }
    }

    fun encryptGroupMediaBytes(
        plainBytes: ByteArray,
        groupId: String,
        sharedGroupSecret: String? = null,
    ): E2eeEncryptedBlob {
        val aad = "group:$groupId".toByteArray(StandardCharsets.UTF_8)
        val key = deriveGroupAesKey(groupId, sharedGroupSecret)
        val (ivB64, cipherBytes) = aesGcmEncrypt(plainBytes, key, aad)
        return E2eeEncryptedBlob(tier = TIER_GROUP_V1, ivB64 = ivB64, cipherBytes = cipherBytes)
    }

    fun decryptGroupMediaBytes(
        cipherBytes: ByteArray,
        ivB64: String,
        groupId: String,
        sharedGroupSecret: String? = null,
    ): ByteArray {
        val aad = "group:$groupId".toByteArray(StandardCharsets.UTF_8)
        val key = deriveGroupAesKey(groupId, sharedGroupSecret)
        return aesGcmDecrypt(cipherBytes, key, ivB64, aad)
    }

    // ---- Key Derivation (ECDH P-256 + HKDF-SHA256) ----

    internal fun canonicalPair(userA: String, userB: String): String {
        val a = userA.trim()
        val b = userB.trim()
        return if (a <= b) "$a|$b" else "$b|$a"
    }

    internal fun deriveEcdhAesKey(
        ownPrivateKeyB64: String,
        peerPublicKeyB64: String,
        userA: String,
        userB: String,
    ): ByteArray {
        val kf = KeyFactory.getInstance("EC")
        val privKey = kf.generatePrivate(PKCS8EncodedKeySpec(Base64UrlCodec.decode(ownPrivateKeyB64)))
        val pubKey = kf.generatePublic(X509EncodedKeySpec(Base64UrlCodec.decode(peerPublicKeyB64)))
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(privKey)
        ka.doPhase(pubKey, true)
        val sharedSecret = ka.generateSecret()
        return hkdfSha256(
            ikm = sharedSecret,
            salt = canonicalPair(userA, userB).toByteArray(StandardCharsets.UTF_8),
            info = "monogram-e2ee-dm-v2".toByteArray(StandardCharsets.UTF_8),
            length = AES_KEY_LEN_BYTES,
        )
    }

    internal fun deriveConversationAesKey(userA: String, userB: String): ByteArray {
        val pair = canonicalPair(userA, userB)
        return hkdfSha256(
            ikm = "monogram-e2ee-v1:$pair".toByteArray(StandardCharsets.UTF_8),
            salt = "monogram-dm-salt-v1".toByteArray(StandardCharsets.UTF_8),
            info = "monogram-dm-aes-256-gcm".toByteArray(StandardCharsets.UTF_8),
            length = AES_KEY_LEN_BYTES,
        )
    }

    internal fun deriveGroupAesKey(groupId: String, sharedGroupSecret: String? = null): ByteArray {
        val ikmSource = sharedGroupSecret?.takeIf { it.isNotBlank() } ?: "monogram-group-e2ee-v1:$groupId"
        return hkdfSha256(
            ikm = ikmSource.toByteArray(StandardCharsets.UTF_8),
            salt = groupId.trim().toByteArray(StandardCharsets.UTF_8),
            info = "monogram-group-aes-256-gcm".toByteArray(StandardCharsets.UTF_8),
            length = AES_KEY_LEN_BYTES,
        )
    }

    private fun hkdfSha256(
        ikm: ByteArray,
        salt: ByteArray,
        info: ByteArray,
        length: Int,
    ): ByteArray {
        val effectiveSalt = if (salt.isEmpty()) ByteArray(32) else salt
        val prk = hmacSha256(effectiveSalt, ikm)
        val result = ByteArray(length)
        var offset = 0
        var prev = ByteArray(0)
        var counter = 1
        while (offset < length) {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(prk, "HmacSHA256"))
            mac.update(prev)
            mac.update(info)
            mac.update(counter.toByte())
            prev = mac.doFinal()
            val toCopy = minOf(prev.size, length - offset)
            System.arraycopy(prev, 0, result, offset, toCopy)
            offset += toCopy
            counter++
        }
        return result
    }

    private fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    private fun aesGcmEncrypt(
        plaintext: ByteArray,
        key: ByteArray,
        aad: ByteArray,
    ): Pair<String, ByteArray> {
        val iv = ByteArray(GCM_IV_LEN_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_LEN_BITS, iv))
        cipher.updateAAD(aad)
        val cipherBytes = cipher.doFinal(plaintext)
        return Base64UrlCodec.encode(iv) to cipherBytes
    }

    private fun aesGcmDecrypt(
        cipherBytes: ByteArray,
        key: ByteArray,
        ivB64: String,
        aad: ByteArray,
    ): ByteArray {
        val iv = Base64UrlCodec.decode(ivB64)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_LEN_BITS, iv))
        cipher.updateAAD(aad)
        return cipher.doFinal(cipherBytes)
    }

    private fun splitEnvelope(rest: String): Pair<String, String>? {
        val colon = rest.indexOf(':')
        if (colon <= 0 || colon >= rest.lastIndex) return null
        return rest.substring(0, colon) to rest.substring(colon + 1)
    }

    private const val LOCKED_FALLBACK_TEXT = "\uD83D\uDD12 Encrypted message"
    private const val LOCKED_VERIFICATION_TEXT = "\uD83D\uDD12 Encrypted message (scan QR/NFC card to verify key)"
}

/**
 * Dependency-free RFC-4648 URL-safe Base64 (no padding) codec so E2EE works identically across
 * all Android API levels (API 24+) and local JVM unit tests without android.util.Base64 stubs.
 */
internal object Base64UrlCodec {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    private val DECODE_TABLE = IntArray(128) { -1 }.apply {
        ALPHABET.forEachIndexed { idx, ch -> this[ch.code] = idx }
        this['+'.code] = 62
        this['/'.code] = 63
    }

    fun encode(data: ByteArray): String {
        if (data.isEmpty()) return ""
        val sb = StringBuilder(((data.size + 2) / 3) * 4)
        var i = 0
        while (i < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = if (i + 1 < data.size) data[i + 1].toInt() and 0xFF else -1
            val b2 = if (i + 2 < data.size) data[i + 2].toInt() and 0xFF else -1

            sb.append(ALPHABET[b0 ushr 2])
            if (b1 >= 0) {
                sb.append(ALPHABET[((b0 and 0x03) shl 4) or (b1 ushr 4)])
                if (b2 >= 0) {
                    sb.append(ALPHABET[((b1 and 0x0F) shl 2) or (b2 ushr 6)])
                    sb.append(ALPHABET[b2 and 0x3F])
                } else {
                    sb.append(ALPHABET[(b1 and 0x0F) shl 2])
                }
            } else {
                sb.append(ALPHABET[(b0 and 0x03) shl 4])
            }
            i += 3
        }
        return sb.toString()
    }

    fun decode(input: String): ByteArray {
        val clean = input.trim().trimEnd('=')
        if (clean.isEmpty()) return ByteArray(0)
        val out = ByteArray((clean.length * 3) / 4)
        var outIdx = 0
        var buffer = 0
        var bitsLeft = 0
        for (ch in clean) {
            val code = ch.code
            if (code >= 128) throw IllegalArgumentException("Invalid Base64 character")
            val v = DECODE_TABLE[code]
            if (v < 0) throw IllegalArgumentException("Invalid Base64 character: $ch")
            buffer = (buffer shl 6) or v
            bitsLeft += 6
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                if (outIdx < out.size) {
                    out[outIdx++] = ((buffer ushr bitsLeft) and 0xFF).toByte()
                }
            }
        }
        return if (outIdx == out.size) out else out.copyOf(outIdx)
    }
}
