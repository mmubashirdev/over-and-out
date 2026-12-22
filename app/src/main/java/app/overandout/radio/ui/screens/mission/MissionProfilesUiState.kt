package app.overandout.radio.ui.screens.mission

import app.overandout.core.MissionPreset

/**
 * UI state for the Mission Profiles screen.
 */
data class MissionProfilesUiState(
    val selected: MissionPreset = MissionPreset.CAMPUS,
    val featuresExpanded: Boolean = true,
)
