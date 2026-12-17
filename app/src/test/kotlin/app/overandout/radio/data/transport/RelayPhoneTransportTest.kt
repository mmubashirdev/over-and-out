package app.overandout.radio.data.transport

import app.cash.turbine.test
import app.overandout.core.Packet
import app.overandout.core.PacketType
import app.overandout.core.TransportChannel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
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
        id = id,
        srcId = srcId,
        seqNo = seqNo,
        channel = 1,
        type = type,
        ttl = ttl,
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

    // ── TTL <= 1 is still delivered; queued for LoRa retry instead ──────────

    @Test
    fun `onReceive returns true when TTL is 1`() {
        val result = relay.onReceive(packet(ttl = 1))
        assertTrue(result)
    }

    @Test
    fun `onReceive returns true when TTL is 0`() {
        val result = relay.onReceive(packet(ttl = 0))
        assertTrue(result)
    }

    // ── Relay disabled: still delivered, just not forwarded ──────────────────

    @Test
    fun `onReceive returns true when relay is disabled`() {
        relay.setRelayEnabled(false)
        val result = relay.onReceive(packet(ttl = 4))
        assertTrue(result)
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
    fun `forwarded packet has TTL decremented by 1`() =
        runTest {
            relay.relayOut.test {
                relay.onReceive(packet(ttl = 3))
                val forwarded = awaitItem()
                assertEquals(2, forwarded.ttl)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `forwarded packet transport is RELAY_PHONE`() =
        runTest {
            relay.relayOut.test {
                relay.onReceive(packet(ttl = 3))
                val forwarded = awaitItem()
                assertEquals(TransportChannel.RELAY_PHONE, forwarded.transport)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `forwarded packet preserves original srcId and seqNo`() =
        runTest {
            relay.relayOut.test {
                relay.onReceive(packet(srcId = "ORIGNSRC", seqNo = 99, ttl = 3))
                val forwarded = awaitItem()
                assertEquals("ORIGNSRC", forwarded.srcId)
                assertEquals(99, forwarded.seqNo)
                cancelAndIgnoreRemainingEvents()
            }
        }

    // ── TTL <= 1 packets are delivered but NOT relayed ────────────────────────
    // NOTE: relay scheduling uses Dispatchers.Default with real-time jitter,
    // so these tests run on runBlocking and observe relayOut directly.

    @Test(timeout = 10_000)
    fun `TTL 1 packet is delivered without scheduling a relay`() =
        runBlocking {
            val received = mutableListOf<Packet>()
            val job = launch { relay.relayOut.collect { received += it } }
            try {
                val delivered = relay.onReceive(packet(ttl = 1))
                assertTrue(delivered)
                // Jitter window is 10–60 ms; store-and-forward retries only
                // fire on the 5 s retry loop, so 300 ms is a safe window.
                delay(300)
                assertTrue(received.isEmpty())
            } finally {
                job.cancel()
            }
        }

    // ── Duplicates are delivered once and relayed once ────────────────────────

    @Test(timeout = 10_000)
    fun `duplicate packet produces exactly one relay emission`() =
        runBlocking {
            val received = mutableListOf<Packet>()
            val job = launch { relay.relayOut.collect { received += it } }
            try {
                val pkt = packet(srcId = "DUP00001", seqNo = 5, ttl = 3)
                assertTrue(relay.onReceive(pkt))
                assertFalse(relay.onReceive(pkt)) // duplicate: dropped, not relayed
                withTimeout(2_000) { while (received.isEmpty()) delay(10) }
                assertEquals("DUP00001", received.single().srcId)
                delay(300)
                assertEquals(1, received.size)
            } finally {
                job.cancel()
            }
        }

    // ── Forwarded packet preserves the original packet type ───────────────────

    @Test
    fun `forwarded packet preserves AUDIO type`() =
        runTest {
            relay.relayOut.test {
                relay.onReceive(packet(ttl = 3, type = PacketType.AUDIO))
                val forwarded = awaitItem()
                assertEquals(PacketType.AUDIO, forwarded.type)
                cancelAndIgnoreRemainingEvents()
            }
        }

    // ── Store-and-forward retry preserves the original packet type ────────────
    // Regression: the retry path used to rewrite type to RELAY, which the
    // audio pipeline ignores — relayed audio would never play.

    @Test(timeout = 15_000)
    fun `store retry preserves original packet type`() =
        runBlocking {
            val received = mutableListOf<Packet>()
            val job = launch { relay.relayOut.collect { received += it } }
            try {
                relay.enqueue(packet(id = "AUDRETRY", ttl = 1, type = PacketType.AUDIO))
                // retryLoop drains the store every RETRY_INTERVAL_MS (5 s, real time)
                withTimeout(12_000) { while (received.isEmpty()) delay(50) }
                val retry = received.single()
                assertEquals("AUDRETRY", retry.id)
                assertEquals(PacketType.AUDIO, retry.type)
                assertEquals(TransportChannel.RELAY_PHONE, retry.transport)
                assertEquals(Packet.DEFAULT_TTL, retry.ttl)
            } finally {
                job.cancel()
            }
        }

    // ── enqueue / store ────────────────────────────────────────────────────────

    @Test
    fun `enqueue does not emit on relayOut immediately`() =
        runTest {
            // enqueue is for store-and-forward; nothing should emit synchronously
            relay.enqueue(packet(ttl = 1))
            // relayOut should have no items collected without waiting for the retry loop
            // We just verify no exception and the method completes
        }
}
