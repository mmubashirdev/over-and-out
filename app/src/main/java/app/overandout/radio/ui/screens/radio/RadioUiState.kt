package app.overandout.radio.ui.screens.radio

/**
 * Immutable UI state for the Radio Main screen.
 * The ViewModel produces this; the composable observes it.
 */
data class RadioUiState(
    // Wire channel: 1 = GUARD open net, 2–11 = squad nets,
    // 16–255 = locked rooms (see RoomChannels).
    val channel: Int = 1,
    val channelName: String = "GUARD",
    val squadName: String = "Alpha",
    val signalLevel: Int = 0, // 0–5 bars; 0 until a peer responds
    val isConnected: Boolean = false, // false until service reports a live peer
    val isLocked: Boolean = false,
    val isScanning: Boolean = false,
    val isMonitoring: Boolean = false,
    val isPttActive: Boolean = false,
    val squelchLevel: SquelchLevel = SquelchLevel.MEDIUM,
    val totSeconds: Int = 60,
    val busyLockout: Boolean = true,
    // ── New fields matching the reference image ──────────────────────────
    val peerCount: Int = 0, // 0 until peers are discovered
    val batteryPercent: Int = -1, // -1 = unknown until queried
    val statusText: String = "Listening\u2026", // shown on LCD bottom row
    // ── Locked room (private net keyed by name + code) ────────────────────
    val roomName: String? = null,
    val roomCode: String? = null,
) {
    val isInRoom: Boolean get() = roomName != null
}

enum class SquelchLevel(
    val label: String,
) {
    LOW("Low"),
    MEDIUM("Medium"),
    HIGH("High"),
    OPEN("Open"),
}
