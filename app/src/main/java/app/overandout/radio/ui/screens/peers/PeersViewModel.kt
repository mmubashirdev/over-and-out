package app.overandout.radio.ui.screens.peers

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Manages [PeersUiState] for the Peers screen.
 * Peer discovery will be driven by a PeerRepository injected here later.
 */
class PeersViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(PeersUiState())
    val uiState: StateFlow<PeersUiState> = _uiState.asStateFlow()

    fun selectTab(tab: PeersTab) = _uiState.update { it.copy(selectedTab = tab) }

    fun triggerRadioCheck() {
        // Stub: will broadcast a radio-check ping via transport layer
    }
}
