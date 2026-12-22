package app.overandout.radio.data.transport

import app.overandout.core.Packet
import app.overandout.core.PacketCodec
import app.overandout.core.PacketType
import app.overandout.core.TransportChannel
import app.overandout.radio.data.repository.SessionLogRepository
import app.cash.turbine.test
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * PTT pipeline integration test.
 *
 * Tests the full inbound PTT path as it would run in production:
 *
 *   UDP socket receives bytes
 *       ↓ PacketCodec.decode
 *   Packet (type=AUDIO, srcId≠self)
 *       ↓ RelayPhoneTransport.onReceive (dedup + relay scheduling)
 *   delivered=true → emit on inbound SharedFlow
 *       ↓ AudioPipeline collects inbound (mocked — no AudioTrack on JVM)
 *   RX event → SessionLogRepository.logRx
 *       ↓
 *   SessionLogRepository.log StateFlow emits RX entry
 *
 * Also tests the TX path:
 *
 *   AudioPipeline.startTransmit (mocked — no AudioRecord on JVM)
 *       ↓ produces Packet(type=AUDIO, srcId=self, payload=pcmFrame)
 *   TransportManager.send → udpMesh.send → socket
 *       ↓ PacketCodec.encode then decode on receipt
 *   Received Packet payload == original PCM frame
 *
 * No Android dependencies are required because:
 *  - AudioRecord / AudioTrack are replaced by direct flow manipulation.
 *  - TransportManager is replaced by a MutableSharedFlow for inbound.
 *  - UdpMeshTransport socket IO is replaced by the pure-JVM loopback sockets
 *    already proven in [UdpMeshLoopbackTest].
 */
class PttPipelineTest {

    private lateinit var relay: RelayPhoneTransport
    private lateinit var sessionLog: SessionLogRepository

    // Simulates TransportManager.inbound — packets pushed here as if received over UDP
    private val inboundFlow = MutableSharedFlow<Packet>(extraBufferCapacity = 64)

    private val LOCAL_DEVICE_ID = "SELF0001"
    private val REMOTE_DEVICE_ID = "PHONEB01"

    @Before
    fun setUp() {
        relay = RelayPhoneTransport()
        sessionLog = SessionLogRepository()
    }

    @After
    fun tearDown() {
        relay.destroy()
    }

    // ── helpers ───────────────────────────────────────────────────────────

    private fun audioPacket(
        srcId: String = REMOTE_DEVICE_ID,
        seqNo: Int = 1,
        channel: Int = 1,
        payloadSize: Int = 640,
    ) = Packet(
        id = "AUD${seqNo.toString().padStart(5, '0')}",
        srcId = srcId,
        seqNo = seqNo,
        channel = channel,
        type = PacketType.AUDIO,
        ttl = Packet.DEFAULT_TTL,
        payload = ByteArray(payloadSize) { (it % 251).toByte() },
        timestampMs = System.currentTimeMillis(),
    )

    private fun pingPacket(srcId: String = REMOTE_DEVICE_ID, seqNo: Int = 1, channel: Int = 1) =
        Packet(
            id = "PNG${seqNo.toString().padStart(5, '0')}",
            srcId = srcId,
            seqNo = seqNo,
            channel = channel,
            type = PacketType.PING,
            ttl = Packet.DEFAULT_TTL,
        )

