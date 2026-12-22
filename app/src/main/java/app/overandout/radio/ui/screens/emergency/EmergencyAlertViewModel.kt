package app.overandout.radio.ui.screens.emergency

import androidx.lifecycle.viewModelScope
import app.overandout.radio.data.RadioForegroundService
import app.overandout.radio.ui.RadioServiceViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Sends the emergency alert until it is cancelled or the countdown ends. The
 * countdown pauses while the user is talking, so the alert never ends mid-sentence.
 */
class EmergencyAlertViewModel : RadioServiceViewModel() {
    private val _uiState = MutableStateFlow(EmergencyAlertUiState())
    val uiState: StateFlow<EmergencyAlertUiState> = _uiState.asStateFlow()

    private var countdownJob: Job? = null

    override fun CoroutineScope.observe(svc: RadioForegroundService) {
        if (_uiState.value.isActive) svc.startEmergency()
        svc.audioPipeline.txActive
            .onEach { talking -> _uiState.update { it.copy(isTalking = talking) } }
            .launchIn(this)
        svc.transportManager.peers
            .onEach { peers -> _uiState.update { state -> state.copy(peerCount = peers.count { it.isOnline }) } }
            .launchIn(this)
    }

    fun startAlert() {
        if (_uiState.value.isActive) return
        _uiState.update { it.copy(isActive = true, countdownSeconds = EmergencyAlertUiState.ALERT_SECONDS) }
        service?.startEmergency()
        countdownJob =
            viewModelScope.launch {
                while (_uiState.value.countdownSeconds > 0) {
                    delay(1_000L)
                    _uiState.update { if (it.isTalking) it else it.copy(countdownSeconds = it.countdownSeconds - 1) }
                }
                endAlert()
            }
    }

    fun endAlert() {
        _uiState.update { it.copy(isActive = false) }
        service?.pttUp()
        service?.stopEmergency()
        countdownJob?.cancel()
    }

    fun onPttDown() {
        service?.pttDown()
    }

    fun onPttUp() {
        service?.pttUp()
    }
}
