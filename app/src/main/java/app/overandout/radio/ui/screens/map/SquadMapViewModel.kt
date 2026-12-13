package app.overandout.radio.ui.screens.map

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Manages [SquadMapUiState] for the Squad Map screen.
 * Real peer-location updates will be driven by a LocationRepository injected here later.
 */
class SquadMapViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(SquadMapUiState())
    val uiState: StateFlow<SquadMapUiState> = _uiState.asStateFlow()

    fun selectTab(tab: MapTab) = _uiState.update { it.copy(selectedTab = tab) }
}
