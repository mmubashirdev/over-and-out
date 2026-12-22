package app.overandout.core

import java.util.TreeMap
import kotlin.math.abs
import kotlin.math.ceil

/**
 * Reorders the audio frames of one transmission and hides gaps.
 *
 * Playback starts once [targetDepth] frames are queued; the depth follows the
 * measured network jitter between 60 and 120 ms.
 */
class JitterBuffer(
    private val frameMs: Int = 20,
) {
    sealed interface Pop {
        class Play(
            val pcm: ByteArray,
        ) : Pop

        /** A frame is missing: repeat the last one more quietly. */
        data object Conceal : Pop

        data object Wait : Pop

        data object Finished : Pop
    }

    // Keyed by distance from the first sequence number seen, so wrap-around is safe.
    private val frames = TreeMap<Int, ByteArray>()
    private var origin: Int? = null
    private var next = 0
    private var playing = false
    private var ended = false
    private var endAt = 0
    private var stalls = 0
    private var lastArrivalMs = 0L
    private var lastSeq = 0
    private var hasArrival = false

    var received = 0
        private set
    var lost = 0
        private set
    var jitterMs = 0.0
        private set

    val targetDepth: Int
        get() = (MIN_DEPTH - 1 + ceil(jitterMs / frameMs).toInt()).coerceIn(MIN_DEPTH, MAX_DEPTH)

    fun offer(
        seq: Int,
        pcm: ByteArray,
        nowMs: Long,
    ) {
        val start = origin ?: seq.also { origin = it }
        val index = seq - start
        if (hasArrival) {
            val drift = abs((nowMs - lastArrivalMs) - (seq - lastSeq).toLong() * frameMs).coerceAtMost(MAX_DRIFT_MS)
            jitterMs += (drift - jitterMs) / JITTER_SMOOTHING
        }
        hasArrival = true
        lastArrivalMs = nowMs
        lastSeq = seq

        if (playing && index < next) return // too late, its slot has already played
        if (abs(index - next) > MAX_JUMP) return
        if (frames.put(index, pcm) == null) received++
        // A burst after a stall would otherwise add permanent delay.
        while (frames.size > MAX_DEPTH + SLACK) {
            frames.pollFirstEntry()
            next = frames.firstKey()
        }
    }

    /** The sender finished; [seq] is one past its last audio frame, or null if it just went quiet. */
    fun markEnded(seq: Int?) {
        if (ended) return
        ended = true
        endAt = if (seq == null) Int.MIN_VALUE else seq - (origin ?: seq)
        stalls = 0
    }

    fun pop(): Pop {
        if (!playing) {
            if (frames.isEmpty()) return if (ended) Pop.Finished else Pop.Wait
            if (frames.size < targetDepth && !ended) return Pop.Wait
            playing = true
            next = frames.firstKey()
        }
        val frame = frames.remove(next)
        return when {
            frame != null -> {
                next++
                stalls = 0
                Pop.Play(frame)
            }
            frames.isNotEmpty() -> {
                next++
                lost++
                Pop.Conceal
            }
            ended && (next >= endAt || stalls >= MAX_STALLS) -> {
                if (endAt > next) lost += endAt - next
                Pop.Finished
            }
            stalls < MAX_STALLS -> {
                stalls++
                Pop.Conceal
            }
            else -> {
                playing = false // ran dry: build the lead up again
                Pop.Wait
            }
        }
    }

    private companion object {
        const val MIN_DEPTH = 3
        const val MAX_DEPTH = 6
        const val SLACK = 4
        const val MAX_STALLS = 3
        const val MAX_JUMP = 250
        const val MAX_DRIFT_MS = 200L
        const val JITTER_SMOOTHING = 16.0
    }
}
