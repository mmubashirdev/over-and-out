package app.overandout.radio.ui.screens.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.overandout.radio.data.RadioForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlin.math.cos
import kotlin.math.sin

/**
 * Manages [SquadMapUiState] for the Squad Map screen.
 *
 * Without GPS the map is relative: "You" sit at the centre (0.5, 0.5) and
 * peers are placed at angles derived from their peer-id hash, spaced by an
 * estimated distance derived from RSSI (stronger = closer to centre).
 *
 * This keeps the map useful without requiring location permissions or GPS fix.
 */
class SquadMapViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(SquadMapUiState())
    val uiState: StateFlow<SquadMapUiState> = _uiState.asStateFlow()

    fun attachService(svc: RadioForegroundService) {
        svc.peerRepository.peers
            .onEach { peers ->
                val online = peers.filter { it.isOnline }
                val markers =
                    online.mapIndexed { idx, info ->
                        if (info.callsign == "You") {
                            PeerMarker("You", 0, 0.50f, 0.52f, isYou = true)
                        } else {
                            // Distribute peers in a ring; RSSI controls radius
                            val angle = (idx.toDouble() / maxOf(online.size - 1, 1)) * 2 * Math.PI
                            val rssiNorm = ((info.rssi ?: -80) + 100).coerceIn(0, 60) / 60.0 // 0..1
                            val radius = 0.15 + (1 - rssiNorm) * 0.25 // 0.15..0.40 of canvas
                            val distMeters = ((1 - rssiNorm) * 200).toInt()
                            PeerMarker(
                                callsign = info.callsign,
                                distanceMeters = distMeters,
                                offsetX = (0.50 + radius * cos(angle)).toFloat().coerceIn(0.05f, 0.95f),
                                offsetY = (0.52 + radius * sin(angle)).toFloat().coerceIn(0.05f, 0.95f),
                            )
                        }
                    }
                _uiState.update { state ->
                    state.copy(
                        peers = markers,
                        onlineCount = online.size,
                    )
                }
            }.launchIn(viewModelScope)
    }

    fun selectTab(tab: MapTab) = _uiState.update { it.copy(selectedTab = tab) }
}
