package app.overandout.radio.ui.screens.mission

import app.overandout.core.MissionPreset
import app.overandout.radio.data.RadioForegroundService
import app.overandout.radio.ui.RadioServiceViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

/** Lets the user pick a [MissionPreset], which changes several settings at once. */
class MissionProfilesViewModel : RadioServiceViewModel() {
    private val _uiState = MutableStateFlow(MissionProfilesUiState())
    val uiState: StateFlow<MissionProfilesUiState> = _uiState.asStateFlow()

    override fun CoroutineScope.observe(svc: RadioForegroundService) {
        svc.settingsRepository.state
            .map { MissionPreset.byId(it.missionProfileId) }
            .distinctUntilChanged()
            .onEach { active -> _uiState.update { it.copy(selected = active) } }
            .launchIn(this)
    }

    fun selectProfile(preset: MissionPreset) = _uiState.update { it.copy(selected = preset) }

    fun toggleFeaturesExpanded() = _uiState.update { it.copy(featuresExpanded = !it.featuresExpanded) }

    fun applyProfile() {
        val preset = _uiState.value.selected
        service?.settingsRepository?.update(preset::applyTo)
    }
}
