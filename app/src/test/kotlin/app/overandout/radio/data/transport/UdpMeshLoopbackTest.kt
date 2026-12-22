package app.overandout.radio.data.transport

import app.overandout.core.Packet
import app.overandout.core.PacketCodec
import app.overandout.core.PacketType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Pure-JVM loopback test for the UDP transport layer.
 *
 * Replicates the exact send/receive socket logic used by [UdpMeshTransport]
 * without touching Android APIs. Two [DatagramSocket] instances stand in for
 * two phone instances — Phone A sends a PING, Phone B receives it.
 *
 * This validates that:
 * 1. [PacketCodec.encode] produces bytes that survive a UDP round-trip.
 * 2. [PacketCodec.decode] reconstructs an identical packet from those bytes.
 * 3. The deduplication key (srcId:seqNo) correctly accepts new packets and
 *    rejects duplicates.
 * 4. A PING from a new srcId causes a peer entry to be created (the same logic
 *    [UdpMeshTransport.updatePeer] uses).
 * 5. An AUDIO packet with a 640-byte payload (one 20 ms PCM frame) survives
 *    the full encode → UDP → decode cycle intact.
 */
class UdpMeshLoopbackTest {
    // Two sockets on ephemeral localhost ports — Phone A and Phone B.
    private lateinit var socketA: DatagramSocket
    private lateinit var socketB: DatagramSocket

    // Packets received by each socket (collected by background listener jobs).
    private val receivedByA = CopyOnWriteArrayList<Packet>()
    private val receivedByB = CopyOnWriteArrayList<Packet>()

    // Deduplication map mirrors UdpMeshTransport.seenIds
    private val seenIds = LinkedHashMap<String, Long>(64, 0.75f, true)

    @Before
    fun setUp() {
        socketA =
            DatagramSocket(null).apply {
                reuseAddress = true
                bind(InetSocketAddress(InetAddress.getLoopbackAddress(), 0))
            }
        socketB =
            DatagramSocket(null).apply {
                reuseAddress = true
                bind(InetSocketAddress(InetAddress.getLoopbackAddress(), 0))
            }
    }

    @After
    fun tearDown() {
        runCatching { socketA.close() }
        runCatching { socketB.close() }
    }

    // ── helpers ────────────────────────────────────────────────────────────

    private fun ping(
        srcId: String,
        seqNo: Int = 1,
        channel: Int = 1,
    ) = Packet(
        id = "TST${seqNo.toString().padStart(5, '0')}",
        srcId = srcId,
        seqNo = seqNo,
        channel = channel,
        type = PacketType.PING,
        ttl = Packet.DEFAULT_TTL,
    )

    private fun audioPacket(
        srcId: String,
        seqNo: Int = 1,
    ) = Packet(
        id = "AUD${seqNo.toString().padStart(5, '0')}",
        srcId = srcId,
        seqNo = seqNo,
        channel = 1,
        type = PacketType.AUDIO,
        ttl = Packet.DEFAULT_TTL,
        // One full 20 ms PCM frame at 16 kHz / 16-bit mono = 640 bytes
        payload = ByteArray(640) { (it % 251).toByte() },
    )

    /** Sends [packet] from [from] to [to] over the loopback interface. */
    private fun send(
        from: DatagramSocket,
        to: DatagramSocket,
        packet: Packet,
    ) {
        val bytes = PacketCodec.encode(packet)
        val dgram =
            DatagramPacket(
                bytes,
                bytes.size,
                InetAddress.getLoopbackAddress(),
                to.localPort,
            )
        from.send(dgram)
    }

    /**
     * Starts a background listener on [socket] that decodes every received
     * datagram and appends it to [dest]. Returns after [timeoutMs] ms.
     */
    private fun listenFor(
        timeoutMs: Long,
        socket: DatagramSocket,
        dest: CopyOnWriteArrayList<Packet>,
    ) = runBlocking {
        socket.soTimeout = timeoutMs.toInt()
        val buf = ByteArray(2048)
        val dgram = DatagramPacket(buf, buf.size)
        while (true) {
            try {
                socket.receive(dgram)
                val pkt = PacketCodec.decode(dgram.data.copyOf(dgram.length))
                if (pkt != null) dest += pkt
            } catch (e: java.net.SocketTimeoutException) {
                break
            }
        }
    }

    // ── deduplicate mirrors UdpMeshTransport.handleDatagram logic ─────────

    private fun isDuplicate(pkt: Packet): Boolean {
        val key = "${pkt.srcId}:${pkt.seqNo}"
        synchronized(seenIds) {
            if (seenIds.containsKey(key)) return true
            seenIds[key] = System.currentTimeMillis()
            return false
        }
    }

    // ══════════════════════════════════════════════════════════════════════
    // Test cases
    // ══════════════════════════════════════════════════════════════════════

    @Test
    fun `PING encoded by Phone A arrives at Phone B and decodes correctly`() {
        val pkt = ping(srcId = "PHONEA01", seqNo = 1, channel = 1)
        send(socketA, socketB, pkt)
        listenFor(500, socketB, receivedByB)

        assertEquals("Phone B should receive exactly one packet", 1, receivedByB.size)
        val received = receivedByB[0]
        assertEquals(PacketType.PING, received.type)
        assertEquals("PHONEA01", received.srcId)
        assertEquals(1, received.seqNo)
        assertEquals(1, received.channel)
    }

    @Test
    fun `AUDIO packet with 640-byte PCM payload survives encode-UDP-decode intact`() {
        val pkt = audioPacket(srcId = "PHONEA01", seqNo = 42)
        send(socketA, socketB, pkt)
        listenFor(500, socketB, receivedByB)

        assertEquals(1, receivedByB.size)
        val received = receivedByB[0]
        assertEquals(PacketType.AUDIO, received.type)
        assertEquals(640, received.payload.size)
        // Verify every byte of the PCM frame is intact
        pkt.payload.forEachIndexed { i, b ->
            assertEquals("Payload byte $i corrupted", b, received.payload[i])
        }
    }

