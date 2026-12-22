package app.overandout.radio

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.net.wifi.aware.WifiAwareManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.down
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.up
import app.overandout.core.Packet
import app.overandout.core.PacketType
import app.overandout.core.Presence
import app.overandout.core.RadioSettings
import app.overandout.radio.data.RadioForegroundService
import app.overandout.radio.data.repository.SessionLogDatabase
import app.overandout.radio.data.settings.SettingsRepository
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/** The real activity, service and storage; only the network and audio hardware are simulated. */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [36],
    application = Application::class,
    qualifiers = "w411dp-h891dp-xxhdpi",
    shadows = [ShadowUdpMeshTransport::class],
    instrumentedPackages = ["app.overandout.radio.data.transport"],
)
class AppTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private lateinit var service: ServiceController<RadioForegroundService>

    /** Robolectric does not run services by itself, so create it the way Android would. */
    private fun startService() {
        val app = RuntimeEnvironment.getApplication()
        SettingsRepository.get(app).update { RadioSettings(callsign = "ALPHA") }
        SessionLogDatabase.closeForTest()
        shadowOf(app.getSystemService(WifiAwareManager::class.java)).setAvailable(false)
        service = Robolectric.buildService(RadioForegroundService::class.java).create().startCommand(0, 1)
        val name = ComponentName(app, RadioForegroundService::class.java)
        shadowOf(app).setComponentNameAndServiceForBindService(name, service.get().onBind(null))
    }

    @get:Rule
    val rules: RuleChain =
        RuleChain
            .outerRule(
                object : ExternalResource() {
                    override fun before() {
                        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(
                            Manifest.permission.RECORD_AUDIO,
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.BLUETOOTH_CONNECT,
                            Manifest.permission.POST_NOTIFICATIONS,
                            Manifest.permission.NEARBY_WIFI_DEVICES,
                        )
                        FakeAir.reset()
                        FakeAudio.install(1_000)
                        startService()
                    }

                    override fun after() {
                        service.destroy()
                        FakeAudio.remove()
                    }
                },
            ).around(compose)

    private fun eventually(
        what: String,
        condition: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + TIMEOUT_MS
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "Timed out waiting: $what" }
            settle(FRAME_MS)
        }
    }

    private fun settle(ms: Long = 500) {
        ShadowLooper.idleMainLooper()
        compose.mainClock.advanceTimeBy(ms)
        Thread.sleep(5)
    }

    private fun press(
        text: String,
        substring: Boolean = false,
    ) {
        val node = compose.onAllNodesWithText(text, substring = substring).onFirst()
        node.performClick()
        settle()
    }

    private fun scrollAndPress(
        text: String,
        substring: Boolean = false,
    ) {
        compose.onNodeWithText(text, substring = substring).performScrollTo()
        settle()
        press(text, substring)
    }

    private fun shows(text: String) = compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun awaitText(text: String) = eventually("'$text' is shown") { shows(text) }

    private fun tap(description: String) {
        compose.onNodeWithContentDescription(description).performClick()
        settle()
    }

    private fun remote(
        type: PacketType,
        seq: Int,
        payload: ByteArray = ByteArray(0),
        channel: Int = 1,
    ) = FakeAir.receive(Packet("$type$seq", "REMOTE01", seq, channel, type, payload = payload))

    private fun sent(type: PacketType) = FakeAir.sent.filter { it.type == type }

    @Before
    fun waitForTheRadio() = awaitText("Listening")

    @After
    fun leave() {
        FakeAir.reset()
    }

    @Test
    fun `holding the talk button in the app transmits`() {
        compose.onNodeWithContentDescription("Push to talk").performTouchInput { down(center) }
        awaitText("Transmitting")
        eventually("voice is sent") { sent(PacketType.AUDIO).size > 10 }
        compose.onNodeWithContentDescription("Push to talk").performTouchInput { up() }
        awaitText("Listening")
        eventually("the end is sent") { sent(PacketType.END).size == 3 }
        assertEquals(1, sent(PacketType.AUDIO).first().channel)

        tap("Session log")
        awaitText("Transmit • CH 01")
    }

    @Test
    fun `the channel buttons retune the radio`() {
        tap("Next channel")
        awaitText("CH 02")
        tap("Previous channel")
        tap("Previous channel")
        awaitText("CH 11")
        eventually("the others are told") { sent(PacketType.PING).any { it.channel == 11 } }
        assertEquals(
            11,
            SettingsRepository
                .get(RuntimeEnvironment.getApplication())
                .state.value.channel,
        )
    }

    @Test
    fun `another phone shows up, is heard and is logged by name`() {
        remote(PacketType.PING, 1, Presence("BRAVO", 10_000).encode())
        awaitText("Ready")
        eventually("the ping is answered") { sent(PacketType.PONG).isNotEmpty() }

        remote(PacketType.START, 100)
        repeat(40) {
            remote(PacketType.AUDIO, 100 + it, ByteArray(640))
            Thread.sleep(20)
        }
        awaitText("RX BRAVO")
        remote(PacketType.END, 140)
        awaitText("Listening")
        tap("Session log")
        awaitText("BRAVO • CH 01")
        tap("Navigate up")

        press("Peers")
        awaitText("BRAVO")
        press("Squad")
        awaitText("BRAVO")
        press("Map")
        awaitText("1 phone in range")
    }

    @Test
    fun `calls and emergencies reach the user`() {
        remote(PacketType.CALL, 1, "BRAVO".toByteArray())
        awaitText("BRAVO is calling")

        remote(PacketType.EMERGENCY, 2, "ON|BRAVO".toByteArray(), channel = 7)
        awaitText("BRAVO needs help")
        press("Acknowledge")
        eventually("the alert closes") { !shows("BRAVO needs help") }

        tap("Call everyone on this channel")
        eventually("the call is sent") { sent(PacketType.CALL).any { it.payload.decodeToString() == "ALPHA" } }
    }

    @Test
    fun `an emergency alert is sent until cancelled`() {
        tap("Emergency alert")
        press("Send Alert")
        awaitText("EMERGENCY ALERT")
        eventually("the alert is sent") { sent(PacketType.EMERGENCY).any { it.payload.decodeToString() == "ON|ALPHA" } }
        press("Cancel Alert", substring = true)
        eventually("the end is sent") { sent(PacketType.EMERGENCY).count { it.payload.decodeToString() == "OFF|ALPHA" } == 3 }
        awaitText("Listening")

        FakeAir.sent.clear()
        tap("Emergency alert")
        press("Send Alert")
        awaitText("EMERGENCY ALERT")
        eventually("a second alert works too") { sent(PacketType.EMERGENCY).isNotEmpty() }
    }

    @Test
    fun `every menu entry opens its screen and settings take effect`() {
        val settings = SettingsRepository.get(RuntimeEnvironment.getApplication()).state

        fun open(
            entry: String,
            expected: String,
        ) {
            tap("Menu")
            press(entry)
            awaitText(expected)
        }
        open("Mission Profiles", "Apply Profile")
        press("Security Mode")
        scrollAndPress("Apply Profile", substring = true)
        awaitText("Scanning")
        assertTrue(settings.value.scanEnabled)
        assertEquals(30, settings.value.totSeconds)

        open("Diagnostics", "Network Status")
        compose.onNodeWithText("LoRa Bridge").performScrollTo()
        settle()
        compose.onNodeWithText("LoRa Bridge").assertIsDisplayed()
        tap("Navigate up")
        open("Session Log", "Nothing here yet")
        tap("Navigate up")

        tap("Settings")
        awaitText("Radio Settings")
        scrollAndPress("Hang Time")
        eventually("hang time changes") { settings.value.hangTimeSeconds == 5 }
        scrollAndPress("Theme")
        awaitText("Night Red")
        scrollAndPress("Scan List")
        scrollAndPress("CH 04")
        eventually("the scan list changes") { 4 !in settings.value.scanList }
    }

    @Test
    fun `joining and leaving a locked room`() {
        // A focused text field in a dialog never goes idle under Robolectric, so join without the dialog.
        compose.runOnUiThread { service.get().joinRoom("Cell", 4321) }
        awaitText("ROOM")
        tap("Next channel")
        assertTrue("channel buttons do nothing in a room", shows("ROOM"))

        tap("Locked room")
        press("Leave Room")
        awaitText("CH 01")
    }

    @Test
    fun `the radio keeps its state when the screen is recreated`() {
        tap("Next channel")
        awaitText("CH 02")
        compose.activityRule.scenario.recreate()
        awaitText("CH 02")
        tap("Next channel")
        awaitText("CH 03")
    }

    private companion object {
        const val TIMEOUT_MS = 8_000L
        const val FRAME_MS = 32L
    }
}
