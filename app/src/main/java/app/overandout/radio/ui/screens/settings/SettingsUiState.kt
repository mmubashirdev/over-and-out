package app.overandout.radio.ui.screens.settings

import app.overandout.core.RadioSettings

/**
 * Immutable UI state for the Settings screen: the saved settings plus live
 * values from the radio service.
 */
data class SettingsUiState(
    val settings: RadioSettings = RadioSettings(),
    val deviceId: String = "",
    val wifiSsid: String? = null,
    val wifiAwareAvailable: Boolean = false,
    val wifiDirectSupported: Boolean = false,
    val wifiDirectConnected: Boolean = false,
    val loraConnected: Boolean = false,
)
