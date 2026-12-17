package app.overandout.radio.data.transport

import android.util.Log
import app.overandout.core.Packet
import app.overandout.core.PacketCodec
import app.overandout.core.PeerInfo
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

/**
 * Relay-phone store-and-forward transport.
 *
 * # Role
 * Any phone running Over & Out acts as a transparent relay node.  When a
 * packet arrives on *any* transport and the phone is not the intended consumer
 * (i.e. it arrived with TTL > 1), it re-transmits the packet via all other
 * active transports after a small random jitter delay.  This stitches disjoint
 * Wi-Fi cells together:
 *
 *   Phone A (direct connect) → Phone B (relay) → Phone C (unreachable from A)
 *
 * # Deduplication
 * We track (srcId, seqNo) pairs in a bounded LRU set.  Any packet we have
 * already forwarded is silently dropped to prevent relay storms.
 *
 * # Store-and-forward for LoRa
 * When no other transport can deliver a packet (TTL exhausted over Wi-Fi),
 * the packet is queued in [store] and periodically retried via the LoRa
 * bridge transport.  Entries are evicted after [STORE_TTL_MS] (30 s).
 *
 * # Usage
 * [RelayPhoneTransport] does not open its own sockets.  Instead it sits above
 * the other transports and is wired by [TransportManager]:
 *   - [TransportManager] calls [onReceive] with every inbound packet.
 *   - [RelayPhoneTransport] decides whether to forward and emits via [relayOut].
 *   - [TransportManager] picks up [relayOut] and sends through the right transport.
 */
class RelayPhoneTransport {

    companion object {
        private const val TAG           = "RelayPhoneTransport"
        private const val MAX_SEEN      = 2048
        private const val MIN_JITTER_MS = 10L
        private const val MAX_JITTER_MS = 60L
        private const val STORE_TTL_MS  = 30_000L
        private const val RETRY_INTERVAL_MS = 5_000L
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // Packets ready to be re-transmitted by TransportManager
    private val _relayOut = MutableSharedFlow<Packet>(extraBufferCapacity = 256)
    val relayOut: SharedFlow<Packet> = _relayOut.asSharedFlow()

    // Set of "srcId:seqNo" strings we have already processed
    private val seen = object : LinkedHashMap<String, Long>(MAX_SEEN, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>) =
            size > MAX_SEEN
    }

    // Store-and-forward queue for packets that could not be delivered
    private data class StoredPacket(val packet: Packet, val storedAt: Long)
    private val store = ArrayDeque<StoredPacket>()

    // Whether relay is active (can be toggled from Settings)
    private val _relayEnabled = MutableStateFlow(true)
    val relayEnabled: StateFlow<Boolean> = _relayEnabled.asStateFlow()

    init {
        scope.launch { retryLoop() }
    }

    fun setRelayEnabled(enabled: Boolean) {
        _relayEnabled.value = enabled
    }

    /**
     * Called by [TransportManager] for every packet received on any transport.
     *
     * @return `true` when the packet is first-seen and should be delivered to
     *         the app layer; `false` for duplicates that must be dropped.
     *         First-seen packets are also scheduled for relay (ttl > 1) or
     *         queued for LoRa retry (ttl <= 1) as appropriate.
     */
    fun onReceive(packet: Packet): Boolean {
        val key = "${packet.srcId}:${packet.seqNo}"
        synchronized(seen) {
            if (seen.containsKey(key)) return false
            seen[key] = System.currentTimeMillis()
        }
        if (packet.ttl <= 1) {
            Log.d(TAG, "TTL exhausted for ${packet.id}, storing for LoRa retry")
            enqueue(packet)
            return true
        }
        if (_relayEnabled.value) {
            val forwarded = packet.copy(
                ttl       = packet.ttl - 1,
                transport = TransportChannel.RELAY_PHONE,
            )
            scope.launch {
                val jitter = (MIN_JITTER_MS..MAX_JITTER_MS).random()
                delay(jitter)
                _relayOut.emit(forwarded)
                Log.d(TAG, "Relayed ${forwarded.id} ttl=${forwarded.ttl} via ${forwarded.transport}")
            }
        }
        return true
    }

    /**
     * Store a packet that could not be forwarded due to TTL exhaustion or
     * transport unavailability, for later retry via LoRa.
     */
    fun enqueue(packet: Packet) {
        synchronized(store) {
            store.addLast(StoredPacket(packet, System.currentTimeMillis()))
        }
    }

    /**
     * Drains the store: re-emits queued packets as RELAY type every
     * [RETRY_INTERVAL_MS] ms, evicting entries older than [STORE_TTL_MS].
     */
    private suspend fun retryLoop() {
        while (true) {
            delay(RETRY_INTERVAL_MS)
            val now = System.currentTimeMillis()
            synchronized(store) {
                val iter = store.iterator()
                while (iter.hasNext()) {
                    val entry = iter.next()
                    if (now - entry.storedAt > STORE_TTL_MS) {
                        iter.remove()
                    } else {
                        // Keep the original packet type — receivers must still
                        // see AUDIO/PING/etc., not a RELAY envelope they can't use.
                        val retry = entry.packet.copy(
                            ttl       = Packet.DEFAULT_TTL,
                            transport = TransportChannel.RELAY_PHONE,
                        )
                        _relayOut.tryEmit(retry)
                        iter.remove()
                    }
                }
            }
        }
    }

    fun destroy() = scope.cancel()
}

private fun ClosedRange<Long>.random(): Long =
    start + (Math.random() * (endInclusive - start)).toLong()
