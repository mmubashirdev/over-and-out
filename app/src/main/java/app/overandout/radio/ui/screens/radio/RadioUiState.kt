package app.overandout.radio.ui.screens.radio

/**
 * Immutable UI state for the Radio Main screen.
 * The ViewModel produces this; the composable observes it.
 */
data class RadioUiState(
    val channel: Int               = 3,
    val channelName: String        = "Alpha Squad",
    val squadName: String          = "Alpha",
    val signalLevel: Int           = 4,          // 0–5 bars
    val isConnected: Boolean       = true,
    val isLocked: Boolean          = false,
    val isScanning: Boolean        = false,
    val isMonitoring: Boolean      = false,
    val isPttActive: Boolean       = false,
    val squelchLevel: SquelchLevel = SquelchLevel.MEDIUM,
    val totSeconds: Int            = 60,
    val busyLockout: Boolean       = true,
    // ── New fields matching the reference image ──────────────────────────
    val peerCount: Int             = 3,          // "👥 3" in status header
    val batteryPercent: Int        = 92,         // "🔋 92%" in status header
    val statusText: String         = "Listening...", // shown on LCD bottom row
)

enum class SquelchLevel(val label: String) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    OPEN("Open"),
}
