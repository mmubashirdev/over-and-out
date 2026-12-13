package app.overandout.radio.ui.screens.sessionlog

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Manages [SessionLogUiState].
 * Log entries will be sourced from a Room-backed LogRepository in the next phase.
 */
class SessionLogViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(SessionLogUiState())
    val uiState: StateFlow<SessionLogUiState> = _uiState.asStateFlow()

    fun selectFilter(filter: LogFilter) = _uiState.update { it.copy(selectedFilter = filter) }

    fun clearLog() = _uiState.update { it.copy(entries = emptyList()) }
}
