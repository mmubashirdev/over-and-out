package app.overandout.core

/**
 * Discriminator for packet payload interpretation.
 */
enum class PacketType(
    val wire: Byte,
) {
    AUDIO(0x01), // PCM audio frame
    PING(0x02), // Peer-discovery heartbeat
    PONG(0x03), // Ping reply
    RELAY(0x04), // Store-and-forward relay envelope
    EMERGENCY(0x05), // Emergency alert broadcast
    ACK(0x06), // Acknowledgement for critical packets
    START(0x07), // A transmission begins
    END(0x08), // A transmission ends (sent three times)
    CALL(0x09), // Call tone: alerts everyone on the channel
    ;

    companion object {
        fun fromWire(b: Byte): PacketType = entries.firstOrNull { it.wire == b } ?: PING
    }
}
