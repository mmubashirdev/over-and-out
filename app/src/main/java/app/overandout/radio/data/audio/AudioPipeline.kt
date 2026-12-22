package app.overandout.radio.data.audio

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.os.Process
import android.util.Log
import androidx.core.content.ContextCompat
import app.overandout.core.Packet
import app.overandout.core.PacketType
import app.overandout.core.PttState
import app.overandout.core.PttStateMachine
import app.overandout.core.RadioReceiver
import app.overandout.core.RadioSettings
import app.overandout.core.RadioSounds
import app.overandout.core.ReceptionSummary
import app.overandout.core.RoomCipher
import app.overandout.core.Talker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.random.Random

/** Short message for the LCD, e.g. why a press did not transmit. */
enum class RadioNotice(
    val text: String,
) {
    CHANNEL_BUSY("Channel busy"),
    TIMED_OUT("Time limit - release"),
    NO_MICROPHONE("Allow microphone access"),
    MICROPHONE_FAILED("Microphone unavailable"),
    IN_CALL("Phone call active"),
    SECURING_ROOM("Securing room - wait"),
}

/**
 * Microphone to network, and network to speaker.
 *
 * What is heard is decided by [RadioReceiver]; this class owns the Android
 * audio devices, audio focus and the two audio threads. Audio is 16 kHz, 16-bit
 * mono in 20 ms frames. Nothing is written to storage.
 */
