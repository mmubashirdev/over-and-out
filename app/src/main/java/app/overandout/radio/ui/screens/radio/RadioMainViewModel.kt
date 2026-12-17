package app.overandout.radio.ui.screens.radio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.overandout.radio.data.RadioForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

/**
 * Manages [RadioUiState] for the Radio Main screen.
 *
 * When the app binds to [RadioForegroundService], call [attachService] to wire
 * real peer count, signal level, and PTT state through to the UI.
 * Before binding (or in preview), the ViewModel uses sensible defaults.
 */
class RadioMainViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(RadioUiState())
    val uiState: StateFlow<RadioUiState> = _uiState.asStateFlow()

    private var service: RadioForegroundService? = null

    /** Called by the Activity once the service binding is established. */
    fun attachService(svc: RadioForegroundService) {
        service = svc

        // Sync the radio channel with whatever the UI is already showing
        svc.setChannel(_uiState.value.channel)

        // Live peer count + signal level
        svc.peerRepository.peers
            .onEach { peers ->
                val online = peers.count { it.isOnline }
                val bestRssi = peers.maxOfOrNull { it.rssi ?: Int.MIN_VALUE }
                _uiState.update { state ->
                    state.copy(
                        peerCount = online,
                        signalLevel = rssiToBars(bestRssi),
                        isConnected = online > 1,
                    )
                }
            }.launchIn(viewModelScope)

        // Active transport → channel name shown in LCD
        svc.transportManager.activeTransport
            .onEach { transport ->
                _uiState.update { it.copy(statusText = "via ${transport.name.replace('_', ' ')}") }
            }.launchIn(viewModelScope)

        // TX/RX activity → PTT state + LCD status line
        combine(svc.audioPipeline.txActive, svc.audioPipeline.rxActive) { tx, rx -> tx to rx }
            .onEach { (tx, rx) ->
                _uiState.update {
                    it.copy(
                        isPttActive = tx,
                        statusText =
                            when {
                                tx -> "Transmitting…"
                                rx -> "Receiving…"
                                else -> "Listening…"
                            },
                    )
                }
            }.launchIn(viewModelScope)
    }

    // ── Channel ──────────────────────────────────────────────────────────────

    fun incrementChannel() =
        _uiState.update { state ->
            val next = if (state.channel >= MAX_CHANNEL) 1 else state.channel + 1
            service?.setChannel(next)
            state.copy(channel = next, statusText = "Listening…")
        }

    fun decrementChannel() =
        _uiState.update { state ->
            val prev = if (state.channel <= 1) MAX_CHANNEL else state.channel - 1
            service?.setChannel(prev)
            state.copy(channel = prev, statusText = "Listening…")
        }

    // ── PTT ──────────────────────────────────────────────────────────────────

    fun onPttDown() {
        service?.pttDown()
            ?: _uiState.update { it.copy(isPttActive = true, statusText = "Transmitting…") }
    }

    fun onPttUp() {
        service?.pttUp()
            ?: _uiState.update { it.copy(isPttActive = false, statusText = "Listening…") }
    }

    // ── Controls ─────────────────────────────────────────────────────────────

    fun toggleLock() = _uiState.update { it.copy(isLocked = !it.isLocked) }

    fun toggleScan() = _uiState.update { it.copy(isScanning = !it.isScanning) }

    fun toggleMonitor() = _uiState.update { it.copy(isMonitoring = !it.isMonitoring) }

    fun toggleBusyLockout() = _uiState.update { it.copy(busyLockout = !it.busyLockout) }

    fun cycleSquelch() =
        _uiState.update { state ->
            val levels = SquelchLevel.entries
            val nextIdx = (levels.indexOf(state.squelchLevel) + 1) % levels.size
            state.copy(squelchLevel = levels[nextIdx])
        }

    private fun rssiToBars(rssi: Int?): Int =
        when {
            rssi == null || rssi == Int.MIN_VALUE -> 0
            rssi >= -50 -> 5
            rssi >= -60 -> 4
            rssi >= -70 -> 3
            rssi >= -80 -> 2
            rssi >= -90 -> 1
            else -> 0
        }

    private companion object {
        const val MAX_CHANNEL = 11
    }
}
