package app.overandout.radio.data.transport

import app.overandout.core.Packet
import app.overandout.core.PacketCodec
import app.overandout.core.PacketType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * Covers the Wi-Fi Direct socket framing contract: every write must be
 * [4-byte big-endian length][PacketCodec payload] to match the reader in
 * WifiDirectTransport.handleSocket.
 */
class WifiDirectFramingTest {
    private fun decodeLength(frame: ByteArray): Int =
        ((frame[0].toInt() and 0xFF) shl 24) or
            ((frame[1].toInt() and 0xFF) shl 16) or
            ((frame[2].toInt() and 0xFF) shl 8) or
            (frame[3].toInt() and 0xFF)

    @Test
    fun `framePacket prefixes payload with big-endian length`() {
        val payload = byteArrayOf(1, 2, 3, 4, 5)
        val frame = WifiDirectTransport.framePacket(payload)

        assertEquals(4 + payload.size, frame.size)
        assertEquals(payload.size, decodeLength(frame))
        assertArrayEquals(payload, frame.copyOfRange(4, frame.size))
    }

    @Test
    fun `framed audio packet round-trips through PacketCodec`() {
        val pkt =
            Packet(
                id = "AUD00001",
                srcId = "PHONE001",
                seqNo = 7,
                channel = 3,
                type = PacketType.AUDIO,
                ttl = Packet.DEFAULT_TTL,
                payload = ByteArray(640) { (it % 251).toByte() },
            )
        val payload = PacketCodec.encode(pkt)
        val frame = WifiDirectTransport.framePacket(payload)

        // Simulate the reader side: strip the 4-byte length header, decode body
        val body = frame.copyOfRange(4, frame.size)
        val decoded = PacketCodec.decode(body)

        assertNotNull(decoded)
        decoded!!
        assertEquals(pkt.id, decoded.id)
        assertEquals(pkt.srcId, decoded.srcId)
        assertEquals(pkt.seqNo, decoded.seqNo)
        assertEquals(PacketType.AUDIO, decoded.type)
        assertArrayEquals(pkt.payload, decoded.payload)
    }

    @Test
    fun `framePacket handles empty payload`() {
        val frame = WifiDirectTransport.framePacket(ByteArray(0))
        assertEquals(4, frame.size)
        assertEquals(0, decodeLength(frame))
    }
}
