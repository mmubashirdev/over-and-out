package app.overandout.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PacketTypeTest {

    // ── Wire byte round-trips ───────────────────────────────────────────────

    @Test
    fun `AUDIO wire byte is 0x01`() {
        assertEquals(0x01.toByte(), PacketType.AUDIO.wire)
    }

    @Test
    fun `PING wire byte is 0x02`() {
        assertEquals(0x02.toByte(), PacketType.PING.wire)
    }

    @Test
    fun `PONG wire byte is 0x03`() {
        assertEquals(0x03.toByte(), PacketType.PONG.wire)
    }

    @Test
    fun `RELAY wire byte is 0x04`() {
        assertEquals(0x04.toByte(), PacketType.RELAY.wire)
    }

    @Test
    fun `EMERGENCY wire byte is 0x05`() {
        assertEquals(0x05.toByte(), PacketType.EMERGENCY.wire)
    }

    @Test
    fun `ACK wire byte is 0x06`() {
        assertEquals(0x06.toByte(), PacketType.ACK.wire)
    }

    // ── fromWire known values ───────────────────────────────────────────────

    @Test
    fun `fromWire returns correct type for every defined wire byte`() {
        PacketType.entries.forEach { expected ->
            assertEquals(expected, PacketType.fromWire(expected.wire))
        }
    }

    // ── fromWire unknown fallback ────────────────────────────────────────────

    @Test
    fun `fromWire returns PING for unknown byte 0x00`() {
        assertEquals(PacketType.PING, PacketType.fromWire(0x00.toByte()))
    }

    @Test
    fun `fromWire returns PING for unknown byte 0xFF`() {
        assertEquals(PacketType.PING, PacketType.fromWire(0xFF.toByte()))
    }

    @Test
    fun `fromWire returns PING for unknown byte 0x20`() {
        assertEquals(PacketType.PING, PacketType.fromWire(0x20.toByte()))
    }

    // ── Enum completeness ───────────────────────────────────────────────────

    @Test
    fun `all 6 packet types are defined`() {
        assertEquals(6, PacketType.entries.size)
    }

    @Test
    fun `all wire bytes are distinct`() {
        val wireBytes = PacketType.entries.map { it.wire }
        assertEquals(wireBytes.size, wireBytes.toSet().size)
    }
}
