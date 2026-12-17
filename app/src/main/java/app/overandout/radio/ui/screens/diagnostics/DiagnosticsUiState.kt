package app.overandout.radio.ui.screens.diagnostics

/**
 * UI state for the Diagnostics screen.
 */
data class DiagnosticsUiState(
    val networkStatus: NetworkStatus = NetworkStatus(),
    val deviceInfo: DeviceInfo = DeviceInfo(),
    val transport: TransportInfo = TransportInfo(),
    val latencySamples: List<Float> = sampleLatency(),
)

data class NetworkStatus(
    val isConnected: Boolean = false,
    val connectionType: String = "No connection",
    val signalLevel: Int = 0,
    val packetLoss: Double = 0.0,
    val jitterMs: Int = 0,
    val latencyMs: Int = 0,
)

data class DeviceInfo(
    val model: String = android.os.Build.MODEL,
    val androidVersion: Int = android.os.Build.VERSION.SDK_INT,
    val batteryPercent: Int = -1,
)

data class TransportInfo(
    val multicastSupported: Boolean = true,
    val wifiDirectAvailable: Boolean = false,
    val wifiAwareAvailable: Boolean = false,
    val loraConnected: Boolean = false,
    val activeTransport: String = "NONE",
    val peerCount: Int = 0,
)

/** Seed latency samples used before any real data arrives. */
private fun sampleLatency(): List<Float> =
    listOf(
        40f,
        55f,
        48f,
        62f,
        70f,
        58f,
        65f,
        72f,
        60f,
        80f,
        75f,
        68f,
        90f,
        85f,
        78f,
        92f,
        88f,
        95f,
        82f,
        100f,
    )
