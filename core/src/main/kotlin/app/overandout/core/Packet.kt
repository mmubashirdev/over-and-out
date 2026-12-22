package app.overandout.core

/**
 * A single over-the-air packet exchanged between peers.
 *
 * The packet is transport-agnostic; every transport encodes this into its own
 * framing (UDP datagram, Wi-Fi Direct byte stream, LoRa frame, etc.).
 *
 * Binary layout (for over-the-air encoding, see PacketCodec):
 *   [2 magic] [1 version] [1 type] [4 srcId] [4 seqNo] [1 channel]
 *   [1 ttl]   [4 payloadLen] [payloadLen payload]
 *
 * @param id         Globally unique packet ID (UUID hex short, 8 chars)
 * @param srcId      Sender device ID (first 8 hex chars of device MAC / SSID)
 * @param seqNo      Per-sender monotonic sequence number (wraps at Int.MAX)
 * @param channel    Radio channel 1–11 that this packet belongs to
 * @param type       Packet type (AUDIO, PING, PONG, RELAY, EMERGENCY)
 * @param ttl        Time-to-live hop count; decremented by each relay; drop at 0
 * @param payload    Raw payload bytes (PCM audio frame or control bytes)
 * @param transport  Which transport delivered this packet (populated on receive)
 * @param rssi       Received signal strength in dBm (or null if not available)
 * @param ingress    For relayed copies: the transport the original arrived on
 * @param timestampMs Wall-clock milliseconds when the packet was created
 */
data class Packet(
    val id: String,
    val srcId: String,
    val seqNo: Int,
    val channel: Int,
    val type: PacketType,
    val ttl: Int = DEFAULT_TTL,
    val payload: ByteArray = ByteArray(0),
    val transport: TransportChannel = TransportChannel.NONE,
    val rssi: Int? = null,
    val timestampMs: Long = System.currentTimeMillis(),
    val ingress: TransportChannel = TransportChannel.NONE,
) {
    companion object {
        const val DEFAULT_TTL = 4 // max 4 hops across relays
        const val MAX_PAYLOAD_BYTES = 640 // 20 ms of 16 kHz 16-bit mono PCM
        const val MAX_WIRE_PAYLOAD = 1_400 // hard cap accepted from the network
        const val MAGIC: Short = 0x4F4F // "OO" for Over & Out
        const val VERSION: Byte = 1
    }

    // ByteArray breaks default equals/hashCode — override explicitly
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Packet) return false
        return id == other.id && srcId == other.srcId && seqNo == other.seqNo
    }

    override fun hashCode(): Int = 31 * id.hashCode() + seqNo
}
