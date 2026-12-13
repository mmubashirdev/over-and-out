package app.overandout.radio.ui.screens.radio

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Holds and mutates [RadioUiState] for the Radio Main screen.
 * Business logic (actual audio, Bluetooth transport) will be injected later
 * via a RadioRepository interface; this ViewModel only manages UI state for now.
 */
class RadioMainViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(RadioUiState())
    val uiState: StateFlow<RadioUiState> = _uiState.asStateFlow()

    // ── Channel ──────────────────────────────────────────────────────────────

    fun incrementChannel() = _uiState.update { state ->
        val next = if (state.channel >= MAX_CHANNEL) 1 else state.channel + 1
        state.copy(channel = next, statusText = "Listening...")
    }

    fun decrementChannel() = _uiState.update { state ->
        val prev = if (state.channel <= 1) MAX_CHANNEL else state.channel - 1
        state.copy(channel = prev, statusText = "Listening...")
    }

    // ── PTT ──────────────────────────────────────────────────────────────────

    fun onPttDown() = _uiState.update { it.copy(isPttActive = true, statusText = "Transmitting...") }

    fun onPttUp() = _uiState.update { it.copy(isPttActive = false, statusText = "Listening...") }

    // ── Controls ─────────────────────────────────────────────────────────────

    fun toggleLock() = _uiState.update { it.copy(isLocked = !it.isLocked) }

    fun toggleScan() = _uiState.update { it.copy(isScanning = !it.isScanning) }

    fun toggleMonitor() = _uiState.update { it.copy(isMonitoring = !it.isMonitoring) }

    fun toggleBusyLockout() = _uiState.update { it.copy(busyLockout = !it.busyLockout) }

    fun cycleSquelch() = _uiState.update { state ->
        val levels  = SquelchLevel.entries
        val nextIdx = (levels.indexOf(state.squelchLevel) + 1) % levels.size
        state.copy(squelchLevel = levels[nextIdx])
    }

    private companion object {
        const val MAX_CHANNEL = 11
    }
}
