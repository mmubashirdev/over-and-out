package app.overandout.radio.data.transport

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.p2p.WifiP2pConfig
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceInfo
import android.net.wifi.p2p.nsd.WifiP2pDnsSdServiceRequest
import android.util.Log
import androidx.core.content.ContextCompat
import app.overandout.core.Packet
import app.overandout.core.PacketCodec
import app.overandout.core.TransportChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Router-less link over Wi-Fi Direct. Off by default: Android asks the other
 * person to accept the connection, and searching slows the normal Wi-Fi down.
 *
 * Phones announce an Over & Out service and only connect to others that do, so
 * printers and TVs nearby are left alone. Of any two phones, the one with the
 * lower id sends the invitation.
 */
@SuppressLint("MissingPermission") // every call is wrapped; without permission the link stays off
class WifiDirectTransport(
    private val context: Context,
    private val localDeviceId: String,
) {
    companion object {
        private const val TAG = "WifiDirectTransport"
        private const val PORT = 45_455
        private const val SERVICE_TYPE = "_overandout._tcp"
        private const val KEY_ID = "id"
        private const val SEARCH_INTERVAL_MS = 20_000L
        private const val INVITE_COOLDOWN_MS = 45_000L
        private const val CONNECT_TIMEOUT_MS = 4_000
        private const val CONNECT_ATTEMPTS = 5
        private const val CONNECT_RETRY_MS = 1_000L

        internal fun framePacket(payload: ByteArray): ByteArray = FramedLink.frame(payload)
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val manager = context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
    private var channel: WifiP2pManager.Channel? = null
    private var searchJob: Job? = null
    private var serverSocket: ServerSocket? = null
    private var clientJob: Job? = null
    private var lastInviteMs = 0L
    private var enabled = false
    private val links = CopyOnWriteArraySet<FramedLink>()

    private val _inbound = MutableSharedFlow<Packet>(extraBufferCapacity = 256, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val inbound: SharedFlow<Packet> = _inbound.asSharedFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    val supported: Boolean get() = manager != null

    @Synchronized
    fun setEnabled(value: Boolean) {
        if (value == enabled || manager == null) return
        enabled = value
        if (value) begin(manager) else end()
    }

    fun stop() {
        setEnabled(false)
        scope.cancel()
    }

    fun send(packet: Packet) {
        if (links.isEmpty()) return
        val payload = PacketCodec.encode(packet)
        links.forEach { it.send(payload) }
    }

    private fun begin(p2p: WifiP2pManager) {
        val opened = runCatching { p2p.initialize(context, context.mainLooper, null) }.getOrNull() ?: return
        channel = opened
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION),
            ContextCompat.RECEIVER_EXPORTED,
        )
        scope.launch { serve() }
        searchJob =
            scope.launch {
                announce(p2p, opened)
                while (true) {
                    if (links.isEmpty()) search(p2p, opened)
                    delay(SEARCH_INTERVAL_MS)
                }
            }
    }

    private fun end() {
        searchJob?.cancel()
        clientJob?.cancel()
        runCatching { context.unregisterReceiver(receiver) }
        runCatching { serverSocket?.close() }
        serverSocket = null
        closeLinks()
        val opened = channel ?: return
        runCatching {
            manager?.clearLocalServices(opened, null)
            manager?.clearServiceRequests(opened, null)
            manager?.stopPeerDiscovery(opened, null)
            manager?.cancelConnect(opened, null)
            manager?.removeGroup(opened, null)
        }
        channel = null
    }

    private fun announce(
        p2p: WifiP2pManager,
        opened: WifiP2pManager.Channel,
    ) {
        runCatching {
            val info = WifiP2pDnsSdServiceInfo.newInstance("OverAndOut", SERVICE_TYPE, mapOf(KEY_ID to localDeviceId))
            p2p.clearLocalServices(opened, null)
            p2p.addLocalService(opened, info, null)
            p2p.setDnsSdResponseListeners(
                opened,
                { _, _, _ -> },
                { domain, record, device ->
                    val peerId = record[KEY_ID]
                    if (domain.contains(SERVICE_TYPE.substringBefore('.'), ignoreCase = true) && peerId != null) {
                        invite(p2p, opened, peerId, device.deviceAddress)
                    }
                },
            )
        }.onFailure { Log.w(TAG, "Cannot announce: ${it.message}") }
    }

    private fun search(
        p2p: WifiP2pManager,
        opened: WifiP2pManager.Channel,
    ) {
        runCatching {
            p2p.clearServiceRequests(opened, null)
            p2p.addServiceRequest(opened, WifiP2pDnsSdServiceRequest.newInstance(), null)
            p2p.discoverServices(
                opened,
                object : WifiP2pManager.ActionListener {
                    override fun onSuccess() = Unit

                    override fun onFailure(reason: Int) {
                        Log.w(TAG, "Search failed: $reason")
                    }
                },
            )
        }.onFailure { Log.w(TAG, "Cannot search: ${it.message}") }
    }

    private fun invite(
        p2p: WifiP2pManager,
        opened: WifiP2pManager.Channel,
        peerId: String,
        address: String,
    ) {
        val now = System.currentTimeMillis()
        if (localDeviceId >= peerId || links.isNotEmpty() || now - lastInviteMs < INVITE_COOLDOWN_MS) return
        lastInviteMs = now
        runCatching { p2p.connect(opened, WifiP2pConfig().apply { deviceAddress = address }, null) }
            .onFailure { Log.w(TAG, "Cannot invite: ${it.message}") }
    }

    private fun serve() {
        try {
            val server = ServerSocket()
            server.reuseAddress = true
            server.bind(InetSocketAddress(PORT))
            serverSocket = server
            while (!server.isClosed) addLink(server.accept())
        } catch (e: IOException) {
            Log.d(TAG, "Server stopped: ${e.message}")
        }
    }

    private fun addLink(socket: Socket) {
        val link =
            FramedLink(
                socket,
                scope,
                onPacket = { _inbound.tryEmit(it.copy(transport = TransportChannel.WIFI_DIRECT)) },
                onClosed = {
                    links.remove(it)
                    _connected.value = links.isNotEmpty()
                },
            )
        links.add(link)
        _connected.value = true
        link.start()
    }

    private fun closeLinks() {
        links.forEach { it.close() }
        links.clear()
        _connected.value = false
    }

    private fun joinOwner(host: String) {
        if (clientJob?.isActive == true || links.isNotEmpty()) return
        clientJob =
            scope.launch {
                repeat(CONNECT_ATTEMPTS) {
                    // the owner's server may need a moment
                    try {
                        val socket = Socket()
                        socket.connect(InetSocketAddress(host, PORT), CONNECT_TIMEOUT_MS)
                        addLink(socket)
                        return@launch
                    } catch (e: IOException) {
                        Log.d(TAG, "Group owner not ready: ${e.message}")
                        delay(CONNECT_RETRY_MS)
                    }
                }
            }
    }

    private val receiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                ctx: Context,
                intent: Intent,
            ) {
                val opened = channel ?: return
                runCatching {
                    manager?.requestConnectionInfo(opened) { info ->
                        when {
                            info == null || !info.groupFormed -> closeLinks()
                            !info.isGroupOwner -> info.groupOwnerAddress?.hostAddress?.let(::joinOwner)
                        }
                    }
                }
            }
        }
}
