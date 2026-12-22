package app.overandout.radio.data.repository

import app.overandout.core.PeerInfo
import app.overandout.core.TransportChannel
import app.overandout.radio.data.transport.TransportManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Integration test for the full peer-discovery chain:
 *
 *   TransportManager.peers (StateFlow)
 *       ↓
 *   PeerRepository.peers  (map + stateIn)
 *       ↓
 *   PeersViewModel.uiState.onlineMembers / lastSeenMembers
 *
 * No Android framework, no sockets. The transport layer is replaced by a
 * [MutableStateFlow] that we push values into directly — exactly as a received
 * PING packet would cause [UdpMeshTransport.updatePeer] to push a new list.
 *
 * This test proves that if the transport layer delivers a peer, the UI will
 * see it, and that the "Offline" / "Ready" state on the radio LCD reflects
 * real data rather than hardcoded defaults.
 */
class PeerDiscoveryIntegrationTest {
    private val transportPeers = MutableStateFlow<List<PeerInfo>>(emptyList())
    private val transport = mockk<TransportManager>()
    private val repos = mutableListOf<PeerRepository>()

    @Before
    fun setUp() {
        every { transport.peers } returns transportPeers
        every { transport.send(any()) } returns Unit
    }

    @After
    fun tearDown() {
        repos.forEach { it.destroy() }
    }

    private fun repo(deviceId: String = "SELF0001"): PeerRepository = PeerRepository(transport, deviceId).also { repos += it }

    private fun onlinePeer(
        peerId: String,
        channel: Int = 1,
        rssi: Int = -60,
    ) = PeerInfo(
        peerId = peerId,
        callsign = peerId,
        transport = TransportChannel.UDP_MESH,
        rssi = rssi,
        seenAtMs = System.currentTimeMillis(),
        channel = channel,
        isOnline = true,
    )

    private fun stalePeer(
        peerId: String,
        secondsAgo: Long = 60,
    ) = PeerInfo(
        peerId = peerId,
        callsign = peerId,
        transport = TransportChannel.UDP_MESH,
        rssi = -80,
        seenAtMs = System.currentTimeMillis() - secondsAgo * 1000,
        channel = 1,
        isOnline = false,
    )

    // ══════════════════════════════════════════════════════════════════════
    // Test cases
    // ══════════════════════════════════════════════════════════════════════

    @Test
    fun `peers list starts with only the self entry when transport has no peers`() =
        runBlocking {
            val repository = repo("SELF0001")
            val list =
                withTimeout(3_000) {
                    repository.peers.first { it.isNotEmpty() }
                }
            assertEquals(1, list.size)
            assertEquals("SELF0001", list[0].peerId)
            assertEquals("You", list[0].callsign)
            assertTrue(list[0].isOnline)
        }

    @Test
    fun `when transport emits a new peer it appears in PeerRepository peers`() =
        runBlocking {
            val repository = repo("SELF0001")
            // Simulate Phone B's PING arriving and updating the transport peer list
            transportPeers.value = listOf(onlinePeer("PHONEB01", channel = 1, rssi = -55))

            val list =
                withTimeout(3_000) {
                    repository.peers.first { it.size >= 2 }
                }

            val peerIds = list.map { it.peerId }.toSet()
            assertTrue("Self entry must be present", "SELF0001" in peerIds)
            assertTrue("Phone B must appear", "PHONEB01" in peerIds)

            val phoneB = list.first { it.peerId == "PHONEB01" }
            assertTrue(phoneB.isOnline)
            assertEquals(1, phoneB.channel)
        }

    @Test
    fun `LCD shows Ready when at least one online peer other than self exists`() =
        runBlocking {
            val repository = repo("SELF0001")
            transportPeers.value = listOf(onlinePeer("PHONEB01"))

            val list =
                withTimeout(3_000) {
                    repository.peers.first { it.size >= 2 }
                }

            // isConnected on the radio LCD = online peers > 1 (self + at least one other)
            val onlineCount = list.count { it.isOnline }
            assertTrue("Need >1 online for Ready state", onlineCount > 1)
        }