@Suppress("TooManyFunctions")
class AudioPipeline(
    private val context: Context,
    private val localDeviceId: String,
    private val send: (Packet) -> Unit,
    private val events: Events,
) {
    interface Events {
        fun onTransmitted(
            channel: Int,
            durationMs: Long,
        )

        fun onReceived(summary: ReceptionSummary)

        fun onReceptionStarted(talker: Talker)

        fun onScannerTuned(channel: Int)
    }

    /** One press of the talk button. */
    private class Session(
        val channel: Int,
        val cipher: RoomCipher?,
        val limitSeconds: Int,
    ) {
        val held = AtomicBoolean(true)
    }

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val ptt = PttStateMachine()
    private val sequence = AtomicInteger(Random.nextInt())

    @Volatile private var settings = RadioSettings()

    @Volatile private var channel = 1

    @Volatile private var cipher: RoomCipher? = null

    @Volatile private var awaitingCipher = false

    @Volatile private var playing = false

    private var session: Session? = null
    private var captureThread: Thread? = null

    private val _txActive = MutableStateFlow(false)
    val txActive: StateFlow<Boolean> = _txActive.asStateFlow()

    private val _talker = MutableStateFlow<Talker?>(null)
    val talker: StateFlow<Talker?> = _talker.asStateFlow()

    private val _notice = MutableStateFlow<RadioNotice?>(null)
    val notice: StateFlow<RadioNotice?> = _notice.asStateFlow()

    private val receiver =
        RadioReceiver(
            object : RadioReceiver.Listener {
                override fun onReceptionStarted(talker: Talker) {
                    _talker.value = talker
                    events.onReceptionStarted(talker)
                }

                override fun onReceptionEnded(summary: ReceptionSummary) {
                    _talker.value = null
                    events.onReceived(summary)
                }

                override fun onScannerTuned(channel: Int) {
                    this@AudioPipeline.channel = channel
                    events.onScannerTuned(channel)
                }
            },
        )

    fun configure(value: RadioSettings) {
        settings = value
        receiver.configure(value)
    }

    /**
     * Tunes to [value]. For a locked room pass its [roomCipher], or null with
     * [cipherPending] while the key is still being derived.
     */
    fun tune(
        value: Int,
        roomCipher: RoomCipher? = null,
        cipherPending: Boolean = false,
    ) {
        if (value != channel) stopTransmit()
        cipher = roomCipher
        awaitingCipher = cipherPending
        channel = value
        receiver.tune(value)
    }

    fun playCue(samples: ShortArray) = receiver.playCue(samples)

    fun setSiren(on: Boolean) = receiver.setSiren(on)

    fun setEmergency(
        srcId: String,
        untilMs: Long?,
    ) = receiver.setEmergency(srcId, untilMs)

    /** Opens a packet if it belongs to our room; null when it is not for us. */
    fun decrypt(packet: Packet): Packet? {
        if (packet.channel <= RadioSettings.MAX_CHANNEL) return packet
        return if (packet.channel == channel) cipher?.open(packet) else null
    }

    /** Encrypts [packet] when we are in a locked room. */
    fun encrypt(packet: Packet): Packet? =
        when {
            packet.channel <= RadioSettings.MAX_CHANNEL -> packet
            else -> cipher?.seal(packet)
        }

    fun onPacket(packet: Packet) {
        if (packet.type != PacketType.START && packet.type != PacketType.AUDIO && packet.type != PacketType.END) return
        decrypt(packet)?.let { receiver.onPacket(it, now()) }
    }

    // ── Transmit ─────────────────────────────────────────────────────────────

    @Synchronized
    fun startTransmit() {
        if (ptt.state != PttState.IDLE) return
        val problem =
            when {
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) !=
                    PackageManager.PERMISSION_GRANTED -> RadioNotice.NO_MICROPHONE
                inPhoneCall() -> RadioNotice.IN_CALL
                awaitingCipher -> RadioNotice.SECURING_ROOM
                else -> null
            }
        if (problem != null) {
            ptt.press(channelBusy = true, busyLockout = true, now())
            return refuse(problem)
        }
        when (ptt.press(receiver.isBusy(), settings.busyLockout, now())) {
            PttState.BLOCKED -> refuse(RadioNotice.CHANNEL_BUSY)
            PttState.TRANSMITTING -> {
                _notice.value = null
                _txActive.value = true
                receiver.setTransmitting(true, now())
                receiver.playCue(RadioSounds.keyUp)
                val started = Session(channel, cipher, settings.totSeconds)
                val previous = captureThread
                session = started
                captureThread =
                    thread(name = "radio-capture") {
                        previous?.join(PREVIOUS_CAPTURE_WAIT_MS) // the microphone can only be opened once
                        capture(started)
                    }
            }
            else -> Unit
        }
    }

    @Synchronized
    fun stopTransmit() {
        ptt.release()
        _notice.value = null
        session?.held?.set(false)
        session = null
    }

    private fun refuse(reason: RadioNotice) {
        _notice.value = reason
        receiver.playCue(RadioSounds.blocked)
    }

    private fun capture(active: Session) {
        val startedAt = elapsedMs()
        val echo = if (settings.echoTest) ArrayList<ByteArray>() else null
        var failed = false
        sendControl(PacketType.START, active)
        try {
            // Let the local key-up tone finish so it is not picked up and sent.
            while (active.held.get() && elapsedMs() - startedAt < KEY_UP_MS) Thread.sleep(POLL_MS)
            if (active.held.get()) failed = !record(active, echo)
        } finally {
            val end = sequence.get()
            repeat(END_COPIES) { copy ->
                sendControl(PacketType.END, active, end, END_ID_PREFIX + end.toUInt().toString(HEX))
                if (copy < END_COPIES - 1) Thread.sleep(FRAME_MS)
            }
            finish(active, elapsedMs() - startedAt, failed)
            if (echo != null && echo.isNotEmpty()) receiver.playVoice(toSamples(echo))
        }
    }

    private fun finish(
        active: Session,
        durationMs: Long,
        failed: Boolean,
    ) {
        synchronized(this) {
            val superseded = session != null && session !== active
            if (!superseded) {
                receiver.setTransmitting(false, now())
                _txActive.value = false
                when {
                    failed -> refuse(RadioNotice.MICROPHONE_FAILED)
                    ptt.state != PttState.TIMED_OUT -> receiver.playCue(RadioSounds.roger)
                }
            }
        }
        events.onTransmitted(active.channel, durationMs)
    }

    /** @return false when the microphone could not be used. */
    @SuppressLint("MissingPermission") // checked in startTransmit()
    private fun record(
        active: Session,
        echo: MutableList<ByteArray>?,
    ): Boolean {
        val minimum = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val recorder =
            try {
                AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minimum, FRAME_BYTES * CAPTURE_BUFFER_FRAMES),
                )
            } catch (e: IllegalArgumentException) {
                Log.e(TAG, "Microphone rejected the format", e)
                return false
            } catch (e: SecurityException) {
                Log.e(TAG, "Microphone permission missing", e)
                return false
            }
        try {
            if (recorder.state != AudioRecord.STATE_INITIALIZED) return false
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            recorder.startRecording()
            if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) return false
            val frame = ByteArray(FRAME_BYTES)
            while (active.held.get()) {
                if (!fill(recorder, frame)) return false
                transmit(frame.copyOf(), active)
                echo?.add(frame.copyOf())
                if (ptt.checkTimeout(active.limitSeconds, now())) {
                    _notice.value = RadioNotice.TIMED_OUT
                    receiver.playCue(RadioSounds.timeOut)
                    return true
                }
            }
            return true
        } catch (e: IllegalStateException) {
            Log.e(TAG, "Recording failed", e)
            return false
        } finally {
            runCatching { recorder.stop() }
            recorder.release()
        }
    }

    private fun fill(
        recorder: AudioRecord,
        frame: ByteArray,
    ): Boolean {
        var filled = 0
        while (filled < frame.size) {
            val read = recorder.read(frame, filled, frame.size - filled)
            if (read <= 0) return false
            filled += read
        }
        return true
    }

    private fun transmit(
        pcm: ByteArray,
        active: Session,
    ) = sendIn(
        active,
        Packet(
            id = newId(),
            srcId = localDeviceId,
            seqNo = sequence.getAndIncrement(),
            channel = active.channel,
            type = PacketType.AUDIO,
            payload = pcm,
        ),
    )

    private fun sendControl(
        type: PacketType,
        active: Session,
        seqNo: Int = sequence.get(),
        id: String = newId(),
    ) = sendIn(active, Packet(id = id, srcId = localDeviceId, seqNo = seqNo, channel = active.channel, type = type))

    private fun sendIn(
        active: Session,
        packet: Packet,
    ) {
        if (active.channel <= RadioSettings.MAX_CHANNEL) {
            send(packet)
        } else {
            active.cipher?.let { send(it.seal(packet)) } // never fall back to sending a room in the clear
        }
    }

    private fun toSamples(frames: List<ByteArray>) =
        ShortArray(frames.size * RadioSounds.FRAME_SAMPLES) { i ->
            val pcm = frames[i / RadioSounds.FRAME_SAMPLES]
            val at = i % RadioSounds.FRAME_SAMPLES * 2
            ((pcm[at].toInt() and 0xFF) or (pcm[at + 1].toInt() shl 8)).toShort()
        }

    // ── Playback ─────────────────────────────────────────────────────────────

    fun startPlayback() {
        if (playing) return
        playing = true
        thread(name = "radio-playout") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
            while (playing) {
                try {
                    playLoop()
                } catch (e: IllegalStateException) {
                    Log.w(TAG, "Speaker lost, reopening", e)
                } catch (e: UnsupportedOperationException) {
                    Log.w(TAG, "Speaker unavailable, retrying", e)
                }
                if (playing) Thread.sleep(REOPEN_MS)
            }
        }
    }

    fun destroy() {
        stopTransmit()
        playing = false
    }

    private fun playLoop() {
        val track = openSpeaker()
        val silence = ShortArray(RadioSounds.FRAME_SAMPLES)
        val bytes = ByteArray(FRAME_BYTES)
        var idleFrames = IDLE_FRAMES
        var frames = 0
        try {
            while (playing) {
                if (frames++ % CALL_CHECK_FRAMES == 0) receiver.setSuspended(inPhoneCall())
                val frame = receiver.nextFrame(now())
                if (frame != null) {
                    if (idleFrames >= IDLE_FRAMES) {
                        requestFocus()
                        track.play()
                    }
                    idleFrames = 0
                } else {
                    idleFrames++
                }
                when {
                    // Trailing silence pushes the end of the last sound out of the buffer.
                    idleFrames < IDLE_FRAMES -> {
                        toBytes(frame ?: silence, bytes)
                        check(track.write(bytes, 0, bytes.size) > 0) { "The speaker stopped accepting audio" }
                    }
                    idleFrames == IDLE_FRAMES -> {
                        track.pause()
                        track.flush()
                        abandonFocus()
                    }
                    else -> Thread.sleep(FRAME_MS)
                }
            }
        } finally {
            abandonFocus()
            track.release()
        }
    }

    private fun toBytes(
        samples: ShortArray,
        out: ByteArray,
    ) = samples.forEachIndexed { i, sample ->
        out[2 * i] = sample.toByte()
        out[2 * i + 1] = (sample.toInt() shr Byte.SIZE_BITS).toByte()
    }

    private fun openSpeaker(): AudioTrack {
        val minimum = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        return AudioTrack
            .Builder()
            .setAudioAttributes(attributes)
            .setAudioFormat(
                AudioFormat
                    .Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .build(),
            ).setBufferSizeInBytes(maxOf(minimum, FRAME_BYTES * PLAYOUT_BUFFER_FRAMES))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
    }

    // USAGE_MEDIA plays on the loudspeaker; the voice-call usage would pick the earpiece.
    private val attributes: AudioAttributes by lazy {
        AudioAttributes
            .Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }

    private val focusRequest: AudioFocusRequest by lazy {
        AudioFocusRequest
            .Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes)
            .setOnAudioFocusChangeListener { }
            .build()
    }

    /** Lowers other apps' audio while the radio is talking. */
    private fun requestFocus() {
        audioManager?.requestAudioFocus(focusRequest)
    }

    private fun abandonFocus() {
        audioManager?.abandonAudioFocusRequest(focusRequest)
    }

    private fun inPhoneCall(): Boolean {
        val mode = audioManager?.mode ?: return false
        val inCall = mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_RINGTONE
        if (inCall && _txActive.value) stopTransmit()
        return inCall
    }

    private fun newId() = UUID.randomUUID().toString().take(ID_LENGTH)

    private fun now() = System.currentTimeMillis()

    private fun elapsedMs() = System.nanoTime() / NANOS_PER_MS

    private companion object {
        const val TAG = "AudioPipeline"
        const val SAMPLE_RATE = RadioSounds.SAMPLE_RATE
        const val FRAME_BYTES = RadioSounds.FRAME_SAMPLES * 2
        const val FRAME_MS = 20L
        const val NANOS_PER_MS = 1_000_000L
        const val CAPTURE_BUFFER_FRAMES = 4
        const val PLAYOUT_BUFFER_FRAMES = 3
        const val IDLE_FRAMES = 25
        const val CALL_CHECK_FRAMES = 10
        const val KEY_UP_MS = 110L
        const val POLL_MS = 5L
        const val END_COPIES = 3
        const val ID_LENGTH = 8
        const val END_ID_PREFIX = "E"
        const val HEX = 36
        const val REOPEN_MS = 500L
        const val PREVIOUS_CAPTURE_WAIT_MS = 500L
    }
}
