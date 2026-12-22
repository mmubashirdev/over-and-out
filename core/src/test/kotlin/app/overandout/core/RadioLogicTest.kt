package app.overandout.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class PttStateMachineTest {
    private val ptt = PttStateMachine()

    @Test
    fun `busy lockout blocks until the button is released`() {
        assertEquals(PttState.BLOCKED, ptt.press(channelBusy = true, busyLockout = true, nowMs = 0))
        assertNull("still held", ptt.press(channelBusy = false, busyLockout = true, nowMs = 10))
        assertFalse(ptt.release())
        assertEquals(PttState.TRANSMITTING, ptt.press(channelBusy = false, busyLockout = true, nowMs = 20))
        assertTrue(ptt.release())
    }

    @Test
    fun `without lockout a busy channel can be talked over`() {
        assertEquals(PttState.TRANSMITTING, ptt.press(channelBusy = true, busyLockout = false, nowMs = 0))
    }

    @Test
    fun `the talk limit fires once and needs a release`() {
        ptt.press(channelBusy = false, busyLockout = true, nowMs = 0)
        assertFalse(ptt.checkTimeout(30, 29_999))
        assertTrue(ptt.checkTimeout(30, 30_000))
        assertFalse(ptt.checkTimeout(30, 30_020))
        assertEquals(PttState.TIMED_OUT, ptt.state)
        assertNull(ptt.press(channelBusy = false, busyLockout = true, nowMs = 31_000))
        ptt.release()
        assertEquals(PttState.IDLE, ptt.state)
    }
}

class RoomCipherTest {
    private val packet =
        Packet(id = "A1", srcId = "ALPHA", seqNo = 7, channel = 40, type = PacketType.AUDIO, payload = ByteArray(640) { it.toByte() })
    private val room = RoomCipher("Bravo Cell", "4321")

    @Test
    fun `members with the same name and code understand each other`() {
        val sealed = room.seal(packet)
        assertFalse(sealed.payload.contentEquals(packet.payload))
        assertTrue(sealed.payload.size <= Packet.MAX_WIRE_PAYLOAD)
        val overTheAir = checkNotNull(PacketCodec.decode(PacketCodec.encode(sealed)))
        assertArrayEquals(packet.payload, RoomCipher(" bravo cell ", "4321").open(overTheAir)?.payload)
    }

    @Test
    fun `a relayed packet still opens`() {
        assertArrayEquals(packet.payload, room.open(room.seal(packet).copy(ttl = 1))?.payload)
    }

    @Test
    fun `other rooms and altered packets are rejected`() {
        val sealed = room.seal(packet)
        assertNull(RoomCipher("Bravo Cell", "4322").open(sealed))
        assertNull(RoomCipher("Other", "4321").open(sealed))
        assertNull(room.open(sealed.copy(srcId = "MALLORY")))
        assertNull(room.open(packet.copy(payload = ByteArray(3))))
    }
}

class PeerTableTest {
    private val table = PeerTable("SELF")

    private fun ping(
        src: String,
        presence: Presence = Presence("Bravo", 10_000),
        ttl: Int = Packet.DEFAULT_TTL,
        transport: TransportChannel = TransportChannel.UDP_MESH,
    ) = Packet(
        id = "P1",
        srcId = src,
        seqNo = 1,
        channel = 3,
        type = PacketType.PING,
        ttl = ttl,
        payload = presence.encode(),
        transport = transport,
    )

    @Test
    fun `presence survives the wire`() {
        val here = Presence("ALPHA-1", 30_000, 24.860966, 66.990501)
        assertEquals(here, Presence.decode(here.encode()))
        assertEquals(Presence("Bravo", 0), Presence.decode(Presence("Bravo", 0).encode()))
    }

    @Test
    fun `hostile presence payloads are harmless`() {
        assertNull(Presence.decode(ByteArray(0)))
        assertNull(Presence.decode("no separators".toByteArray()))
        assertNull(Presence.decode(ByteArray(5_000) { '|'.code.toByte() }))
        assertNull(Presence.decode("A|1|999|1".toByteArray())?.latitude)
        assertNull(Presence.decode("A|1|NaN|1".toByteArray())?.latitude)
    }

    @Test
    fun `peers appear with their callsign, go offline and are forgotten`() {
        assertTrue(table.onPacket(ping("B1"), 0))
        assertEquals("Bravo", table.callsignOf("B1"))
        assertEquals(3, table.snapshot(1_000).single().channel)
        assertTrue(table.snapshot(29_000).single().isOnline)
        assertFalse(table.snapshot(31_000).single().isOnline)
        assertTrue(table.snapshot(20 * 60_000L).isEmpty())
    }

    @Test
    fun `a slow heartbeat is not mistaken for absence`() {
        table.onPacket(ping("B1", Presence("Bravo", 60_000)), 0)
        assertTrue(table.snapshot(100_000).single().isOnline)
    }

    @Test
    fun `our own packets are not a peer and relayed peers are marked`() {
        table.onPacket(ping("SELF"), 0)
        table.onPacket(ping("C1", ttl = 3), 0)
        val peer = table.snapshot(0).single()
        assertEquals("C1", peer.peerId)
        assertEquals(TransportChannel.RELAY_PHONE, peer.transport)
    }
}

class RadioSoundsTest {
    private fun VoiceFilter.gainAt(hz: Double): Double {
        val output = (0 until 8_000).map { process(sin(2 * PI * hz * it / RadioSounds.SAMPLE_RATE)) }
        return output.drop(4_000).maxOf { abs(it) }
    }

    @Test
    fun `the voice filter keeps speech and removes rumble and hiss`() {
        assertTrue(VoiceFilter().gainAt(1_000.0) > 0.9)
        assertTrue(VoiceFilter().gainAt(60.0) < 0.1)
        assertTrue(VoiceFilter().gainAt(7_000.0) < 0.25)
    }

    @Test
    fun `cues are short, audible and start and end without a click`() {
        listOf(RadioSounds.keyUp, RadioSounds.roger, RadioSounds.blocked, RadioSounds.timeOut).forEach { cue ->
            assertTrue(cue.size < RadioSounds.SAMPLE_RATE)
            assertTrue(cue.maxOf { abs(it.toInt()) } > 10_000)
            assertTrue(abs(cue.first().toInt()) < 500 && abs(cue.last().toInt()) < 500)
        }
    }
}

class MissionPresetTest {
    @Test
    fun `presets keep identity and connections`() {
        val mine = RadioSettings(callsign = "ALPHA", channel = 4, loraAddress = "00:11", shareLocation = true)
        MissionPreset.entries.forEach { preset ->
            val applied = preset.applyTo(mine)
            assertEquals("ALPHA", applied.callsign)
            assertEquals("00:11", applied.loraAddress)
            assertTrue(applied.shareLocation)
            assertEquals(preset, MissionPreset.byId(applied.missionProfileId))
        }
        assertEquals(1, MissionPreset.EMERGENCY.applyTo(mine).channel)
        assertTrue(MissionPreset.SILENT.applyTo(mine).silentMode)
        assertFalse(MissionPreset.CAMPUS.applyTo(MissionPreset.SILENT.applyTo(mine)).silentMode)
        assertNotEquals(mine, MissionPreset.SECURITY.applyTo(mine))
    }

    @Test
    fun `callsigns are cleaned before they go on the air`() {
        assertEquals("Al-1 x", RadioSettings.cleanCallsign(" Al|-1\n x"))
        assertFalse(RadioSettings.isValidCallsign("ab"))
        assertTrue(RadioSettings.isValidCallsign("abc"))
    }
}
