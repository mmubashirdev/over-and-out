package app.overandout.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PacketCodecTest {
    private fun minimalPacket(
        id: String = "ABCD1234",
        srcId: String = "SRC00001",
        seqNo: Int = 0,
        channel: Int = 1,
        type: PacketType = PacketType.PING,
        ttl: Int = Packet.DEFAULT_TTL,
        payload: ByteArray = ByteArray(0),
    ) = Packet(
        id = id,
        srcId = srcId,
        seqNo = seqNo,
        channel = channel,
        type = type,
        ttl = ttl,
        payload = payload,
    )

    // ── Round-trip ──────────────────────────────────────────────────────────

    @Test
    fun `encode then decode returns equivalent packet`() {
        val original = minimalPacket()
        val decoded = PacketCodec.decode(PacketCodec.encode(original))!!
        assertEquals(original.id, decoded.id)
        assertEquals(original.srcId, decoded.srcId)
        assertEquals(original.seqNo, decoded.seqNo)
        assertEquals(original.channel, decoded.channel)
        assertEquals(original.type, decoded.type)
        assertEquals(original.ttl, decoded.ttl)
    }

    @Test
    fun `round-trip preserves non-empty payload`() {
        val payload = byteArrayOf(0x01, 0x7F, 0xFF.toByte(), 0x00)
        val pkt = minimalPacket(payload = payload)
        val decoded = PacketCodec.decode(PacketCodec.encode(pkt))!!
        assertArrayEquals(payload, decoded.payload)
    }

    @Test
    fun `round-trip preserves all PacketType values`() {
        PacketType.entries.forEach { type ->
            val pkt = minimalPacket(type = type)
            val decoded = PacketCodec.decode(PacketCodec.encode(pkt))!!
            assertEquals(type, decoded.type)
        }
    }

    @Test
    fun `round-trip preserves max-payload packet`() {
        val payload = ByteArray(Packet.MAX_PAYLOAD_BYTES) { it.toByte() }
        val pkt = minimalPacket(payload = payload)
        val decoded = PacketCodec.decode(PacketCodec.encode(pkt))!!
        assertArrayEquals(payload, decoded.payload)
        assertEquals(Packet.MAX_PAYLOAD_BYTES, decoded.payload.size)
    }

    @Test
    fun `round-trip preserves TTL values including 1 and max`() {
        listOf(1, 2, Packet.DEFAULT_TTL, 255).forEach { ttl ->
            val pkt = minimalPacket(ttl = ttl)
            val decoded = PacketCodec.decode(PacketCodec.encode(pkt))!!
            assertEquals(ttl, decoded.ttl)
        }
    }

    @Test
    fun `round-trip preserves all channels 1 to 11`() {
        (1..11).forEach { ch ->
            val pkt = minimalPacket(channel = ch)
            val decoded = PacketCodec.decode(PacketCodec.encode(pkt))!!
            assertEquals(ch, decoded.channel)
        }
    }

    @Test
    fun `round-trip preserves max Int seqNo`() {
        val pkt = minimalPacket(seqNo = Int.MAX_VALUE)
        val decoded = PacketCodec.decode(PacketCodec.encode(pkt))!!
        assertEquals(Int.MAX_VALUE, decoded.seqNo)
    }

    // ── id / srcId string field truncation ──────────────────────────────────

    @Test
    fun `id longer than 8 chars is truncated to 8 on decode`() {
        // The wire format stores exactly 8 bytes for id; longer strings are
        // silently truncated by putFixedString.
        val pkt = minimalPacket(id = "TOOLONGID")
        val decoded = PacketCodec.decode(PacketCodec.encode(pkt))!!
        assertEquals("TOOLONGI", decoded.id)
    }

    @Test
    fun `short id is padded and trimmed correctly`() {
        val pkt = minimalPacket(id = "AB")
        val decoded = PacketCodec.decode(PacketCodec.encode(pkt))!!
        assertEquals("AB", decoded.id)
    }

    // ── Reject malformed bytes ───────────────────────────────────────────────

    @Test
    fun `decode returns null for empty input`() {
        assertNull(PacketCodec.decode(ByteArray(0)))
    }

    @Test
    fun `decode returns null for input shorter than header`() {
        assertNull(PacketCodec.decode(ByteArray(29)))
    }

    @Test
    fun `decode returns null when magic bytes are wrong`() {
        val bytes = PacketCodec.encode(minimalPacket())
        bytes[0] = 0x00 // corrupt magic
        assertNull(PacketCodec.decode(bytes))
    }

    @Test
    fun `decode returns null when version byte is wrong`() {
        val bytes = PacketCodec.encode(minimalPacket())
        bytes[2] = 0xFF.toByte() // corrupt version
        assertNull(PacketCodec.decode(bytes))
    }

    @Test
    fun `decode returns null when payload length exceeds remaining bytes`() {
        val bytes = PacketCodec.encode(minimalPacket())
        // Overwrite payload length field (offset 26, 4 bytes LE) with a huge value
        bytes[26] = 0xFF.toByte()
        bytes[27] = 0xFF.toByte()
        assertNull(PacketCodec.decode(bytes))
    }

    // ── Wire format constants ────────────────────────────────────────────────

    @Test
    fun `encoded packet starts with magic 0x4F4F little-endian`() {
        val bytes = PacketCodec.encode(minimalPacket())
        // Little-endian short 0x4F4F: low byte = 0x4F, high byte = 0x4F
        assertEquals(0x4F.toByte(), bytes[0])
        assertEquals(0x4F.toByte(), bytes[1])
    }

    @Test
    fun `encoded packet version byte is 1`() {
        val bytes = PacketCodec.encode(minimalPacket())
        assertEquals(1.toByte(), bytes[2])
    }

    @Test
    fun `header size is 30 bytes for empty payload`() {
        val bytes = PacketCodec.encode(minimalPacket())
        assertEquals(30, bytes.size)
    }
}
