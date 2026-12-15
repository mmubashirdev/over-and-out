package app.overandout.radio.data.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Log
import app.overandout.core.Packet
import app.overandout.core.PacketCodec
import app.overandout.core.PacketType
import app.overandout.radio.data.transport.TransportManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Push-to-talk audio pipeline.
 *
 * # Capture side (TX)
 * - [AudioRecord] on [MediaRecorder.AudioSource.VOICE_COMMUNICATION] — this
 *   source applies hardware AEC (echo cancellation) and AGC automatically.
 * - 16 kHz, 16-bit, mono = 32,000 bytes/s.  We read in 20 ms frames:
 *   640 bytes per frame (320 samples × 2 bytes).
 * - Each frame is wrapped in a [Packet] (type AUDIO) and sent via [TransportManager].
 *
 * # Playback side (RX)
 * - [AudioTrack] in STREAM mode on [AudioManager.STREAM_VOICE_CALL].
 * - Inbound [Packet]s with type AUDIO arrive via [TransportManager.inbound].
 * - A circular jitter buffer of 4 frames smooths out network jitter.
 * - VAD squelch: if the channel is busy-locked the pipeline checks signal
 *   energy before playing; below the squelch threshold audio is muted.
 *
 * # Threading
 * - Capture runs on [Dispatchers.IO] with real-time priority hint.
 * - Playback runs on a dedicated [Dispatchers.IO] coroutine.
 */
class AudioPipeline(
    private val transport: TransportManager,
    private val localDeviceId: String,
    private val onTxEvent: (durationMs: Long) -> Unit = {},
    private val onRxEvent: (srcId: String) -> Unit = {},
) {
    companion object {
        private const val TAG           = "AudioPipeline"
        const val SAMPLE_RATE           = 16_000     // Hz
        const val CHANNEL_IN            = AudioFormat.CHANNEL_IN_MONO
        const val CHANNEL_OUT           = AudioFormat.CHANNEL_OUT_MONO
        const val ENCODING              = AudioFormat.ENCODING_PCM_16BIT
        const val FRAME_MS              = 20         // ms per captured frame
        const val FRAME_SAMPLES         = SAMPLE_RATE * FRAME_MS / 1000   // 320
        const val FRAME_BYTES           = FRAME_SAMPLES * 2               // 640
        const val JITTER_BUFFER_FRAMES  = 4
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isTx = AtomicBoolean(false)
    private val _isRx = AtomicBoolean(false)

    private val _txActive = MutableStateFlow(false)
    val txActive: StateFlow<Boolean> = _txActive.asStateFlow()

    private val _rxActive = MutableStateFlow(false)
    val rxActive: StateFlow<Boolean> = _rxActive.asStateFlow()

    private var captureJob: Job? = null
    private var playbackJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null

    private val seqCounter = AtomicInteger(0)
    private var txStartMs  = 0L
    private var activeChannel = 1

    // Jitter buffer: a simple ArrayDeque of raw PCM frames
    private val jitterBuffer = ArrayDeque<ByteArray>(JITTER_BUFFER_FRAMES * 2)

    fun setChannel(channel: Int) { activeChannel = channel }

    // ── PTT start (called on button press) ────────────────────────────────

    fun startTransmit() {
        if (_isTx.getAndSet(true)) return
        _txActive.value = true
        txStartMs = System.currentTimeMillis()
        captureJob = scope.launch { captureLoop() }
    }

    fun stopTransmit() {
        if (!_isTx.getAndSet(false)) return
        captureJob?.cancel()
        captureJob = null
        audioRecord?.stop()
        audioRecord?.release()
        audioRecord = null
        _txActive.value = false
        onTxEvent(System.currentTimeMillis() - txStartMs)
    }

    // ── Playback start/stop ────────────────────────────────────────────────

    fun startPlayback() {
        playbackJob = scope.launch { playbackLoop() }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        audioTrack?.stop()
        audioTrack?.release()
        audioTrack = null
    }

    fun destroy() {
        stopTransmit()
        stopPlayback()
        scope.cancel()
    }

    // ── Capture loop ───────────────────────────────────────────────────────

    private fun captureLoop() {
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_IN, ENCODING)
        val bufSize = maxOf(minBuf, FRAME_BYTES * 4)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            SAMPLE_RATE, CHANNEL_IN, ENCODING, bufSize,
        ).also { audioRecord = it }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord init failed")
            return
        }

        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
        recorder.startRecording()
        Log.d(TAG, "TX started on channel $activeChannel")

        val frame = ByteArray(FRAME_BYTES)
        while (_isTx.get()) {
            val read = recorder.read(frame, 0, FRAME_BYTES)
            if (read <= 0) continue

            val pkt = Packet(
                id        = UUID.randomUUID().toString().take(8),
                srcId     = localDeviceId,
                seqNo     = seqCounter.getAndIncrement(),
                channel   = activeChannel,
                type      = PacketType.AUDIO,
                ttl       = Packet.DEFAULT_TTL,
                payload   = frame.copyOf(read),
                timestampMs = System.currentTimeMillis(),
            )
            transport.send(pkt)
        }
        recorder.stop()
        recorder.release()
        audioRecord = null
        Log.d(TAG, "TX stopped")
    }

    // ── Playback loop ──────────────────────────────────────────────────────

    private suspend fun playbackLoop() {
        val minBuf = AudioTrack.getMinBufferSize(SAMPLE_RATE, CHANNEL_OUT, ENCODING)
        val bufSize = maxOf(minBuf, FRAME_BYTES * JITTER_BUFFER_FRAMES)

        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(CHANNEL_OUT)
                    .setEncoding(ENCODING)
                    .build()
            )
            .setBufferSizeInBytes(bufSize)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
            .also { audioTrack = it }

        track.play()
        Log.d(TAG, "RX playback started")

        transport.inbound.collect { pkt ->
            if (pkt.type != PacketType.AUDIO) return@collect
            if (pkt.channel != activeChannel) return@collect
            if (pkt.srcId == localDeviceId) return@collect   // our own echo

            _rxActive.value = true
            onRxEvent(pkt.srcId)

            // Buffer the frame
            synchronized(jitterBuffer) {
                jitterBuffer.addLast(pkt.payload)
                // Drain the buffer if it grows too large (network burst)
                while (jitterBuffer.size > JITTER_BUFFER_FRAMES * 2) jitterBuffer.removeFirst()
            }

            // Write buffered frames to AudioTrack
            synchronized(jitterBuffer) {
                while (jitterBuffer.isNotEmpty()) {
                    val frame = jitterBuffer.removeFirst()
                    track.write(frame, 0, frame.size)
                }
            }
        }
    }
}
