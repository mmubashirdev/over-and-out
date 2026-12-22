package app.overandout.radio.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomChannelsTest {
    @Test
    fun `squad channels pass through unchanged`() {
        for (ch in 1..11) {
            assertEquals(ch, RoomChannels.squadWireChannel(ch))
            assertTrue(RoomChannels.isSquadChannel(ch))
        }
    }

    @Test
    fun `guard channel is channel 1`() {
        assertEquals(1, RoomChannels.GUARD_CHANNEL)
        assertFalse(RoomChannels.isRoomChannel(1))
    }

    @Test
    fun `room wire channels always land in 16-255`() {
        for (code in listOf(0, 1, 42, 999, 4321, 9999)) {
            val wire = RoomChannels.roomWireChannel(code)
            assertTrue("code $code → $wire", wire in 16..255)
            assertTrue(RoomChannels.isRoomChannel(wire))
        }
    }

    @Test
    fun `same code always maps to same channel`() {
        assertEquals(
            RoomChannels.roomWireChannel(1234),
            RoomChannels.roomWireChannel(1234),
        )
    }

    @Test
    fun `codes wrap modulo room range`() {
        // 240 and 0 collide by design (documented trade-off)
        assertEquals(
            RoomChannels.roomWireChannel(0),
            RoomChannels.roomWireChannel(240),
        )
    }

    @Test
    fun `room channels never collide with squad channels`() {
        for (code in 0..9999 step 37) {
            assertFalse(RoomChannels.isSquadChannel(RoomChannels.roomWireChannel(code)))
        }
    }

    @Test
    fun `displayName prefers room name then guard then squad`() {
        assertEquals("My Room", RoomChannels.displayName(200, roomName = "My Room"))
        assertEquals("GUARD", RoomChannels.displayName(1))
        assertEquals("CH 07", RoomChannels.displayName(7))
        assertEquals("ROOM", RoomChannels.displayName(200))
    }
}
