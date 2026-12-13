package app.overandout.radio.ui.screens.settings

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Manages [SettingsUiState]. Persistence will be delegated to a
 * DataStore-backed SettingsRepository injected here later.
 */
class SettingsViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    fun setChannelScan(enabled: Boolean)  = _uiState.update { it.copy(channelScanEnabled = enabled) }
    fun setBusyLockout(enabled: Boolean)  = _uiState.update { it.copy(busyLockout = enabled) }
    fun setVoiceFilter(enabled: Boolean)  = _uiState.update { it.copy(voiceFilter = enabled) }
    fun setVibration(enabled: Boolean)    = _uiState.update { it.copy(vibration = enabled) }
    fun setCueVolume(value: Float)        = _uiState.update { it.copy(cueVolume = value) }
}
