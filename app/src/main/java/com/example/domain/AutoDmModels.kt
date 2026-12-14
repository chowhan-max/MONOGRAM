package com.example.domain

import java.nio.charset.StandardCharsets

enum class AutoDmTriggerMode(val wireValue: String, val label: String) {
    SPECIFIC_KEYWORD("keyword", "Specific Keyword"),
    ANY_COMMENT("any", "Any Comment");

    companion object {
        fun fromWire(value: String?): AutoDmTriggerMode =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) }
                ?: SPECIFIC_KEYWORD
    }
}

data class AutoDmRule(
    val postId: String = "",
    val enabled: Boolean = false,
    val triggerMode: AutoDmTriggerMode = AutoDmTriggerMode.SPECIFIC_KEYWORD,
    val keywords: String = "",
    val dmMessage: String = "",
    val ctaLabel: String = "",
    val ctaUrl: String = "",
    val requireFollower: Boolean = true,
    val publicReplyEnabled: Boolean = false,
    val publicReplyText: String = "Sent to your DMs!",
    val sentCount: Int = 0,
    val updatedAtMs: Long = 0L,
) {
    val parsedKeywords: List<String>
        get() = AutoDmMatcher.parseKeywords(keywords)

    val effectiveCtaLabel: String
        get() = ctaLabel.trim().ifBlank { "Open Resource" }

    val normalizedCtaUrl: String
        get() = AutoDmMessageCodec.normalizeActionUrl(ctaUrl)

    val isConfigured: Boolean
        get() = enabled &&
            (dmMessage.trim().isNotEmpty() || normalizedCtaUrl.isNotEmpty()) &&
            (triggerMode == AutoDmTriggerMode.ANY_COMMENT || parsedKeywords.isNotEmpty())
}

data class AutoDmMessagePayload(
    val postId: String,
    val creatorUsername: String,
    val message: String,
    val ctaLabel: String = "",
    val ctaUrl: String = "",
    val isFollowPrompt: Boolean = false,
)

sealed interface AutoDmTriggerOutcome {
    data object None : AutoDmTriggerOutcome

    data class AlreadySent(
        val postId: String,
        val creatorUsername: String,
    ) : AutoDmTriggerOutcome

    data class FollowRequired(
        val postId: String,
        val creatorId: String,
        val creatorUsername: String,
        val commentBody: String,
    ) : AutoDmTriggerOutcome

    data class Delivered(
        val postId: String,
        val creatorId: String,
        val creatorUsername: String,
        val dmMessageId: String,
        val dmBody: String,
        val publicReplyComment: CommentItem? = null,
    ) : AutoDmTriggerOutcome
}

data class CommentSubmissionResult(
    val comment: CommentItem,
    val autoDmOutcome: AutoDmTriggerOutcome = AutoDmTriggerOutcome.None,
)

object AutoDmMatcher {

    fun parseKeywords(raw: String): List<String> =
        raw.split(',', '\n', ';')
            .map { it.trim().lowercase() }
            .filter { it.isNotBlank() }
            .distinct()

    fun matchesComment(rule: AutoDmRule?, commentBody: String): Boolean {
        if (rule == null || !rule.enabled) return false
        val cleanComment = commentBody.trim()
        if (cleanComment.isEmpty()) return false
        if (rule.dmMessage.trim().isEmpty() && rule.normalizedCtaUrl.isEmpty()) return false

        return when (rule.triggerMode) {
            AutoDmTriggerMode.ANY_COMMENT -> true
            AutoDmTriggerMode.SPECIFIC_KEYWORD -> {
                val keywords = parseKeywords(rule.keywords)
                if (keywords.isEmpty()) return false
                keywords.any { keyword -> containsKeywordMatch(cleanComment, keyword) }
            }
        }
    }

    fun canTriggerForUser(
        rule: AutoDmRule?,
        creatorUserId: String,
        commenterUserId: String,
        alreadyDelivered: Boolean,
    ): Boolean {
        if (rule == null || !rule.enabled) return false
        if (creatorUserId.isBlank() || commenterUserId.isBlank()) return false
        if (creatorUserId == commenterUserId) return false
        if (alreadyDelivered) return false
        return true
    }

    private fun containsKeywordMatch(comment: String, keywordLower: String): Boolean {
        val hasOnlyWordCharsOrSpaces = keywordLower.all {
            it.isLetterOrDigit() || it == '_' || it.isWhitespace()
        }
        return if (hasOnlyWordCharsOrSpaces) {
            val escaped = Regex.escape(keywordLower).replace("\\ ", "\\s+")
            val regex = Regex("""(?:^|[^\p{L}\p{N}_])$escaped(?:$|[^\p{L}\p{N}_])""", RegexOption.IGNORE_CASE)
            regex.containsMatchIn(comment)
        } else {
            comment.contains(keywordLower, ignoreCase = true)
        }
    }
}

object AutoDmMessageCodec {
    private const val PREFIX = "[[MONO_AUTO_DM_V1|"
    private const val SUFFIX = "]]"

