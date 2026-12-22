package app.overandout.core

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Radio cues, synthesized on the device. They are never transmitted. */
object RadioSounds {
    const val SAMPLE_RATE = 16_000
    const val FRAME_SAMPLES = 320 // 20 ms

    val keyUp: ShortArray = tones(1_150.0 to 45, 1_700.0 to 55)
    val roger: ShortArray = tones(1_500.0 to 70, 0.0 to 25, 1_050.0 to 90)
    val blocked: ShortArray = tones(320.0 to 120, 0.0 to 50, 320.0 to 160)
    val timeOut: ShortArray = tones(900.0 to 120, 0.0 to 60, 900.0 to 120, 0.0 to 60, 600.0 to 250)
    val call: ShortArray = tones(*Array(CALL_TONES) { (if (it % 2 == 0) 1_250.0 else 1_600.0) to 110 })
    val siren: ShortArray = tones(780.0 to 260, 1_180.0 to 260)

    private const val CALL_TONES = 10
    private const val FADE_SAMPLES = 80
    private const val AMPLITUDE = 0.55 * Short.MAX_VALUE

    /** Plays each (frequency in Hz, length in ms) in turn; 0 Hz is silence. */
    fun tones(vararg parts: Pair<Double, Int>): ShortArray {
        val out = ShortArray(parts.sumOf { it.second * SAMPLE_RATE / 1000 })
        var offset = 0
        for ((hz, ms) in parts) {
            val count = ms * SAMPLE_RATE / 1000
            for (i in 0 until count) {
                val fade = min(1.0, min(i, count - 1 - i).toDouble() / FADE_SAMPLES) // avoids clicks
                out[offset + i] = (sin(2 * PI * hz * i / SAMPLE_RATE) * AMPLITUDE * fade).toInt().toShort()
            }
            offset += count
        }
        return out
    }
}

/** Band-pass of roughly 300-3400 Hz that gives voices a radio tone. */
class VoiceFilter {
    private val high = Biquad.highPass(300.0)
    private val low = Biquad.lowPass(3_400.0)

    fun process(sample: Double): Double = low.process(high.process(sample))

    fun reset() {
        high.reset()
        low.reset()
    }

    private class Biquad(
        private val b0: Double,
        private val b1: Double,
        private val b2: Double,
        private val a1: Double,
        private val a2: Double,
    ) {
        private var z1 = 0.0
        private var z2 = 0.0

        fun process(x: Double): Double {
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return y
        }

        fun reset() {
            z1 = 0.0
            z2 = 0.0
        }

        companion object {
            private const val Q = 0.7071

            fun highPass(hz: Double): Biquad {
                val w = 2 * PI * hz / RadioSounds.SAMPLE_RATE
                val alpha = sin(w) / (2 * Q)
                val a0 = 1 + alpha
                val k = (1 + cos(w)) / 2
                return Biquad(k / a0, -2 * k / a0, k / a0, -2 * cos(w) / a0, (1 - alpha) / a0)
            }

            fun lowPass(hz: Double): Biquad {
                val w = 2 * PI * hz / RadioSounds.SAMPLE_RATE
                val alpha = sin(w) / (2 * Q)
                val a0 = 1 + alpha
                val k = (1 - cos(w)) / 2
                return Biquad(k / a0, 2 * k / a0, k / a0, -2 * cos(w) / a0, (1 - alpha) / a0)
            }
        }
    }
}
