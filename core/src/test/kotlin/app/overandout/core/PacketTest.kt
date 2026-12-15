package app.overandout.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketTest {

    private fun packet(
        id: String = "AAAABBBB",
        srcId: String = "SRC00001",
        seqNo: Int = 1,
        type: PacketType = PacketType.PING,
        payload: ByteArray = ByteArray(0),
    ) = Packet(id = id, srcId = srcId, seqNo = seqNo, channel = 1, type = type, payload = payload)

    // ── Constants ───────────────────────────────────────────────────────────

    @Test
    fun `DEFAULT_TTL is 4`() {
        assertEquals(4, Packet.DEFAULT_TTL)
    }

    @Test
    fun `MAX_PAYLOAD_BYTES is 480`() {
        assertEquals(480, Packet.MAX_PAYLOAD_BYTES)
    }

    @Test
    fun `MAGIC constant is 0x4F4F`() {
        assertEquals(0x4F4F.toShort(), Packet.MAGIC)
    }

    @Test
    fun `VERSION constant is 1`() {
        assertEquals(1.toByte(), Packet.VERSION)
    }

    // ── Default parameter values ─────────────────────────────────────────────

    @Test
    fun `default TTL equals DEFAULT_TTL`() {
        assertEquals(Packet.DEFAULT_TTL, packet().ttl)
    }

    @Test
    fun `default payload is empty`() {
        assertEquals(0, packet().payload.size)
    }

    @Test
    fun `default transport is NONE`() {
        assertEquals(TransportChannel.NONE, packet().transport)
    }

    @Test
    fun `default rssi is null`() {
        assertEquals(null, packet().rssi)
    }

    // ── equals — identity on id + srcId + seqNo ─────────────────────────────

    @Test
    fun `two packets with same id srcId seqNo are equal`() {
        val a = packet(id = "ID000001", srcId = "SRC00001", seqNo = 7)
        val b = packet(id = "ID000001", srcId = "SRC00001", seqNo = 7)
        assertEquals(a, b)
    }

    @Test
    fun `packets with different seqNo are not equal`() {
        val a = packet(seqNo = 1)
        val b = packet(seqNo = 2)
        assertNotEquals(a, b)
    }

    @Test
    fun `packets with different id are not equal`() {
        val a = packet(id = "AAAAAAAA")
        val b = packet(id = "BBBBBBBB")
        assertNotEquals(a, b)
    }

    @Test
    fun `packets with different srcId are not equal`() {
        val a = packet(srcId = "SRCA0001")
        val b = packet(srcId = "SRCB0001")
        assertNotEquals(a, b)
    }

    @Test
    fun `packet equals itself`() {
        val p = packet()
        assertEquals(p, p)
    }

    @Test
    fun `packet does not equal null`() {
        assertFalse(packet().equals(null))
    }

    @Test
    fun `packet does not equal a different type`() {
        assertFalse(packet().equals("not a packet"))
    }

    @Test
    fun `equal packets have equal hashCode`() {
        val a = packet(id = "IDFIXED1", srcId = "SRC00001", seqNo = 42)
        val b = packet(id = "IDFIXED1", srcId = "SRC00001", seqNo = 42)
        assertEquals(a.hashCode(), b.hashCode())
    }

    // ── Payload does not affect equality ────────────────────────────────────

    @Test
    fun `two packets with same id+srcId+seqNo but different payloads are equal`() {
        val a = packet(payload = byteArrayOf(0x01, 0x02))
        val b = packet(payload = byteArrayOf(0x03, 0x04))
        assertEquals(a, b)
    }

    // ── copy preserves fields ────────────────────────────────────────────────

    @Test
    fun `copy with new ttl produces packet with updated ttl`() {
        val original = packet()
        val copied = original.copy(ttl = 1)
        assertEquals(1, copied.ttl)
        assertEquals(original.id, copied.id)
    }
}
