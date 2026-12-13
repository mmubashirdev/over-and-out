package app.overandout.radio.ui.screens.diagnostics

/**
 * UI state for the Diagnostics screen.
 */
data class DiagnosticsUiState(
    val networkStatus: NetworkStatus             = NetworkStatus(),
    val deviceInfo: DeviceInfo                   = DeviceInfo(),
    val transport: TransportInfo                 = TransportInfo(),
    val latencySamples: List<Float>              = sampleLatency(),
)

data class NetworkStatus(
    val isConnected: Boolean   = true,
    val connectionType: String = "Wi-Fi (2.4 GHz)",
    val signalLevel: Int       = 4,
    val packetLoss: Double     = 0.8,
    val jitterMs: Int          = 12,
    val latencyMs: Int         = 148,
)

data class DeviceInfo(
    val model: String       = "Pixel 8",
    val androidVersion: Int = 15,
    val batteryPercent: Int = 87,
)

data class TransportInfo(
    val multicastSupported: Boolean  = true,
    val wifiDirectAvailable: Boolean = true,
)

/** Fake latency samples for the sparkline chart. */
private fun sampleLatency(): List<Float> = listOf(
    40f, 55f, 48f, 62f, 70f, 58f, 65f, 72f, 60f, 80f,
    75f, 68f, 90f, 85f, 78f, 92f, 88f, 95f, 82f, 100f,
)