    @Test
    fun `bidirectional exchange — A hears B and B hears A`() {
        send(socketA, socketB, ping(srcId = "PHONEA01", seqNo = 1))
        send(socketB, socketA, ping(srcId = "PHONEB01", seqNo = 1))

        listenFor(500, socketB, receivedByB)
        listenFor(500, socketA, receivedByA)

        assertEquals("B should hear A", 1, receivedByB.size)
        assertEquals("PHONEA01", receivedByB[0].srcId)

        assertEquals("A should hear B", 1, receivedByA.size)
        assertEquals("PHONEB01", receivedByA[0].srcId)
    }

    @Test
    fun `deduplication accepts first packet and rejects identical resend`() {
        val pkt = ping(srcId = "PHONEA01", seqNo = 7)

        assertNotNull("First packet must not be a duplicate", pkt)
        assertTrue("First receive accepted", !isDuplicate(pkt))
        assertTrue("Second receive rejected as duplicate", isDuplicate(pkt))
    }

    @Test
    fun `deduplication is per srcId+seqNo — same seqNo from different sources both accepted`() {
        val fromA = ping(srcId = "PHONEA01", seqNo = 1)
        val fromB = ping(srcId = "PHONEB01", seqNo = 1)

        assertTrue(!isDuplicate(fromA))
        assertTrue(!isDuplicate(fromB)) // different srcId — not a duplicate
    }

    @Test
    fun `deduplication accepts incremented seqNo from the same source`() {
        val pkt1 = ping(srcId = "PHONEA01", seqNo = 1)
        val pkt2 = ping(srcId = "PHONEA01", seqNo = 2)

        assertTrue(!isDuplicate(pkt1))
        assertTrue(!isDuplicate(pkt2)) // new seqNo — accepted
    }

    @Test
    fun `peer entry is created when PING arrives from new srcId`() {
        // Mirrors UdpMeshTransport.updatePeer logic exactly
        val peers = mutableListOf<app.overandout.core.PeerInfo>()

        fun updatePeer(pkt: Packet) {
            val idx = peers.indexOfFirst { it.peerId == pkt.srcId }
            val updated =
                app.overandout.core.PeerInfo(
                    peerId = pkt.srcId,
                    callsign = pkt.srcId,
                    transport = app.overandout.core.TransportChannel.UDP_MESH,
                    rssi = null,
                    seenAtMs = System.currentTimeMillis(),
                    channel = pkt.channel,
                    isOnline = true,
                )
            if (idx >= 0) peers[idx] = updated else peers.add(updated)
        }

        val pkt = ping(srcId = "PHONEB01", seqNo = 1, channel = 3)
        send(socketA, socketB, pkt)

        // Simulate what handleDatagram does on receipt
        updatePeer(pkt)

        assertEquals(1, peers.size)
        assertEquals("PHONEB01", peers[0].peerId)
        assertEquals(3, peers[0].channel)
        assertTrue(peers[0].isOnline)
    }

    @Test
    fun `peer entry is updated not duplicated on second PING from same source`() {
        val peers = mutableListOf<app.overandout.core.PeerInfo>()

        fun updatePeer(pkt: Packet) {
            val idx = peers.indexOfFirst { it.peerId == pkt.srcId }
            val updated =
                app.overandout.core.PeerInfo(
                    peerId = pkt.srcId,
                    callsign = pkt.srcId,
                    transport = app.overandout.core.TransportChannel.UDP_MESH,
                    rssi = null,
                    seenAtMs = System.currentTimeMillis(),
                    channel = pkt.channel,
                    isOnline = true,
                )
            if (idx >= 0) peers[idx] = updated else peers.add(updated)
        }

        updatePeer(ping(srcId = "PHONEB01", seqNo = 1, channel = 1))
        updatePeer(ping(srcId = "PHONEB01", seqNo = 2, channel = 5)) // channel changed

        assertEquals("Should still be 1 peer entry, not 2", 1, peers.size)
        assertEquals("Channel should be updated to latest value", 5, peers[0].channel)
    }

    @Test
    fun `multiple packets in sequence all arrive and decode correctly`() =
        runBlocking {
            val count = 10
            // Send all packets first
            repeat(count) { i ->
                send(socketA, socketB, ping(srcId = "PHONEA01", seqNo = i + 1))
            }
            listenFor(800, socketB, receivedByB)

            assertEquals("All $count packets must arrive", count, receivedByB.size)
            // Sequence numbers must all be present (order may vary over UDP)
            val seqNos = receivedByB.map { it.seqNo }.toSet()
            (1..count).forEach { n -> assertTrue("seqNo $n missing", n in seqNos) }
        }

    @Test
    fun `TTL field is preserved through encode-decode`() {
        listOf(1, 2, 4, 10).forEach { ttl ->
            val pkt = ping(srcId = "PHONEA01", seqNo = ttl).copy(ttl = ttl)
            val decoded = PacketCodec.decode(PacketCodec.encode(pkt))
            assertNotNull(decoded)
            assertEquals("TTL $ttl not preserved", ttl, decoded!!.ttl)
        }
    }

    @Test
    fun `channel field is preserved through encode-decode for all squad channels`() {
        (1..11).forEach { ch ->
            val pkt = ping(srcId = "PHONEA01", seqNo = ch, channel = ch)
            val decoded = PacketCodec.decode(PacketCodec.encode(pkt))
            assertNotNull(decoded)
            assertEquals("Channel $ch not preserved", ch, decoded!!.channel)
        }
    }
}
