package app.overandout.radio.data.repository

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
 * # Self entry
 * "You" always appears in the list as the first entry with signal level 5
 * and [PeerInfo.isOnline] = true.
 */
class PeerRepository(
    private val transport: TransportManager,
    private val sessionLog: SessionLogRepository,
) {
    companion object {
        private const val PING_INTERVAL_MS = 10_000L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val selfId: String = UUID.randomUUID().toString().take(8).uppercase()

    /** Live peer list including the local device at position 0. */
    val peers: StateFlow<List<PeerInfo>> = transport.peers
        .map { remotePeers ->
            val self = PeerInfo(
                peerId   = selfId,
                callsign = "You",
                isOnline = true,
                rssi     = 0,
                seenAtMs = System.currentTimeMillis(),
            )
            listOf(self) + remotePeers
        }
        .stateIn(scope, SharingStarted.Eagerly, listOf())

    init {
        scope.launch { pingLoop() }
    }

    fun destroy() = scope.cancel()

    private suspend fun pingLoop() {
        while (true) {
            delay(PING_INTERVAL_MS)
            val ping = app.overandout.core.Packet(
                id        = UUID.randomUUID().toString().take(8),
                srcId     = selfId,
                seqNo     = System.currentTimeMillis().toInt(),
                channel   = 0,
                type      = PacketType.PING,
            )
            transport.send(ping)
        }
    }
}
