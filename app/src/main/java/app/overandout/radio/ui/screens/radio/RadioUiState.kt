package app.overandout.radio.ui.screens.radio

import app.overandout.core.SquelchLevel

/**
 * Immutable UI state for the Radio Main screen.
 * The ViewModel produces this; the composable observes it.
 */
data class RadioUiState(
    // Wire channel: 1 = GUARD open net, 2–11 = squad nets,
    // 16–255 = locked rooms (see RoomChannels).
    val channel: Int = 1,
    val channelName: String = "GUARD",
    val signalLevel: Int = 0, // 0–5 bars; 0 until a peer responds
    val isConnected: Boolean = false, // true while at least one other phone is reachable
    val isScanning: Boolean = false,
    val isPttActive: Boolean = false,
    val isReceiving: Boolean = false,
    val squelchLevel: SquelchLevel = SquelchLevel.MEDIUM,
    val totSeconds: Int = 60,
    val busyLockout: Boolean = true,
    val peerCount: Int = 0, // other phones in range
    val batteryPercent: Int = -1, // -1 = unknown until queried
    val statusText: String = LISTENING, // shown on LCD bottom row
    // ── Locked room (private net keyed by name + code) ────────────────────
    val roomName: String? = null,
    val roomCode: String? = null,
) {
    val isInRoom: Boolean get() = roomName != null
    val isLocked: Boolean get() = isInRoom

    companion object {
        const val LISTENING = "Listening\u2026"
        const val TRANSMITTING = "Transmitting\u2026"
    }
}
