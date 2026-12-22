package app.overandout.radio.data.repository

import app.overandout.core.Packet
import app.overandout.core.PacketType
import app.overandout.core.PeerInfo
import app.overandout.core.Presence
import app.overandout.radio.data.transport.TransportManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * The list of stations heard, with this phone first as "You", and the regular
 * PING that tells everyone else we are here.
 */
class PeerRepository(
    private val transport: TransportManager,
    private val selfId: String,
    private val presence: () -> Presence = { Presence("") },
) {
    companion object {
        const val HEARTBEAT_DEFAULT_MS = 10_000L
        const val HEARTBEAT_OFF_MS = 0L
        private const val ID_LENGTH = 8
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val heartbeat = MutableStateFlow(HEARTBEAT_DEFAULT_MS)

    private val selfChannel = MutableStateFlow(1)

    /** Active radio channel, announced in every PING. */
    var channel: Int by selfChannel::value

    val heartbeatIntervalMs: Long get() = heartbeat.value

    val peers: StateFlow<List<PeerInfo>> =
        transport.peers
            .combine(selfChannel) { remote, ownChannel ->
                val self =
                    PeerInfo(
                        peerId = selfId,
                        callsign = "You",
                        isOnline = true,
                        channel = ownChannel,
                    )
                listOf(self) + remote.filter { it.peerId != selfId }
            }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    init {
        scope.launch {
            heartbeat.collectLatest { interval ->
                while (interval > HEARTBEAT_OFF_MS) {
                    delay(interval)
                    radioCheck()
                }
            }
        }
    }

    /** Restarts the timer; [HEARTBEAT_OFF_MS] stops it. [radioCheck] works either way. */
    fun setHeartbeatInterval(intervalMs: Long) {
        heartbeat.value = intervalMs.coerceAtLeast(HEARTBEAT_OFF_MS)
    }

    /** Announces this phone now; everyone in range answers. */
    fun radioCheck() {
        val id = UUID.randomUUID().toString().take(ID_LENGTH)
        transport.send(
            Packet(
                id = id,
                srcId = selfId,
                seqNo = id.hashCode(),
                channel = channel,
                type = PacketType.PING,
                payload = presence().copy(heartbeatMs = heartbeat.value).encode(),
            ),
        )
    }

    fun destroy() = scope.cancel()
}
