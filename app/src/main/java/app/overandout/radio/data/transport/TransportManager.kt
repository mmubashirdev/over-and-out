package app.overandout.radio.data.transport

import android.content.Context
import android.net.wifi.WifiManager
import app.overandout.core.Packet
import app.overandout.core.PacketType
import app.overandout.core.PeerInfo
import app.overandout.core.PeerTable
import app.overandout.core.RadioSettings
import app.overandout.core.ReceptionSummary
import app.overandout.core.TransportChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Sends every packet over all links that are up and merges what comes back into
 * one de-duplicated stream. Also answers PINGs, tracks who has been heard, and
 * measures the round trip.
 *
 * LoRa is far too slow for voice, so it only carries small control packets.
 */
class TransportManager(
    context: Context,
    private val localDeviceId: String = "",
) {
    private companion object {
        const val PEER_REFRESH_MS = 1_000L
        const val SSID_REFRESH_MS = 5_000L
        const val MAX_LATENCY_SAMPLES = 50
        const val PING_MEMORY_MS = 10_000L
        const val NANOS_PER_MS = 1_000_000.0
        const val ID_LENGTH = 8
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val wifiDirect = WifiDirectTransport(context, localDeviceId)
    val wifiAware = WifiAwareTransport(context, localDeviceId)
    val udpMesh = UdpMeshTransport(context, localDeviceId)
    val relay = RelayPhoneTransport()
    val lora = LoRaBridgeTransport(context)

    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val peerTable = PeerTable(localDeviceId)
    private val pendingPings = ConcurrentHashMap<String, Long>()
    private val started = AtomicBoolean(false)

    private val _wifiSsid = MutableStateFlow<String?>(null)
    val wifiSsid: StateFlow<String?> = _wifiSsid.asStateFlow()

    private val _inbound = MutableSharedFlow<Packet>(extraBufferCapacity = 256, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val inbound: SharedFlow<Packet> = _inbound.asSharedFlow()

    private val _peers = MutableStateFlow<List<PeerInfo>>(emptyList())
    val peers: StateFlow<List<PeerInfo>> = _peers.asStateFlow()

    private val _stats = MutableStateFlow(TransportStats())
    val stats: StateFlow<TransportStats> = _stats.asStateFlow()

    private val _activeTransport = MutableStateFlow(TransportChannel.NONE)

    /** The link the nearest reachable phone was last heard on. */
    val activeTransport: StateFlow<TransportChannel> = _activeTransport.asStateFlow()

    fun start() {
        if (!started.compareAndSet(false, true)) return
        scope.launch {
            merge(wifiDirect.inbound, wifiAware.inbound, udpMesh.inbound, lora.inbound).collect(::receive)
        }
        scope.launch {
            relay.relayOut.collect { packet ->
                // Everyone on the shared network already heard it; the other links may lead further.
                dispatch(packet, skipUdp = packet.ingress == TransportChannel.UDP_MESH)
            }
        }
        scope.launch {
            while (true) {
                publishPeers()
                delay(PEER_REFRESH_MS)
            }
        }
        scope.launch { ssidLoop() }
        udpMesh.start()
        wifiAware.start()
        lora.start()
    }

    fun stop() {
        wifiDirect.stop()
        wifiAware.stop()
        udpMesh.stop()
        lora.stop()
        relay.destroy()
        scope.cancel()
    }

    fun applySettings(settings: RadioSettings) {
        relay.setRelayEnabled(settings.phoneRelay)
        lora.setDevice(settings.loraAddress)
        wifiDirect.setEnabled(settings.wifiDirect)
    }

    fun send(packet: Packet) {
        if (packet.type == PacketType.PING) {
            val now = System.nanoTime()
            pendingPings.values.removeAll { now - it > PING_MEMORY_MS * NANOS_PER_MS }
            pendingPings[packet.id] = now
        }
        dispatch(packet, skipUdp = false)
    }

    fun callsignOf(peerId: String): String = peerTable.callsignOf(peerId)

    /** Feeds real loss and jitter of the last transmission into the diagnostics. */
    fun recordReception(summary: ReceptionSummary) {
        _stats.update { it.copy(packetLoss = summary.lossPercent, jitterMs = summary.jitterMs) }
    }

    private fun dispatch(
        packet: Packet,
        skipUdp: Boolean,
    ) {
        wifiDirect.send(packet)
        wifiAware.send(packet)
        if (!skipUdp) udpMesh.send(packet)
        lora.send(packet)
    }

    private suspend fun receive(packet: Packet) {
        if (packet.srcId == localDeviceId) return
        if (peerTable.onPacket(packet, System.currentTimeMillis())) publishPeers()
        if (!relay.onReceive(packet)) return
        _stats.update {
            it.copy(
                lastTransport = packet.transport,
                rssi = packet.rssi,
                packetsReceived = it.packetsReceived + 1,
            )
        }
        when (packet.type) {
            PacketType.PING -> answerPing(packet)
            PacketType.PONG -> recordPong(packet)
            else -> Unit
        }
        _inbound.emit(packet)
    }

    private fun answerPing(ping: Packet) {
        val id = UUID.randomUUID().toString().take(ID_LENGTH)
        dispatch(
            Packet(
                id = id,
                srcId = localDeviceId,
                seqNo = id.hashCode(),
                channel = ping.channel,
                type = PacketType.PONG,
                payload = ping.id.toByteArray(Charsets.US_ASCII),
            ),
            skipUdp = false,
        )
    }

    private fun recordPong(pong: Packet) {
        // Not removed: every phone in range answers the same ping.
        val sentAt = pendingPings[pong.payload.toString(Charsets.US_ASCII)] ?: return
        val oneWayMs = (System.nanoTime() - sentAt) / NANOS_PER_MS / 2
        _stats.update {
            it.copy(
                latencyMs = oneWayMs.toInt(),
                latencySamples = (it.latencySamples + oneWayMs.toFloat()).takeLast(MAX_LATENCY_SAMPLES),
            )
        }
    }

    private fun publishPeers() {
        val snapshot = peerTable.snapshot(System.currentTimeMillis())
        _peers.value = snapshot
        _activeTransport.value = snapshot.filter { it.isOnline }.minOfOrNull { it.transport } ?: TransportChannel.NONE
    }

    @Suppress("DEPRECATION")
    private suspend fun ssidLoop() {
        while (true) {
            _wifiSsid.value =
                runCatching { wifiManager?.connectionInfo?.ssid }
                    .getOrNull()
                    ?.removeSurrounding("\"")
                    ?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
            delay(SSID_REFRESH_MS)
        }
    }
}

/** Live figures for the Diagnostics screen. */
data class TransportStats(
    val lastTransport: TransportChannel = TransportChannel.NONE,
    val rssi: Int? = null,
    val latencyMs: Int = 0,
    val latencySamples: List<Float> = emptyList(),
    val packetsReceived: Long = 0L,
    val packetLoss: Double = 0.0,
    val jitterMs: Int = 0,
)
