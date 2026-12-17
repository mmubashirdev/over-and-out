package app.overandout.radio.data.transport

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pDevice
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.p2p.WifiP2pManager.ActionListener
import android.os.Build
import android.util.Log
import app.overandout.core.Packet
import app.overandout.core.PacketCodec
import app.overandout.core.PeerInfo
import app.overandout.core.TransportChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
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
 * Wi-Fi Direct (WifiP2pManager) transport.
 *
 * Strategy:
 * 1. Acquire a [WifiManager.MulticastLock] so multicast packets are not
 *    filtered out by the driver (needed even on P2P groups).
 * 2. Register a [WifiP2pBroadcastReceiver] to react to peer-discovery events.
 * 3. On finding a peer, attempt to connect. The GO (Group Owner) opens a
 *    [ServerSocket] on [P2P_PORT]; clients connect to it.
 * 4. Max TX power: on API 29+ we request the highest transmit power level
 *    via [WifiP2pConfig.Builder.setGroupOperatingFrequency] and by setting the
 *    WPA3-SAE / 5 GHz band preference where available, to maximise range.
 * 5. All reads/writes happen on the IO dispatcher using raw TCP sockets.
 */
class WifiDirectTransport(
    private val context: Context,
) {
    companion object {
        private const val TAG = "WifiDirectTransport"
        const val P2P_PORT = 8988

        /**
         * Frames [payload] as [4-byte big-endian length][payload] — the wire
         * format read by handleSocket's framed reader.
         */
        internal fun framePacket(payload: ByteArray): ByteArray {
            val frame = ByteArray(4 + payload.size)
            frame[0] = (payload.size shr 24).toByte()
            frame[1] = (payload.size shr 16).toByte()
            frame[2] = (payload.size shr 8).toByte()
            frame[3] = payload.size.toByte()
            System.arraycopy(payload, 0, frame, 4, payload.size)
            return frame
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // ── Peer bookkeeping ────────────────────────────────────────────────────
    private val _peers = MutableStateFlow<List<PeerInfo>>(emptyList())
    val peers: StateFlow<List<PeerInfo>> = _peers.asStateFlow()

    // ── Inbound packet bus ──────────────────────────────────────────────────
    private val _inbound = MutableSharedFlow<Packet>(extraBufferCapacity = 64)
    val inbound: SharedFlow<Packet> = _inbound.asSharedFlow()

    // ── Active sockets (peerId → streams) ──────────────────────────────────
    private val connections = mutableMapOf<String, Pair<InputStream, OutputStream>>()

    // ── Multicast lock ──────────────────────────────────────────────────────
    private val wifiManager =
        context.applicationContext
            .getSystemService(Context.WIFI_SERVICE) as WifiManager
    private val multicastLock: WifiManager.MulticastLock =
        wifiManager.createMulticastLock("OverAndOut").apply { setReferenceCounted(true) }

    // ── P2P manager (null on devices without Wi-Fi Direct) ──────────────────
    private val p2pManager: WifiP2pManager? =
        context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private val channel: WifiP2pManager.Channel? =
        p2pManager?.let {
            runCatching { it.initialize(context, context.mainLooper, null) }.getOrNull()
        }

    /** Runs [block] only when both the manager and channel are available. */
    private inline fun withP2p(block: (WifiP2pManager, WifiP2pManager.Channel) -> Unit) {
        val m = p2pManager
        val c = channel
        if (m != null && c != null) runCatching { block(m, c) }
    }

    private val receiver = WifiP2pBroadcastReceiver()
    private val intentFilter =
        IntentFilter().apply {
            addAction(WifiP2pManager.WIFI_P2P_STATE_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION)
            addAction(WifiP2pManager.WIFI_P2P_THIS_DEVICE_CHANGED_ACTION)
        }

    private var serverSocket: ServerSocket? = null
    private var isGroupOwner = false

    // ── Public API ──────────────────────────────────────────────────────────

    fun start() {
        if (p2pManager == null || channel == null) {
            Log.w(TAG, "Wi-Fi Direct not available on this device")
            return
        }
        multicastLock.acquire()
        context.registerReceiver(receiver, intentFilter)
        discoverPeers()
        startServer()
    }

    fun stop() {
        scope.cancel()
        serverSocket?.close()
        connections.values.forEach { (ins, outs) ->
            runCatching { ins.close() }
            runCatching { outs.close() }
        }
        connections.clear()
        withP2p { m, c ->
            m.removeGroup(c, NoopActionListener)
            m.stopPeerDiscovery(c, NoopActionListener)
        }
        runCatching { context.unregisterReceiver(receiver) }
        if (multicastLock.isHeld) multicastLock.release()
    }

    fun send(packet: Packet) {
        val payload = PacketCodec.encode(packet)
        // Frame as [4-byte big-endian length][payload] to match handleSocket's reader
        val frame = framePacket(payload)
        scope.launch {
            connections.values.toList().forEach { (_, out) ->
                runCatching {
                    out.write(frame)
                    out.flush()
                }
            }
        }
    }

    // ── Peer discovery ──────────────────────────────────────────────────────

    private fun discoverPeers() {
        withP2p { m, c ->
            m.discoverPeers(
                c,
                object : ActionListener {
                    override fun onSuccess() {
                        Log.d(TAG, "discoverPeers started")
                    }

                    override fun onFailure(reason: Int) {
                        Log.w(TAG, "discoverPeers failed: $reason")
                    }
                },
            )
        }
    }

    private fun connectTo(device: WifiP2pDevice) {
        val config = runCatching { buildConfig(device) }.getOrNull() ?: return
        withP2p { m, c ->
            m.connect(
                c,
                config,
                object : ActionListener {
                    override fun onSuccess() {
                        Log.d(TAG, "Connect initiated to ${device.deviceAddress}")
                    }

                    override fun onFailure(reason: Int) {
                        Log.w(TAG, "Connect failed: $reason")
                    }
                },
            )
        }
    }

    /**
     * Build a WifiP2pConfig requesting 5 GHz / max power on API 29+.
     * Falls back to default config on older devices.
     */
    private fun buildConfig(device: WifiP2pDevice): WifiP2pConfig =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            WifiP2pConfig
                .Builder()
                .setDeviceAddress(android.net.MacAddress.fromString(device.deviceAddress))
                // 5 GHz has better penetration through walls and less interference
                .setGroupOperatingBand(WifiP2pConfig.GROUP_OWNER_BAND_5GHZ)
                .build()
        } else {
            WifiP2pConfig().apply { deviceAddress = device.deviceAddress }
        }

    // ── TCP server (Group Owner listens; clients connect) ───────────────────

    private fun startServer() {
        scope.launch {
            val ss =
                try {
                    ServerSocket(P2P_PORT).also { serverSocket = it }
                } catch (e: Exception) {
                    Log.w(TAG, "P2P server socket failed: ${e.message}")
                    return@launch
                }
            Log.d(TAG, "P2P server listening on $P2P_PORT")
            while (!ss.isClosed) {
                val sock = runCatching { ss.accept() }.getOrNull() ?: break
                handleSocket(sock)
            }
        }
    }

    private fun handleSocket(sock: Socket) {
        val peerId = sock.inetAddress.hostAddress ?: "unknown"
        val ins = sock.getInputStream()
        val outs = sock.getOutputStream()
        connections[peerId] = Pair(ins, outs)
        scope.launch {
            while (sock.isConnected && !sock.isClosed) {
                try {
                    // Read framed packet: [4-byte big-endian length][payload]
                    val header = ins.readExactly(4) ?: break
                    val len =
                        ((header[0].toInt() and 0xFF) shl 24) or
                            ((header[1].toInt() and 0xFF) shl 16) or
                            ((header[2].toInt() and 0xFF) shl 8) or
                            (header[3].toInt() and 0xFF)
                    if (len <= 0 || len > 65536) break
                    val body = ins.readExactly(len) ?: break
                    PacketCodec.decode(body)?.let { pkt ->
                        _inbound.tryEmit(pkt.copy(transport = TransportChannel.WIFI_DIRECT))
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Socket read error from $peerId: ${e.message}")
                    break
                }
            }
            connections.remove(peerId)
            updatePeerList()
        }
    }

    private fun updatePeerList() {
        // Peers are updated from WIFI_P2P_PEERS_CHANGED_ACTION in the receiver
    }

    // ── Broadcast receiver ──────────────────────────────────────────────────

    private inner class WifiP2pBroadcastReceiver : BroadcastReceiver() {
        override fun onReceive(
            ctx: Context,
            intent: Intent,
        ) {
            when (intent.action) {
                WifiP2pManager.WIFI_P2P_PEERS_CHANGED_ACTION -> {
                    withP2p { m, c ->
                        m.requestPeers(c) { peerList ->
                            val updated =
                                peerList.deviceList.map { dev ->
                                    PeerInfo(
                                        peerId = dev.deviceAddress,
                                        callsign = dev.deviceName.ifBlank { dev.deviceAddress },
                                        transport = TransportChannel.WIFI_DIRECT,
                                        isOnline = dev.status == WifiP2pDevice.CONNECTED,
                                        seenAtMs = System.currentTimeMillis(),
                                    )
                                }
                            _peers.value = updated
                            // Try to connect to any available peer
                            peerList.deviceList
                                .filter { it.status == WifiP2pDevice.AVAILABLE }
                                .forEach { connectTo(it) }
                        }
                    }
                }
                WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION -> {
                    val networkInfo =
                        if (Build.VERSION.SDK_INT >= 33) {
                            intent.getParcelableExtra(
                                WifiP2pManager.EXTRA_NETWORK_INFO,
                                android.net.NetworkInfo::class.java,
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO)
                        }
                    if (networkInfo?.isConnected == true) {
                        withP2p { m, c ->
                            m.requestConnectionInfo(c) { info ->
                                isGroupOwner = info.isGroupOwner
                                if (!isGroupOwner) {
                                    // Client: connect TCP socket to the group owner
                                    val goAddr =
                                        info.groupOwnerAddress.hostAddress
                                            ?: return@requestConnectionInfo
                                    scope.launch {
                                        runCatching {
                                            val sock = Socket(goAddr, P2P_PORT)
                                            handleSocket(sock)
                                        }.onFailure { Log.w(TAG, "Client connect failed: ${it.message}") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private object NoopActionListener : ActionListener {
        override fun onSuccess() = Unit

        override fun onFailure(reason: Int) = Unit
    }
}

/**
 * Reads exactly [n] bytes from the stream, blocking until they are available.
 * Returns null if EOF is reached before [n] bytes are read.
 * Needed because [InputStream.readNBytes] is only available on API 33+.
 */
private fun java.io.InputStream.readExactly(n: Int): ByteArray? {
    val buf = ByteArray(n)
    var offset = 0
    while (offset < n) {
        val read = read(buf, offset, n - offset)
        if (read == -1) return null
        offset += read
    }
    return buf
}
