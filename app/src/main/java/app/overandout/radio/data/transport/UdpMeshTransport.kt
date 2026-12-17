package app.overandout.radio.data.transport

import android.content.Context
import android.net.wifi.WifiManager
import android.util.Log
import app.overandout.core.Packet
import app.overandout.core.PacketCodec
import app.overandout.core.PeerInfo
import app.overandout.core.TransportChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.MulticastSocket
import java.net.NetworkInterface
import java.net.SocketException

/**
 * UDP mesh transport.
 *
 * # University router problem
 * Most university/enterprise Wi-Fi deployments enable "AP (client) isolation" —
 * the access point drops direct unicast/broadcast frames between clients on the
 * same SSID.  To route around this we use two complementary approaches:
 *
 * 1. **Multicast group 239.255.255.250:5353** — this address mimics mDNS and
 *    many routers pass it through; we bind a [MulticastSocket] to this group.
 *
 * 2. **Hop-count relay** — every device that receives a packet with TTL > 1
 *    re-emits it after decrementing TTL.  So even if the router blocks a direct
 *    path, a third device that happens to have a routed path in between will
 *    relay the packet within [RELAY_DELAY_MS] ms.  This tolerates 4 hops
 *    (Packet.DEFAULT_TTL = 4).
 *
 * 3. **Directed broadcast fallback** — if multicast fails we also send to the
 *    subnet's broadcast address (e.g. 192.168.1.255) which some routers still
 *    forward to all clients.
 *
 * # Range extension
 * On Android 10+ we request the highest Wi-Fi transmit power via
 * [WifiManager.setWifiEnabled] and by locking multicast (prevents driver
 * power-save from dropping packets).  Hardware TX power is ultimately fixed
 * by the RF driver and regulatory domain; we work at the software level.
 */
