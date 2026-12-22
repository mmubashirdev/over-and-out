package app.overandout.radio.ui.screens.settings

import app.overandout.core.AppTheme
import app.overandout.core.RadioSettings
import app.overandout.core.SquelchLevel
import app.overandout.radio.data.RadioForegroundService
import app.overandout.radio.ui.RadioServiceViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

/** Shows and changes the saved [RadioSettings]; the service applies them immediately. */
class SettingsViewModel : RadioServiceViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    override fun CoroutineScope.observe(svc: RadioForegroundService) {
        val transports = svc.transportManager
        _uiState.update {
            it.copy(deviceId = svc.settingsRepository.deviceId, wifiDirectSupported = transports.wifiDirect.supported)
        }
        svc.settingsRepository.state
            .onEach { s -> _uiState.update { it.copy(settings = s) } }
            .launchIn(this)
        combine(
            transports.wifiSsid,
            transports.wifiAware.available,
            transports.wifiDirect.connected,
            transports.lora.connected,
        ) { ssid, aware, direct, lora ->
            _uiState.update {
                it.copy(wifiSsid = ssid, wifiAwareAvailable = aware, wifiDirectConnected = direct, loraConnected = lora)
            }
        }.launchIn(this)
    }

    fun change(edit: (RadioSettings) -> RadioSettings) {
        service?.settingsRepository?.update(edit) ?: _uiState.update { it.copy(settings = edit(it.settings)) }
    }

    fun setCallsign(value: String) {
        val callsign = RadioSettings.cleanCallsign(value).trim()
        if (!RadioSettings.isValidCallsign(callsign)) return
        change { it.copy(callsign = callsign) }
        service?.peerRepository?.radioCheck() // tell the others right away
    }

    fun toggleScanChannel(channel: Int) =
        change {
            val list = if (channel in it.scanList) it.scanList - channel else it.scanList + channel
            it.copy(scanList = list.ifEmpty { it.scanList }) // at least one channel
        }

    fun cyclePriorityChannel() = change { it.copy(priorityChannel = it.priorityChannel % RadioSettings.MAX_CHANNEL + 1) }

    fun cycleHangTime() = change { it.copy(hangTimeSeconds = RadioSettings.HANG_RANGE.toList().after(it.hangTimeSeconds)) }

    fun cycleHeartbeat() = change { it.copy(heartbeatMs = RadioSettings.HEARTBEAT_STEPS.after(it.heartbeatMs)) }

    fun cycleTimeLimit() = change { it.copy(totSeconds = RadioSettings.TOT_STEPS.after(it.totSeconds)) }

    fun cycleSquelch() = change { it.copy(squelch = SquelchLevel.entries.after(it.squelch)) }

    fun cycleTheme() = change { it.copy(theme = AppTheme.entries.after(it.theme)) }

    /** Bluetooth devices already paired in Android's settings: address to name. */
    fun pairedDevices(): List<Pair<String, String>> =
        service
            ?.transportManager
            ?.lora
            ?.pairedDevices()
            .orEmpty()

    private fun <T> List<T>.after(current: T): T = this[(indexOf(current) + 1) % size]
}
