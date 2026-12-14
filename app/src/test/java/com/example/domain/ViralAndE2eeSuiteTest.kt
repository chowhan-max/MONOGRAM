package com.example.domain

import com.example.data.SessionStore
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ViralAndE2eeSuiteTest {

    // =========================================================================
    // 1. Complete End-to-End Encryption (ECDH P-256 + HKDF-SHA256 + AES-256-GCM)
    // =========================================================================

    @Test
    fun e2ee_identityKeyPairGenerationAndValidation() {
        val alice = E2eeCryptoEngine.generateIdentityKeyPair()
        val bob = E2eeCryptoEngine.generateIdentityKeyPair()

        assertTrue(E2eeCryptoEngine.isValidPublicKey(alice.publicKeyB64))
        assertTrue(E2eeCryptoEngine.isValidPublicKey(bob.publicKeyB64))
        assertNotEquals(alice.publicKeyB64, bob.publicKeyB64)
        assertFalse(E2eeCryptoEngine.isValidPublicKey(""))
        assertFalse(E2eeCryptoEngine.isValidPublicKey("not-a-valid-key"))
    }

    @Test
    fun e2ee_verifiedEcdhDirectMessage_roundTripBothDirectionsAndSymmetricFingerprint() {
        val alice = E2eeCryptoEngine.generateIdentityKeyPair()
        val bob = E2eeCryptoEngine.generateIdentityKeyPair()
        val aliceId = "user-alice-111"
        val bobId = "user-bob-222"

        val fpAlice = E2eeCryptoEngine.computeSafetyFingerprint(alice.publicKeyB64, bob.publicKeyB64)
        val fpBob = E2eeCryptoEngine.computeSafetyFingerprint(bob.publicKeyB64, alice.publicKeyB64)
        assertEquals(fpAlice, fpBob)
        assertEquals(8, fpAlice.split(' ').size)

        val secret = "Meet at rooftop studio @ 9pm! 🔒✨"
        val cipher1 = E2eeCryptoEngine.encryptDirectText(
            plaintext = secret,
            myUserId = aliceId,
            partnerId = bobId,
            ownPrivateKeyB64 = alice.privateKeyB64,
            peerPublicKeyB64 = bob.publicKeyB64,
        )
        val cipher2 = E2eeCryptoEngine.encryptDirectText(
            plaintext = secret,
            myUserId = aliceId,
            partnerId = bobId,
            ownPrivateKeyB64 = alice.privateKeyB64,
            peerPublicKeyB64 = bob.publicKeyB64,
        )

        // Ciphertext must never reveal plaintext and must use fresh random 96-bit IVs every message
        assertTrue(cipher1.startsWith(E2eeCryptoEngine.PREFIX_DM_V2))
        assertTrue(E2eeCryptoEngine.isEncryptedText(cipher1))
        assertFalse(cipher1.contains("rooftop"))
        assertNotEquals(cipher1, cipher2)

        // Bob decrypts Alice's message using Bob's private key + Alice's public key
        val decryptedByBob = E2eeCryptoEngine.decryptDirectText(
            payload = cipher1,
            myUserId = bobId,
            partnerId = aliceId,
            ownPrivateKeyB64 = bob.privateKeyB64,
            peerPublicKeyB64 = alice.publicKeyB64,
        )
        assertEquals(secret, decryptedByBob)

        // Alice can also decrypt her own sent message using Alice's private key + Bob's public key
        val decryptedByAlice = E2eeCryptoEngine.decryptDirectText(
            payload = cipher1,
            myUserId = aliceId,
            partnerId = bobId,
            ownPrivateKeyB64 = alice.privateKeyB64,
            peerPublicKeyB64 = bob.publicKeyB64,
        )
        assertEquals(secret, decryptedByAlice)
    }

    @Test
    fun e2ee_verifiedEcdh_rejectsTamperingWrongPeerAndMissingKeysGracefully() {
        val alice = E2eeCryptoEngine.generateIdentityKeyPair()
        val bob = E2eeCryptoEngine.generateIdentityKeyPair()
        val eve = E2eeCryptoEngine.generateIdentityKeyPair()

        val cipher = E2eeCryptoEngine.encryptDirectText(
            plaintext = "Top secret payload",
            myUserId = "alice",
            partnerId = "bob",
            ownPrivateKeyB64 = alice.privateKeyB64,
            peerPublicKeyB64 = bob.publicKeyB64,
        )

        // Eve with wrong key pair cannot decrypt
        val eveAttempt = E2eeCryptoEngine.decryptDirectText(
            payload = cipher,
            myUserId = "bob",
            partnerId = "alice",
            ownPrivateKeyB64 = eve.privateKeyB64,
            peerPublicKeyB64 = alice.publicKeyB64,
        )
        assertNotEquals("Top secret payload", eveAttempt)
        assertTrue(eveAttempt.contains("Encrypted"))

        // Wrong AAD (different conversation IDs) fails GCM authentication
        val wrongAadAttempt = E2eeCryptoEngine.decryptDirectText(
            payload = cipher,
            myUserId = "charlie",
            partnerId = "alice",
            ownPrivateKeyB64 = bob.privateKeyB64,
            peerPublicKeyB64 = alice.publicKeyB64,
        )
        assertNotEquals("Top secret payload", wrongAadAttempt)

        // Tampered ciphertext character fails GCM authentication tag (flip inside tag, not trailing padding bits)
        val tamperIdx = (cipher.length - 4).coerceAtLeast(0)
        val flippedChar = if (cipher[tamperIdx] == 'X') 'Y' else 'X'
        val tampered = cipher.substring(0, tamperIdx) + flippedChar + cipher.substring(tamperIdx + 1)
        val tamperedAttempt = E2eeCryptoEngine.decryptDirectText(
            payload = tampered,
            myUserId = "bob",
            partnerId = "alice",
            ownPrivateKeyB64 = bob.privateKeyB64,
            peerPublicKeyB64 = alice.publicKeyB64,
        )
        assertNotEquals("Top secret payload", tamperedAttempt)

        // Missing keys returns helpful locked prompt without crashing
        val missingKeyAttempt = E2eeCryptoEngine.decryptDirectText(
            payload = cipher,
            myUserId = "bob",
            partnerId = "alice",
        )
        assertTrue(missingKeyAttempt.contains("scan QR/NFC"))
    }

    @Test
    fun e2ee_automaticTier1DmAndGroupText_roundTripAndLegacyPlaintextPassthrough() {
        val dmPlain = "Automatic zero-friction DM encryption"
        val dmCipher = E2eeCryptoEngine.encryptDirectText(
            plaintext = dmPlain,
            myUserId = "u_alpha",
            partnerId = "u_beta",
        )
        assertTrue(dmCipher.startsWith(E2eeCryptoEngine.PREFIX_DM_V1))
        assertEquals(
            dmPlain,
            E2eeCryptoEngine.decryptDirectText(dmCipher, myUserId = "u_beta", partnerId = "u_alpha"),
        )

        val groupPlain = "Encrypted group chat update 🚀"
        val groupCipher = E2eeCryptoEngine.encryptGroupText(groupPlain, groupId = "grp_42")
        assertTrue(groupCipher.startsWith(E2eeCryptoEngine.PREFIX_GROUP_V1))
        assertEquals(groupPlain, E2eeCryptoEngine.decryptGroupText(groupCipher, groupId = "grp_42"))
        assertNotEquals(groupPlain, E2eeCryptoEngine.decryptGroupText(groupCipher, groupId = "grp_other"))

        // Legacy plaintext messages pass through untouched
        assertEquals("hello legacy dm", E2eeCryptoEngine.decryptDirectText("hello legacy dm", "u_alpha", "u_beta"))
        assertEquals("hello legacy group", E2eeCryptoEngine.decryptGroupText("hello legacy group", "grp_42"))
        assertFalse(E2eeCryptoEngine.isEncryptedText("plain text"))
    }

    @Test
    fun e2ee_mediaByteEncryptionAndUrlFragmentRoundTrip() {
        val alice = E2eeCryptoEngine.generateIdentityKeyPair()
        val bob = E2eeCryptoEngine.generateIdentityKeyPair()
        val samplePhotoBytes = ByteArray(1024) { idx -> ((idx * 31) and 0xFF).toByte() }

        // Tier 2 ECDH DM photo encryption
        val dmBlob = E2eeCryptoEngine.encryptDirectMediaBytes(
            plainBytes = samplePhotoBytes,
            myUserId = "alice",
            partnerId = "bob",
            ownPrivateKeyB64 = alice.privateKeyB64,
            peerPublicKeyB64 = bob.publicKeyB64,
        )
        assertEquals(E2eeCryptoEngine.TIER_DM_V2, dmBlob.tier)
        assertFalse(samplePhotoBytes.contentEquals(dmBlob.cipherBytes))

        val taggedUrl = E2eeCryptoEngine.attachE2eeMediaFragment(
            baseUrl = "https://cdn.example.com/e2ee/blob123.bin",
            tier = dmBlob.tier,
            ivB64 = dmBlob.ivB64,
            kind = "img",
        )
        assertTrue(E2eeCryptoEngine.isEncryptedMediaUrl(taggedUrl))
        assertEquals("https://cdn.example.com/e2ee/blob123.bin", E2eeCryptoEngine.stripE2eeMediaFragment(taggedUrl))

        val parsedTag = E2eeCryptoEngine.parseE2eeMediaFragment(taggedUrl)
        assertNotNull(parsedTag)
        assertEquals(E2eeCryptoEngine.TIER_DM_V2, parsedTag!!.tier)
        assertEquals(dmBlob.ivB64, parsedTag.ivB64)
        assertEquals("img", parsedTag.kind)

        val decryptedPhoto = E2eeCryptoEngine.decryptDirectMediaBytes(
            cipherBytes = dmBlob.cipherBytes,
            tier = parsedTag.tier,
            ivB64 = parsedTag.ivB64,
            myUserId = "bob",
            partnerId = "alice",
            ownPrivateKeyB64 = bob.privateKeyB64,
            peerPublicKeyB64 = alice.publicKeyB64,
        )
        assertArrayEquals(samplePhotoBytes, decryptedPhoto)

        // Group voice note byte encryption
        val sampleAudioBytes = ByteArray(512) { idx -> ((idx * 17 + 5) and 0xFF).toByte() }
        val groupBlob = E2eeCryptoEngine.encryptGroupMediaBytes(sampleAudioBytes, groupId = "grp_99")
        assertEquals(E2eeCryptoEngine.TIER_GROUP_V1, groupBlob.tier)
        val decryptedAudio = E2eeCryptoEngine.decryptGroupMediaBytes(
            cipherBytes = groupBlob.cipherBytes,
            ivB64 = groupBlob.ivB64,
            groupId = "grp_99",
        )
        assertArrayEquals(sampleAudioBytes, decryptedAudio)
    }

    // =========================================================================
    // 2. Offline QR / NFC Handshake Codec (with ECDH Public Key & 24h Expiry)
    // =========================================================================

    @Test
    fun handshakeCodec_buildsAndParsesProfileChatAndGroupDropWithPublicKey() {
        val kp = E2eeCryptoEngine.generateIdentityKeyPair()
        val futureExpiry = System.currentTimeMillis() + 86_400_000L

        val chatPayload = HandshakePayload(
            type = HandshakeType.CHAT,
            targetId = "user-987",
            label = "alex",
            expiresAtMs = null,
            publicKeyB64 = kp.publicKeyB64,
        )
        val uri = HandshakeCodec.buildUri(chatPayload)
        val parsed = HandshakeCodec.parseUri(uri)
        assertNotNull(parsed)
        assertEquals(HandshakeType.CHAT, parsed!!.type)
        assertEquals("user-987", parsed.targetId)
        assertEquals("alex", parsed.label)
        assertEquals(kp.publicKeyB64, parsed.publicKeyB64)
        assertFalse(parsed.isExpired)

        val dropPayload = HandshakePayload(
            type = HandshakeType.GROUP_DROP,
            targetId = "grp-party",
            label = "Rooftop 24h Drop",
            expiresAtMs = futureExpiry,
        )
        val parsedDrop = HandshakeCodec.parseUri(HandshakeCodec.buildUri(dropPayload))
        assertNotNull(parsedDrop)
        assertEquals(HandshakeType.GROUP_DROP, parsedDrop!!.type)
        assertEquals("Rooftop 24h Drop", parsedDrop.label)
        assertFalse(parsedDrop.isExpired)

        val expiredDrop = HandshakePayload(
            type = HandshakeType.GROUP_DROP,
            targetId = "grp-old",
            label = "Expired Drop",
            expiresAtMs = System.currentTimeMillis() - 10_000L,
        )
        assertTrue(expiredDrop.isExpired)
        assertNull(HandshakeCodec.parseUri("https://example.com/not-monogram"))
    }

    // =========================================================================
    // 4. Founder Invite Codes & Interactive Algorithm Dial
    // =========================================================================

    @Test
    fun founderCodeFormatAndAlgorithmDialStops() {
        assertTrue(SessionStore.isValidFounderCodeFormat("MONO-A1B2-C3"))
        assertTrue(SessionStore.isValidFounderCodeFormat("  mono-9z8x-7y "))
        assertFalse(SessionStore.isValidFounderCodeFormat("MONO-123-45"))
        assertFalse(SessionStore.isValidFounderCodeFormat("INVALID"))

        val base = AlgorithmPreferences()
        val friends = FeedRankingEngine.preferencesForDialPosition(base, 0f)
        val local = FeedRankingEngine.preferencesForDialPosition(base, 1f)
        val viral = FeedRankingEngine.preferencesForDialPosition(base, 2f)
        val fresh = FeedRankingEngine.preferencesForDialPosition(base, 3f)

        assertEquals(AlgorithmPreset.CHRONOLOGICAL, friends.preset)
        assertEquals(1f, friends.recencyWeight, 0.001f)
        assertEquals(2f, friends.closeFriendsWeight, 0.001f)

        assertEquals(1f, local.localBuzzWeight, 0.001f)
        assertEquals(0f, local.freshCreatorsWeight, 0.001f)

        assertEquals(AlgorithmPreset.VIRAL_TRENDING, viral.preset)
        assertEquals(1f, viral.popularityWeight, 0.001f)

        assertEquals(1f, fresh.freshCreatorsWeight, 0.001f)
        assertEquals(0f, fresh.localBuzzWeight, 0.001f)
    }
}
