package app.overandout.radio.ui.screens.peers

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
 * Manages [PeersUiState] for the Peers screen.
 *
 * Call [attachService] once the Activity has bound to [RadioForegroundService]
 * to start receiving live peer updates.
 */
class PeersViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(PeersUiState())
    val uiState: StateFlow<PeersUiState> = _uiState.asStateFlow()

    private var service: RadioForegroundService? = null

    fun attachService(svc: RadioForegroundService) {
        service = svc

        svc.peerRepository.peers.onEach { peerInfoList ->
            val now = System.currentTimeMillis()
            val online = peerInfoList
                .filter { it.isOnline }
                .map { info ->
                    Peer(
                        callsign     = info.callsign,
                        unitId       = info.peerId,
                        signalLevel  = info.signalBars,
                        isOnline     = true,
                    )
                }
            val lastSeen = peerInfoList
                .filter { !it.isOnline }
                .map { info ->
                    val agoMs  = now - info.seenAtMs
                    val agoMin = (agoMs / 60_000).toInt()
                    val label  = when {
                        agoMin < 1  -> "just now"
                        agoMin == 1 -> "1 min ago"
                        else        -> "$agoMin min ago"
                    }
                    Peer(
                        callsign      = info.callsign,
                        unitId        = info.peerId,
                        signalLevel   = 0,
                        isOnline      = false,
                        lastSeenLabel = label,
                    )
                }
            _uiState.update { it.copy(onlineMembers = online, lastSeenMembers = lastSeen) }
        }.launchIn(viewModelScope)
    }

    fun selectTab(tab: PeersTab) = _uiState.update { it.copy(selectedTab = tab) }

    fun triggerRadioCheck() {
        // Sends a PING via all transports so every peer can respond with PONG
        service?.transportManager?.let { tm ->
            val ping = app.overandout.core.Packet(
                id    = java.util.UUID.randomUUID().toString().take(8),
                srcId = "local",
                seqNo = System.currentTimeMillis().toInt(),
                channel = 0,
                type  = app.overandout.core.PacketType.PING,
            )
            tm.send(ping)
        }
    }
}
