package app.overandout.radio.ui.screens.settings

/**
 * Immutable UI state for the Settings screen.
 */
data class SettingsUiState(
    // Radio
    val channelScanEnabled: Boolean = true,
    val scanList: String = "1, 2, 3, 5, 7, 8",
    val priorityChannel: Int = 1,
    val hangTimeSeconds: Int = 4,
    val totSeconds: Int = 60,
    val busyLockout: Boolean = true,
    // Power saving — peer heartbeat period (0 = off)
    val heartbeatIntervalMs: Long = 10_000,
    val heartbeatLabel: String = "10 sec",
    // Audio
    val squelchLevel: String = "Medium",
    val cueVolume: Float = 0.6f, // 0f–1f
    val voiceFilter: Boolean = true,
    // Appearance
    val theme: String = "Tactical Dark",
    val vibration: Boolean = true,
    // Network & Transport (live values from RadioForegroundService)
    val wifiSsid: String? = null,
    val wifiAwareAvailable: Boolean = false,
    val phoneRelayEnabled: Boolean = true,
)
