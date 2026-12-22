package app.overandout.core

import java.util.Locale

/** What a device announces about itself in every PING. */
data class Presence(
    val callsign: String,
    val heartbeatMs: Long = 0L,
    val latitude: Double? = null,
    val longitude: Double? = null,
) {
    fun encode(): ByteArray {
        val position =
            if (latitude != null && longitude != null) {
                String.format(Locale.ROOT, "%.6f|%.6f", latitude, longitude)
            } else {
                "|"
            }
        return "$callsign|$heartbeatMs|$position".toByteArray(Charsets.UTF_8)
    }

    companion object {
        private const val FIELDS = 4
        private const val MAX_BYTES = 120
        private const val MAX_LATITUDE = 90.0
        private const val MAX_LONGITUDE = 180.0

        /** Null for an empty or malformed payload: network input is never trusted. */
        fun decode(payload: ByteArray): Presence? {
            if (payload.isEmpty() || payload.size > MAX_BYTES) return null
            val parts = payload.toString(Charsets.UTF_8).split('|')
            if (parts.size != FIELDS) return null
            val lat = parts[2].toDoubleOrNull()?.takeIf { it in -MAX_LATITUDE..MAX_LATITUDE }
            val lon = parts[3].toDoubleOrNull()?.takeIf { it in -MAX_LONGITUDE..MAX_LONGITUDE }
            return Presence(
                callsign = RadioSettings.cleanCallsign(parts[0]),
                heartbeatMs = (parts[1].toLongOrNull() ?: 0L).coerceIn(0L, 600_000L),
                latitude = lat.takeIf { lon != null },
                longitude = lon.takeIf { lat != null },
            )
        }
    }
}

/**
 * Remembers who has been heard. Fed with every packet from every transport, so
 * one phone is one entry however many links it is reachable over.
 */
class PeerTable(
    private val localId: String,
) {
    private val peers = LinkedHashMap<String, PeerInfo>()

    /** @return true when something the user can see changed (not just the last-heard time). */
    @Synchronized
    fun onPacket(
        packet: Packet,
        nowMs: Long,
    ): Boolean {
        if (packet.srcId == localId || packet.srcId.isBlank()) return false
        val old = peers[packet.srcId]
        if (old == null && peers.size >= MAX_PEERS) return false
        val presence = if (packet.type == PacketType.PING) Presence.decode(packet.payload) else null
        val relayed = packet.ttl < Packet.DEFAULT_TTL
        val heardDirectly = old != null && old.transport != TransportChannel.RELAY_PHONE && isOnline(old, nowMs)
        val base = old ?: PeerInfo(peerId = packet.srcId, callsign = packet.srcId)
        val updated =
            base.copy(
                callsign = presence?.callsign?.ifBlank { null } ?: base.callsign,
                transport =
                    when {
                        !relayed -> packet.transport
                        heardDirectly -> base.transport
                        else -> TransportChannel.RELAY_PHONE
                    },
                rssi = if (relayed) base.rssi else packet.rssi ?: base.rssi,
                seenAtMs = nowMs,
                channel = packet.channel,
                isOnline = true,
                latitude = if (presence != null) presence.latitude else base.latitude,
                longitude = if (presence != null) presence.longitude else base.longitude,
                heartbeatMs = presence?.heartbeatMs ?: base.heartbeatMs,
            )
        peers[packet.srcId] = updated
        return old == null || old.copy(seenAtMs = nowMs, rssi = updated.rssi) != updated
    }

    @Synchronized
    fun snapshot(nowMs: Long): List<PeerInfo> {
        peers.values.removeAll { nowMs - it.seenAtMs > FORGET_MS }
        peers.entries.forEach { it.setValue(it.value.copy(isOnline = isOnline(it.value, nowMs))) }
        return peers.values.sortedWith(compareByDescending<PeerInfo> { it.isOnline }.thenBy { it.callsign })
    }

    @Synchronized
    fun callsignOf(peerId: String): String = peers[peerId]?.callsign ?: peerId

    private fun isOnline(
        peer: PeerInfo,
        nowMs: Long,
    ): Boolean = nowMs - peer.seenAtMs < maxOf(PeerInfo.TIMEOUT_MS, peer.heartbeatMs * MISSED_HEARTBEATS)

    private companion object {
        const val MAX_PEERS = 128
        const val MISSED_HEARTBEATS = 3
        const val FORGET_MS = 15 * 60_000L
    }
}
