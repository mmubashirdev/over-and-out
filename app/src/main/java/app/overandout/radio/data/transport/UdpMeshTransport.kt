package app.overandout.radio.data.transport

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import app.overandout.core.Packet
import app.overandout.core.PacketCodec
import app.overandout.core.TransportChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.util.concurrent.ConcurrentHashMap

/**
 * Voice over the local network: a shared Wi-Fi, or one phone's hotspot.
 *
 * Routers and hotspots differ in what they pass on, so every packet goes out
 * three ways: multicast, subnet broadcast, and directly to each phone already
 * heard from. Receivers drop the copies ([RelayPhoneTransport.onReceive]).
 *
 * All local interfaces are used, because a phone that hosts a hotspot reaches
 * its guests through a different interface than its own Wi-Fi. Mobile data is
 * never used: those interfaces have no broadcast address.
 */
class UdpMeshTransport(
    context: Context,
    private val localDeviceId: String,
) {
    companion object {
        private const val TAG = "UdpMeshTransport"
        const val MULTICAST_GROUP = "239.255.37.42"
        const val PORT = 45_454
        private const val MAX_DATAGRAM = 2_048
        private const val OUTBOX_PACKETS = 64
        private const val NETWORK_CHECK_MS = 2_000L
        private const val PEER_ADDRESS_TTL_MS = 60_000L
        private const val MAX_PEER_ADDRESSES = 32
        private const val INVALID_RSSI = -127
        private val IGNORED_INTERFACES = listOf("rmnet", "ccmni", "tun", "ppp", "dummy", "pdp")
    }

    private class LocalNet(
        val iface: NetworkInterface,
        val address: InetAddress,
        val broadcast: InetAddress,
    ) {
        val key = "${iface.name}/${address.hostAddress}"
    }

    private class PeerAddress(
        val address: InetAddress,
        val seenAtMs: Long,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _inbound = MutableSharedFlow<Packet>(extraBufferCapacity = 256, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val inbound: SharedFlow<Packet> = _inbound.asSharedFlow()

    private val _ready = MutableStateFlow(false)

    /** True while a socket is open on at least one local network. */
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    private val outbox = Channel<ByteArray>(OUTBOX_PACKETS, BufferOverflow.DROP_OLDEST)
    private val peerAddresses = ConcurrentHashMap<String, PeerAddress>()
    private val group: InetAddress = InetAddress.getByName(MULTICAST_GROUP)

    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val multicastLock = wifiManager?.createMulticastLock("OooUdpMesh")?.apply { setReferenceCounted(false) }

    @Volatile private var socket: MulticastSocket? = null

    @Volatile private var nets: List<LocalNet> = emptyList()

    @Volatile private var linkRssi: Int? = null

    fun start() {
        runCatching { multicastLock?.acquire() }
        scope.launch { networkLoop() }
        scope.launch { for (bytes in outbox) transmit(bytes) }
    }

    fun stop() {
        scope.cancel()
        outbox.close()
        socket?.close()
        socket = null
        _ready.value = false
        if (multicastLock?.isHeld == true) multicastLock.release()
    }

    fun send(packet: Packet) {
        outbox.trySend(PacketCodec.encode(packet))
    }

    /** Reopens the socket whenever the phone joins, leaves or changes network. */
    private suspend fun networkLoop() {
        while (true) {
            linkRssi = wifiRssi()
            val current = localNets()
            val changed = current.map { it.key } != nets.map { it.key }
            if (changed || (current.isNotEmpty() && socket?.isClosed != false)) reopen(current)
            delay(NETWORK_CHECK_MS)
        }
    }

    private fun reopen(current: List<LocalNet>) {
        socket?.close()
        socket = null
        peerAddresses.clear()
        nets = current
        _ready.value = false
        if (current.isEmpty()) return
        try {
            val opened = MulticastSocket(null as java.net.SocketAddress?)
            opened.reuseAddress = true
            opened.broadcast = true
            opened.bind(InetSocketAddress(PORT))
            opened.timeToLive = Packet.DEFAULT_TTL
            current.forEach { net ->
                runCatching { opened.joinGroup(InetSocketAddress(group, PORT), net.iface) }
                    .onFailure { Log.w(TAG, "No multicast on ${net.key}: ${it.message}") }
            }
            socket = opened
            _ready.value = true
            Log.i(TAG, "Listening on ${current.joinToString { it.key }}")
            scope.launch { listen(opened) }
        } catch (e: IOException) {
            Log.w(TAG, "Could not open the radio socket: ${e.message}")
        }
    }

    private fun listen(source: DatagramSocket) {
        val datagram = DatagramPacket(ByteArray(MAX_DATAGRAM), MAX_DATAGRAM)
        while (!source.isClosed) {
            try {
                datagram.length = MAX_DATAGRAM
                source.receive(datagram)
                handle(datagram)
            } catch (e: IOException) {
                if (!source.isClosed) {
                    Log.w(TAG, "Receive failed, reopening: ${e.message}")
                    source.close() // networkLoop() opens a fresh one
                }
            }
        }
    }

    private fun handle(datagram: DatagramPacket) {
        val packet = PacketCodec.decode(datagram.data.copyOf(datagram.length)) ?: return
        if (packet.srcId == localDeviceId) return
        val heardDirectly = packet.ttl == Packet.DEFAULT_TTL
        if (heardDirectly && (peerAddresses.size < MAX_PEER_ADDRESSES || peerAddresses.containsKey(packet.srcId))) {
            peerAddresses[packet.srcId] = PeerAddress(datagram.address, System.currentTimeMillis())
        }
        _inbound.tryEmit(packet.copy(transport = TransportChannel.UDP_MESH, rssi = linkRssi))
    }

    private fun transmit(bytes: ByteArray) {
        val out = socket ?: return
        nets.forEach { net ->
            attempt("multicast") {
                out.networkInterface = net.iface
                out.send(DatagramPacket(bytes, bytes.size, group, PORT))
            }
            attempt("broadcast") { out.send(DatagramPacket(bytes, bytes.size, net.broadcast, PORT)) }
        }
        val now = System.currentTimeMillis()
        peerAddresses.values.removeAll { now - it.seenAtMs > PEER_ADDRESS_TTL_MS }
        peerAddresses.values.map { it.address }.distinct().forEach { address ->
            attempt("unicast") { out.send(DatagramPacket(bytes, bytes.size, address, PORT)) }
        }
    }

    private inline fun attempt(
        label: String,
        block: () -> Unit,
    ) {
        try {
            block()
        } catch (e: IOException) {
            Log.d(TAG, "$label send failed: ${e.message}")
        }
    }

    private fun localNets(): List<LocalNet> =
        runCatching {
            NetworkInterface
                .getNetworkInterfaces()
                .asSequence()
                .filter { it.isUp && !it.isLoopback && IGNORED_INTERFACES.none(it.name::startsWith) }
                .flatMap { iface ->
                    iface.interfaceAddresses
                        .asSequence()
                        .filter { it.address is Inet4Address && it.broadcast != null }
                        .map { LocalNet(iface, it.address, it.broadcast) }
                }.sortedBy { it.key }
                .toList()
        }.getOrDefault(emptyList())

    /** Strength of this phone's own Wi-Fi link; Android offers no per-sender figure here. */
    @Suppress("DEPRECATION")
    private fun wifiRssi(): Int? = runCatching { wifiManager?.connectionInfo?.rssi }.getOrNull()?.takeIf { it > INVALID_RSSI && it < 0 }
}
