package com.example.domain

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

enum class PasswordStrengthLevel {
    EMPTY,
    WEAK,
    FAIR,
    STRONG,
    VERY_STRONG,
}

data class PasswordStrengthReport(
    val level: PasswordStrengthLevel,
    val score: Int,
    val hasMinLength: Boolean,
    val hasUppercase: Boolean,
    val hasLowercase: Boolean,
    val hasDigit: Boolean,
    val hasSymbol: Boolean,
    val isCommonPattern: Boolean,
    val containsUsername: Boolean,
    val feedback: String,
)

object AuthCrypto {
    private val USERNAME_REGEX = Regex("^[a-z0-9_.]{3,24}$")
    private val PASSKEY_PIN_REGEX = Regex("^\\d{4,6}$")
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256

    private val COMMON_WEAK_TOKENS = setOf(
        "password",
        "passw0rd",
        "123456",
        "12345678",
        "123456789",
        "qwerty",
        "qwerty123",
        "abc123",
        "abcdef",
        "letmein",
        "welcome",
        "monogram",
        "admin123",
        "iloveyou",
        "000000",
        "111111",
    )

    enum class UsernameStatus {
        VALID,
        EMPTY,
        INVALID_FORMAT,
    }

    fun normalizeUsername(raw: String): String = raw.trim().lowercase()

    fun validateUsername(raw: String): UsernameStatus {
        val normalized = normalizeUsername(raw)
        if (normalized.isEmpty()) return UsernameStatus.EMPTY
        return if (USERNAME_REGEX.matches(normalized)) {
            UsernameStatus.VALID
        } else {
            UsernameStatus.INVALID_FORMAT
        }
    }

    /**
     * Backwards-compatible login check: allows both legacy 4-6 digit PIN accounts
     * and upgraded 8-64 character alphanumeric/symbol passwords.
     */
    fun validateLoginSecret(secret: String): Boolean =
        secret.length in 4..64 && secret.isNotBlank()

    fun validatePasskeyPin(pin: String): Boolean = PASSKEY_PIN_REGEX.matches(pin)

    fun validatePattern(nodes: List<Int>): Boolean =
        nodes.size in 4..9 &&
            nodes.distinct().size == nodes.size &&
            nodes.all { it in 0..8 }

    fun encodePattern(nodes: List<Int>): String = nodes.joinToString(separator = "-")

    fun evaluatePasswordStrength(
        password: String,
        username: String = "",
    ): PasswordStrengthReport {
        if (password.isEmpty()) {
            return PasswordStrengthReport(
                level = PasswordStrengthLevel.EMPTY,
                score = 0,
                hasMinLength = false,
                hasUppercase = false,
                hasLowercase = false,
                hasDigit = false,
                hasSymbol = false,
                isCommonPattern = false,
                containsUsername = false,
                feedback = "Use 8+ characters mixing letters, numbers, and symbols.",
            )
        }

        val hasMinLength = password.length >= 8
        val hasUppercase = password.any { it.isUpperCase() }
        val hasLowercase = password.any { it.isLowerCase() }
        val hasDigit = password.any { it.isDigit() }
        val hasSymbol = password.any { !it.isLetterOrDigit() && !it.isWhitespace() }

        val lowerPassword = password.lowercase()
        val normalizedUser = normalizeUsername(username)
        val containsUsername = normalizedUser.length >= 3 && lowerPassword.contains(normalizedUser)
        val allSameChar = password.toSet().size <= 1
        val hasSequentialRun = containsSequentialChars(lowerPassword)
        val isCommonWord = COMMON_WEAK_TOKENS.any { lowerPassword == it || lowerPassword.contains(it) }
        val isCommonPattern = allSameChar || hasSequentialRun || isCommonWord

        var score = 0
        score += when {
            password.length >= 14 -> 32
            password.length >= 12 -> 28
            password.length >= 10 -> 22
            password.length >= 8 -> 16
            password.length >= 6 -> 8
            else -> 2
        }
        if (hasLowercase) score += 15
        if (hasUppercase) score += 17
        if (hasDigit) score += 16
        if (hasSymbol) score += 20

        val uniqueRatio = password.toSet().size.toFloat() / password.length.coerceAtLeast(1)
        if (uniqueRatio < 0.5f && password.length >= 4) score -= 18
        if (isCommonPattern) score -= 35
        if (containsUsername) score -= 25
        if (!hasLowercase && !hasUppercase) score -= 22

        val clampedScore = score.coerceIn(0, 100)
        val hasLetter = hasLowercase || hasUppercase

        val level = when {
            !hasMinLength || !hasLetter || isCommonPattern || containsUsername || clampedScore < 40 ->
                PasswordStrengthLevel.WEAK
            clampedScore < 65 -> PasswordStrengthLevel.FAIR
            clampedScore < 85 -> PasswordStrengthLevel.STRONG
            else -> PasswordStrengthLevel.VERY_STRONG
        }

        val feedback = when {
            containsUsername -> "Avoid using your username inside your password."
            isCommonPattern -> "Too easy to guess. Avoid repeated or sequential patterns."
            !hasMinLength -> "Add at least ${8 - password.length} more character(s)."
            !hasLetter -> "Include uppercase or lowercase alphabets (A–Z, a–z)."
            !hasDigit -> "Add at least one number (0–9)."
            !hasUppercase -> "Add an uppercase letter (A–Z) for stronger security."
            !hasSymbol -> "Add a symbol (!@#\$%) to make it Very Strong."
            password.length < 12 -> "Strong! Make it 12+ characters for maximum protection."
            else -> "Excellent — very hard to guess or crack."
        }

        return PasswordStrengthReport(
            level = level,
            score = clampedScore,
            hasMinLength = hasMinLength,
            hasUppercase = hasUppercase,
            hasLowercase = hasLowercase,
            hasDigit = hasDigit,
            hasSymbol = hasSymbol,
            isCommonPattern = isCommonPattern,
            containsUsername = containsUsername,
            feedback = feedback,
        )
    }

