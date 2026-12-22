package app.overandout.radio.ui.screens.sessionlog

import app.overandout.radio.data.RadioForegroundService
import app.overandout.radio.data.RoomChannels
import app.overandout.radio.data.repository.SessionLogRepository
import app.overandout.radio.ui.RadioServiceViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

/** Shows the history kept by [SessionLogRepository], newest first. */
class SessionLogViewModel : RadioServiceViewModel() {
    private val _uiState = MutableStateFlow(SessionLogUiState())
    val uiState: StateFlow<SessionLogUiState> = _uiState.asStateFlow()

    override fun CoroutineScope.observe(svc: RadioForegroundService) {
        svc.sessionLogRepository.log
            .onEach { events -> _uiState.update { it.copy(entries = events.asReversed().map(::toEntry)) } }
            .launchIn(this)
    }

    fun selectFilter(filter: LogFilter) = _uiState.update { it.copy(selectedFilter = filter) }

    fun clearLog() {
        service?.sessionLogRepository?.clear()
    }

    private fun toEntry(event: SessionLogRepository.LogEvent): LogEntry {
        val where = if (RoomChannels.isRoomChannel(event.channel)) "Room" else "CH %02d".format(event.channel)
        val who = event.callsign.ifBlank { event.srcId }.ifBlank { "Unknown" }
        val direction =
            when (event.direction) {
                SessionLogRepository.Direction.TX -> LogDirection.TRANSMIT
                SessionLogRepository.Direction.RX -> LogDirection.RECEIVE
                SessionLogRepository.Direction.ALERT -> LogDirection.ALERT
            }
        return LogEntry(
            direction = direction,
            title =
                when (direction) {
                    LogDirection.TRANSMIT -> "Transmit • $where"
                    LogDirection.RECEIVE -> "$who • $where"
                    LogDirection.ALERT -> "Emergency Alert • $who"
                },
            timestampMs = event.timestampMs,
            durationSeconds = event.durationMs / MILLIS_PER_SECOND,
            lossPercent = event.lossPercent,
        )
    }

    private companion object {
        const val MILLIS_PER_SECOND = 1000.0
    }
}
