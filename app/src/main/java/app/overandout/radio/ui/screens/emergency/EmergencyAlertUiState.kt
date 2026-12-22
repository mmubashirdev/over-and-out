package app.overandout.radio.ui.screens.emergency

/**
 * UI state for the Emergency Alert screen.
 */
data class EmergencyAlertUiState(
    val countdownSeconds: Int = ALERT_SECONDS,
    val isActive: Boolean = false,
    val isTalking: Boolean = false,
    val peerCount: Int = 0,
) {
    companion object {
        const val ALERT_SECONDS = 30
    }
}