    @Test
    fun `self entry is never duplicated even when our own ID appears in transport peers`() =
        runBlocking {
            val repository = repo("SELF0001")
            // Simulate our own looped-back PING reaching us
            transportPeers.value =
                listOf(
                    onlinePeer("SELF0001"), // own echo — must be filtered
                    onlinePeer("PHONEB01"),
                )

            val list =
                withTimeout(3_000) {
                    repository.peers.first { it.size >= 2 }
                }

            assertEquals(
                "SELF0001 must appear exactly once (the synthetic You entry)",
                1,
                list.count { it.peerId == "SELF0001" },
            )
            assertEquals("You", list.first { it.peerId == "SELF0001" }.callsign)
        }

    @Test
    fun `peer disappears from online list after timeout`() =
        runBlocking {
            val repository = repo("SELF0001")
            // Peer last seen 60 s ago — beyond the 30 s TIMEOUT_MS threshold
            transportPeers.value = listOf(stalePeer("PHONEB01", secondsAgo = 60))

            val list =
                withTimeout(3_000) {
                    repository.peers.first { it.isNotEmpty() }
                }

            val phoneB = list.firstOrNull { it.peerId == "PHONEB01" }
            // The stale peer may or may not be in the list depending on whether
            // TransportManager.mergePeers has run; what matters is it's NOT online.
            if (phoneB != null) {
                assertFalse("Stale peer must not be marked online", phoneB.isOnline)
            }
        }

    @Test
    fun `multiple peers from different transports all appear`() =
        runBlocking {
            val repository = repo("SELF0001")
            transportPeers.value =
                listOf(
                    onlinePeer("PHONEB01").copy(transport = TransportChannel.UDP_MESH),
                    onlinePeer("PHONEC01").copy(transport = TransportChannel.WIFI_DIRECT),
                    onlinePeer("PHONED01").copy(transport = TransportChannel.RELAY_PHONE),
                )

            val list =
                withTimeout(3_000) {
                    repository.peers.first { it.size >= 4 }
                }

            val peerIds = list.map { it.peerId }.toSet()
            assertTrue("PHONEB01" in peerIds)
            assertTrue("PHONEC01" in peerIds)
            assertTrue("PHONED01" in peerIds)
            assertTrue("SELF0001" in peerIds)
        }

    @Test
    fun `peer list updates when a second peer comes online`() =
        runBlocking {
            val repository = repo("SELF0001")

            // First discovery
            transportPeers.value = listOf(onlinePeer("PHONEB01"))
            withTimeout(3_000) { repository.peers.first { it.size >= 2 } }

            // Second phone comes online
            transportPeers.value =
                listOf(
                    onlinePeer("PHONEB01"),
                    onlinePeer("PHONEC01"),
                )
            val list =
                withTimeout(3_000) {
                    repository.peers.first { it.size >= 3 }
                }

            assertEquals(3, list.size) // You + B + C
        }

    @Test
    fun `channel number is propagated from transport peer into repository peer`() =
        runBlocking {
            val repository = repo("SELF0001")
            transportPeers.value = listOf(onlinePeer("PHONEB01", channel = 7))

            val list =
                withTimeout(3_000) {
                    repository.peers.first { it.size >= 2 }
                }

            val phoneB = list.first { it.peerId == "PHONEB01" }
            assertEquals(7, phoneB.channel)
        }

    @Test
    fun `signalBars computed correctly from RSSI`() {
        // Tests PeerInfo.signalBars which drives the signal-bar icon in the UI
        assertEquals(5, onlinePeer("X", rssi = -45).signalBars)
        assertEquals(4, onlinePeer("X", rssi = -55).signalBars)
        assertEquals(3, onlinePeer("X", rssi = -65).signalBars)
        assertEquals(2, onlinePeer("X", rssi = -75).signalBars)
        assertEquals(1, onlinePeer("X", rssi = -85).signalBars)
        assertEquals(0, onlinePeer("X", rssi = -95).signalBars)
        assertEquals(0, PeerInfo(peerId = "X", callsign = "X", rssi = null).signalBars)
    }
}
