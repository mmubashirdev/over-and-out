package app.overandout.radio.data.transport

import android.util.Log
import app.overandout.core.Packet
import app.overandout.core.PacketCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import java.io.IOException
import java.io.InputStream
import java.net.Socket

/**
 * One TCP connection to another phone carrying `[4-byte length][packet]` frames.
 *
 * A single writer keeps frames whole and in order. When the link is slower than
 * the audio, the oldest frames are dropped: late voice is useless.
 */
internal class FramedLink(
    private val socket: Socket,
    private val scope: CoroutineScope,
    private val onPacket: (Packet) -> Unit,
    private val onClosed: (FramedLink) -> Unit,
) {
    private val outbox = Channel<ByteArray>(OUTBOX_FRAMES, BufferOverflow.DROP_OLDEST)

    fun start() {
        runCatching { socket.tcpNoDelay = true }
        scope.launch {
            try {
                val out = socket.getOutputStream()
                for (payload in outbox) {
                    out.write(frame(payload))
                    out.flush()
                }
            } catch (e: IOException) {
                Log.d(TAG, "Link write ended: ${e.message}")
            } finally {
                close()
            }
        }
        scope.launch {
            try {
                val input = socket.getInputStream()
                while (true) {
                    val payload = readFrame(input) ?: break
                    PacketCodec.decode(payload)?.let(onPacket)
                }
            } catch (e: IOException) {
                Log.d(TAG, "Link read ended: ${e.message}")
            } finally {
                close()
                onClosed(this@FramedLink)
            }
        }
    }

    fun send(payload: ByteArray) {
        outbox.trySend(payload)
    }

    fun close() {
        outbox.close()
        runCatching { socket.close() }
    }

    companion object {
        private const val TAG = "FramedLink"
        private const val OUTBOX_FRAMES = 32
        private const val HEADER_BYTES = 4
        private const val MAX_FRAME = 4_096

        fun frame(payload: ByteArray): ByteArray {
            val size = payload.size
            return byteArrayOf(
                (size shr 24).toByte(),
                (size shr 16).toByte(),
                (size shr 8).toByte(),
                size.toByte(),
            ) + payload
        }

        /** Null at end of stream or when the length makes no sense. */
        fun readFrame(input: InputStream): ByteArray? {
            val header = readExactly(input, HEADER_BYTES) ?: return null
            val size = header.fold(0) { acc, b -> (acc shl 8) or (b.toInt() and 0xFF) }
            return if (size in 1..MAX_FRAME) readExactly(input, size) else null
        }

        private fun readExactly(
            input: InputStream,
            count: Int,
        ): ByteArray? {
            val buffer = ByteArray(count)
            var offset = 0
            while (offset < count) {
                val read = input.read(buffer, offset, count - offset)
                if (read == -1) return null
                offset += read
            }
            return buffer
        }
    }
}