    fun encode(payload: AutoDmMessagePayload): String {
        val parts = listOf(
            encodeField(payload.postId),
            encodeField(payload.creatorUsername.trim()),
            encodeField(payload.message.trim()),
            encodeField(payload.ctaLabel.trim()),
            encodeField(normalizeActionUrl(payload.ctaUrl)),
            if (payload.isFollowPrompt) "1" else "0",
        )
        return "$PREFIX${parts.joinToString("|")}$SUFFIX"
    }

    fun decode(rawBody: String?): AutoDmMessagePayload? {
        if (rawBody.isNullOrBlank()) return null
        val trimmed = rawBody.trim()
        if (!trimmed.startsWith(PREFIX) || !trimmed.endsWith(SUFFIX)) return null
        val inner = trimmed.removePrefix(PREFIX).removeSuffix(SUFFIX)
        val parts = inner.split('|')
        if (parts.size < 6) return null
        val postId = decodeField(parts[0]) ?: return null
        val creator = decodeField(parts[1]) ?: return null
        val msg = decodeField(parts[2]) ?: return null
        val ctaLabel = decodeField(parts[3]) ?: ""
        val ctaUrl = decodeField(parts[4]) ?: ""
        val isFollowPrompt = parts[5] == "1"
        return AutoDmMessagePayload(
            postId = postId,
            creatorUsername = creator,
            message = msg,
            ctaLabel = ctaLabel,
            ctaUrl = ctaUrl,
            isFollowPrompt = isFollowPrompt,
        )
    }

    fun isAutoDmMessage(rawBody: String?): Boolean = decode(rawBody) != null

    fun formatInboxPreview(rawBody: String): String {
        val decoded = decode(rawBody) ?: return rawBody
        return if (decoded.isFollowPrompt) {
            "Follow @${decoded.creatorUsername} to unlock Auto DM"
        } else if (decoded.message.isNotBlank()) {
            "Auto DM: ${decoded.message}"
        } else if (decoded.ctaUrl.isNotBlank()) {
            "Auto DM: ${decoded.ctaLabel.ifBlank { "Resource Link" }}"
        } else {
            "Auto DM"
        }
    }

    fun normalizeActionUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return ""
        val lower = trimmed.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("file:") || lower.startsWith("content:") || lower.startsWith("data:")) {
            return ""
        }
        if (lower.startsWith("https://") || lower.startsWith("http://")) {
            return if (trimmed.length > 10 && trimmed.contains('.')) trimmed else ""
        }
        return if (!trimmed.contains("://") && !trimmed.contains(' ') && trimmed.contains('.')) {
            "https://$trimmed"
        } else {
            ""
        }
    }

    private const val B64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    private fun encodeField(value: String): String {
        val bytes = value.toByteArray(StandardCharsets.UTF_8)
        if (bytes.isEmpty()) return ""
        val out = StringBuilder(((bytes.size + 2) / 3) * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val hasB1 = i + 1 < bytes.size
            val b1 = if (hasB1) bytes[i + 1].toInt() and 0xFF else 0
            val hasB2 = i + 2 < bytes.size
            val b2 = if (hasB2) bytes[i + 2].toInt() and 0xFF else 0
            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(B64_ALPHABET[(triple ushr 18) and 0x3F])
            out.append(B64_ALPHABET[(triple ushr 12) and 0x3F])
            if (hasB1) out.append(B64_ALPHABET[(triple ushr 6) and 0x3F])
            if (hasB2) out.append(B64_ALPHABET[triple and 0x3F])
            i += 3
        }
        return out.toString()
    }

    private fun decodeField(encoded: String): String? {
        if (encoded.isEmpty()) return ""
        val reverse = IntArray(128) { -1 }
        B64_ALPHABET.forEachIndexed { idx, ch -> reverse[ch.code] = idx }
        val clean = encoded.trimEnd('=')
        val out = ByteArray((clean.length * 3) / 4)
        var outIdx = 0
        var i = 0
        while (i < clean.length) {
            val c0 = clean[i].code
            val c1 = if (i + 1 < clean.length) clean[i + 1].code else return null
            if (c0 >= 128 || c1 >= 128) return null
            val v0 = reverse[c0]
            val v1 = reverse[c1]
            if (v0 < 0 || v1 < 0) return null
            val v2 = if (i + 2 < clean.length) {
                val code = clean[i + 2].code
                if (code >= 128 || reverse[code] < 0) return null else reverse[code]
            } else -1
            val v3 = if (i + 3 < clean.length) {
                val code = clean[i + 3].code
                if (code >= 128 || reverse[code] < 0) return null else reverse[code]
            } else -1

            out[outIdx++] = ((v0 shl 2) or (v1 ushr 4)).toByte()
            if (v2 >= 0) {
                out[outIdx++] = (((v1 and 0x0F) shl 4) or (v2 ushr 2)).toByte()
            }
            if (v3 >= 0 && v2 >= 0) {
                out[outIdx++] = (((v2 and 0x03) shl 6) or v3).toByte()
            }
            i += 4
        }
        return String(out, 0, outIdx, StandardCharsets.UTF_8)
    }
}
