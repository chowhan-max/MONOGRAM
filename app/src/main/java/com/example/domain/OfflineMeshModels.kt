package com.example.domain

import java.nio.charset.StandardCharsets
import java.util.Locale

enum class MeshRole {
    IDLE,
    HOSTING,
    DISCOVERING,
    JOINED,
}

enum class MeshPeerStatus {
    DISCOVERED,
    CONNECTING,
    CONNECTED,
}

data class MeshPeer(
    val endpointId: String,
    val username: String,
    val roomName: String,
    val roomCode: String,
    val isHost: Boolean,
    val status: MeshPeerStatus,
    val connectedAtMs: Long = 0L,
)

enum class MeshMessageType {
    TEXT,
    PHOTO,
    VOICE_NOTE,
    SYSTEM,
    ;

    companion object {
        fun fromWire(raw: String?): MeshMessageType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TEXT
    }
}

data class MeshMessage(
    val id: String,
    val senderId: String,
    val senderUsername: String,
    val type: MeshMessageType,
    val text: String = "",
    val localMediaPath: String? = null,
    val durationMs: Long = 0L,
    val timestampMs: Long = System.currentTimeMillis(),
    val isMine: Boolean = false,
    val hopCount: Int = 0,
    val transferProgress: Float? = null,
    val payloadId: Long? = null,
)

data class MeshWirePacket(
    val id: String,
    val type: MeshMessageType,
    val senderId: String,
    val senderUsername: String,
    val body: String,
    val ttl: Int = MAX_TTL,
    val hopCount: Int = 0,
    val filePayloadId: Long = 0L,
    val durationMs: Long = 0L,
    val fileExtension: String = "",
    val timestampMs: Long = System.currentTimeMillis(),
) {
    companion object {
        const val MAX_TTL = 2
    }
}

data class MeshEndpointIdentity(
    val username: String,
    val roomName: String,
    val roomCode: String,
    val isHost: Boolean,
)

data class OfflineMeshUiState(
    val role: MeshRole = MeshRole.IDLE,
    val isHardwareAvailable: Boolean = true,
    val hardwareStatusNote: String? = null,
    val hasRequiredPermissions: Boolean = false,
    val activeRoomName: String = "",
    val activeRoomCode: String = "",
    val isAdvertising: Boolean = false,
    val isDiscovering: Boolean = false,
    val peers: List<MeshPeer> = emptyList(),
    val messages: List<MeshMessage> = emptyList(),
    val errorMessage: String? = null,
    val statusBanner: String? = null,
) {
    val isInRoom: Boolean
        get() = role == MeshRole.HOSTING || role == MeshRole.JOINED

    val connectedPeers: List<MeshPeer>
        get() = peers.filter { it.status == MeshPeerStatus.CONNECTED }

    val discoveredRooms: List<MeshPeer>
        get() = peers.filter { it.status != MeshPeerStatus.CONNECTED }
}

/**
 * Pure Kotlin wire codec & room-key E2EE layer for Offline Mesh Mode.
 * Uses URL-safe Base64 field framing and [E2eeCryptoEngine] AES-256-GCM encryption
 * so payloads remain compact, tamper-evident, and testable on pure JVM.
 */
object MeshPacketCodec {
    private const val WIRE_VERSION = "MGMESH1"
    private const val ENDPOINT_PREFIX = "MG1"

    fun sanitizeRoomName(raw: String): String {
        val cleaned = raw.trim().replace("|", " ").replace("\n", " ").replace("\r", " ")
        return cleaned.take(36).ifBlank { "Local Drop Room" }
    }

    fun deriveRoomCode(roomName: String): String {
        val clean = sanitizeRoomName(roomName).lowercase(Locale.US)
        val hash = clean.hashCode().toUInt().toString(36).uppercase(Locale.US)
        return hash.padStart(6, '0').take(6)
    }

    fun roomE2eeGroupId(roomCode: String): String =
        "offline-mesh:${roomCode.trim().uppercase(Locale.US).ifBlank { "LOCAL0" }}"

    fun encodeEndpointName(identity: MeshEndpointIdentity): String {
        val safeUser = identity.username.trim().replace("|", "_").take(24).ifBlank { "user" }
        val safeRoom = sanitizeRoomName(identity.roomName)
        val safeCode = identity.roomCode.trim().uppercase(Locale.US).replace("|", "").take(10)
            .ifBlank { deriveRoomCode(safeRoom) }
        val hostFlag = if (identity.isHost) "H" else "P"
        return "$ENDPOINT_PREFIX|$hostFlag|$safeCode|$safeUser|$safeRoom"
    }

