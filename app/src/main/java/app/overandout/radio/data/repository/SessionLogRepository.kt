package app.overandout.radio.data.repository

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * History of transmissions, receptions and alerts.
 *
 * The latest entries are held in memory for the UI. With a [dao] they are also
 * stored on the phone and reloaded at the next start; without one (unit tests)
 * the log lives in memory only.
 */
class SessionLogRepository(
    private val dao: SessionLogDao? = null,
) {
    data class LogEvent(
        val direction: Direction,
        val channel: Int,
        val durationMs: Long,
        val srcId: String = "",
        val timestampMs: Long = System.currentTimeMillis(),
        val callsign: String = "",
        val lossPercent: Double = 0.0,
    )

    enum class Direction { TX, RX, ALERT }

    private val _log = MutableStateFlow<List<LogEvent>>(emptyList())
    val log: StateFlow<List<LogEvent>> = _log.asStateFlow()

    // One worker, so a clear can never overtake an insert.
    private val storage = Channel<suspend (SessionLogDao) -> Unit>(Channel.UNLIMITED)

    init {
        if (dao != null) {
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                runCatching {
                    dao.deleteOlderThan(System.currentTimeMillis() - RETENTION_MS)
                    val saved = dao.latest(MAX_ENTRIES).map(::toEvent)
                    _log.update { (saved + it).takeLast(MAX_ENTRIES) }
                }
                for (work in storage) runCatching { work(dao) }
            }
        }
    }

    /** Ends the storage worker once everything queued has been written. */
    fun close() {
        storage.close()
    }

    fun logTx(
        channel: Int,
        durationMs: Long,
    ) = append(LogEvent(Direction.TX, channel, durationMs))

    fun logRx(
        channel: Int,
        srcId: String,
        durationMs: Long = 0L,
        callsign: String = "",
        lossPercent: Double = 0.0,
    ) = append(LogEvent(Direction.RX, channel, durationMs, srcId, callsign = callsign, lossPercent = lossPercent))

    fun logAlert(
        channel: Int,
        srcId: String = "",
        callsign: String = "",
    ) = append(LogEvent(Direction.ALERT, channel, 0L, srcId, callsign = callsign))

    fun clear() {
        _log.value = emptyList()
        if (dao != null) storage.trySend { it.clear() }
    }

    private fun append(event: LogEvent) {
        _log.update { (it + event).takeLast(MAX_ENTRIES) }
        if (dao != null) storage.trySend { it.insert(toRow(event)) }
    }

    private fun toRow(e: LogEvent) =
        SessionLogRow(
            direction = e.direction.name,
            channel = e.channel,
            durationMs = e.durationMs,
            srcId = e.srcId,
            callsign = e.callsign,
            lossPercent = e.lossPercent,
            timestampMs = e.timestampMs,
        )

    private fun toEvent(r: SessionLogRow) =
        LogEvent(
            direction = Direction.entries.firstOrNull { it.name == r.direction } ?: Direction.RX,
            channel = r.channel,
            durationMs = r.durationMs,
            srcId = r.srcId,
            timestampMs = r.timestampMs,
            callsign = r.callsign,
            lossPercent = r.lossPercent,
        )

    private companion object {
        const val MAX_ENTRIES = 200
        const val RETENTION_MS = 30L * 24 * 60 * 60 * 1000
    }
}
