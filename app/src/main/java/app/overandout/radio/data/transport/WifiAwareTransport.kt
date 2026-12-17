package app.overandout.radio.data.transport

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.aware.AttachCallback
import android.net.wifi.aware.DiscoverySessionCallback
import android.net.wifi.aware.IdentityChangedListener
import android.net.wifi.aware.PeerHandle
import android.net.wifi.aware.PublishConfig
import android.net.wifi.aware.PublishDiscoverySession
import android.net.wifi.aware.SubscribeConfig
import android.net.wifi.aware.SubscribeDiscoverySession
import android.net.wifi.aware.WifiAwareManager
import android.net.wifi.aware.WifiAwareNetworkInfo
import android.net.wifi.aware.WifiAwareNetworkSpecifier
import android.net.wifi.aware.WifiAwareSession
import android.os.Build
import android.os.Handler
import android.os.Looper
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
import java.io.InputStream
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket

/**
 * Wi-Fi Aware (Neighbor Awareness Networking) transport.
 *
 * # Why this exists
 * University/enterprise Wi-Fi (e.g. the LGU student network) typically enables
 * **AP client isolation**: the access point drops all client-to-client frames,
 * so UDP broadcast/multicast and unicast between phones never arrive.  Wi-Fi
 * Aware sidesteps the AP entirely — devices discover each other through NAN
 * cluster beaconing on the same channel, then open a direct device-to-device
 * data link.  Two phones on the same isolated SSID can still talk.
 *
 * # Flow (in-band data path, API 33+)
 * Every device both publishes and subscribes to [SERVICE_NAME]:
 *
 *   1. Subscriber discovers publisher → learns publisher's deviceId from
 *      `serviceSpecificInfo`, replies with a hello message carrying its own id.
 *   2. Publisher receives hello → opens a [ServerSocket], requests an aware
 *      network with [WifiAwareNetworkSpecifier] (PSK + port), then sends a
 *      "go" message.
 *   3. Subscriber receives "go" → requests its aware network (no port).
 *   4. Both sides get a [Network]; subscriber reads peer IPv6/port from
 *      [WifiAwareNetworkInfo] and connects; publisher accepts.
 *   5. First bytes on the socket are a text handshake `"OO1:<deviceId>"` so the
 *      accept side can map the socket to a peer.  After that, packets use the
 *      same `[4-byte BE length][PacketCodec payload]` framing as Wi-Fi Direct.
 *
 * Requires API 33+ (in-band data path); older devices fall back to the other
 * transports.  No-op when the hardware lacks NAN support.
 */
