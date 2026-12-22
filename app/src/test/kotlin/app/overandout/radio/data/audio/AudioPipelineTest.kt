package app.overandout.radio.data.audio

import android.Manifest
import android.app.Application
import app.overandout.core.Packet
import app.overandout.core.PacketCodec
import app.overandout.core.PacketType
import app.overandout.core.RadioSettings
import app.overandout.core.ReceptionSummary
import app.overandout.core.RoomCipher
import app.overandout.core.SquelchLevel
import app.overandout.core.Talker
import app.overandout.radio.FakeAudio
import app.overandout.radio.waitUntil
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

/** Two complete audio engines talking to each other through encoded packets. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class AudioPipelineTest {
    private class Phone(
        id: String,
        settings: RadioSettings,
        deliver: (Packet) -> Unit,
    ) {
        val sent = CopyOnWriteArrayList<Packet>()
        val transmitted = CopyOnWriteArrayList<Long>()
        val received = CopyOnWriteArrayList<ReceptionSummary>()
        val audio =
            AudioPipeline(
                RuntimeEnvironment.getApplication(),
                id,
                send = { packet ->
                    sent += packet
                    deliver(checkNotNull(PacketCodec.decode(PacketCodec.encode(packet))))
                },
                events =
                    object : AudioPipeline.Events {
                        override fun onTransmitted(
                            channel: Int,
                            durationMs: Long,
                        ) {
                            transmitted += durationMs
                        }

                        override fun onReceived(summary: ReceptionSummary) {
                            received += summary
                        }

                        override fun onReceptionStarted(talker: Talker) = Unit

                        override fun onScannerTuned(channel: Int) = Unit
                    },
            ).apply { configure(settings) }

        fun sentCount(type: PacketType) = sent.count { it.type == type }
    }

    private val plain = RadioSettings(squelch = SquelchLevel.HIGH, voiceFilter = false)
    private lateinit var alpha: Phone
    private lateinit var bravo: Phone

    @Before
    fun setUp() {
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.RECORD_AUDIO)
        FakeAudio.install(LEVEL)
        alpha = Phone("ALPHA", plain) { bravo.audio.onPacket(it) }
        bravo = Phone("BRAVO", plain) { alpha.audio.onPacket(it) }
        bravo.audio.startPlayback()
    }

    @After
    fun tearDown() {
        alpha.audio.destroy()
        bravo.audio.destroy()
        FakeAudio.remove()
    }

    private fun Phone.talkFor(ms: Long) {
        audio.startTransmit()
        Thread.sleep(ms)
        audio.stopTransmit()
        waitUntil("the transmission ends") { !audio.txActive.value && transmitted.isNotEmpty() }
    }

    @Test
    fun `a voice spoken into one phone comes out of the other`() {
        alpha.talkFor(800)
        waitUntil("Bravo finishes playing") { bravo.received.isNotEmpty() }

        val heard = FakeAudio.millisecondsOf(LEVEL)
        assertTrue("heard $heard ms", heard in 450..800)
        assertEquals(PacketType.START, alpha.sent.first().type)
        assertEquals(3, alpha.sentCount(PacketType.END))
        assertEquals("ALPHA", bravo.received.single().srcId)
        assertEquals(0.0, bravo.received.single().lossPercent, 0.0)
        assertNull(bravo.audio.talker.value)
    }

    @Test
    fun `consecutive presses are all heard`() {
        repeat(3) { press ->
            alpha.talkFor(250)
            waitUntil("press ${press + 1} is received") { bravo.received.size == press + 1 }
        }
        assertEquals(3, alpha.transmitted.size)
    }

    @Test
    fun `a quick release and press keeps the second transmission alive`() {
        alpha.audio.startTransmit()
        Thread.sleep(200)
        alpha.audio.stopTransmit()
        alpha.audio.startTransmit()
        Thread.sleep(400)

        assertTrue(alpha.audio.txActive.value)
        val before = alpha.sentCount(PacketType.AUDIO)
        Thread.sleep(200)
        assertTrue("still sending", alpha.sentCount(PacketType.AUDIO) > before)
        alpha.audio.stopTransmit()
        waitUntil("both end") { alpha.transmitted.size == 2 && !alpha.audio.txActive.value }
    }

    @Test
    fun `a busy channel blocks the second talker`() {
        alpha.audio.startTransmit()
        waitUntil("Bravo hears Alpha") { bravo.audio.talker.value != null }
        bravo.audio.startTransmit()

        assertEquals(RadioNotice.CHANNEL_BUSY, bravo.audio.notice.value)
        assertFalse(bravo.audio.txActive.value)
        assertTrue(bravo.sent.isEmpty())
        bravo.audio.stopTransmit()
        assertNull(bravo.audio.notice.value)
        alpha.audio.stopTransmit()
    }

    @Test
    fun `the talk limit stops the transmission while the button is held`() {
        alpha.audio.configure(plain.copy(totSeconds = 1))
        alpha.audio.startTransmit()
        waitUntil("the limit is reached") { alpha.audio.notice.value == RadioNotice.TIMED_OUT }
        waitUntil("the microphone closes") { !alpha.audio.txActive.value }
        val sent = alpha.sent.size
        Thread.sleep(150)
        assertEquals("nothing more is sent", sent, alpha.sent.size)
        alpha.audio.stopTransmit()
        assertNull(alpha.audio.notice.value)
    }

    @Test
    fun `rooms are private`() {
        val room = 100
        alpha.audio.tune(room, RoomCipher("Bravo Cell", "1234"))
        bravo.audio.tune(room, RoomCipher("Other", "9999"))
        alpha.talkFor(300)
        Thread.sleep(200)
        assertTrue("a different room hears nothing", bravo.received.isEmpty())

        bravo.audio.tune(room, RoomCipher("Bravo Cell", "1234"))
        alpha.transmitted.clear()
        alpha.talkFor(300)
        waitUntil("the same room hears it") { bravo.received.isNotEmpty() }
    }

    @Test
    fun `talking waits until the room key is ready`() {
        alpha.audio.tune(100, cipherPending = true)
        alpha.audio.startTransmit()
        assertEquals(RadioNotice.SECURING_ROOM, alpha.audio.notice.value)
        assertTrue(alpha.sent.isEmpty())
    }

    @Test
    fun `without microphone permission nothing is sent and the user is told`() {
        shadowOf(RuntimeEnvironment.getApplication()).denyPermissions(Manifest.permission.RECORD_AUDIO)
        alpha.audio.startTransmit()
        assertEquals(RadioNotice.NO_MICROPHONE, alpha.audio.notice.value)
        assertTrue(alpha.sent.isEmpty())
    }

    @Test
    fun `the echo test replays the speaker's own voice`() {
        bravo.audio.configure(plain.copy(echoTest = true))
        bravo.talkFor(500)
        waitUntil("the echo plays") { FakeAudio.millisecondsOf(LEVEL) > 250 }
    }

    private companion object {
        const val LEVEL: Short = 1_234
    }
}