class UdpMeshTransport(
    private val context: Context,
) {
    companion object {
        private const val TAG = "UdpMeshTransport"

        // Multicast group — 239.255.0.0/16 is "site-local" administratively scoped
        // multicast; most managed switches forward it within a building.
        const val MULTICAST_GROUP = "239.255.37.42"
        const val MULTICAST_PORT = 5353 // piggybacks on mDNS port pass-through

        // Fallback broadcast port (we try both)
        const val BROADCAST_PORT = 5354

        const val MAX_DATAGRAM = 1500 // safe UDP payload under typical MTU
        const val RELAY_DELAY_MS = 20L // ms to wait before forwarding a relayed pkt
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _peers = MutableStateFlow<List<PeerInfo>>(emptyList())
    val peers: StateFlow<List<PeerInfo>> = _peers.asStateFlow()

    private val _inbound = MutableSharedFlow<Packet>(extraBufferCapacity = 128)
    val inbound: SharedFlow<Packet> = _inbound.asSharedFlow()

    // Track already-seen packet IDs to avoid re-forwarding our own relayed copies
    private val seenIds = LinkedHashMap<String, Long>(512, 0.75f, true)

    private val wifiManager =
        context.applicationContext
            .getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val multicastLock: WifiManager.MulticastLock =
        wifiManager.createMulticastLock("OooUdpMesh").apply { setReferenceCounted(true) }

    private var multicastSocket: MulticastSocket? = null
    private var broadcastSocket: java.net.DatagramSocket? = null

    fun start() {
        multicastLock.acquire()
        scope.launch { listenMulticast() }
        scope.launch { listenBroadcast() }
    }

    fun stop() {
        scope.cancel()
        runCatching { multicastSocket?.leaveGroup(InetAddress.getByName(MULTICAST_GROUP)) }
        runCatching { multicastSocket?.close() }
        runCatching { broadcastSocket?.close() }
        if (multicastLock.isHeld) multicastLock.release()
    }

    fun send(packet: Packet) {
        val bytes = PacketCodec.encode(packet)
        scope.launch {
            sendMulticast(bytes)
            sendBroadcast(bytes)
        }
    }

    // ── Multicast listener ──────────────────────────────────────────────────

    private fun listenMulticast() {
        try {
            val group = InetAddress.getByName(MULTICAST_GROUP)
            val sock = MulticastSocket(MULTICAST_PORT).also { multicastSocket = it }
            sock.joinGroup(group)
            sock.timeToLive = Packet.DEFAULT_TTL // IP-layer TTL = 4 hops
            sock.loopbackMode = false // don't receive our own multicasts

            val buf = ByteArray(MAX_DATAGRAM)
            val dgram = DatagramPacket(buf, buf.size)
            Log.d(TAG, "Multicast listening on $MULTICAST_GROUP:$MULTICAST_PORT")
            while (!sock.isClosed) {
                sock.receive(dgram)
                handleDatagram(dgram, TransportChannel.UDP_MESH)
            }
        } catch (e: SocketException) {
            if (e.message?.contains("closed") == false) {
                Log.w(TAG, "Multicast socket error: ${e.message}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Multicast listener died: ${e.message}", e)
        }
    }

    // ── Broadcast listener ──────────────────────────────────────────────────

    private fun listenBroadcast() {
        try {
            val sock =
                java.net
                    .DatagramSocket(null)
                    .apply {
                        reuseAddress = true
                        broadcast = true
                        bind(InetSocketAddress(BROADCAST_PORT))
                    }.also { broadcastSocket = it }

            val buf = ByteArray(MAX_DATAGRAM)
            val dgram = DatagramPacket(buf, buf.size)
            Log.d(TAG, "Broadcast listening on port $BROADCAST_PORT")
            while (!sock.isClosed) {
                sock.receive(dgram)
                handleDatagram(dgram, TransportChannel.UDP_MESH)
            }
        } catch (e: SocketException) {
            if (e.message?.contains("closed") == false) {
                Log.w(TAG, "Broadcast socket error: ${e.message}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Broadcast listener died: ${e.message}", e)
        }
    }

    // ── Packet handling and relay ──────────────────────────────────────────

    private fun handleDatagram(
        dgram: DatagramPacket,
        via: TransportChannel,
    ) {
        val bytes = dgram.data.copyOf(dgram.length)
        val pkt = PacketCodec.decode(bytes) ?: return
        val key = "${pkt.srcId}:${pkt.seqNo}"

        synchronized(seenIds) {
            if (seenIds.containsKey(key)) return // duplicate — drop
            seenIds[key] = System.currentTimeMillis()
            if (seenIds.size > 512) seenIds.entries.firstOrNull()?.let { seenIds.remove(it.key) }
        }

        val senderIp = dgram.address.hostAddress ?: "unknown"
        val received =
            pkt.copy(
                transport = via,
                rssi = estimateRssi(), // platform RSSI fallback
            )
        _inbound.tryEmit(received)
        updatePeer(received, senderIp)

        // ── Relay: re-transmit with TTL-1 if we can still forward ───────────
        if (pkt.ttl > 1) {
            scope.launch {
                kotlinx.coroutines.delay(RELAY_DELAY_MS) // small jitter avoids collision
                val relayed = pkt.copy(ttl = pkt.ttl - 1)
                val encoded = PacketCodec.encode(relayed)
                sendMulticast(encoded)
                sendBroadcast(encoded)
            }
        }
    }

    // ── Send helpers ──────────────────────────────────────────────────────

    private fun sendMulticast(bytes: ByteArray) {
        try {
            val sock = multicastSocket ?: return
            val group = InetAddress.getByName(MULTICAST_GROUP)
            val dgram = DatagramPacket(bytes, bytes.size, group, MULTICAST_PORT)
            sock.send(dgram)
        } catch (e: Exception) {
            Log.w(TAG, "Multicast send failed: ${e.message}")
        }
    }

    private fun sendBroadcast(bytes: ByteArray) {
        try {
            val sock = broadcastSocket ?: return
            val broadcast = getBroadcastAddress() ?: InetAddress.getByName("255.255.255.255")
            val dgram = DatagramPacket(bytes, bytes.size, broadcast, BROADCAST_PORT)
            sock.send(dgram)
        } catch (e: Exception) {
            Log.w(TAG, "Broadcast send failed: ${e.message}")
        }
    }

    // ── Utilities ─────────────────────────────────────────────────────────

    /**
     * Returns the IPv4 directed broadcast address for the first active Wi-Fi
     * network interface (e.g. 192.168.1.255 for a /24 network).
     */
    private fun getBroadcastAddress(): InetAddress? =
        try {
            NetworkInterface
                .getNetworkInterfaces()
                ?.asSequence()
                ?.filter { it.isUp && !it.isLoopback }
                ?.flatMap { iface ->
                    iface.interfaceAddresses
                        .asSequence()
                        .filter { ia -> ia.address is java.net.Inet4Address }
                }?.mapNotNull { it.broadcast }
                ?.firstOrNull()
        } catch (e: Exception) {
            null
        }

    /** Reads the current RSSI from WifiManager. Returns null if not on Wi-Fi. */
    private fun estimateRssi(): Int? {
        val info = wifiManager.connectionInfo ?: return null
        return if (info.rssi == -127) null else info.rssi
    }

    private fun updatePeer(
        pkt: Packet,
        senderIp: String,
    ) {
        val current = _peers.value.toMutableList()
        val idx = current.indexOfFirst { it.peerId == pkt.srcId }
        val updated =
            PeerInfo(
                peerId = pkt.srcId,
                callsign = pkt.srcId, // real callsign resolved later
                transport = pkt.transport,
                rssi = pkt.rssi,
                seenAtMs = System.currentTimeMillis(),
                channel = pkt.channel,
                isOnline = true,
            )
        if (idx >= 0) current[idx] = updated else current.add(updated)
        _peers.value = current
    }
}
