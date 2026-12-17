package app.overandout.radio.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * In-memory session log.
 *
 * Records TX and RX events fired by [AudioPipeline] callbacks.
 * This is intentionally a simple in-memory list; a Room-backed implementation
 * can replace it later by implementing the same interface.
 */
class SessionLogRepository {
    data class LogEvent(
        val direction: Direction,
        val channel: Int,
        val durationMs: Long,
        val srcId: String = "",
        val timestampMs: Long = System.currentTimeMillis(),
    )

    enum class Direction { TX, RX, ALERT }

    private val _log = MutableStateFlow<List<LogEvent>>(emptyList())
    val log: StateFlow<List<LogEvent>> = _log.asStateFlow()

    fun logTx(
        channel: Int,
        durationMs: Long,
    ) {
        append(LogEvent(Direction.TX, channel, durationMs))
    }

    fun logRx(
        channel: Int,
        srcId: String,
    ) {
        append(LogEvent(Direction.RX, channel, 0L, srcId))
    }

    fun logAlert(channel: Int) {
        append(LogEvent(Direction.ALERT, channel, 0L))
    }

    fun clear() {
        _log.value = emptyList()
    }

    private fun append(event: LogEvent) {
        _log.update { current ->
            // Keep the most recent 200 entries
            (current + event).takeLast(200)
        }
    }
}
