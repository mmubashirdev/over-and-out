package app.overandout.radio.ui.screens.mission

/**
 * UI state for the Mission Profiles screen.
 */
data class MissionProfilesUiState(
    val profiles: List<MissionProfile> = defaultProfiles(),
    val selectedProfileId: String = "emergency",
    val featuresExpanded: Boolean = true,
)

/**
 * A single mission profile that the operator can select.
 */
data class MissionProfile(
    val id: String,
    val name: String,
    val description: String,
    val features: List<String>,
)

private fun defaultProfiles() =
    listOf(
        MissionProfile(
            id = "campus",
            name = "Campus Mode",
            description = "General communication",
            features = listOf("Standard channels", "Normal priority"),
        ),
        MissionProfile(
            id = "security",
            name = "Security Mode",
            description = "Priority channels & alerts",
            features = listOf("Priority Override", "Alert Channels"),
        ),
        MissionProfile(
            id = "emergency",
            name = "Emergency Mode",
            description = "Max priority, SOS enabled",
            features = listOf("Priority Override", "Welfare Check", "Emergency Channel (CH 01)"),
        ),
        MissionProfile(
            id = "silent",
            name = "Silent Mode",
            description = "Vibration only",
            features = listOf("No audio", "Vibration alerts"),
        ),
    )
