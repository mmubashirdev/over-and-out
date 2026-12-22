package app.overandout.radio.data.transport

import android.annotation.SuppressLint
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
import android.net.wifi.aware.DiscoverySession
import android.net.wifi.aware.DiscoverySessionCallback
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
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import app.overandout.core.Packet
import app.overandout.core.PacketCodec
import app.overandout.core.TransportChannel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket

/**
 * Direct phone-to-phone link over Wi-Fi Aware. It needs no access point, so it
 * works where the campus Wi-Fi blocks phones from reaching each other.
 * Requires Android 10+ and hardware support; otherwise it stays off.
 *
 * Every phone publishes and subscribes. For each pair the higher id is the
 * client and the lower id the server, so exactly one link is built:
 *
 *  1. The client discovers the server and sends HELLO with its id.
 *  2. The server requests the network, then immediately answers GO. It must not
 *     wait for the network first: that only comes up once both sides ask.
 *  3. The client requests the network and connects to the address it is given.
 *
 * Everything except socket traffic runs on the main thread.
 */
@SuppressLint("MissingPermission") // attach() is guarded; without permission the link stays off
class WifiAwareTransport(
    private val context: Context,
    private val localDeviceId: String,
) {
    private companion object {
        const val TAG = "WifiAwareTransport"
        const val SERVICE_NAME = "over-and-out-radio"

        // Same in every install: it satisfies the API, it is not a secret.
        const val LINK_PASSPHRASE = "OoCampusMesh!2026"
        const val HELLO = "OO1:"
        const val GO = "OO2"
        const val RETRY_MS = 6_000L
        const val LINK_TIMEOUT_MS = 20_000
    }

    private class Peer(
        var handle: PeerHandle,
        var callback: ConnectivityManager.NetworkCallback? = null,
        var link: FramedLink? = null,
        var connecting: Boolean = false,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val main = Handler(Looper.getMainLooper())
    private val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val aware =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            context.packageManager?.hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE) == true
        ) {
            context.getSystemService(Context.WIFI_AWARE_SERVICE) as? WifiAwareManager
        } else {
            null
        }

    private val _inbound = MutableSharedFlow<Packet>(extraBufferCapacity = 256, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val inbound: SharedFlow<Packet> = _inbound.asSharedFlow()

    private val _available = MutableStateFlow(false)
    val available: StateFlow<Boolean> = _available.asStateFlow()

    private var running = false
    private var attaching = false
    private var session: WifiAwareSession? = null
    private var publishing: PublishDiscoverySession? = null
    private var subscribing: SubscribeDiscoverySession? = null
    private var server: ServerSocket? = null
    private val peers = HashMap<String, Peer>()

    @Volatile private var links: List<FramedLink> = emptyList()

    fun start() {
        if (aware == null || connectivity == null) return
        running = true
        ContextCompat.registerReceiver(
            context,
            stateReceiver,
            IntentFilter(WifiAwareManager.ACTION_WIFI_AWARE_STATE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED,
        )
        main.post(::maintain)
    }

    fun stop() {
        if (running) {
            running = false
            runCatching { context.unregisterReceiver(stateReceiver) }
        }
        main.removeCallbacksAndMessages(null)
        teardown()
        scope.cancel()
    }

    fun send(packet: Packet) {
        val targets = links
        if (targets.isEmpty()) return
        val payload = PacketCodec.encode(packet)
        targets.forEach { it.send(payload) }
    }

    /** Attaches when possible and repeats HELLO until each link is up. */
    private fun maintain() {
        if (!running || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (session == null) {
            attach()
        } else {
            peers.forEach { (id, peer) -> if (localDeviceId > id && peer.callback == null) sendHello(peer.handle) }
        }
        main.postDelayed(::maintain, RETRY_MS)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun attach() {
        val manager = aware
        if (attaching || manager?.isAvailable != true) return
        attaching = true
        runCatching {
            manager.attach(
                object : AttachCallback() {
                    override fun onAttached(opened: WifiAwareSession) {
                        attaching = false
                        if (!running) return opened.close()
                        session = opened
                        begin(opened)
                    }

                    override fun onAttachFailed() {
                        attaching = false
                    }
                },
                main,
            )
        }.onFailure {
            attaching = false
            Log.w(TAG, "Attach refused: ${it.message}")
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun begin(opened: WifiAwareSession) {
        val socket =
            try {
                ServerSocket(0)
            } catch (e: IOException) {
                Log.w(TAG, "No server socket: ${e.message}")
                return teardown()
            }
        server = socket
        scope.launch { accept(socket) }
        runCatching {
            opened.publish(
                PublishConfig
                    .Builder()
                    .setServiceName(SERVICE_NAME)
                    .setServiceSpecificInfo(localDeviceId.toByteArray(Charsets.US_ASCII))
                    .build(),
                publishCallback,
                main,
            )
            opened.subscribe(SubscribeConfig.Builder().setServiceName(SERVICE_NAME).build(), subscribeCallback, main)
            _available.value = true
        }.onFailure {
            Log.w(TAG, "Discovery refused: ${it.message}")
            teardown()
        }
    }

    private val publishCallback =
        object : DiscoverySessionCallback() {
            override fun onPublishStarted(started: PublishDiscoverySession) {
                publishing = started
            }

            override fun onMessageReceived(
                handle: PeerHandle,
                message: ByteArray,
            ) {
                val text = message.toString(Charsets.US_ASCII)
                if (!text.startsWith(HELLO) || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
                val peerId = text.removePrefix(HELLO)
                val session = publishing ?: return
                val port = server?.localPort ?: return
                if (peerId.isBlank() || peerId <= localDeviceId) return
                val peer = peers.getOrPut(peerId) { Peer(handle) }
                peer.handle = handle
                if (peer.link != null) return
                if (peer.callback == null) {
                    requestLink(peerId, peer, session, port)
                }
                runCatching { session.sendMessage(handle, 0, GO.toByteArray(Charsets.US_ASCII)) }
            }

            override fun onSessionTerminated() = teardown()
        }

    private val subscribeCallback =
        object : DiscoverySessionCallback() {
            override fun onSubscribeStarted(started: SubscribeDiscoverySession) {
                subscribing = started
            }

            override fun onServiceDiscovered(
                handle: PeerHandle,
                info: ByteArray?,
                filters: MutableList<ByteArray>?,
            ) {
                val peerId = info?.toString(Charsets.US_ASCII).orEmpty()
                if (peerId.isBlank() || peerId >= localDeviceId) return // the other phone is the client
                val peer = peers.getOrPut(peerId) { Peer(handle) }
                peer.handle = handle
                if (peer.callback == null) sendHello(handle)
            }

            override fun onMessageReceived(
                handle: PeerHandle,
                message: ByteArray,
            ) {
                if (message.toString(Charsets.US_ASCII) != GO || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
                val session = subscribing ?: return
                val (peerId, peer) = peers.entries.firstOrNull { it.value.handle == handle } ?: return
                if (peer.callback == null) requestLink(peerId, peer, session, port = null)
            }

            override fun onSessionTerminated() = teardown()
        }

    private fun sendHello(handle: PeerHandle) {
        runCatching { subscribing?.sendMessage(handle, 0, "$HELLO$localDeviceId".toByteArray(Charsets.US_ASCII)) }
    }

    /** [port] is set on the server side only. */
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun requestLink(
        peerId: String,
        peer: Peer,
        session: DiscoverySession,
        port: Int?,
    ) {
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(
                    network: Network,
                    capabilities: NetworkCapabilities,
                ) {
                    val info = capabilities.transportInfo as? WifiAwareNetworkInfo ?: return
                    if (port != null || peer.connecting || peer.link != null) return
                    peer.connecting = true
                    scope.launch { connect(peerId, network, info) }
                }

                override fun onLost(network: Network) = dropPeerLink(peerId)

                override fun onUnavailable() = dropPeerLink(peerId)
            }
        runCatching {
            val specifier =
                WifiAwareNetworkSpecifier
                    .Builder(session, peer.handle)
                    .setPskPassphrase(LINK_PASSPHRASE)
                    .apply { if (port != null) setPort(port) }
                    .build()
            val request =
                NetworkRequest
                    .Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI_AWARE)
                    .setNetworkSpecifier(specifier)
                    .build()
            peer.callback = callback
            connectivity?.requestNetwork(request, callback, main, LINK_TIMEOUT_MS)
        }.onFailure {
            peer.callback = null
            Log.w(TAG, "Link to $peerId refused: ${it.message}")
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun connect(
        peerId: String,
        network: Network,
        info: WifiAwareNetworkInfo,
    ) {
        try {
            val socket = network.socketFactory.createSocket(info.peerIpv6Addr, info.port)
            // The first frame says who we are; packets follow.
            socket.getOutputStream().write(FramedLink.frame("$HELLO$localDeviceId".toByteArray(Charsets.US_ASCII)))
            main.post { addLink(peerId, socket) }
        } catch (e: IOException) {
            Log.w(TAG, "Connect to $peerId failed: ${e.message}")
            main.post { dropPeerLink(peerId) }
        }
    }

    private fun accept(socket: ServerSocket) {
        while (!socket.isClosed) {
            val client = runCatching { socket.accept() }.getOrNull() ?: break
            scope.launch {
                val hello = runCatching { FramedLink.readFrame(client.getInputStream()) }.getOrNull()
                val text = hello?.toString(Charsets.US_ASCII).orEmpty()
                if (text.startsWith(HELLO)) {
                    main.post { addLink(text.removePrefix(HELLO), client) }
                } else {
                    runCatching { client.close() }
                }
            }
        }
    }

    private fun addLink(
        peerId: String,
        socket: Socket,
    ) {
        val peer = peers[peerId]
        if (!running || peer == null) {
            runCatching { socket.close() }
            return
        }
        val link =
            FramedLink(
                socket,
                scope,
                onPacket = { _inbound.tryEmit(it.copy(transport = TransportChannel.WIFI_AWARE)) },
                onClosed = { closed -> main.post { if (peers[peerId]?.link === closed) dropPeerLink(peerId) } },
            )
        peer.link?.close()
        peer.link = link
        peer.connecting = false
        links = peers.values.mapNotNull { it.link }
        link.start()
        Log.i(TAG, "Direct link to $peerId is up")
    }

    /** Forgets the link but keeps the peer, so [maintain] can try again. */
    private fun dropPeerLink(peerId: String) {
        val peer = peers[peerId] ?: return
        peer.link?.close()
        peer.link = null
        peer.connecting = false
        peer.callback?.let { runCatching { connectivity?.unregisterNetworkCallback(it) } }
        peer.callback = null
        links = peers.values.mapNotNull { it.link }
    }

    private fun teardown() {
        peers.keys.toList().forEach(::dropPeerLink)
        peers.clear()
        runCatching { publishing?.close() }
        runCatching { subscribing?.close() }
        runCatching { session?.close() }
        runCatching { server?.close() }
        publishing = null
        subscribing = null
        session = null
        server = null
        _available.value = false
    }

    private val stateReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                ctx: Context,
                intent: Intent,
            ) {
                if (aware?.isAvailable != true) teardown()
            }
        }
}
