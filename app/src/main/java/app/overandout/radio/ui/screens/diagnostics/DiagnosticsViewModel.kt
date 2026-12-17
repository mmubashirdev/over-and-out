package app.overandout.radio.ui.screens.diagnostics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.overandout.core.TransportChannel
import app.overandout.radio.data.RadioForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

/**
 * Manages [DiagnosticsUiState], pulling live metrics from [TransportManager.stats].
 */
class DiagnosticsViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(DiagnosticsUiState())
    val uiState: StateFlow<DiagnosticsUiState> = _uiState.asStateFlow()

    fun attachService(svc: RadioForegroundService) {
        svc.transportManager.stats
            .onEach { stats ->
                val peerCount =
                    svc.peerRepository.peers.value
                        .count { it.isOnline }
                val transport = stats.lastTransport
                val rssi = stats.rssi
                _uiState.update { state ->
                    state.copy(
                        networkStatus =
                            NetworkStatus(
                                isConnected = transport != TransportChannel.NONE,
                                connectionType = transport.friendlyName(),
                                signalLevel = rssiToBars(rssi),
                                packetLoss = stats.packetLoss,
                                jitterMs = stats.jitterMs,
                                latencyMs = stats.latencyMs,
                            ),
                        transport =
                            TransportInfo(
                                multicastSupported = true,
                                wifiDirectAvailable =
                                    svc.transportManager.wifiDirect.peers.value
                                        .isNotEmpty() ||
                                        transport == TransportChannel.WIFI_DIRECT,
                                wifiAwareAvailable =
                                    svc.transportManager.wifiAware.available.value ||
                                        transport == TransportChannel.WIFI_AWARE,
                                loraConnected = svc.transportManager.lora.connected.value,
                                activeTransport = transport.name,
                                peerCount = peerCount,
                            ),
                        latencySamples = stats.latencySamples,
                    )
                }
            }.launchIn(viewModelScope)
    }

    private fun rssiToBars(rssi: Int?): Int =
        when {
            rssi == null -> 0
            rssi >= -50 -> 5
            rssi >= -60 -> 4
            rssi >= -70 -> 3
            rssi >= -80 -> 2
            rssi >= -90 -> 1
            else -> 0
        }

    private fun TransportChannel.friendlyName(): String =
        when (this) {
            TransportChannel.WIFI_DIRECT -> "Wi-Fi Direct P2P"
            TransportChannel.WIFI_AWARE -> "Wi-Fi Aware (NAN)"
            TransportChannel.UDP_MESH -> "UDP Mesh (LAN)"
            TransportChannel.RELAY_PHONE -> "Relay Phone"
            TransportChannel.LORA_BRIDGE -> "LoRa Bridge"
            TransportChannel.NONE -> "No connection"
        }
}
