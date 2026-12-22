package app.overandout.radio.ui.screens.diagnostics

import android.os.Build
import app.overandout.core.TransportChannel
import app.overandout.radio.ui.components.shortName
import java.util.Locale

/**
 * UI state for the Diagnostics screen.
 */
data class DiagnosticsUiState(
    val networkStatus: NetworkStatus = NetworkStatus(),
    val deviceInfo: DeviceInfo = DeviceInfo(),
    val transports: List<TransportStatus> = emptyList(),
    val latencySamples: List<Float> = emptyList(),
) {
    /** Plain-text report for sharing. Contains no names, locations or audio. */
    fun report(): String =
        buildString {
            appendLine("Over & Out diagnostics")
            appendLine("Phone: ${deviceInfo.model}, Android ${deviceInfo.androidVersion}, battery ${deviceInfo.batteryLabel}")
            appendLine("Link: ${networkStatus.connectionType}, ${networkStatus.peerCount} phones in range")
            appendLine(
                String.format(
                    Locale.ROOT,
                    "Signal %d/5, loss %.1f%%, jitter %d ms, latency %d ms",
                    networkStatus.signalLevel,
                    networkStatus.packetLoss,
                    networkStatus.jitterMs,
                    networkStatus.latencyMs,
                ),
            )
            appendLine("Packets received: ${networkStatus.packetsReceived}")
            transports.forEach { appendLine("${it.label}: ${it.status}") }
        }
}

data class NetworkStatus(
    val isConnected: Boolean = false,
    val connectionType: String = TransportChannel.NONE.shortName(),
    val signalLevel: Int = 0,
    val packetLoss: Double = 0.0,
    val jitterMs: Int = 0,
    val latencyMs: Int = 0,
    val peerCount: Int = 0,
    val packetsReceived: Long = 0,
)

data class DeviceInfo(
    val model: String = Build.MODEL.orEmpty(),
    val androidVersion: String = Build.VERSION.RELEASE.orEmpty(),
    val batteryPercent: Int = -1,
) {
    val batteryLabel: String get() = if (batteryPercent < 0) "--" else "$batteryPercent%"
}

data class TransportStatus(
    val label: String,
    val status: String,
    val isUp: Boolean,
)
