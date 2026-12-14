package com.example.domain

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.os.Build
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Codec for Offline QR & NFC Nearby Handshake Drops (`monogram://handshake?...`).
 * Carries optional ECDH P-256 public key (`pk=`) so nearby QR scans & NFC taps
 * automatically verify End-to-End Encryption identity keys.
 */
object HandshakeCodec {
    const val SCHEME = "monogram"
    const val HOST = "handshake"

    fun buildUri(payload: HandshakePayload): String {
        val sb = StringBuilder("$SCHEME://$HOST?")
        sb.append("type=").append(encode(payload.type.wireValue))
        sb.append("&id=").append(encode(payload.targetId.trim()))
        sb.append("&name=").append(encode(payload.label.trim().take(48)))
        if (payload.expiresAtMs != null && payload.expiresAtMs > 0L) {
            sb.append("&expires=").append(payload.expiresAtMs)
        }
        if (!payload.publicKeyB64.isNullOrBlank()) {
            sb.append("&pk=").append(encode(payload.publicKeyB64.trim()))
        }
        return sb.toString()
    }

    fun parseUri(raw: String): HandshakePayload? {
        val trimmed = raw.trim()
        val prefix = "$SCHEME://$HOST"
        if (!trimmed.startsWith(prefix, ignoreCase = true)) return null
        val query = trimmed.substringAfter("?", missingDelimiterValue = "")
        if (query.isBlank()) return null

        val params = mutableMapOf<String, String>()
        query.split("&").forEach { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0) {
                val key = decode(pair.substring(0, idx)).lowercase()
                val value = decode(pair.substring(idx + 1))
                params[key] = value
            }
        }

        val id = params["id"]?.trim().orEmpty()
        if (id.isBlank()) return null
        val type = HandshakeType.fromWire(params["type"])
        val label = params["name"]?.trim().orEmpty().ifBlank {
            when (type) {
                HandshakeType.GROUP_DROP -> "Event Photo Drop"
                else -> "user"
            }
        }
        val expires = params["expires"]?.toLongOrNull()
        val pubKey = params["pk"]?.trim()?.takeIf { it.isNotBlank() }

        return HandshakePayload(
            type = type,
            targetId = id,
            label = label,
            expiresAtMs = expires,
            publicKeyB64 = pubKey,
        )
    }

    fun generateQrBitmap(
        payloadUri: String,
        sizePx: Int = 640,
        darkCard: Boolean = true,
    ): Bitmap {
        val hints = mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        )
        val bitMatrix = QRCodeWriter().encode(payloadUri, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val width = bitMatrix.width
        val height = bitMatrix.height

        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (darkCard) Color.parseColor("#0B0E17") else Color.WHITE
        }
        canvas.drawRoundRect(
            RectF(0f, 0f, width.toFloat(), height.toFloat()),
            width * 0.08f,
            height * 0.08f,
            bgPaint,
        )

        val modulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = if (darkCard) {
                LinearGradient(
                    0f,
                    0f,
                    width.toFloat(),
                    height.toFloat(),
                    intArrayOf(
                        Color.parseColor("#E0F2FE"),
                        Color.parseColor("#F5F3FF"),
                        Color.parseColor("#FCE7F3"),
                    ),
                    null,
                    Shader.TileMode.CLAMP,
                )
            } else {
                LinearGradient(
                    0f,
                    0f,
                    width.toFloat(),
                    height.toFloat(),
                    intArrayOf(
                        Color.parseColor("#0F172A"),
                        Color.parseColor("#1E1B4B"),
                        Color.parseColor("#0F172A"),
                    ),
                    null,
                    Shader.TileMode.CLAMP,
                )
            }
        }

        // Group individual pixels into clean crisp blocks
        val pixels = IntArray(width * height)
        bmp.getPixels(pixels, 0, width, 0, 0, width, height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                if (bitMatrix[x, y]) {
                    canvas.drawPoint(x.toFloat(), y.toFloat(), modulePaint)
                }
            }
        }
        return bmp
    }

    fun createNdefMessage(payloadUri: String): NdefMessage {
        val uriRecord = NdefRecord.createUri(payloadUri)
        return NdefMessage(arrayOf(uriRecord))
    }

    fun extractUriFromIntent(intent: Intent?): String? {
        if (intent == null) return null

        // 1. Direct deep link (`monogram://handshake?...`)
        intent.dataString?.takeIf { it.startsWith("$SCHEME://$HOST", ignoreCase = true) }?.let {
            return it
        }

        // 2. NFC NDEF message payload
        if (NfcAdapter.ACTION_NDEF_DISCOVERED == intent.action ||
            NfcAdapter.ACTION_TAG_DISCOVERED == intent.action ||
            NfcAdapter.ACTION_TECH_DISCOVERED == intent.action
        ) {
            val rawMsgs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
            }
            rawMsgs?.forEach { msgObj ->
                val ndef = msgObj as? NdefMessage ?: return@forEach
                ndef.records.forEach { record ->
                    val uriFromRecord = record.toUri()?.toString()
                    if (uriFromRecord != null && uriFromRecord.startsWith("$SCHEME://$HOST", ignoreCase = true)) {
                        return uriFromRecord
                    }
                    val payloadText = runCatching {
                        String(record.payload, StandardCharsets.UTF_8)
                    }.getOrNull()
                    if (payloadText != null) {
                        val idx = payloadText.indexOf("$SCHEME://$HOST", ignoreCase = true)
                        if (idx >= 0) {
                            return payloadText.substring(idx).trim()
                        }
                    }
                }
            }
        }
        return null
    }

    private fun encode(raw: String): String =
        URLEncoder.encode(raw, StandardCharsets.UTF_8.name())

    private fun decode(raw: String): String =
        runCatching { URLDecoder.decode(raw, StandardCharsets.UTF_8.name()) }.getOrDefault(raw)
}