    fun decodeEndpointName(raw: String): MeshEndpointIdentity {
        val parts = raw.split("|", limit = 5)
        if (parts.size == 5 && parts[0] == ENDPOINT_PREFIX) {
            val isHost = parts[1] == "H"
            val roomCode = parts[2].ifBlank { deriveRoomCode(parts[4]) }
            val username = parts[3].ifBlank { "nearby_user" }
            val roomName = sanitizeRoomName(parts[4])
            return MeshEndpointIdentity(
                username = username,
                roomName = roomName,
                roomCode = roomCode,
                isHost = isHost,
            )
        }
        val fallbackName = raw.trim().take(24).ifBlank { "nearby_user" }
        return MeshEndpointIdentity(
            username = fallbackName,
            roomName = "$fallbackName's Room",
            roomCode = deriveRoomCode(fallbackName),
            isHost = true,
        )
    }

    fun encodePacket(packet: MeshWirePacket, roomCode: String): ByteArray {
        val encryptedBody = if (packet.body.isNotEmpty() && packet.type != MeshMessageType.SYSTEM) {
            E2eeCryptoEngine.encryptGroupText(
                plaintext = packet.body,
                groupId = roomE2eeGroupId(roomCode),
            )
        } else {
            packet.body
        }
        val fields = listOf(
            WIRE_VERSION,
            b64(packet.id),
            packet.type.name,
            b64(packet.senderId),
            b64(packet.senderUsername),
            b64(encryptedBody),
            packet.ttl.coerceIn(0, MeshWirePacket.MAX_TTL).toString(),
            packet.hopCount.coerceAtLeast(0).toString(),
            packet.filePayloadId.toString(),
            packet.durationMs.coerceAtLeast(0L).toString(),
            b64(packet.fileExtension),
            packet.timestampMs.toString(),
        )
        return fields.joinToString(separator = "|").toByteArray(StandardCharsets.UTF_8)
    }

    fun decodePacket(bytes: ByteArray, roomCode: String): MeshWirePacket? {
        if (bytes.isEmpty()) return null
        return runCatching {
            val raw = String(bytes, StandardCharsets.UTF_8)
            val parts = raw.split("|")
            if (parts.size < 12 || parts[0] != WIRE_VERSION) return null
            val id = unb64(parts[1])
            if (id.isBlank()) return null
            val type = MeshMessageType.fromWire(parts[2])
            val senderId = unb64(parts[3])
            val senderUsername = unb64(parts[4]).ifBlank { "nearby" }
            val rawBody = unb64(parts[5])
            val decryptedBody = if (rawBody.isNotEmpty() && type != MeshMessageType.SYSTEM) {
                E2eeCryptoEngine.decryptGroupText(
                    payload = rawBody,
                    groupId = roomE2eeGroupId(roomCode),
                )
            } else {
                rawBody
            }
            MeshWirePacket(
                id = id,
                type = type,
                senderId = senderId,
                senderUsername = senderUsername,
                body = decryptedBody,
                ttl = parts[6].toIntOrNull()?.coerceIn(0, MeshWirePacket.MAX_TTL) ?: 0,
                hopCount = parts[7].toIntOrNull()?.coerceAtLeast(0) ?: 0,
                filePayloadId = parts[8].toLongOrNull() ?: 0L,
                durationMs = parts[9].toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
                fileExtension = unb64(parts[10]),
                timestampMs = parts[11].toLongOrNull() ?: System.currentTimeMillis(),
            )
        }.getOrNull()
    }

    fun prepareRelayPacket(packet: MeshWirePacket): MeshWirePacket? {
        if (packet.ttl <= 0) return null
        // Only relay text/system messages across hops to keep local radio airtime fast
        if (packet.type != MeshMessageType.TEXT) return null
        return packet.copy(
            ttl = (packet.ttl - 1).coerceAtLeast(0),
            hopCount = packet.hopCount + 1,
        )
    }

    private fun b64(text: String): String =
        Base64UrlCodec.encode(text.toByteArray(StandardCharsets.UTF_8))

    private fun unb64(encoded: String): String =
        if (encoded.isEmpty()) "" else String(Base64UrlCodec.decode(encoded), StandardCharsets.UTF_8)
}
