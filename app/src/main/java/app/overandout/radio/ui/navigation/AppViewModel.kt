package app.overandout.radio.ui.navigation

import app.overandout.core.AppTheme
import app.overandout.core.RadioSettings
import app.overandout.radio.data.IncomingAlert
import app.overandout.radio.data.RadioForegroundService
import app.overandout.radio.ui.RadioServiceViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

data class AppUiState(
    val theme: AppTheme = AppTheme.TACTICAL_DARK,
    val needsCallsign: Boolean = false,
    val alert: IncomingAlert? = null,
)

/** State that applies on top of every screen. */
class AppViewModel : RadioServiceViewModel() {
    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    override fun CoroutineScope.observe(svc: RadioForegroundService) {
        svc.settingsRepository.state
            .onEach { s -> _uiState.update { it.copy(theme = s.theme, needsCallsign = s.callsign.isBlank()) } }
            .launchIn(this)
        svc.alert.onEach { alert -> _uiState.update { it.copy(alert = alert) } }.launchIn(this)
    }

    fun setCallsign(value: String) {
        val callsign = RadioSettings.cleanCallsign(value).trim()
        if (RadioSettings.isValidCallsign(callsign)) service?.settingsRepository?.update { it.copy(callsign = callsign) }
    }

    /** Uses a generated name so the user can start talking immediately. */
    fun skipCallsign() {
        service?.settingsRepository?.let { repo -> setCallsign("UNIT-${repo.deviceId.take(4)}") }
    }

    fun acknowledgeAlert() {
        service?.acknowledgeAlert()
    }
}
