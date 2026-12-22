package app.overandout.radio.data.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.util.Log
import app.overandout.core.Packet
import app.overandout.core.PacketType
import app.overandout.radio.data.transport.TransportManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launchimport java.util.UUID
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
 * - [AudioTrack] in STREAM mode with USAGE_MEDIA → loudspeaker at media volume.
 * - Inbound [Packet]s with type AUDIO arrive via [TransportManager.inbound].
 * - A small jitter buffer + paced 20 ms drain loop smooths out network jitter
 *   without blocking the collector on AudioTrack backpressure.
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
        private const val TAG = "AudioPipeline"
        const val SAMPLE_RATE = 16_000 // Hz
        const val CHANNEL_IN = AudioFormat.CHANNEL_IN_MONO
        const val CHANNEL_OUT = AudioFormat.CHANNEL_OUT_MONO
        const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
        const val FRAME_MS = 20 // ms per captured frame
        const val FRAME_SAMPLES = SAMPLE_RATE * FRAME_MS / 1000 // 320
        const val FRAME_BYTES = FRAME_SAMPLES * 2 // 640
        const val JITTER_BUFFER_FRAMES = 4
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val isTransmitting = AtomicBoolean(false)

    private val _txActive = MutableStateFlow(false)
    val txActive: StateFlow<Boolean> = _txActive.asStateFlow()

    private val _rxActive = MutableStateFlow(false)
    val rxActive: StateFlow<Boolean> = _rxActive.asStateFlow()

    private var captureJob: Job? = null
    private var playbackJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null

    private val seqCounter = AtomicInteger(0)
    private var txStartMs = 0L
    private var activeChannel = 1

    // Jitter buffer: a simple ArrayDeque of raw PCM frames
    private val jitterBuffer = ArrayDeque<ByteArray>(JITTER_BUFFER_FRAMES * 2)

    fun setChannel(channel: Int) {
        activeChannel = channel
    }

    // ── PTT start (called on button press) ────────────────────────────────

    fun startTransmit() {
        if (isTransmitting.getAndSet(true)) return
        _txActive.value = true
        txStartMs = System.currentTimeMillis()
        captureJob = scope.launch { captureLoop() }
    }

    fun stopTransmit() {
        if (!isTransmitting.getAndSet(false)) return
        captureJob?.cancel()
        captureJob = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        _txActive.value = false
        onTxEvent(System.currentTimeMillis() - txStartMs)
    }

    // ── Playback start/stop ────────────────────────────────────────────────

    fun startPlayback() {
        if (playbackJob?.isActive == true) return
        playbackJob = scope.launch {
            // Auto-restart: if the AudioTrack dies (e.g. audio focus stolen and
            // returned, or the route changes), rebuild it and keep going.
            while (true) {
                playbackLoop()
                // playbackLoop() only returns on a hard error or scope cancel.
                // Wait briefly before retrying so we don't spin tight on a
                // persistent failure (e.g. audio service temporarily unavailable).
                if (!isActive) break
                Log.w(TAG, "Playback loop exited — restarting in 500 ms")
                delay(500)
            }
        }
    }

    fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        _rxActive.value = false
        synchronized(jitterBuffer) { jitterBuffer.clear() }
        runCatching { audioTrack?.stop() }
        runCatching { audioTrack?.release() }
        audioTrack = null
    }

    fun destroy() {
        stopTransmit()
        stopPlayback()
        scope.cancel()
    }

    // ── Capture loop ───────────────────────────────────────────────────────

    private fun captureLoop() {
        if (!isTransmitting.get()) return // PTT was released before the loop started

        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_IN, ENCODING)
        val bufSize = maxOf(minBuf, FRAME_BYTES * 4)

        val recorder =
            try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    SAMPLE_RATE,
                    CHANNEL_IN,
                    ENCODING,
                    bufSize,
                ).also { audioRecord = it }
            } catch (e: Exception) {
                // SecurityException when RECORD_AUDIO is denied, or device without mic
                Log.e(TAG, "AudioRecord failed: ${e.message}")
                isTransmitting.set(false)
                _txActive.value = false
                return
            }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord init failed")
            runCatching { recorder.release() }
            if (audioRecord === recorder) audioRecord = null
            isTransmitting.set(false)
            _txActive.value = false
            return
        }

        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
        recorder.startRecording()
        Log.d(TAG, "TX started on channel $activeChannel")

        val frame = ByteArray(FRAME_BYTES)
        try {
            while (isTransmitting.get()) {
                val read = recorder.read(frame, 0, FRAME_BYTES)
                if (read < 0) break // ERROR_* — recorder stopped/lost
                if (read == 0) continue

                val pkt =
                    Packet(
                        id = UUID.randomUUID().toString().take(8),
                        srcId = localDeviceId,
                        seqNo = seqCounter.getAndIncrement(),
                        channel = activeChannel,
                        type = PacketType.AUDIO,
                        ttl = Packet.DEFAULT_TTL,
                        payload = frame.copyOf(read),
                        timestampMs = System.currentTimeMillis(),
                    )
                transport.send(pkt)
            }
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
            if (audioRecord === recorder) audioRecord = null
            Log.d(TAG, "TX stopped")
        }
    }

    // ── Playback loop ──────────────────────────────────────────────────────

    private suspend fun playbackLoop() {
        val minBuf = AudioTrack.getMinBufferSize(SAMPLE_RATE, CHANNEL_OUT, ENCODING)
        val bufSize = maxOf(minBuf, FRAME_BYTES * JITTER_BUFFER_FRAMES)

        // USAGE_MEDIA routes playback to the loudspeaker at media volume —
        // USAGE_VOICE_COMMUNICATION would go to the earpiece like a phone call.
        val track =
            try {
                AudioTrack
                    .Builder()
                    .setAudioAttributes(
                        AudioAttributes
                            .Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    ).setAudioFormat(
                        AudioFormat
                            .Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(CHANNEL_OUT)
                            .setEncoding(ENCODING)
                            .build(),
                    ).setBufferSizeInBytes(bufSize)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (e: Exception) {
                Log.e(TAG, "AudioTrack init failed: ${e.message}")
                return
            }.also { audioTrack = it }

        track.play()
        Log.d(TAG, "RX playback started")

        coroutineScope {
            // Paced drain: pops one 20 ms frame per tick so the collect loop is
            // never blocked by AudioTrack backpressure, and the buffer fully
            // empties after a transmission ends (no clipped tail audio).
            val drain =
                launch {
                    while (isActive) {
                        delay(FRAME_MS.toLong())
                        val frame =
                            synchronized(jitterBuffer) {
                                if (jitterBuffer.isEmpty()) null else jitterBuffer.removeFirst()
                            }
                        if (frame != null) {
                            runCatching { track.write(frame, 0, frame.size) }
                        } else if (_rxActive.value) {
                            _rxActive.value = false
                        }
                    }
                }

            try {
                transport.inbound.collect { pkt ->
                    if (pkt.type != PacketType.AUDIO) return@collect
                    if (pkt.channel != activeChannel) return@collect
                    // Note: we do NOT filter srcId == localDeviceId here.
                    // Loopback packets (transport == NONE) come from us and are
                    // the mechanism for single-device PTT monitoring.
                    // Network echoes of our own packets are already dropped by
                    // TransportManager's self-filter before reaching this flow.

                    if (!_rxActive.value) {
                        _rxActive.value = true
                        onRxEvent(pkt.srcId)
                    }

                    synchronized(jitterBuffer) {
                        jitterBuffer.addLast(pkt.payload)
                        while (jitterBuffer.size > JITTER_BUFFER_FRAMES * 2) {
                            jitterBuffer.removeFirst()
                        }
                    }
                }
            } finally {
                drain.cancel()
            }
        }
    }
}
