package app.overandout.radio.ui.screens.emergency

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Manages [EmergencyAlertUiState] and drives the countdown timer.
 * When countdown reaches 0 the alert auto-cancels by notifying the UI.
 */
class EmergencyAlertViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(EmergencyAlertUiState())
    val uiState: StateFlow<EmergencyAlertUiState> = _uiState.asStateFlow()

    /** Callback invoked when the countdown reaches 0 or the user cancels. */
    var onAlertExpired: (() -> Unit)? = null

    private var countdownJob: Job? = null

    init {
        startCountdown()
    }

    fun cancelAlert() {
        countdownJob?.cancel()
        _uiState.update { it.copy(isActive = false) }
        onAlertExpired?.invoke()
    }

    private fun startCountdown() {
        countdownJob =
            viewModelScope.launch {
                while (_uiState.value.countdownSeconds > 0) {
                    delay(1_000L)
                    _uiState.update { it.copy(countdownSeconds = it.countdownSeconds - 1) }
                }
                _uiState.update { it.copy(isActive = false) }
                onAlertExpired?.invoke()
            }
    }
}