class WifiAwareTransport(
    private val context: Context,
    private val localDeviceId: String,
) {
    companion object {
        private const val TAG = "WifiAwareTransport"
        private const val SERVICE_NAME = "over-and-out-radio"

        /** Shared PSK for aware data links — same value on every app install. */
        private const val LINK_PSK = "OoCampusMesh!2026"

        private const val MSG_ID = 1
        private val HELLO_PREFIX = "OO1:".toByteArray(Charsets.US_ASCII)
        private val GO_MSG = "OO2".toByteArray(Charsets.US_ASCII)
        private const val HANDSHAKE_MAX = 64
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _peers = MutableStateFlow<List<PeerInfo>>(emptyList())
    val peers: StateFlow<List<PeerInfo>> = _peers.asStateFlow()

    private val _inbound = MutableSharedFlow<Packet>(extraBufferCapacity = 64)
    val inbound: SharedFlow<Packet> = _inbound.asSharedFlow()

    private val _available = MutableStateFlow(false)
    val available: StateFlow<Boolean> = _available.asStateFlow()

    private val connMgr: ConnectivityManager? =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val awareManager: WifiAwareManager? =
        context.getSystemService(Context.WIFI_AWARE_SERVICE) as? WifiAwareManager

    private val supported: Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE)

    private val uiHandler = Handler(Looper.getMainLooper())

    private var session: WifiAwareSession? = null
    private var publishSession: PublishDiscoverySession? = null
    private var subscribeSession: SubscribeDiscoverySession? = null
    private var serverSocket: ServerSocket? = null

    // peerId → open socket streams
    private val connections = mutableMapOf<String, Pair<InputStream, OutputStream>>()

    // PeerHandle → peerId (learned from serviceSpecificInfo or hello message)
    private val handleToPeer = mutableMapOf<PeerHandle, String>()

    // peerId → live aware Network + its callback (for cleanup)
    private val peerNetworks = mutableMapOf<String, Network>()
    private val peerCallbacks = mutableMapOf<String, ConnectivityManager.NetworkCallback>()

    // peerIds with a data link already requested/established
    private val linkedPeers = mutableSetOf<String>()

    private var acceptJob: kotlinx.coroutines.Job? = null
    private var attached = false

    // ── Lifecycle ───────────────────────────────────────────────────────────

    fun start() {
        if (!supported || awareManager == null || connMgr == null) {
            Log.w(TAG, "Wi-Fi Aware unsupported on this device")
            return
        }
        context.registerReceiver(stateReceiver, IntentFilter(WifiAwareManager.ACTION_WIFI_AWARE_STATE_CHANGED))
        if (!awareManager.isAvailable) {
            Log.w(TAG, "Wi-Fi Aware currently unavailable")
            return
        }
        attach()
    }

    fun stop() {
        teardown()
        scope.cancel()
        runCatching { context.unregisterReceiver(stateReceiver) }
    }

    private fun attach() {
        if (attached) return
        attached = true
        awareManager?.attach(
            object : AttachCallback() {
                override fun onAttached(s: WifiAwareSession) {
                    session = s
                    _available.value = true
                    publish()
                    subscribe()
                    startAcceptLoop()
                }

                override fun onAttachFailed() {
                    Log.w(TAG, "Wi-Fi Aware attach failed")
                    _available.value = false
                }
            },
            object : IdentityChangedListener() {
                override fun onIdentityChanged(macAddress: ByteArray) = Unit
            },
            uiHandler,
        )
    }

    private fun publish() {
        val s = session ?: return
        val config =
            PublishConfig
                .Builder()
                .setServiceName(SERVICE_NAME)
                .setServiceSpecificInfo(localDeviceId.toByteArray(Charsets.US_ASCII))
                .build()
        s.publish(config, publishCallback, uiHandler)
    }

    private fun subscribe() {
        val s = session ?: return
        val config =
            SubscribeConfig
                .Builder()
                .setServiceName(SERVICE_NAME)
                .build()
        s.subscribe(config, subscribeCallback, uiHandler)
    }

    // ── Discovery callbacks ─────────────────────────────────────────────────

    private val publishCallback =
        object : DiscoverySessionCallback() {
            override fun onPublishStarted(s: PublishDiscoverySession) {
                publishSession = s
                Log.d(TAG, "Aware publish started")
            }

            override fun onMessageReceived(
                peerHandle: PeerHandle,
                message: ByteArray,
            ) {
                // Subscriber hello: "OO1:<peerDeviceId>"
                if (message.size > HELLO_PREFIX.size &&
                    message.copyOfRange(0, HELLO_PREFIX.size).contentEquals(HELLO_PREFIX)
                ) {
                    val peerId =
                        String(message, HELLO_PREFIX.size, message.size - HELLO_PREFIX.size, Charsets.US_ASCII)
                            .trimEnd('\u0000')
                    if (peerId.isNotBlank() && peerId != localDeviceId) {
                        handleToPeer[peerHandle] = peerId
                        updatePeer(peerId)
                        ensureServerLink(peerId, peerHandle)
                    }
                }
            }

            override fun onServiceLost(
                peerHandle: PeerHandle,
                reason: Int,
            ) {
                handleToPeer[peerHandle]?.let { cleanupPeer(it) }
            }
        }

    private val subscribeCallback =
        object : DiscoverySessionCallback() {
            override fun onSubscribeStarted(s: SubscribeDiscoverySession) {
                subscribeSession = s
                Log.d(TAG, "Aware subscribe started")
            }

            override fun onServiceDiscovered(
                peerHandle: PeerHandle,
                serviceSpecificInfo: ByteArray,
                matchFilter: MutableList<ByteArray>,
            ) {
                val peerId = String(serviceSpecificInfo, Charsets.US_ASCII).trimEnd('\u0000')
                if (peerId.isBlank() || peerId == localDeviceId) return
                handleToPeer[peerHandle] = peerId
                updatePeer(peerId)

                // Announce ourselves so the publisher can build the data link
                val hello = HELLO_PREFIX + localDeviceId.toByteArray(Charsets.US_ASCII)
                subscribeSession?.sendMessage(peerHandle, MSG_ID, hello)
            }

            override fun onMessageReceived(
                peerHandle: PeerHandle,
                message: ByteArray,
            ) {
                // Publisher go-ahead → we are the client side of the data link
                if (message.contentEquals(GO_MSG)) {
                    val peerId = handleToPeer[peerHandle] ?: return
                    ensureClientLink(peerId, peerHandle)
                }
            }

            override fun onServiceLost(
                peerHandle: PeerHandle,
                reason: Int,
            ) {
                handleToPeer[peerHandle]?.let { cleanupPeer(it) }
            }
        }

    // ── Data-link setup ─────────────────────────────────────────────────────

    /** We are the publisher/server: open ServerSocket port, request network, reply GO. */
    private fun ensureServerLink(
        peerId: String,
        peerHandle: PeerHandle,
    ) {
        if (!linkedPeers.add(peerId)) return
        val port = serverSocket?.localPort
        val pub = publishSession
        if (port == null || port == 0 || pub == null) {
            linkedPeers.remove(peerId)
            return
        }
        val specifier =
            WifiAwareNetworkSpecifier
                .Builder(pub, peerHandle)
                .setPskPassphrase(LINK_PSK)
                .setPort(port)
                .build()
        requestLink(
            peerId = peerId,
            specifier = specifier,
            isClient = false,
            peerHandle = peerHandle,
            onUp = { pub.sendMessage(peerHandle, MSG_ID, GO_MSG) },
        )
    }

    /** We are the subscriber/client: request network without a port, then connect. */
    private fun ensureClientLink(
        peerId: String,
        peerHandle: PeerHandle,
    ) {
        if (!linkedPeers.add(peerId)) return
        val sub = subscribeSession
        if (sub == null) {
            linkedPeers.remove(peerId)
            return
        }
        val specifier =
            WifiAwareNetworkSpecifier
                .Builder(sub, peerHandle)
                .setPskPassphrase(LINK_PSK)
                .build()
        requestLink(peerId, specifier, isClient = true, peerHandle = peerHandle, onUp = {})
    }

    private fun requestLink(
        peerId: String,
        specifier: android.net.NetworkSpecifier,
        isClient: Boolean,
        peerHandle: PeerHandle,
        onUp: () -> Unit,
    ) {
        val request =
            NetworkRequest
                .Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI_AWARE)
                .setNetworkSpecifier(specifier)
                .build()
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    peerNetworks[peerId] = network
                    onUp()
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    caps: NetworkCapabilities,
                ) {
                    if (!isClient) return
                    val info = caps.transportInfo as? WifiAwareNetworkInfo ?: return
                    scope.launch { connectClient(peerId, network, info) }
                }

                override fun onLost(network: Network) {
                    cleanupPeer(peerId)
                }
            }
        peerCallbacks[peerId]?.let { runCatching { connMgr?.unregisterNetworkCallback(it) } }
        peerCallbacks[peerId] = callback
        connMgr?.requestNetwork(request, callback)
    }

    // ── Socket IO ───────────────────────────────────────────────────────────

    private fun startAcceptLoop() {
        if (acceptJob?.isActive == true) return
        acceptJob =
            scope.launch {
                val ss =
                    try {
                        ServerSocket(0).also { serverSocket = it }
                    } catch (e: Exception) {
                        Log.w(TAG, "Aware server socket failed: ${e.message}")
                        return@launch
                    }
                Log.d(TAG, "Aware server on port ${ss.localPort}")
                while (!ss.isClosed) {
                    val sock = runCatching { ss.accept() }.getOrNull() ?: break
                    scope.launch { handleAcceptedSocket(sock) }
                }
            }
    }

    /** Server side: read the "OO1:<peerId>" handshake, then framed packets. */
    private fun handleAcceptedSocket(sock: Socket) {
        try {
            val ins = sock.getInputStream()
            val peerId =
                readHandshake(ins) ?: run {
                    sock.close()
                    return
                }
            if (peerId == localDeviceId || connections.containsKey(peerId)) {
                sock.close()
                return
            }
            connections[peerId] = ins to sock.getOutputStream()
            updatePeer(peerId)
            Log.d(TAG, "Aware link up with $peerId (server)")
            readLoop(sock, ins, peerId)
        } catch (e: Exception) {
            Log.w(TAG, "Aware accept handling failed: ${e.message}")
            runCatching { sock.close() }
        }
    }

    /** Client side: connect to the publisher's aware address, send handshake. */
    private fun connectClient(
        peerId: String,
        network: Network,
        info: WifiAwareNetworkInfo,
    ) {
        if (connections.containsKey(peerId)) return
        try {
            val sock = network.socketFactory.createSocket(info.peerIpv6Addr, info.port)
            val outs = sock.getOutputStream()
            outs.write(("OO1:$localDeviceId\n").toByteArray(Charsets.US_ASCII))
            outs.flush()
            val ins = sock.getInputStream()
            connections[peerId] = ins to outs
            updatePeer(peerId)
            Log.d(TAG, "Aware link up with $peerId (client)")
            readLoop(sock, ins, peerId)
        } catch (e: Exception) {
            Log.w(TAG, "Aware client connect failed: ${e.message}")
            cleanupPeer(peerId)
        }
    }

    private fun readHandshake(ins: InputStream): String? {
        val buf = ByteArray(HANDSHAKE_MAX)
        var n = 0
        while (n < buf.size) {
            val b = ins.read()
            if (b == -1) return null
            if (b == '\n'.code) break
            buf[n++] = b.toByte()
        }
        val line = String(buf, 0, n, Charsets.US_ASCII)
        return line.removePrefix("OO1:").takeIf { it.isNotBlank() }
    }

    private fun readLoop(
        sock: Socket,
        ins: InputStream,
        peerId: String,
    ) {
        try {
            while (true) {
                val header = ins.readExactly(4) ?: break
                val len =
                    ((header[0].toInt() and 0xFF) shl 24) or
                        ((header[1].toInt() and 0xFF) shl 16) or
                        ((header[2].toInt() and 0xFF) shl 8) or
                        (header[3].toInt() and 0xFF)
                if (len <= 0 || len > 65536) break
                val body = ins.readExactly(len) ?: break
                PacketCodec.decode(body)?.let { pkt ->
                    _inbound.tryEmit(pkt.copy(transport = TransportChannel.WIFI_AWARE))
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Aware read ended for $peerId: ${e.message}")
        } finally {
            runCatching { sock.close() }
            cleanupPeer(peerId)
        }
    }

    // ── Send / peers ────────────────────────────────────────────────────────

    fun send(packet: Packet) {
        val payload = PacketCodec.encode(packet)
        val frame = ByteArray(4 + payload.size)
        frame[0] = (payload.size shr 24).toByte()
        frame[1] = (payload.size shr 16).toByte()
        frame[2] = (payload.size shr 8).toByte()
        frame[3] = payload.size.toByte()
        System.arraycopy(payload, 0, frame, 4, payload.size)
        scope.launch {
            connections.values.toList().forEach { (_, out) ->
                runCatching {
                    out.write(frame)
                    out.flush()
                }
            }
        }
    }

    private fun updatePeer(peerId: String) {
        val current = _peers.value.toMutableList()
        val idx = current.indexOfFirst { it.peerId == peerId }
        val updated =
            PeerInfo(
                peerId = peerId,
                callsign = peerId,
                transport = TransportChannel.WIFI_AWARE,
                seenAtMs = System.currentTimeMillis(),
                isOnline = true,
            )
        if (idx >= 0) current[idx] = updated else current.add(updated)
        _peers.value = current
    }

    private fun cleanupPeer(peerId: String) {
        connections.remove(peerId)?.let { (ins, outs) ->
            runCatching { ins.close() }
            runCatching { outs.close() }
        }
        peerNetworks.remove(peerId)
        peerCallbacks.remove(peerId)?.let {
            runCatching { connMgr?.unregisterNetworkCallback(it) }
        }
        linkedPeers.remove(peerId)
        handleToPeer.entries.removeAll { it.value == peerId }
        _peers.value =
            _peers.value.map {
                if (it.peerId == peerId) it.copy(isOnline = false, seenAtMs = 0L) else it
            }
    }

    // ── Teardown ────────────────────────────────────────────────────────────

    private fun teardown() {
        attached = false
        acceptJob?.cancel()
        runCatching { publishSession?.close() }
        runCatching { subscribeSession?.close() }
        publishSession = null
        subscribeSession = null
        runCatching { session?.close() }
        session = null
        _available.value = false
        connections.values.forEach { (ins, outs) ->
            runCatching { ins.close() }
            runCatching { outs.close() }
        }
        connections.clear()
        peerCallbacks.values.forEach { runCatching { connMgr?.unregisterNetworkCallback(it) } }
        peerCallbacks.clear()
        peerNetworks.clear()
        linkedPeers.clear()
        handleToPeer.clear()
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private val stateReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                if (intent.action == WifiAwareManager.ACTION_WIFI_AWARE_STATE_CHANGED) {
                    val mgr = awareManager ?: return
                    if (!mgr.isAvailable) {
                        Log.w(TAG, "Wi-Fi Aware became unavailable — tearing down")
                        scope.launch { teardown() }
                    } else if (!attached) {
                        attach()
                    }
                }
            }
        }
}

/** Reads exactly [n] bytes; null on EOF. */
private fun InputStream.readExactly(n: Int): ByteArray? {
    val buf = ByteArray(n)
    var offset = 0
    while (offset < n) {
        val read = read(buf, offset, n - offset)
        if (read == -1) return null
        offset += read
    }
    return buf
}
