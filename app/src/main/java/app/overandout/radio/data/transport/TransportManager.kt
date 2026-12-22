package app.overandout.radio.data.transport

import android.content.Context
import android.net.wifi.WifiManager
import app.overandout.core.Packet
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Orchestrates all transport channels and exposes a single send/receive surface.
 *
 * # Priority
 *   1. Wi-Fi Direct P2P      — highest bandwidth, lowest latency (~2–10 ms)
 *   2. Wi-Fi Aware (NAN)     — device-to-device on the same SSID; bypasses
 *                             AP client isolation (e.g. LGU student Wi-Fi)
 *   3. UDP Mesh (uni router) — works across the LAN; relies on relay hops for AP isolation
 *   4. Relay Phone           — store-and-forward through intermediate phones
 *   5. LoRa Bridge           — 1–5 km range, very low throughput (~250 bps effective)
 *
 * # Send strategy
 * [send] transmits on ALL available transports simultaneously for redundancy
 * (belt-and-suspenders).  Audio packets are large (480 bytes) so we skip LoRa
 * for audio — LoRa only carries PING/PONG/EMERGENCY/RELAY packets.
 *
 * # Deduplication
 * Every received packet flows through [RelayPhoneTransport.onReceive] which
 * handles deduplication and re-forwarding.  The de-duped stream is exposed via
 * [inbound] for the audio pipeline and ViewModels.
 *
 * # Stats
 * [stats] is a [StateFlow<TransportStats>] updated on every inbound packet.
 */
