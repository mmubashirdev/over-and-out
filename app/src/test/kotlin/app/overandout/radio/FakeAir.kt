package app.overandout.radio

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import app.overandout.core.Packet
import app.overandout.core.TransportChannel
import app.overandout.radio.data.transport.UdpMeshTransport
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAudioRecord
import org.robolectric.shadows.ShadowAudioTrack
import org.robolectric.shadows.ShadowLooper
import java.nio.ByteBuffer
import java.util.concurrent.CopyOnWriteArrayList

/** Replaces the UDP link: records what the app sends and lets a test play the other phone. */
object FakeAir {
    val sent = CopyOnWriteArrayList<Packet>()
    val inbound = MutableSharedFlow<Packet>(extraBufferCapacity = 256)

    fun reset() = sent.clear()

    fun receive(packet: Packet) {
        check(inbound.tryEmit(packet.copy(transport = TransportChannel.UDP_MESH, rssi = -55)))
    }
}

@Implements(UdpMeshTransport::class, isInAndroidSdk = false)
class ShadowUdpMeshTransport {
    @Implementation
    fun start() = Unit

    @Implementation
    fun send(packet: Packet) {
        FakeAir.sent += packet
    }

    @Implementation
    fun getInbound(): SharedFlow<Packet> = FakeAir.inbound
}

/** A microphone and speaker that run in real time, like the hardware does. */
object FakeAudio {
    private const val BYTES_PER_MS = 32L
    val played = CopyOnWriteArrayList<ByteArray>()
    private val speaker =
        object : ShadowAudioTrack.OnAudioDataWrittenListener {
            override fun onAudioDataWritten(
                audioTrack: AudioTrack,
                audioData: ByteArray,
                format: AudioFormat,
            ) {
                played += audioData
                Thread.sleep(audioData.size / BYTES_PER_MS)
            }
        }

    /** The microphone hears a constant [level]. */
    fun install(level: Short) {
        played.clear()
        ShadowAudioTrack.addAudioDataListener(speaker)
        ShadowAudioRecord.setSourceProvider {
            object : ShadowAudioRecord.AudioRecordSource {
                override fun readInByteArray(
                    audioData: ByteArray,
                    offsetInBytes: Int,
                    sizeInBytes: Int,
                    isBlocking: Boolean,
                ): Int {
                    for (i in 0 until sizeInBytes / 2) {
                        audioData[offsetInBytes + 2 * i] = level.toByte()
                        audioData[offsetInBytes + 2 * i + 1] = (level.toInt() shr 8).toByte()
                    }
                    Thread.sleep(sizeInBytes / BYTES_PER_MS)
                    return sizeInBytes
                }

                override fun readInDirectBuffer(
                    buffer: ByteBuffer,
                    sizeInBytes: Int,
                    isBlocking: Boolean,
                ): Int = AudioRecord.ERROR_INVALID_OPERATION
            }
        }
    }

    fun remove() {
        ShadowAudioTrack.removeAudioDataListener(speaker)
        ShadowAudioRecord.clearSource()
    }

    /** Milliseconds during which the speaker carried [level]. */
    fun millisecondsOf(level: Short): Long =
        played.sumOf { bytes ->
            (bytes.indices step 2).count { ((bytes[it].toInt() and 0xFF) or (bytes[it + 1].toInt() shl 8)).toShort() == level }.toLong()
        } / (BYTES_PER_MS / 2)
}

fun waitUntil(
    what: String,
    timeoutMs: Long = 5_000,
    condition: () -> Boolean,
) {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (!condition()) {
        check(System.currentTimeMillis() < deadline) { "Timed out waiting: $what" }
        ShadowLooper.idleMainLooper()
        Thread.sleep(10)
    }
}
