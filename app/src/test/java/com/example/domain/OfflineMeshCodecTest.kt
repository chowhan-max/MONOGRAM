package com.example.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets

class OfflineMeshCodecTest {

    @Test
    fun endpointIdentity_roundTripsHostAndPeerMetadataCleanly() {
        val identity = MeshEndpointIdentity(
            username = "alex_dev",
            roomName = "Campus Quad Drop",
            roomCode = "QUAD01",
            isHost = true,
        )
        val encoded = MeshPacketCodec.encodeEndpointName(identity)
        val decoded = MeshPacketCodec.decodeEndpointName(encoded)

        assertEquals("alex_dev", decoded.username)
        assertEquals("Campus Quad Drop", decoded.roomName)
        assertEquals("QUAD01", decoded.roomCode)
        assertTrue(decoded.isHost)
    }

    @Test
    fun wirePacket_encryptsTextWithRoomKeyAndDecryptsIdentically() {
        val roomCode = MeshPacketCodec.deriveRoomCode("Train Car 4")
        val original = MeshWirePacket(
            id = "pkt-101",
            type = MeshMessageType.TEXT,
            senderId = "u1",
            senderUsername = "sam",
            body = "Zero signal in tunnel, mesh works!",
            ttl = MeshWirePacket.MAX_TTL,
            hopCount = 0,
            timestampMs = 1730000000000L,
        )

        val wireBytes = MeshPacketCodec.encodePacket(original, roomCode)
        val wireText = String(wireBytes, StandardCharsets.UTF_8)

        // Ensure plaintext body is encrypted on the wire
        assertFalse(wireText.contains("Zero signal"))

        val decoded = MeshPacketCodec.decodePacket(wireBytes, roomCode)
        assertNotNull(decoded)
        assertEquals(original.id, decoded!!.id)
        assertEquals(original.senderUsername, decoded.senderUsername)
        assertEquals(original.body, decoded.body)
        assertEquals(MeshWirePacket.MAX_TTL, decoded.ttl)

        // Wrong room code cannot decrypt body to original plaintext
        val wrongRoomDecoded = MeshPacketCodec.decodePacket(wireBytes, "WRONG9")
        assertNotNull(wrongRoomDecoded)
        assertFalse(wrongRoomDecoded!!.body == original.body)
    }

    @Test
    fun relayPacket_decrementsTtlIncrementsHopAndSkipsNonText() {
        val textPkt = MeshWirePacket(
            id = "pkt-202",
            type = MeshMessageType.TEXT,
            senderId = "u2",
            senderUsername = "riya",
            body = "Relay hop test",
            ttl = 2,
            hopCount = 0,
        )
        val hop1 = MeshPacketCodec.prepareRelayPacket(textPkt)
        assertNotNull(hop1)
        assertEquals(1, hop1!!.ttl)
        assertEquals(1, hop1.hopCount)

        val hop2 = MeshPacketCodec.prepareRelayPacket(hop1)
        assertNotNull(hop2)
        assertEquals(0, hop2!!.ttl)
        assertEquals(2, hop2.hopCount)

        // TTL exhausted stops relaying
        assertNull(MeshPacketCodec.prepareRelayPacket(hop2))

        // Photo payloads are 1-hop direct only
        val photoPkt = textPkt.copy(type = MeshMessageType.PHOTO, filePayloadId = 999L)
        assertNull(MeshPacketCodec.prepareRelayPacket(photoPkt))
    }
}
