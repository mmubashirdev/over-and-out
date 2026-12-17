package app.overandout.radio.ui.screens.sessionlog

/**
 * UI state for the Session Log screen.
 */
data class SessionLogUiState(
    val selectedFilter: LogFilter = LogFilter.ALL,
    val entries: List<LogEntry> = sampleEntries(),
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

/**
 * A single session-log entry.
 *
 * [direction] drives the icon and colour. ALERT is a special emergency row.
 */
data class LogEntry(
    val direction: LogDirection,
    val channel: Int,
    val timeAgo: String,
    val durationSeconds: Double,
    val label: String? = null, // override label for special entries (e.g. "Emergency Alert")
)

private fun sampleEntries() =
    listOf(
        LogEntry(LogDirection.TRANSMIT, 3, "2 min ago", 12.4),
        LogEntry(LogDirection.RECEIVE, 3, "3 min ago", 8.7),
        LogEntry(LogDirection.TRANSMIT, 1, "6 min ago", 15.2),
        LogEntry(LogDirection.RECEIVE, 1, "8 min ago", 7.9),
        LogEntry(LogDirection.ALERT, 5, "10 min ago", 0.0, "Emergency Alert"),
        LogEntry(LogDirection.TRANSMIT, 7, "12 min ago", 9.1),
    )
