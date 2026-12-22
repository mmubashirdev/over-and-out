package app.overandout.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RadioReceiverTest {
    private val started = mutableListOf<Talker>()
    private val ended = mutableListOf<ReceptionSummary>()
    private val tuned = mutableListOf<Int>()
    private val receiver =
        RadioReceiver(
            object : RadioReceiver.Listener {
                override fun onReceptionStarted(talker: Talker) {
                    started += talker
                }

                override fun onReceptionEnded(summary: ReceptionSummary) {
                    ended += summary
                }

                override fun onScannerTuned(channel: Int) {
                    tuned += channel
                }
            },
        ).apply { configure(RadioSettings(squelch = SquelchLevel.HIGH, voiceFilter = false)) }
    private var now = 1_000_000L

    private fun packet(
        src: String,
        seq: Int,
        channel: Int = 1,
        type: PacketType = PacketType.AUDIO,
        level: Int = 1_000,
    ): Packet {
        val pcm = ByteArray(640) { i -> if (i % 2 == 0) level.toByte() else (level shr 8).toByte() }
        val payload = if (type == PacketType.AUDIO) pcm else ByteArray(0)
        return Packet(id = "$src$seq", srcId = src, seqNo = seq, channel = channel, type = type, payload = payload)
    }

    /** Sends [frames] voice frames in real time and returns everything played. */
    private fun talk(
        src: String,
        firstSeq: Int = 1,
        frames: Int = 50,
        channel: Int = 1,
        skip: Set<Int> = emptySet(),
    ): List<ShortArray?> {
        val played = mutableListOf<ShortArray?>()
        receiver.onPacket(packet(src, firstSeq, channel, PacketType.START), now)
        repeat(frames) { i ->
            if (i !in skip) receiver.onPacket(packet(src, firstSeq + i, channel), now)
            played += receiver.nextFrame(now)
            now += 20
        }
        receiver.onPacket(packet(src, firstSeq + frames, channel, PacketType.END), now)
        return played + idle(60)
    }

    private fun idle(frames: Int) = List(frames) { receiver.nextFrame(now).also { now += 20 } }

    private fun List<ShortArray?>.voiceFrames(level: Int = 1_000) = count { frame -> frame != null && frame.all { it.toInt() == level } }

    @Test
    fun `a transmission on our channel is played completely and reported`() {
        val played = talk("BRAVO", frames = 50)

        // The first frames are mixed with the key-up tone.
        assertTrue("played ${played.voiceFrames()} clean frames", played.voiceFrames() >= 45)
        assertEquals(listOf(Talker("BRAVO", 1, false)), started)
        assertEquals(1, ended.size)
        assertEquals(0.0, ended[0].lossPercent, 0.0)
        assertTrue(ended[0].durationMs in 900..1_050)
        assertNull("the speaker goes quiet afterwards", played.last())
        assertFalse(receiver.isBusy())
    }

    @Test
    fun `other channels are not heard`() {
        val played = talk("BRAVO", channel = 5)

        assertTrue(played.all { it == null })
        assertTrue(started.isEmpty())
    }

    @Test
    fun `lost frames are concealed and counted`() {
        talk("BRAVO", frames = 50, skip = setOf(20, 21, 30))

        assertEquals(3 * 100.0 / 50, ended.single().lossPercent, 0.01)
    }

    @Test
    fun `the first talker keeps the channel`() {
        receiver.onPacket(packet("ALPHA", 1), now)
        now += 500
        receiver.onPacket(packet("ALPHA", 2), now)
        receiver.onPacket(packet("ZULU", 1), now)

        assertEquals(listOf("ALPHA"), started.map { it.srcId })
        assertTrue(receiver.isBusy())
    }

    @Test
    fun `simultaneous key-ups settle on the same station whatever arrives first`() {
        receiver.onPacket(packet("ZULU", 1), now)
        now += 50
        receiver.onPacket(packet("ALPHA", 1), now)
        receiver.onPacket(packet("ZULU", 2), now)

        assertEquals("ALPHA", started.last().srcId)
        assertEquals(2, started.size)
    }

    @Test
    fun `late frames do not reopen a finished transmission`() {
        talk("BRAVO", firstSeq = 100, frames = 20)
        receiver.onPacket(packet("BRAVO", 118), now)

        assertEquals(1, started.size)
        assertFalse(receiver.isBusy())
        talk("BRAVO", firstSeq = 120, frames = 20)
        assertEquals("the next press is heard", 2, started.size)
    }

    @Test
    fun `reception ends by itself when the sender vanishes`() {
        receiver.onPacket(packet("BRAVO", 1, type = PacketType.START), now)
        repeat(10) {
            receiver.onPacket(packet("BRAVO", 1 + it), now)
            receiver.nextFrame(now)
            now += 20
        }
        idle(60)

        assertEquals(1, ended.size)
        assertFalse(receiver.isBusy())
    }

    @Test
    fun `nothing is received while transmitting`() {
        receiver.setTransmitting(true, now)
        val played = talk("BRAVO")

        assertTrue(started.isEmpty())
        assertTrue(played.all { it == null })
    }

    @Test
    fun `scanning follows activity and holds the channel`() {
        receiver.configure(RadioSettings(scanEnabled = true, scanList = setOf(1, 3, 4), priorityChannel = 1, hangTimeSeconds = 4))
        talk("BRAVO", channel = 3)
        assertEquals(listOf(3), tuned)

        talk("CHARLIE", firstSeq = 500, channel = 4)
        assertEquals("still held on 3", listOf(3), tuned)

        now += 4_000
        talk("CHARLIE", firstSeq = 900, channel = 4)
        assertEquals(listOf(3, 4), tuned)

        talk("DELTA", channel = 1)
        assertEquals("priority breaks the hold", listOf(3, 4, 1), tuned)

        now += 5_000
        talk("ECHO", channel = 9)
        assertEquals("not in the scan list", listOf(3, 4, 1), tuned)
    }

    @Test
    fun `an emergency station interrupts and is heard on any channel`() {
        receiver.onPacket(packet("ALPHA", 1), now)
        now += 1_000
        receiver.onPacket(packet("ALPHA", 2), now)
        receiver.setEmergency("MAYDAY", now + 5_000)
        receiver.onPacket(packet("MAYDAY", 1, channel = 9), now)

        assertEquals(Talker("MAYDAY", 9, true), started.last())
        assertTrue("the scanner did not move", tuned.isEmpty())
    }

    @Test
    fun `silent mode mutes the speaker but still receives`() {
        receiver.configure(RadioSettings(silentMode = true))
        val played = talk("BRAVO")

        assertTrue(played.all { it == null })
        assertEquals(1, ended.size)
    }

    @Test
    fun `retuning drops the current talker`() {
        receiver.onPacket(packet("BRAVO", 1), now)
        receiver.tune(2)

        assertFalse(receiver.isBusy())
        assertEquals(1, ended.size)
    }

    @Test
    fun `cues follow the cue volume`() {
        fun peakAt(volume: Float): Int {
            receiver.configure(RadioSettings(cueVolume = volume, squelch = SquelchLevel.HIGH))
            receiver.playCue(RadioSounds.roger)
            return idle(20).filterNotNull().maxOf { frame -> frame.maxOf { abs(it.toInt()) } }
        }
        assertEquals(0, peakAt(0f))
        assertTrue(peakAt(1f) > peakAt(0.5f))
    }

    @Test
    fun `the siren repeats until it is switched off`() {
        receiver.setSiren(true)
        assertTrue(idle(200).all { it != null })
        receiver.setSiren(false)
        idle(30)
        assertNull(receiver.nextFrame(now))
    }

    @Test
    fun `open squelch hisses while idle`() {
        receiver.configure(RadioSettings(squelch = SquelchLevel.OPEN))
        assertNotNull(receiver.nextFrame(now))
    }
}
