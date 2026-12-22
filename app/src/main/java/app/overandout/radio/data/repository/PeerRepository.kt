package app.overandout.radio.data.repository

import app.overandout.core.Packet
import app.overandout.core.PacketType
import app.overandout.core.PeerInfo
import app.overandout.radio.data.transport.TransportManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Single source of truth for the peer list.
 *
 * Derives its state from [TransportManager.peers] (which is updated by every
 * received [Packet]) and periodically sends PING packets so remote peers know
 * we exist.
 *
 * # Identity
 * [deviceId] must be the same ID the [app.overandout.radio.data.audio.AudioPipeline]
 * puts in outgoing AUDIO packets — it is generated once by
 * [app.overandout.radio.data.RadioForegroundService] and shared everywhere.
 *
 * # Self entry
 * "You" always appears in the list as the first entry; any looped-back copy of
 * our own packets is filtered out of the remote list.
 */
class PeerRepository(
    private val transport: TransportManager,
    private val sessionLog: SessionLogRepository,
    deviceId: String,
) {
    companion object {
        const val HEARTBEAT_DEFAULT_MS = 10_000L
        const val HEARTBEAT_OFF_MS = 0L
        private const val HEARTBEAT_IDLE_MS = 60_000L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val selfId: String = deviceId

    /** Active radio channel, kept in sync by the service for PING packets. */
    var channel: Int = 1

    /**
     * Heartbeat period in milliseconds; [HEARTBEAT_OFF_MS] disables periodic
     * PINGs entirely (manual [radioCheck] still works). Constant PINGing keeps
     * the radio and CPU awake, so battery-conscious users can stretch or
     * disable it from Settings.
     */
    @Volatile
    var heartbeatIntervalMs: Long = HEARTBEAT_DEFAULT_MS
        private set

    fun setHeartbeatInterval(intervalMs: Long) {
        heartbeatIntervalMs = intervalMs.coerceAtLeast(0)
    }

    /** Live peer list including the local device at position 0. */
    val peers: StateFlow<List<PeerInfo>> =
        transport.peers
            .map { remotePeers ->
                val self =
                    PeerInfo(
                        peerId = selfId,
                        callsign = "You",
                        isOnline = true,
                        rssi = 0,
                        seenAtMs = System.currentTimeMillis(),
                    )
                listOf(self) + remotePeers.filter { it.peerId != selfId }
            }.stateIn(scope, SharingStarted.Eagerly, listOf())

    init {
        scope.launch { pingLoop() }
    }

    fun destroy() = scope.cancel()

    /** Sends an immediate PING so peers respond / refresh our presence. */
    fun radioCheck() {
        transport.send(
            Packet(
                id = UUID.randomUUID().toString().take(8),
                srcId = selfId,
                seqNo = System.currentTimeMillis().toInt(),
                channel = channel,
                type = PacketType.PING,
            ),
        )
    }

    private suspend fun pingLoop() {
        while (true) {
            val interval = heartbeatIntervalMs
            if (interval <= HEARTBEAT_OFF_MS) {
                // Heartbeat disabled — still wake once a minute to pick up a
                // re-enabled interval without busy-looping.
                delay(HEARTBEAT_IDLE_MS)
            } else {
                delay(interval)
                radioCheck()
            }
        }
    }
}
