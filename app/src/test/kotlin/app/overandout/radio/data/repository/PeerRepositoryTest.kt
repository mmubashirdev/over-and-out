package app.overandout.radio.data.repository

import app.overandout.core.Packet
import app.overandout.core.PacketType
import app.overandout.core.PeerInfo
import app.overandout.core.TransportChannel
import app.overandout.radio.data.transport.TransportManager
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Verifies the single-identity contract: [PeerRepository] must use the device
 * ID handed down by RadioForegroundService for its "You" entry, self-filtering,
 * and PING packets.
 */
class PeerRepositoryTest {
    private val transport = mockk<TransportManager>()
    private val sessionLog = SessionLogRepository()
    private val peersFlow = MutableStateFlow<List<PeerInfo>>(emptyList())
    private val repos = mutableListOf<PeerRepository>()

    private fun repo(deviceId: String = "DEV12345"): PeerRepository = PeerRepository(transport, sessionLog, deviceId).also { repos += it }

    @Before
    fun setUp() {
        every { transport.peers } returns peersFlow
        every { transport.send(any()) } just Runs
    }

    @After
    fun tearDown() {
        repos.forEach { it.destroy() }
    }

    private fun peer(
        peerId: String,
        callsign: String = peerId,
    ) = PeerInfo(
        peerId = peerId,
        callsign = callsign,
        transport = TransportChannel.UDP_MESH,
        rssi = -60,
        seenAtMs = System.currentTimeMillis(),
        isOnline = true,
    )

    @Test
    fun `peers list uses injected deviceId for the self entry`() =
        runBlocking {
            val repository = repo("DEV12345")
            peersFlow.value = listOf(peer("OTHER1", "Bravo"))

            val list = withTimeout(5_000) { repository.peers.first { it.isNotEmpty() } }

            assertEquals("DEV12345", list.first().peerId)
            assertEquals("You", list.first().callsign)
            assertTrue(list.first().isOnline)
            assertTrue(list.any { it.peerId == "OTHER1" && it.callsign == "Bravo" })
        }

    @Test
    fun `looped-back self peer is filtered from the remote list`() =
        runBlocking {
            val repository = repo("DEV12345")
            // Simulate our own packet looping back through the transport
            peersFlow.value =
                listOf(
                    peer("DEV12345", "SelfEcho"),
                    peer("OTHER1", "Bravo"),
                )

            val list = withTimeout(5_000) { repository.peers.first { it.size >= 2 } }

            // Exactly one DEV12345 entry — the synthetic "You" self entry
            assertEquals(1, list.count { it.peerId == "DEV12345" })
            assertEquals("You", list.first { it.peerId == "DEV12345" }.callsign)
            assertTrue(list.any { it.peerId == "OTHER1" })
        }

    @Test
    fun `heartbeat interval defaults to 10 seconds`() {
        val repository = repo()
        assertEquals(10_000L, repository.heartbeatIntervalMs)
    }

    @Test
    fun `setHeartbeatInterval accepts zero and clamps negatives`() {
        val repository = repo()
        repository.setHeartbeatInterval(0)
        assertEquals(0L, repository.heartbeatIntervalMs)
        repository.setHeartbeatInterval(-5)
        assertEquals(0L, repository.heartbeatIntervalMs)
        repository.setHeartbeatInterval(30_000)
        assertEquals(30_000L, repository.heartbeatIntervalMs)
    }

    @Test
    fun `radioCheck still works when heartbeat is off`() {
        val repository = repo()
        repository.setHeartbeatInterval(0)
        repository.radioCheck()
        verify {
            transport.send(match<Packet> { it.type == PacketType.PING })
        }
    }

    @Test
    fun `radioCheck sends a PING sourced from the shared deviceId`() {
        val repository = repo("DEV12345")
        repository.channel = 7

        repository.radioCheck()

        verify {
            transport.send(
                match<Packet> {
                    it.srcId == "DEV12345" &&
                        it.type == PacketType.PING &&
                        it.channel == 7
                },
            )
        }
    }
}
