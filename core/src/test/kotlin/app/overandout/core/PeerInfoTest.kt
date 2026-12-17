package app.overandout.core

import org.junit.Assert.assertEquals
import org.junit.Test

class PeerInfoTest {
    private fun peer(rssi: Int?) =
        PeerInfo(
            peerId = "P1",
            callsign = "Alpha",
            rssi = rssi,
        )

    // ── signalBars mapping ──────────────────────────────────────────────────

    @Test
    fun `null RSSI gives 0 bars`() {
        assertEquals(0, peer(null).signalBars)
    }

    @Test
    fun `RSSI minus 49 gives 5 bars`() {
        assertEquals(5, peer(-49).signalBars)
    }

    @Test
    fun `RSSI exactly minus 50 gives 5 bars`() {
        assertEquals(5, peer(-50).signalBars)
    }

    @Test
    fun `RSSI minus 51 gives 4 bars`() {
        assertEquals(4, peer(-51).signalBars)
    }

    @Test
    fun `RSSI exactly minus 60 gives 4 bars`() {
        assertEquals(4, peer(-60).signalBars)
    }

    @Test
    fun `RSSI minus 61 gives 3 bars`() {
        assertEquals(3, peer(-61).signalBars)
    }

    @Test
    fun `RSSI exactly minus 70 gives 3 bars`() {
        assertEquals(3, peer(-70).signalBars)
    }

    @Test
    fun `RSSI minus 71 gives 2 bars`() {
        assertEquals(2, peer(-71).signalBars)
    }

    @Test
    fun `RSSI exactly minus 80 gives 2 bars`() {
        assertEquals(2, peer(-80).signalBars)
    }

    @Test
    fun `RSSI minus 81 gives 1 bar`() {
        assertEquals(1, peer(-81).signalBars)
    }

    @Test
    fun `RSSI exactly minus 90 gives 1 bar`() {
        assertEquals(1, peer(-90).signalBars)
    }

    @Test
    fun `RSSI minus 91 gives 0 bars`() {
        assertEquals(0, peer(-91).signalBars)
    }

    @Test
    fun `RSSI minus 100 gives 0 bars`() {
        assertEquals(0, peer(-100).signalBars)
    }

    @Test
    fun `RSSI 0 gives 5 bars`() {
        // 0 dBm is well above -50
        assertEquals(5, peer(0).signalBars)
    }

    // ── TIMEOUT_MS constant ─────────────────────────────────────────────────

    @Test
    fun `TIMEOUT_MS is 30 seconds`() {
        assertEquals(30_000L, PeerInfo.TIMEOUT_MS)
    }

    // ── default field values ────────────────────────────────────────────────

    @Test
    fun `default transport is NONE`() {
        assertEquals(TransportChannel.NONE, peer(null).transport)
    }

    @Test
    fun `default isOnline is false`() {
        assertEquals(false, peer(null).isOnline)
    }

    @Test
    fun `default channel is 1`() {
        assertEquals(1, peer(null).channel)
    }
}
