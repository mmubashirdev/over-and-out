package app.overandout.core

/**
 * Everything the app knows about a discovered peer.
 *
 * @param peerId     Unique peer identifier (matches Packet.srcId)
 * @param callsign   Human-readable callsign ("Bravo", "Delta", …)
 * @param transport  Which transport last saw this peer
 * @param rssi       Last known RSSI in dBm (null = no measurement yet)
 * @param seenAtMs   Wall-clock milliseconds of last packet from this peer
 * @param channel    Last known active radio channel
 * @param isRelay    True when this peer is acting as a relay forwarder
 * @param isOnline   True when last heartbeat was within [TIMEOUT_MS]
 */
data class PeerInfo(
    val peerId: String,
    val callsign: String,
    val transport: TransportChannel = TransportChannel.NONE,
    val rssi: Int? = null,
    val seenAtMs: Long = 0L,
    val channel: Int = 1,
    val isRelay: Boolean = false,
    val isOnline: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val heartbeatMs: Long = 0L,
) {
    /** Signal level 0–5 derived from RSSI (Wi-Fi / BT scale). */
    val signalBars: Int
        get() =
            when {
                rssi == null -> 0
                rssi >= -50 -> 5
                rssi >= -60 -> 4
                rssi >= -70 -> 3
                rssi >= -80 -> 2
                rssi >= -90 -> 1
                else -> 0
            }

    companion object {
        /** Consider a peer offline after 30 s of silence. */
        const val TIMEOUT_MS = 30_000L
    }
}