    /**
     * Enforces strong passwords on new account creation and password updates.
     * Returns null when valid, or an actionable user-facing error message.
     */
    fun validateNewPassword(password: String, username: String = ""): String? {
        if (password.length > 64) return "Password must be 64 characters or fewer."
        val report = evaluatePasswordStrength(password, username)
        return when {
            !report.hasMinLength -> "Password must be at least 8 characters."
            !report.hasUppercase && !report.hasLowercase -> "Include alphabets (A–Z or a–z) in your password."
            !report.hasDigit -> "Include at least one number (0–9) in your password."
            report.containsUsername -> "Password cannot contain your username."
            report.isCommonPattern -> "This password is too easy to guess. Mix letters, numbers, and symbols."
            report.level == PasswordStrengthLevel.WEAK -> report.feedback
            else -> null
        }
    }

    /**
     * Stretches the user's password/PIN with PBKDF2-HMAC-SHA256 salted by the normalized
     * lowercase username before sending to Supabase RPC (which additionally applies per-user
     * bcrypt hashing via pgcrypto). Plain-text passwords are never stored or persisted.
     */
    fun derivePinDigest(normalizedUsername: String, secret: String): String {
        val salt = "monogram:pin:v1:$normalizedUsername".toByteArray(StandardCharsets.UTF_8)
        return derivePbkdf2Hex(secret, salt)
    }

    fun derivePasskeyDigest(userId: String, type: PasskeyType, secret: String): String {
        val salt = "monogram:passkey:v1:$userId:${type.name}".toByteArray(StandardCharsets.UTF_8)
        return derivePbkdf2Hex(secret, salt)
    }

    fun verifyPasskeyDigest(
        userId: String,
        type: PasskeyType,
        candidateSecret: String,
        storedDigestHex: String,
    ): Boolean {
        if (storedDigestHex.isBlank() || candidateSecret.isBlank()) return false
        val computed = derivePasskeyDigest(userId, type, candidateSecret)
        return MessageDigest.isEqual(
            computed.toByteArray(StandardCharsets.UTF_8),
            storedDigestHex.toByteArray(StandardCharsets.UTF_8),
        )
    }

    private fun derivePbkdf2Hex(secret: String, salt: ByteArray): String {
        val spec = PBEKeySpec(secret.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val encoded = factory.generateSecret(spec).encoded
            encoded.joinToString(separator = "") { byte -> "%02x".format(byte) }
        } finally {
            spec.clearPassword()
        }
    }

    private fun containsSequentialChars(lower: String): Boolean {
        if (lower.length < 4) return false
        var ascRun = 1
        var descRun = 1
        for (i in 1 until lower.length) {
            val prev = lower[i - 1]
            val curr = lower[i]
            if (curr.isLetterOrDigit() && prev.isLetterOrDigit()) {
                ascRun = if (curr.code == prev.code + 1) ascRun + 1 else 1
                descRun = if (curr.code == prev.code - 1) descRun + 1 else 1
                if (ascRun >= 4 || descRun >= 4) return true
            } else {
                ascRun = 1
                descRun = 1
            }
        }
        return false
    }
}
