package app.overandout.radio.ui.screens.radio

import app.overandout.core.SquelchLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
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
class RadioMainViewModelTest {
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
    fun `initial state has expected defaults`() =
        runTest {
            val vm = RadioMainViewModel()
            val state = vm.uiState.value
            assertEquals(1, state.channel)
            assertEquals("GUARD", state.channelName)
            assertEquals(0, state.signalLevel)
            assertFalse(state.isPttActive)
            assertFalse(state.isLocked)
            assertFalse(state.isScanning)
            assertTrue(state.busyLockout)
            assertEquals(SquelchLevel.MEDIUM, state.squelchLevel)
            assertEquals("Listening\u2026", state.statusText)
        }

    @Test
    fun `incrementChannel wraps from 11 to 1`() =
        runTest {
            val vm = RadioMainViewModel()
            repeat(10) { vm.incrementChannel() } // 1 -> 11
            assertEquals(11, vm.uiState.value.channel)
            vm.incrementChannel()
            assertEquals(1, vm.uiState.value.channel)
        }

    @Test
    fun `decrementChannel wraps from 1 to 11`() =
        runTest {
            val vm = RadioMainViewModel()
            assertEquals(1, vm.uiState.value.channel)
            vm.decrementChannel()
            assertEquals(11, vm.uiState.value.channel)
        }

    @Test
    fun `selectChannel jumps directly to a squad channel`() =
        runTest {
            val vm = RadioMainViewModel()
            vm.selectChannel(7)
            val state = vm.uiState.value
            assertEquals(7, state.channel)
            assertEquals("SQUAD 07", state.channelName)
            vm.selectChannel(99) // out of range: ignored
            assertEquals(7, vm.uiState.value.channel)
        }

    @Test
    fun `incrementChannel updates status to Listening`() =
        runTest {
            val vm = RadioMainViewModel()
            vm.onPttDown()
            vm.incrementChannel()
            assertEquals("Listening…", vm.uiState.value.statusText)
        }

    @Test
    fun `onPttDown sets active and transmitting without service`() =
        runTest {
            val vm = RadioMainViewModel()
            vm.onPttDown()
            val state = vm.uiState.value
            assertTrue(state.isPttActive)
            assertEquals("Transmitting…", state.statusText)
        }

    @Test
    fun `onPttUp clears active and returns to listening without service`() =
        runTest {
            val vm = RadioMainViewModel()
            vm.onPttDown()
            vm.onPttUp()
            val state = vm.uiState.value
            assertFalse(state.isPttActive)
            assertEquals("Listening…", state.statusText)
        }

    @Test
    fun `joinRoom moves to a room wire channel and locks`() =
        runTest {
            val vm = RadioMainViewModel()
            vm.selectChannel(5)
            vm.joinRoom("Bravo Cell", 4321)
            val state = vm.uiState.value
            assertTrue(state.isInRoom)
            assertTrue(state.isLocked)
            assertEquals("Bravo Cell", state.roomName)
            assertEquals("4321", state.roomCode)
            // Room wire channels live in 16..255 — never a squad channel
            assertTrue(state.channel in 16..255)
        }

    @Test
    fun `leaveRoom returns to the previous squad channel`() =
        runTest {
            val vm = RadioMainViewModel()
            vm.selectChannel(5)
            vm.joinRoom("Bravo Cell", 4321)
            vm.leaveRoom()
            val state = vm.uiState.value
            assertFalse(state.isInRoom)
            assertFalse(state.isLocked)
            assertEquals(5, state.channel)
            assertEquals("SQUAD 05", state.channelName)
        }

    @Test
    fun `channel controls are no-ops inside a room`() =
        runTest {
            val vm = RadioMainViewModel()
            vm.joinRoom("Solo", 1111)
            val roomChannel = vm.uiState.value.channel
            vm.incrementChannel()
            vm.decrementChannel()
            vm.selectChannel(3)
            assertEquals(roomChannel, vm.uiState.value.channel)
        }

    @Test
    fun `same room code maps to the same wire channel`() =
        runTest {
            val vm = RadioMainViewModel()
            vm.joinRoom("A", 7777)
            val first = vm.uiState.value.channel
            vm.leaveRoom()
            vm.joinRoom("B", 7777) // different name, same code → same wire channel
            assertEquals(first, vm.uiState.value.channel)
        }

    @Test
    fun `toggleScan flips isScanning`() =
        runTest {
            val vm = RadioMainViewModel()
            vm.toggleScan()
            assertTrue(vm.uiState.value.isScanning)
            vm.toggleScan()
            assertFalse(vm.uiState.value.isScanning)
        }

    @Test
    fun `cycleTimeLimit steps through the talk limits and wraps`() =
        runTest {
            val vm = RadioMainViewModel()
            val seen =
                List(4) {
                    vm.uiState.value.totSeconds
                        .also { vm.cycleTimeLimit() }
                }
            assertEquals(listOf(60, 90, 120, 30), seen)
        }

    @Test
    fun `toggleBusyLockout flips busyLockout`() =
        runTest {
            val vm = RadioMainViewModel()
            assertTrue(vm.uiState.value.busyLockout)
            vm.toggleBusyLockout()
            assertFalse(vm.uiState.value.busyLockout)
        }

    @Test
    fun `cycleSquelch cycles through all levels`() =
        runTest {
            val vm = RadioMainViewModel()
            assertEquals(SquelchLevel.MEDIUM, vm.uiState.value.squelchLevel)
            vm.cycleSquelch()
            assertEquals(SquelchLevel.HIGH, vm.uiState.value.squelchLevel)
            vm.cycleSquelch()
            assertEquals(SquelchLevel.OPEN, vm.uiState.value.squelchLevel)
            vm.cycleSquelch()
            assertEquals(SquelchLevel.LOW, vm.uiState.value.squelchLevel)
            vm.cycleSquelch()
            assertEquals(SquelchLevel.MEDIUM, vm.uiState.value.squelchLevel)
        }
}
