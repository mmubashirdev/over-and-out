package app.overandout.radio.ui.screens.radio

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
            assertEquals(3, state.channel)
            assertEquals("Alpha Squad", state.channelName)
            assertEquals(4, state.signalLevel)
            assertFalse(state.isPttActive)
            assertFalse(state.isLocked)
            assertFalse(state.isScanning)
            assertFalse(state.isMonitoring)
            assertTrue(state.busyLockout)
            assertEquals(SquelchLevel.MEDIUM, state.squelchLevel)
            assertEquals("Listening...", state.statusText)
        }

    @Test
    fun `incrementChannel wraps from 11 to 1`() =
        runTest {
            val vm = RadioMainViewModel()
            repeat(8) { vm.incrementChannel() } // 3 -> 11
            assertEquals(11, vm.uiState.value.channel)
            vm.incrementChannel()
            assertEquals(1, vm.uiState.value.channel)
        }

    @Test
    fun `decrementChannel wraps from 1 to 11`() =
        runTest {
            val vm = RadioMainViewModel()
            repeat(2) { vm.decrementChannel() } // 3 -> 2 -> 1
            assertEquals(1, vm.uiState.value.channel)
            vm.decrementChannel()
            assertEquals(11, vm.uiState.value.channel)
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
    fun `toggleLock flips isLocked`() =
        runTest {
            val vm = RadioMainViewModel()
            vm.toggleLock()
            assertTrue(vm.uiState.value.isLocked)
            vm.toggleLock()
            assertFalse(vm.uiState.value.isLocked)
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
    fun `toggleMonitor flips isMonitoring`() =
        runTest {
            val vm = RadioMainViewModel()
            vm.toggleMonitor()
            assertTrue(vm.uiState.value.isMonitoring)
            vm.toggleMonitor()
            assertFalse(vm.uiState.value.isMonitoring)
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