class TransportManager(
    context: Context,
    private val localDeviceId: String = "",
) {
    companion object {
        private const val TAG = "TransportManager"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val wifiDirect = WifiDirectTransport(context)
    val wifiAware = WifiAwareTransport(context, localDeviceId)
    val udpMesh = UdpMeshTransport(context)
    val relay = RelayPhoneTransport()
    val lora = LoRaBridgeTransport(context)
    val loopback = LocalLoopbackTransport()

    private val wifiManager =
        context.applicationContext
            .getSystemService(Context.WIFI_SERVICE) as? WifiManager

    /** SSID of the Wi-Fi network we're currently on (e.g. "LGU-Students"). */
    private val _wifiSsid = MutableStateFlow<String?>(null)
    val wifiSsid: StateFlow<String?> = _wifiSsid.asStateFlow()

    // ── Unified inbound ────────────────────────────────────────────────────
    private val _inbound = MutableSharedFlow<Packet>(extraBufferCapacity = 256)
    val inbound: SharedFlow<Packet> = _inbound.asSharedFlow()

    // ── Peer list (merged from all transports) ─────────────────────────────
    private val _peers = MutableStateFlow<List<PeerInfo>>(emptyList())
    val peers: StateFlow<List<PeerInfo>> = _peers.asStateFlow()

    // ── Live stats ─────────────────────────────────────────────────────────
    private val _stats = MutableStateFlow(TransportStats())
    val stats: StateFlow<TransportStats> = _stats.asStateFlow()

    // ── Active transport (best current path) ──────────────────────────────
    private val _activeTransport = MutableStateFlow(TransportChannel.NONE)
    val activeTransport: StateFlow<TransportChannel> = _activeTransport.asStateFlow()

    private val started = AtomicBoolean(false)

    fun start() {
        if (!started.compareAndSet(false, true)) return

        wifiDirect.start()
        wifiAware.start()
        udpMesh.start()
        lora.start()
        scope.launch { ssidLoop() }

        // Merge inbound streams from all transports.
        // relay.onReceive() dedupes by (srcId, seqNo): it returns true only for
        // first-seen packets, which are the ones delivered to the app.  Our own
        // looped-back packets (broadcast/multicast self-receipt) are dropped.
        scope.launch {
            merge(
                wifiDirect.inbound,
                wifiAware.inbound,
                udpMesh.inbound,
                lora.inbound,
            ).collect { pkt ->
                if (pkt.srcId == localDeviceId) return@collect
                if (relay.onReceive(pkt)) {
                    _inbound.emit(pkt)
                    recordStats(pkt)
                }
            }
        }

        // Local loopback — own transmitted packets heard on this device.
        // Bypasses the self-filter and relay dedup so single-device PTT works.
        scope.launch {
            loopback.inbound.collect { pkt ->
                _inbound.emit(pkt)
            }
        }

        // Relay output → re-send on all transports.  The local app already
        // received the original packet, so relayed copies are NOT re-delivered.
        scope.launch {
            relay.relayOut.collect { pkt ->
                sendOnTransports(pkt, skipLora = pkt.payload.size > LoRaBridgeTransport.MAX_LORA_PAYLOAD)
            }
        }

        // Merge peer lists
        scope.launch {
            combine(
                wifiDirect.peers,
                udpMesh.peers,
                lora.peers,
                wifiAware.peers,
            ) { wdPeers, udpPeers, loraPeers, awarePeers ->
                mergePeers(wdPeers, udpPeers, loraPeers, awarePeers)
            }.collect { merged ->
                _peers.value = merged
                updateActiveTransport(merged)
            }
        }
    }

    fun stop() {
        started.set(false)
        wifiDirect.stop()
        wifiAware.stop()
        udpMesh.stop()
        lora.stop()
        relay.destroy()
        scope.cancel()
    }

    /**
     * Send a packet via all available transports.
     * Audio packets are skipped over LoRa due to bandwidth constraints.
     * Every sent packet is also fed to the local loopback so single-device
     * PTT testing works without a network peer.
     */
    fun send(packet: Packet) {
        scope.launch {
            loopback.loop(packet)
            sendOnTransports(
                packet,
                skipLora = packet.payload.size > LoRaBridgeTransport.MAX_LORA_PAYLOAD,
            )
        }
    }

    // ── Internal helpers ───────────────────────────────────────────────────

    private fun sendOnTransports(
        packet: Packet,
        skipLora: Boolean,
    ) {
        wifiDirect.send(packet)
        wifiAware.send(packet)
        udpMesh.send(packet)
        if (!skipLora && lora.connected.value) {
            lora.send(packet)
        }
    }

    /** Polls the current Wi-Fi SSID so Settings/Diagnostics can display it. */
    private suspend fun ssidLoop() {
        while (true) {
            _wifiSsid.value =
                runCatching {
                    wifiManager
                        ?.connectionInfo
                        ?.ssid
                        ?.removeSurrounding("\"")
                        ?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
                }.getOrNull()
            delay(10_000)
        }
    }

    private fun mergePeers(vararg lists: List<PeerInfo>): List<PeerInfo> {
        val map = mutableMapOf<String, PeerInfo>()
        lists.forEach { list ->
            list.forEach { peer ->
                val existing = map[peer.peerId]
                // Keep the entry with the strongest signal
                if (existing == null || (peer.rssi ?: Int.MIN_VALUE) > (existing.rssi ?: Int.MIN_VALUE)) {
                    map[peer.peerId] = peer
                }
            }
        }
        val now = System.currentTimeMillis()
        return map.values
            .map { it.copy(isOnline = (now - it.seenAtMs) < PeerInfo.TIMEOUT_MS) }
            .sortedByDescending { it.seenAtMs }
    }

    private fun updateActiveTransport(peers: List<PeerInfo>) {
        val best =
            peers
                .filter { it.isOnline }
                .maxByOrNull { it.rssi ?: Int.MIN_VALUE }
                ?.transport ?: TransportChannel.NONE
        _activeTransport.value = best
    }

    private fun recordStats(pkt: Packet) {
        val nowMs = System.currentTimeMillis()
        val latency = (nowMs - pkt.timestampMs).coerceIn(0, 2000).toInt()
        _stats.update { s ->
            val newSamples = (s.latencySamples + latency.toFloat()).takeLast(50)
            s.copy(
                lastTransport = pkt.transport,
                rssi = pkt.rssi,
                latencyMs = latency,
                latencySamples = newSamples,
                packetsReceived = s.packetsReceived + 1,
            )
        }
        _activeTransport.value = pkt.transport
    }
}

/**
 * Live transport metrics exposed to [DiagnosticsViewModel].
 */
data class TransportStats(
    val lastTransport: TransportChannel = TransportChannel.NONE,
    val rssi: Int? = null,
    val latencyMs: Int = 0,
    val latencySamples: List<Float> = emptyList(),
    val packetsReceived: Long = 0L,
    val packetLoss: Double = 0.0,
    val jitterMs: Int = 0,
)
