package app.overandout.radio.data.transport

import app.overandout.core.Packet
import app.overandout.core.PacketType
import app.overandout.core.TransportChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Drops duplicates and turns this phone into a bridge between separate links,
 * for example from a Wi-Fi Direct group to the campus Wi-Fi.
 *
 * It opens no sockets: [TransportManager] feeds it every received packet and
 * sends whatever appears on [relayOut]. The hop limit ([Packet.ttl]) and the
 * duplicate check stop packets from circulating forever.
 */
class RelayPhoneTransport {
    companion object {
        private const val MAX_SEEN = 4_096
        private const val MIN_JITTER_MS = 2L
        private const val MAX_JITTER_MS = 12L
        private const val STORE_TTL_MS = 30_000L
        private const val RETRY_INTERVAL_MS = 5_000L
        private const val MAX_STORED = 32
    }

    private class StoredPacket(
        val packet: Packet,
        val storedAt: Long,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _relayOut = MutableSharedFlow<Packet>(extraBufferCapacity = 256)
    val relayOut: SharedFlow<Packet> = _relayOut.asSharedFlow()

    private val seen =
        object : LinkedHashMap<String, Unit>(MAX_SEEN, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Unit>) = size > MAX_SEEN
        }
    private val store = ArrayDeque<StoredPacket>()

    private val _relayEnabled = MutableStateFlow(true)
    val relayEnabled: StateFlow<Boolean> = _relayEnabled.asStateFlow()

    init {
        scope.launch { retryLoop() }
    }

    fun setRelayEnabled(enabled: Boolean) {
        _relayEnabled.value = enabled
    }

    /** @return true the first time a packet is seen; false for copies, which must be dropped. */
    fun onReceive(packet: Packet): Boolean {
        val key = "${packet.srcId}:${packet.seqNo}:${packet.id}"
        synchronized(seen) {
            if (seen.put(key, Unit) != null) return false
        }
        if (!_relayEnabled.value) return true
        if (packet.ttl > 1) {
            val forwarded =
                packet.copy(
                    ttl = packet.ttl - 1,
                    transport = TransportChannel.RELAY_PHONE,
                    ingress = packet.transport,
                )
            scope.launch {
                delay(Random.nextLong(MIN_JITTER_MS, MAX_JITTER_MS))
                _relayOut.emit(forwarded)
            }
        } else if (packet.type == PacketType.EMERGENCY) {
            enqueue(packet) // worth another try later; stale voice is not
        }
        return true
    }

    /** Keeps a packet for one later attempt. */
    fun enqueue(packet: Packet) {
        synchronized(store) {
            if (store.size >= MAX_STORED) store.removeFirst()
            store.addLast(StoredPacket(packet, System.currentTimeMillis()))
        }
    }

    private suspend fun retryLoop() {
        while (true) {
            delay(RETRY_INTERVAL_MS)
            val now = System.currentTimeMillis()
            val due = synchronized(store) { store.toList().also { store.clear() } }
            due.filter { now - it.storedAt <= STORE_TTL_MS }.forEach {
                _relayOut.emit(it.packet.copy(ttl = Packet.DEFAULT_TTL, transport = TransportChannel.RELAY_PHONE))
            }
        }
    }

    fun destroy() = scope.cancel()
}
