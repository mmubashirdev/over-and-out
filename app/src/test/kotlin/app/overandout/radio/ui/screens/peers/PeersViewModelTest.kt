package app.overandout.radio.ui.screens.peers

import app.overandout.core.PeerInfo
import app.overandout.radio.data.RadioForegroundService
import app.overandout.radio.data.repository.PeerRepository
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PeersViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `initial state has defaults`() =
        runTest {
            val vm = PeersViewModel()
            val state = vm.uiState.value
            assertEquals(PeersTab.PEERS, state.selectedTab)
            assertEquals(4, state.onlineMembers.size)
            assertEquals(2, state.lastSeenMembers.size)
            assertTrue(state.onlineMembers.first().isOnline)
            assertFalse(state.lastSeenMembers.first().isOnline)
        }

    @Test
    fun `selectTab updates selected tab`() =
        runTest {
            val vm = PeersViewModel()
            vm.selectTab(PeersTab.SQUAD)
            assertEquals(PeersTab.SQUAD, vm.uiState.value.selectedTab)
            vm.selectTab(PeersTab.PEERS)
            assertEquals(PeersTab.PEERS, vm.uiState.value.selectedTab)
        }

    @Test
    fun `triggerRadioCheck does nothing when no service attached`() =
        runTest {
            val vm = PeersViewModel()
            vm.triggerRadioCheck() // should not throw
        }

    @Test
    fun `attachService maps online and last-seen peers`() =
        runTest {
            val vm = PeersViewModel()
            val peersFlow =
                MutableStateFlow(
                    listOf(
                        PeerInfo(peerId = "A1", callsign = "Alpha", rssi = -50, seenAtMs = System.currentTimeMillis(), isOnline = true),
                        PeerInfo(
                            peerId = "B2",
                            callsign = "Bravo",
                            rssi = -80,
                            seenAtMs = System.currentTimeMillis() - 120_000,
                            isOnline = false,
                        ),
                    ),
                )
            val peerRepo = mockk<PeerRepository>()
            every { peerRepo.peers } returns peersFlow
            val svc = mockk<RadioForegroundService>()
            every { svc.peerRepository } returns peerRepo

            vm.attachService(svc)
            advanceUntilIdle()

            val state = vm.uiState.value
            assertEquals(1, state.onlineMembers.size)
            assertEquals("Alpha", state.onlineMembers[0].callsign)
            assertEquals("A1", state.onlineMembers[0].unitId)
            assertTrue(state.onlineMembers[0].isOnline)
            assertEquals(5, state.onlineMembers[0].signalLevel)

            assertEquals(1, state.lastSeenMembers.size)
            assertEquals("Bravo", state.lastSeenMembers[0].callsign)
            assertFalse(state.lastSeenMembers[0].isOnline)
            assertEquals(0, state.lastSeenMembers[0].signalLevel)
            assertTrue(state.lastSeenMembers[0].lastSeenLabel.isNotBlank())
        }

    @Test
    fun `attachService updates when peers flow emits`() =
        runTest {
            val vm = PeersViewModel()
            val peersFlow = MutableStateFlow(emptyList<PeerInfo>())
            val peerRepo = mockk<PeerRepository>()
            every { peerRepo.peers } returns peersFlow
            val svc = mockk<RadioForegroundService>()
            every { svc.peerRepository } returns peerRepo

            vm.attachService(svc)
            advanceUntilIdle()
            assertEquals(0, vm.uiState.value.onlineMembers.size)

            peersFlow.value =
                listOf(
                    PeerInfo(peerId = "C3", callsign = "Charlie", rssi = -70, seenAtMs = System.currentTimeMillis(), isOnline = true),
                )
            advanceUntilIdle()

            assertEquals(1, vm.uiState.value.onlineMembers.size)
            assertEquals(
                "Charlie",
                vm.uiState.value.onlineMembers[0]
                    .callsign,
            )
            assertEquals(
                3,
                vm.uiState.value.onlineMembers[0]
                    .signalLevel,
            )
        }

    @Test
    fun `triggerRadioCheck delegates to peer repository`() =
        runTest {
            val vm = PeersViewModel()
            val peerRepo = mockk<PeerRepository>()
            every { peerRepo.peers } returns MutableStateFlow(emptyList())
            every { peerRepo.radioCheck() } just Runs
            val svc = mockk<RadioForegroundService>()
            every { svc.peerRepository } returns peerRepo

            vm.attachService(svc)
            vm.triggerRadioCheck()

            verify(exactly = 1) { peerRepo.radioCheck() }
        }
}
