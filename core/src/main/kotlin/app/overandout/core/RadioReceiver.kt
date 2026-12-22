package app.overandout.core

import kotlin.random.Random

/** The station currently being heard. */
data class Talker(
    val srcId: String,
    val channel: Int,
    val emergency: Boolean,
)

/** Result of one received transmission, for the session log and diagnostics. */
data class ReceptionSummary(
    val srcId: String,
    val channel: Int,
    val durationMs: Long,
    val lossPercent: Double,
    val jitterMs: Int,
)

/**
 * The receiving half of the radio: decides whose voice is heard, follows active
 * channels while scanning, and mixes voice, hiss and cues into 20 ms frames.
 *
 * [onPacket] is called from the network, [nextFrame] from the playout thread.
 * Listener callbacks run while the receiver is locked, so they must not block.
 */
@Suppress("TooManyFunctions")
class RadioReceiver(
    private val listener: Listener,
) {
    interface Listener {
        fun onReceptionStarted(talker: Talker)

        fun onReceptionEnded(summary: ReceptionSummary)

        /** The scanner moved the radio to [channel]. */
        fun onScannerTuned(channel: Int)
    }

    private class Stream(
        val talker: Talker,
        val startedMs: Long,
        val buffer: JitterBuffer = JitterBuffer(),
        var lastPacketMs: Long = startedMs,
    )

    private var settings = RadioSettings()
    private var channel = 1
    private var stream: Stream? = null
    private var hangUntilMs = 0L
    private var transmitting = false
    private var suspended = false
    private var siren = false
    private val emergencyUntil = HashMap<String, Long>()
    private val finishedAt =
        object : LinkedHashMap<String, Int>() {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Int>) = size > MAX_REMEMBERED
        }

    private val sounds = ArrayDeque<Sound>()
    private val filter = VoiceFilter()
    private var lastVoice = ShortArray(RadioSounds.FRAME_SAMPLES)
    private var concealGain = 1.0

    private class Sound(
        val samples: ShortArray,
        val isCue: Boolean,
        var position: Int = 0,
    )

    @Synchronized
    fun configure(value: RadioSettings) {
        settings = value
    }

    @Synchronized
    fun tune(value: Int) {
        if (value == channel) return
        channel = value
        hangUntilMs = 0L
        if (stream?.talker?.emergency == false) endStream(System.currentTimeMillis(), playRoger = false)
    }

    /** While true the radio is sending, so nothing received is played (half duplex). */
    @Synchronized
    fun setTransmitting(
        value: Boolean,
        nowMs: Long,
    ) {
        transmitting = value
        if (value) stream?.let { endStream(nowMs, playRoger = false) } else hangUntilMs = nowMs + hangMs()
    }

    /** While true (a phone call holds the audio) incoming voice is dropped. */
    @Synchronized
    fun setSuspended(value: Boolean) {
        suspended = value
        if (value) {
            stream?.let { endStream(System.currentTimeMillis(), playRoger = false) }
            sounds.clear()
        }
    }

    @Synchronized
    fun setSiren(value: Boolean) {
        siren = value
    }

    @Synchronized
    fun setEmergency(
        srcId: String,
        untilMs: Long?,
    ) {
        if (untilMs == null) emergencyUntil.remove(srcId) else emergencyUntil[srcId] = untilMs
    }

    @Synchronized
    fun isBusy(): Boolean = stream != null

    @Synchronized
    fun playCue(samples: ShortArray) {
        if (sounds.size < MAX_SOUNDS) sounds.addLast(Sound(samples, isCue = true))
    }

    /** Plays recorded voice locally; used by the single-phone echo test. */
    @Synchronized
    fun playVoice(samples: ShortArray) {
        sounds.addLast(Sound(samples, isCue = false))
    }

    @Synchronized
    fun onPacket(
        packet: Packet,
        nowMs: Long,
    ) {
        when (packet.type) {
            PacketType.START, PacketType.AUDIO -> onVoicePacket(packet, nowMs)
            PacketType.END ->
                stream?.takeIf { it.talker.srcId == packet.srcId && it.talker.channel == packet.channel }?.let {
                    it.buffer.markEnded(packet.seqNo)
                    finishedAt[packet.srcId] = packet.seqNo
                }
            else -> Unit
        }
    }

    private fun onVoicePacket(
        packet: Packet,
        nowMs: Long,
    ) {
        if (transmitting || suspended) return
        // Stragglers of a transmission that already ended must not reopen it.
        finishedAt[packet.srcId]?.let { end -> if (packet.seqNo - end in -MAX_STRAGGLER..-1) return }

        val emergency = (emergencyUntil[packet.srcId] ?: 0L) > nowMs
        val current = stream
        val target =
            when {
                current == null -> if (emergency || accepts(packet.channel, nowMs)) begin(packet, emergency, nowMs) else null
                current.talker.srcId == packet.srcId && current.talker.channel == packet.channel -> current
                emergency && !current.talker.emergency -> replace(packet, emergency = true, nowMs)
                winsTie(current, packet, nowMs) -> replace(packet, emergency, nowMs)
                else -> null // first heard wins
            } ?: return
        target.lastPacketMs = nowMs
        if (packet.type == PacketType.AUDIO && packet.payload.size % 2 == 0) {
            target.buffer.offer(packet.seqNo, packet.payload, nowMs)
        }
    }

    /** Two stations keyed up together: every receiver must pick the same one. */
    private fun winsTie(
        current: Stream,
        packet: Packet,
        nowMs: Long,
    ) = packet.channel == current.talker.channel &&
        !current.talker.emergency &&
        nowMs - current.startedMs < TIE_WINDOW_MS &&
        packet.srcId < current.talker.srcId

    private fun accepts(
        packetChannel: Int,
        nowMs: Long,
    ): Boolean {
        if (packetChannel == channel) return true
        val canScan = settings.scanEnabled && channel in 1..RadioSettings.MAX_CHANNEL && packetChannel in settings.scanList
        val held = nowMs < hangUntilMs && packetChannel != settings.priorityChannel
        if (!canScan || held) return false
        channel = packetChannel
        listener.onScannerTuned(packetChannel)
        return true
    }

    private fun replace(
        packet: Packet,
        emergency: Boolean,
        nowMs: Long,
    ): Stream {
        endStream(nowMs, playRoger = false)
        return begin(packet, emergency, nowMs)
    }

    private fun begin(
        packet: Packet,
        emergency: Boolean,
        nowMs: Long,
    ): Stream {
        val talker = Talker(packet.srcId, packet.channel, emergency)
        filter.reset()
        lastVoice.fill(0)
        playCue(RadioSounds.keyUp)
        return Stream(talker, nowMs).also {
            stream = it
            listener.onReceptionStarted(talker)
        }
    }

    private fun endStream(
        nowMs: Long,
        playRoger: Boolean,
    ) {
        val ended = stream ?: return
        stream = null
        hangUntilMs = nowMs + hangMs()
        if (playRoger) playCue(RadioSounds.roger)
        val total = ended.buffer.received + ended.buffer.lost
        listener.onReceptionEnded(
            ReceptionSummary(
                srcId = ended.talker.srcId,
                channel = ended.talker.channel,
                durationMs = (ended.lastPacketMs - ended.startedMs).coerceAtLeast(0L),
                lossPercent = if (total == 0) 0.0 else ended.buffer.lost * 100.0 / total,
                jitterMs = ended.buffer.jitterMs.toInt(),
            ),
        )
    }

    /** The next 20 ms to play, or null when the speaker should stay silent. */
    @Synchronized
    fun nextFrame(nowMs: Long): ShortArray? {
        val voice = nextVoice(nowMs)
        val sound = nextSound()
        val receiving = stream != null
        val noise =
            if (transmitting || suspended || !(receiving || settings.squelch == SquelchLevel.OPEN)) {
                0.0
            } else {
                settings.squelch.noiseLevel * Short.MAX_VALUE
            }
        if (settings.silentMode || (voice == null && sound == null && noise == 0.0 && !receiving)) return null
        return ShortArray(RadioSounds.FRAME_SAMPLES) { i ->
            var sample = 0.0
            if (voice != null) sample += voice[i]
            if (sound != null) sample += sound[i]
            if (noise > 0.0) sample += (Random.nextDouble() * 2 - 1) * noise
            sample.coerceIn(Short.MIN_VALUE.toDouble(), Short.MAX_VALUE.toDouble()).toInt().toShort()
        }
    }

    private fun nextVoice(nowMs: Long): ShortArray? {
        val active = stream ?: return null
        if (nowMs - active.lastPacketMs > SILENCE_TIMEOUT_MS) active.buffer.markEnded(null)
        return when (val pop = active.buffer.pop()) {
            is JitterBuffer.Pop.Play -> {
                concealGain = 1.0
                lastVoice = decode(pop.pcm)
                lastVoice
            }
            JitterBuffer.Pop.Conceal -> {
                concealGain *= CONCEAL_FADE
                ShortArray(lastVoice.size) { (lastVoice[it] * concealGain).toInt().toShort() }
            }
            JitterBuffer.Pop.Wait -> null
            JitterBuffer.Pop.Finished -> {
                endStream(nowMs, playRoger = true)
                null
            }
        }
    }

    private fun decode(pcm: ByteArray): ShortArray =
        ShortArray(RadioSounds.FRAME_SAMPLES) { i ->
            val at = i * 2
            val raw = if (at + 1 < pcm.size) (pcm[at].toInt() and 0xFF) or (pcm[at + 1].toInt() shl 8) else 0
            if (settings.voiceFilter) {
                filter
                    .process(raw.toDouble())
                    .coerceIn(Short.MIN_VALUE.toDouble(), Short.MAX_VALUE.toDouble())
                    .toInt()
                    .toShort()
            } else {
                raw.toShort()
            }
        }

    private fun nextSound(): ShortArray? {
        if (sounds.isEmpty() && siren && !transmitting && !suspended && stream == null) playCue(RadioSounds.siren)
        val sound = sounds.firstOrNull() ?: return null
        val gain = if (sound.isCue) settings.cueVolume.toDouble() else 1.0
        val out =
            ShortArray(RadioSounds.FRAME_SAMPLES) { i ->
                val at = sound.position + i
                if (at < sound.samples.size) (sound.samples[at] * gain).toInt().toShort() else 0
            }
        sound.position += RadioSounds.FRAME_SAMPLES
        if (sound.position >= sound.samples.size) sounds.removeFirst()
        return out
    }

    private fun hangMs() = settings.hangTimeSeconds * 1000L

    private companion object {
        const val SILENCE_TIMEOUT_MS = 450L
        const val TIE_WINDOW_MS = 200L
        const val MAX_STRAGGLER = 500
        const val MAX_REMEMBERED = 64
        const val MAX_SOUNDS = 8
        const val CONCEAL_FADE = 0.6
    }
}
