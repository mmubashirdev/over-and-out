package app.overandout.radio.ui.screens.sessionlog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.overandout.radio.data.RadioForegroundService
import app.overandout.radio.data.repository.SessionLogRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

/**
 * Manages [SessionLogUiState] for the Session Log screen.
 *
 * Call [attachService] once bound to [RadioForegroundService] to receive
 * live TX/RX events from [SessionLogRepository].
 */
class SessionLogViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(SessionLogUiState())
    val uiState: StateFlow<SessionLogUiState> = _uiState.asStateFlow()

    private var repository: SessionLogRepository? = null

    fun attachService(svc: RadioForegroundService) {
        repository = svc.sessionLogRepository

        svc.sessionLogRepository.log
            .onEach { events ->
                val entries =
                    events
                        .map { e ->
                            LogEntry(
                                direction =
                                    when (e.direction) {
                                        SessionLogRepository.Direction.TX -> LogDirection.TRANSMIT
                                        SessionLogRepository.Direction.RX -> LogDirection.RECEIVE
                                        SessionLogRepository.Direction.ALERT -> LogDirection.ALERT
                                    },
                                channel = e.channel,
                                timeAgo = formatAgo(e.timestampMs),
                                durationSeconds = e.durationMs / 1000.0,
                                label =
                                    if (e.direction == SessionLogRepository.Direction.ALERT) {
                                        "Emergency Alert"
                                    } else {
                                        null
                                    },
                            )
                        }.reversed() // newest first
                _uiState.update { it.copy(entries = entries) }
            }.launchIn(viewModelScope)
    }

    fun selectFilter(filter: LogFilter) = _uiState.update { it.copy(selectedFilter = filter) }

    fun clearLog() {
        repository?.clear()
        _uiState.update { it.copy(entries = emptyList()) }
    }

    private fun formatAgo(timestampMs: Long): String {
        val agoMs = System.currentTimeMillis() - timestampMs
        val agoSec = agoMs / 1_000
        return when {
            agoSec < 60 -> "$agoSec sec ago"
            agoSec < 3600 -> "${agoSec / 60} min ago"
            else -> "${agoSec / 3600} hr ago"
        }
    }
}
