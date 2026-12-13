package app.overandout.radio.ui.screens.emergency

/**
 * UI state for the Emergency Alert screen.
 */
data class EmergencyAlertUiState(
    val broadcastChannel: Int = 1,
    val countdownSeconds: Int = 30,
    val isActive: Boolean     = true,
)
