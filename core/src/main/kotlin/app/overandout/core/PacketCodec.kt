package app.overandout.core

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Encodes and decodes [Packet] to/from raw bytes for over-the-air transmission.
 *
 * Wire format (little-endian):
 *   Offset  Size  Field
 *   0       2     Magic (0x4F4F)
 *   2       1     Version (1)
 *   3       1     PacketType.wire
 *   4       8     srcId (ASCII, padded with 0x00)
 *   12      8     id    (ASCII, padded with 0x00)
 *   20      4     seqNo (Int32)
 *   24      1     channel
 *   25      1     ttl
 *   26      4     payloadLength (Int32)
 *   30      N     payload bytes
 */
object PacketCodec {
    private const val HEADER_SIZE = 30
    private const val ID_FIELD_LEN = 8

    fun encode(packet: Packet): ByteArray {
        val buf =
            ByteBuffer
                .allocate(HEADER_SIZE + packet.payload.size)
                .order(ByteOrder.LITTLE_ENDIAN)
        buf.putShort(Packet.MAGIC)
        buf.put(Packet.VERSION)
        buf.put(packet.type.wire)
        putFixedString(buf, packet.srcId, ID_FIELD_LEN)
        putFixedString(buf, packet.id, ID_FIELD_LEN)
        buf.putInt(packet.seqNo)
        buf.put(packet.channel.toByte())
        buf.put(packet.ttl.toByte())
        buf.putInt(packet.payload.size)
        buf.put(packet.payload)
        return buf.array()
    }

    /**
     * Returns null if the bytes are malformed or the magic number does not match.
     */
    fun decode(bytes: ByteArray): Packet? {
        if (bytes.size < HEADER_SIZE) return null
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buf.short
        if (magic != Packet.MAGIC) return null
        val version = buf.get()
        if (version != Packet.VERSION) return null
        val type = PacketType.fromWire(buf.get())
        val srcId = readFixedString(buf, ID_FIELD_LEN)
        val id = readFixedString(buf, ID_FIELD_LEN)
        val seqNo = buf.int
        val channel = buf.get().toInt() and 0xFF
        val ttl = buf.get().toInt() and 0xFF
        val payLen = buf.int
        if (payLen !in 0..Packet.MAX_WIRE_PAYLOAD || buf.remaining() < payLen) return null
        val payload = ByteArray(payLen).also { buf.get(it) }
        return Packet(
            id = id,
            srcId = srcId,
            seqNo = seqNo,
            channel = channel,
            type = type,
            ttl = ttl,
            payload = payload,
        )
    }

    private fun putFixedString(
        buf: ByteBuffer,
        s: String,
        len: Int,
    ) {
        val bytes = s.toByteArray(Charsets.US_ASCII)
        val toCopy = minOf(bytes.size, len)
        buf.put(bytes, 0, toCopy)
        repeat(len - toCopy) { buf.put(0) }
    }

    private fun readFixedString(
        buf: ByteBuffer,
        len: Int,
    ): String {
        val bytes = ByteArray(len).also { buf.get(it) }
        return bytes.toString(Charsets.US_ASCII).trimEnd('\u0000')
    }
}
