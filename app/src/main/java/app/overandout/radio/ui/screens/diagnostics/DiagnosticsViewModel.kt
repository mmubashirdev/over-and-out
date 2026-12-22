package app.overandout.radio.ui.screens.diagnostics

import app.overandout.radio.data.RadioForegroundService
import app.overandout.radio.ui.RadioServiceViewModel
import app.overandout.radio.ui.components.shortName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

/**
 * Live link figures. Loss and jitter are those of the last transmission heard;
 * latency is half the round trip of the last answered PING.
 */
class DiagnosticsViewModel : RadioServiceViewModel() {
    private val _uiState = MutableStateFlow(DiagnosticsUiState())
    val uiState: StateFlow<DiagnosticsUiState> = _uiState.asStateFlow()

    override fun CoroutineScope.observe(svc: RadioForegroundService) {
        val links = svc.transportManager
        combine(links.stats, links.peers, links.activeTransport) { stats, peers, active ->
            val online = peers.filter { it.isOnline }
            _uiState.update { state ->
                state.copy(
                    networkStatus =
                        NetworkStatus(
                            isConnected = online.isNotEmpty(),
                            connectionType = active.shortName(),
                            signalLevel = online.maxOfOrNull { it.signalBars } ?: 0,
                            packetLoss = stats.packetLoss,
                            jitterMs = stats.jitterMs,
                            latencyMs = stats.latencyMs,
                            peerCount = online.size,
                            packetsReceived = stats.packetsReceived,
                        ),
                    latencySamples = stats.latencySamples,
                )
            }
        }.launchIn(this)

        combine(
            links.udpMesh.ready,
            links.wifiDirect.connected,
            links.wifiAware.available,
            links.lora.connected,
            svc.settingsRepository.state,
        ) { udp, direct, aware, lora, settings ->
            listOf(
                TransportStatus("Wi-Fi / Hotspot", if (udp) "Ready" else "No network", udp),
                TransportStatus(
                    "Wi-Fi Direct",
                    when {
                        !links.wifiDirect.supported -> "Not supported"
                        direct -> "Connected"
                        settings.wifiDirect -> "Searching"
                        else -> "Off"
                    },
                    direct,
                ),
                TransportStatus("Wi-Fi Aware", if (aware) "Available" else "Not available", aware),
                TransportStatus(
                    "LoRa Bridge",
                    when {
                        lora -> "Connected"
                        settings.loraAddress != null -> "Connecting"
                        else -> "Off"
                    },
                    lora,
                ),
            )
        }.onEach { list -> _uiState.update { it.copy(transports = list) } }
            .launchIn(this)

        svc.battery.percent
            .onEach { percent -> _uiState.update { it.copy(deviceInfo = it.deviceInfo.copy(batteryPercent = percent)) } }
            .launchIn(this)
    }
}
