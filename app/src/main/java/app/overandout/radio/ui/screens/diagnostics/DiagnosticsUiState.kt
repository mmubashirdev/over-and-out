package app.overandout.radio.ui.screens.diagnostics

/**
 * UI state for the Diagnostics screen.
 */
data class DiagnosticsUiState(
    val networkStatus: NetworkStatus = NetworkStatus(),
    val deviceInfo: DeviceInfo = DeviceInfo(),
    val transport: TransportInfo = TransportInfo(),
    val latencySamples: List<Float> = emptyList(),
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