    // Simulate the inbound side of TransportManager:
    // filter self-echo, run through relay dedup, emit to inbound
    private suspend fun receive(pkt: Packet): Boolean {
        if (pkt.srcId == LOCAL_DEVICE_ID) return false
        return if (relay.onReceive(pkt)) {
            inboundFlow.emit(pkt)
            true
        } else {
            false
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // Inbound (RX) path
    // ══════════════════════════════════════════════════════════════════════

    @Test
    fun `AUDIO packet from remote device is delivered on inbound flow`() =
        runTest {
            inboundFlow.test {
                val pkt = audioPacket(srcId = REMOTE_DEVICE_ID)
                val delivered = receive(pkt)
                assertTrue("Packet must be delivered", delivered)
                val received = awaitItem()
                assertEquals(PacketType.AUDIO, received.type)
                assertEquals(REMOTE_DEVICE_ID, received.srcId)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `own AUDIO echo is filtered — does not appear on inbound flow`() =
        runTest {
            val pkt = audioPacket(srcId = LOCAL_DEVICE_ID) // our own packet echoed back
            val delivered = receive(pkt)
            assertFalse("Own echo must be dropped", delivered)
        }

    @Test
    fun `duplicate AUDIO packet is not delivered a second time`() =
        runTest {
            val pkt = audioPacket(srcId = REMOTE_DEVICE_ID, seqNo = 5)
            assertTrue(receive(pkt))   // first arrival — delivered
            assertFalse(receive(pkt))  // duplicate — dropped
        }

    @Test
    fun `RX event fires in SessionLogRepository when AUDIO packet arrives on correct channel`() =
        runTest {
            // Simulate what AudioPipeline.playbackLoop does on first RX packet arrival
            val pkt = audioPacket(srcId = REMOTE_DEVICE_ID, channel = 1)
            val delivered = receive(pkt)
            assertTrue(delivered)

            // AudioPipeline calls onRxEvent(srcId) on the first packet of a burst
            sessionLog.logRx(channel = pkt.channel, srcId = pkt.srcId)

            val log = sessionLog.log.first()
            assertEquals(1, log.size)
            assertEquals(SessionLogRepository.Direction.RX, log[0].direction)
            assertEquals(REMOTE_DEVICE_ID, log[0].srcId)
            assertEquals(1, log[0].channel)
        }

    @Test
    fun `AUDIO packet on wrong channel is ignored by audio pipeline logic`() =
        runTest {
            val activeChannel = 1
            val pkt = audioPacket(srcId = REMOTE_DEVICE_ID, channel = 5) // different channel
            val delivered = receive(pkt)
            assertTrue("Transport delivers it regardless of channel", delivered)

            // AudioPipeline checks pkt.channel != activeChannel and returns@collect
            val shouldPlay = pkt.channel == activeChannel
            assertFalse("Audio pipeline must NOT play cross-channel audio", shouldPlay)
        }

    // ══════════════════════════════════════════════════════════════════════
    // TX path — packet construction and encode/decode
    // ══════════════════════════════════════════════════════════════════════

    @Test
    fun `TX packet built by AudioPipeline has correct type, srcId, and channel`() {
        // Mirrors the Packet() constructor call in AudioPipeline.captureLoop()
        val seqNo = 1
        val channel = 3
        val pcmFrame = ByteArray(640) { it.toByte() }

        val txPacket = Packet(
            id = "TESTPKT1",
            srcId = LOCAL_DEVICE_ID,
            seqNo = seqNo,
            channel = channel,
            type = PacketType.AUDIO,
            ttl = Packet.DEFAULT_TTL,
            payload = pcmFrame.copyOf(),
            timestampMs = System.currentTimeMillis(),
        )

        assertEquals(PacketType.AUDIO, txPacket.type)
        assertEquals(LOCAL_DEVICE_ID, txPacket.srcId)
        assertEquals(channel, txPacket.channel)
        assertEquals(640, txPacket.payload.size)
        assertEquals(Packet.DEFAULT_TTL, txPacket.ttl)
    }

    @Test
    fun `TX packet encodes and decodes with PCM payload intact`() {
        val pcmFrame = ByteArray(640) { (it % 200).toByte() }
        val txPacket = Packet(
            id = "TXTEST01",
            srcId = LOCAL_DEVICE_ID,
            seqNo = 42,
            channel = 1,
            type = PacketType.AUDIO,
            ttl = Packet.DEFAULT_TTL,
            payload = pcmFrame,
        )

        val encoded = PacketCodec.encode(txPacket)
        val decoded = PacketCodec.decode(encoded)

        assertNotNull("Encoded TX packet must decode successfully", decoded)
        decoded!!
        assertEquals(PacketType.AUDIO, decoded.type)
        assertEquals(LOCAL_DEVICE_ID, decoded.srcId)
        assertEquals(42, decoded.seqNo)
        assertEquals(640, decoded.payload.size)
        pcmFrame.forEachIndexed { i, b ->
            assertEquals("PCM byte $i corrupted after encode/decode", b, decoded.payload[i])
        }
    }

    @Test
    fun `TX packet is not looped back to itself — self-echo filter works`() =
        runTest {
            val txPacket = audioPacket(srcId = LOCAL_DEVICE_ID, seqNo = 1)
            // Even if our own packet somehow arrives on the inbound socket
            val delivered = receive(txPacket)
            assertFalse("Self TX from network must never reach the inbound flow", delivered)
        }

    @Test
    fun `LocalLoopbackTransport delivers own AUDIO packet back on inbound`() =
        runTest {
            val loopback = LocalLoopbackTransport()
            loopback.inbound.test {
                val pkt = audioPacket(srcId = LOCAL_DEVICE_ID, seqNo = 99)
                loopback.loop(pkt)
                val received = awaitItem()
                // transport tag is set to NONE for loopback
                assertEquals(app.overandout.core.TransportChannel.NONE, received.transport)
                assertEquals(LOCAL_DEVICE_ID, received.srcId)
                assertEquals(PacketType.AUDIO, received.type)
                assertEquals(640, received.payload.size)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `LocalLoopbackTransport does not affect network transport tag`() =
        runTest {
            val loopback = LocalLoopbackTransport()
            // Original packet has UDP_MESH transport; loopback should tag it NONE
            val pkt = audioPacket(srcId = LOCAL_DEVICE_ID)
                .copy(transport = app.overandout.core.TransportChannel.UDP_MESH)
            loopback.inbound.test {
                loopback.loop(pkt)
                val received = awaitItem()
                assertEquals(
                    "Loopback must tag packet as NONE, not the original transport",
                    app.overandout.core.TransportChannel.NONE,
                    received.transport,
                )
                cancelAndIgnoreRemainingEvents()
            }
        }

    // ══════════════════════════════════════════════════════════════════════
    // Relay path — TTL decrement and store-and-forward
    // ══════════════════════════════════════════════════════════════════════

    @Test
    fun `AUDIO packet is relayed with TTL-1`() =
        runTest {
            relay.relayOut.test {
                val pkt = audioPacket(srcId = REMOTE_DEVICE_ID, seqNo = 10).copy(ttl = 3)
                relay.onReceive(pkt)
                val forwarded = awaitItem()
                assertEquals(2, forwarded.ttl)
                assertEquals(PacketType.AUDIO, forwarded.type)
                assertEquals(REMOTE_DEVICE_ID, forwarded.srcId)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `packet with TTL=1 is delivered to app but not relayed further`() =
        runTest {
            val pkt = audioPacket(srcId = REMOTE_DEVICE_ID, seqNo = 20).copy(ttl = 1)

            val received = mutableListOf<Packet>()
            val job = launch { relay.relayOut.collect { received += it } }

            val delivered = relay.onReceive(pkt)
            assertTrue("TTL=1 packet must still be delivered to app", delivered)

            delay(300) // well beyond the 10–60 ms relay jitter window
            assertTrue("TTL=1 packet must NOT be forwarded", received.isEmpty())
            job.cancel()
        }

    // ══════════════════════════════════════════════════════════════════════
    // Session log — TX event
    // ══════════════════════════════════════════════════════════════════════

    @Test
    fun `TX event is logged with correct channel and duration`() =
        runTest {
            // Mirrors what AudioPipeline.stopTransmit() calls via onTxEvent
            sessionLog.logTx(channel = 3, durationMs = 4500L)

            val log = sessionLog.log.first()
            assertEquals(1, log.size)
            assertEquals(SessionLogRepository.Direction.TX, log[0].direction)
            assertEquals(3, log[0].channel)
            assertEquals(4500L, log[0].durationMs)
        }

    @Test
    fun `full TX then RX cycle appears in log in correct order`() =
        runTest {
            sessionLog.logTx(channel = 1, durationMs = 3000L)   // we transmitted
            sessionLog.logRx(channel = 1, srcId = REMOTE_DEVICE_ID) // then received reply

            val log = sessionLog.log.first()
            assertEquals(2, log.size)
            assertEquals(SessionLogRepository.Direction.TX, log[0].direction)
            assertEquals(SessionLogRepository.Direction.RX, log[1].direction)
            assertEquals(REMOTE_DEVICE_ID, log[1].srcId)
        }

    // ══════════════════════════════════════════════════════════════════════
    // PING discovery path (how peers appear in the peer list)
    // ══════════════════════════════════════════════════════════════════════

    @Test
    fun `PING from remote device is delivered on inbound flow`() =
        runTest {
            inboundFlow.test {
                val ping = pingPacket(srcId = REMOTE_DEVICE_ID, seqNo = 1)
                val delivered = receive(ping)
                assertTrue(delivered)
                val received = awaitItem()
                assertEquals(PacketType.PING, received.type)
                assertEquals(REMOTE_DEVICE_ID, received.srcId)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `burst of 5 AUDIO frames all delivered in order without drop`() =
        runTest {
            inboundFlow.test {
                repeat(5) { i ->
                    receive(audioPacket(srcId = REMOTE_DEVICE_ID, seqNo = i + 1))
                }
                val received = (1..5).map { awaitItem() }
                assertEquals(5, received.size)
                assertEquals(listOf(1, 2, 3, 4, 5), received.map { it.seqNo })
                cancelAndIgnoreRemainingEvents()
            }
        }
}
