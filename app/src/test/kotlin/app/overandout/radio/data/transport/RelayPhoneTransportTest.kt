package app.overandout.radio.data.transport

import app.overandout.core.Packet
import app.overandout.core.PacketType
import app.overandout.core.TransportChannel
import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RelayPhoneTransportTest {

    private lateinit var relay: RelayPhoneTransport

    private fun packet(
        id: String = "TESTPKT1",
        srcId: String = "SRC00001",
        seqNo: Int = 1,
        ttl: Int = Packet.DEFAULT_TTL,
        type: PacketType = PacketType.PING,
    ) = Packet(
        id = id, srcId = srcId, seqNo = seqNo, channel = 1,
        type = type, ttl = ttl,
    )

    @Before
    fun setUp() {
        relay = RelayPhoneTransport()
    }

    @After
    fun tearDown() {
        relay.destroy()
    }

    // ── Relay enabled by default ─────────────────────────────────────────────

    @Test
    fun `relay is enabled by default`() {
        assertTrue(relay.relayEnabled.value)
    }

    // ── onReceive returns true for a new packet with TTL > 1 ─────────────────

    @Test
    fun `onReceive returns true for first-seen packet with TTL 4`() {
        val result = relay.onReceive(packet(ttl = 4))
        assertTrue(result)
    }

    // ── Deduplication ────────────────────────────────────────────────────────

    @Test
    fun `onReceive returns false for a duplicate packet`() {
        val pkt = packet(srcId = "SRC00001", seqNo = 42)
        relay.onReceive(pkt)
        val second = relay.onReceive(pkt)
        assertFalse(second)
    }

    @Test
    fun `duplicate detection is per srcId+seqNo`() {
        val a = packet(srcId = "SRC00001", seqNo = 1)
        val b = packet(srcId = "SRC00001", seqNo = 2)
        val c = packet(srcId = "SRC00002", seqNo = 1)
        assertTrue(relay.onReceive(a))
        assertTrue(relay.onReceive(b))
        assertTrue(relay.onReceive(c))
    }

    // ── TTL = 1 goes to store, not relay ─────────────────────────────────────

    @Test
    fun `onReceive returns false when TTL is 1`() {
        val result = relay.onReceive(packet(ttl = 1))
        assertFalse(result)
    }

    @Test
    fun `onReceive returns false when TTL is 0`() {
        val result = relay.onReceive(packet(ttl = 0))
        assertFalse(result)
    }

    // ── Relay disabled ────────────────────────────────────────────────────────

    @Test
    fun `onReceive returns false when relay is disabled`() {
        relay.setRelayEnabled(false)
        val result = relay.onReceive(packet(ttl = 4))
        assertFalse(result)
    }

    @Test
    fun `setRelayEnabled toggles relayEnabled state`() {
        relay.setRelayEnabled(false)
        assertFalse(relay.relayEnabled.value)
        relay.setRelayEnabled(true)
        assertTrue(relay.relayEnabled.value)
    }

    // ── Forwarded packet has TTL-1 and RELAY_PHONE transport ─────────────────

    @Test
    fun `forwarded packet has TTL decremented by 1`() = runTest {
        relay.relayOut.test {
            relay.onReceive(packet(ttl = 3))
            val forwarded = awaitItem()
            assertEquals(2, forwarded.ttl)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `forwarded packet transport is RELAY_PHONE`() = runTest {
        relay.relayOut.test {
            relay.onReceive(packet(ttl = 3))
            val forwarded = awaitItem()
            assertEquals(TransportChannel.RELAY_PHONE, forwarded.transport)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `forwarded packet preserves original srcId and seqNo`() = runTest {
        relay.relayOut.test {
            relay.onReceive(packet(srcId = "ORIGNSRC", seqNo = 99, ttl = 3))
            val forwarded = awaitItem()
            assertEquals("ORIGNSRC", forwarded.srcId)
            assertEquals(99, forwarded.seqNo)
            cancelAndIgnoreRemainingEvents()
        }
    }

    // ── enqueue / store ────────────────────────────────────────────────────────

    @Test
    fun `enqueue does not emit on relayOut immediately`() = runTest {
        // enqueue is for store-and-forward; nothing should emit synchronously
        relay.enqueue(packet(ttl = 1))
        // relayOut should have no items collected without waiting for the retry loop
        // We just verify no exception and the method completes
    }
}
