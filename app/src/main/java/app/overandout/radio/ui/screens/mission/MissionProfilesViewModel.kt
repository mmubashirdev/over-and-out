package app.overandout.radio.ui.screens.mission

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Manages [MissionProfilesUiState].
 * Active profile will be persisted to DataStore and applied to the radio
 * transport layer in the next phase.
 */
class MissionProfilesViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(MissionProfilesUiState())
    val uiState: StateFlow<MissionProfilesUiState> = _uiState.asStateFlow()

    fun selectProfile(profileId: String) =
        _uiState.update { it.copy(selectedProfileId = profileId) }

    fun toggleFeaturesExpanded() =
        _uiState.update { it.copy(featuresExpanded = !it.featuresExpanded) }

    fun applyProfile(): String =
        _uiState.value.selectedProfileId   // returns ID; caller navigates or shows confirmation
}
