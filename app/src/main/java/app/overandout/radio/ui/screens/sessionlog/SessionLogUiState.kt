package app.overandout.radio.ui.screens.sessionlog

/**
 * UI state for the Session Log screen.
 */
data class SessionLogUiState(
    val selectedFilter: LogFilter = LogFilter.ALL,
    val entries: List<LogEntry> = emptyList(),
) {
    /** Entries after the active filter is applied. */
    val filteredEntries: List<LogEntry>
        get() =
            when (selectedFilter) {
                LogFilter.ALL -> entries
                LogFilter.TRANSMIT -> entries.filter { it.direction == LogDirection.TRANSMIT }
                LogFilter.RECEIVE -> entries.filter { it.direction == LogDirection.RECEIVE }
            }
}

enum class LogFilter(
    val label: String,
) {
    ALL("All"),
    TRANSMIT("Transmit"),
    RECEIVE("Receive"),
}

enum class LogDirection { TRANSMIT, RECEIVE, ALERT }

/** A single session-log entry. ALERT is a special emergency row. */
data class LogEntry(
    val direction: LogDirection,
    val title: String,
    val timestampMs: Long,
    val durationSeconds: Double,
    val lossPercent: Double = 0.0,
)
