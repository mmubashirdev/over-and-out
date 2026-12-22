package app.overandout.radio.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.overandout.radio.data.RadioForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

/**
 * Manages [SettingsUiState]. Persistence will be delegated to a
 * DataStore-backed SettingsRepository injected here later.
 *
 * Call [attachService] once bound to [RadioForegroundService] to receive
 * live transport values (Wi-Fi SSID, Wi-Fi Aware availability, relay state).
 */
class SettingsViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private var service: RadioForegroundService? = null

    fun attachService(svc: RadioForegroundService) {
        service = svc

        svc.transportManager.wifiSsid
            .onEach { ssid ->
                _uiState.update { it.copy(wifiSsid = ssid) }
            }.launchIn(viewModelScope)

        svc.transportManager.wifiAware.available
            .onEach { available ->
                _uiState.update { it.copy(wifiAwareAvailable = available) }
            }.launchIn(viewModelScope)

        svc.transportManager.relay.relayEnabled
            .onEach { enabled ->
                _uiState.update { it.copy(phoneRelayEnabled = enabled) }
            }.launchIn(viewModelScope)

        val current = svc.peerRepository.heartbeatIntervalMs
        _uiState.update {
            it.copy(
                heartbeatIntervalMs = current,
                heartbeatLabel = heartbeatLabel(current),
            )
        }
    }

    fun setChannelScan(enabled: Boolean) = _uiState.update { it.copy(channelScanEnabled = enabled) }

    fun setBusyLockout(enabled: Boolean) = _uiState.update { it.copy(busyLockout = enabled) }

    /** Cycles the peer heartbeat period: 10 s → 30 s → 60 s → Off → 10 s. */
    fun cycleHeartbeat() {
        val steps = HEARTBEAT_STEPS
        val next = steps[(steps.indexOf(_uiState.value.heartbeatIntervalMs) + 1) % steps.size]
        _uiState.update {
            it.copy(
                heartbeatIntervalMs = next,
                heartbeatLabel = heartbeatLabel(next),
            )
        }
        service?.peerRepository?.setHeartbeatInterval(next)
    }

    private fun heartbeatLabel(intervalMs: Long): String =
        when (intervalMs) {
            0L -> "Off"
            else -> "${intervalMs / MILLIS_PER_SECOND} sec"
        }

    fun setVoiceFilter(enabled: Boolean) = _uiState.update { it.copy(voiceFilter = enabled) }

    fun setVibration(enabled: Boolean) = _uiState.update { it.copy(vibration = enabled) }

    fun setCueVolume(value: Float) = _uiState.update { it.copy(cueVolume = value) }

    fun setPhoneRelay(enabled: Boolean) {
        _uiState.update { it.copy(phoneRelayEnabled = enabled) }
        service?.transportManager?.relay?.setRelayEnabled(enabled)
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1000L
        val HEARTBEAT_STEPS = longArrayOf(10_000, 30_000, 60_000, 0)
    }
}
