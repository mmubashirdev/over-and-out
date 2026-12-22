package app.overandout.radio.ui.screens.peers

import app.overandout.core.PeerInfo
import app.overandout.core.TransportChannel
import app.overandout.radio.data.RadioForegroundService
import app.overandout.radio.ui.RadioServiceViewModel
import app.overandout.radio.ui.components.shortName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

/** Manages [PeersUiState] for the Peers screen. */
class PeersViewModel : RadioServiceViewModel() {
    private val _uiState = MutableStateFlow(PeersUiState())
    val uiState: StateFlow<PeersUiState> = _uiState.asStateFlow()

    override fun CoroutineScope.observe(svc: RadioForegroundService) {
        svc.peerRepository.peers
            .onEach { list ->
                val self = list.firstOrNull { it.callsign == "You" }
                _uiState.update { state ->
                    state.copy(
                        channel = self?.channel ?: state.channel,
                        peers = list.map { toPeer(it, isYou = it === self) },
                    )
                }
            }.launchIn(this)
    }

    fun selectTab(tab: PeersTab) = _uiState.update { it.copy(selectedTab = tab) }

    /** Announces this phone; every phone in range answers and shows up as online. */
    fun triggerRadioCheck() {
        service?.peerRepository?.radioCheck()
    }

    private fun toPeer(
        info: PeerInfo,
        isYou: Boolean,
    ) = Peer(
        callsign = info.callsign,
        unitId = info.peerId,
        signalLevel = if (info.isOnline) info.signalBars else 0,
        isOnline = info.isOnline,
        isYou = isYou,
        channel = info.channel,
        seenAtMs = info.seenAtMs,
        via = if (info.transport == TransportChannel.NONE) "" else info.transport.shortName(),
    )
}
