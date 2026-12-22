package app.overandout.radio.ui.screens.radio

import app.overandout.core.RadioSettings
import app.overandout.core.SquelchLevel
import app.overandout.radio.data.RadioForegroundService
import app.overandout.radio.data.RoomChannels
import app.overandout.radio.data.RoomInfo
import app.overandout.radio.ui.RadioServiceViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update

/**
 * Manages [RadioUiState] for the Radio Main screen.
 *
 * While [RadioForegroundService] is attached it is the source of truth: actions
 * go to the service and the resulting state comes back through its flows. Before
 * that (or in previews) the ViewModel keeps the state itself.
 */
@Suppress("TooManyFunctions") // channel + room + PTT + toggle surface
class RadioMainViewModel : RadioServiceViewModel() {
    private val _uiState = MutableStateFlow(RadioUiState())
    val uiState: StateFlow<RadioUiState> = _uiState.asStateFlow()

    private var settings = RadioSettings()

    override fun CoroutineScope.observe(svc: RadioForegroundService) {
        svc.settingsRepository.state
            .onEach(::showSettings)
            .launchIn(this)

        combine(svc.channel, svc.room) { channel, room -> channel to room }
            .onEach { (channel, room) -> showChannel(channel, room) }
            .launchIn(this)

        svc.transportManager.peers
            .onEach { peers ->
                val online = peers.filter { it.isOnline }
                _uiState.update { state ->
                    state.copy(
                        peerCount = online.size,
                        signalLevel = online.maxOfOrNull { it.signalBars } ?: 0,
                        isConnected = online.isNotEmpty(),
                    )
                }
            }.launchIn(this)

        svc.battery.percent
            .onEach { percent -> _uiState.update { it.copy(batteryPercent = percent) } }
            .launchIn(this)

        val audio = svc.audioPipeline
        combine(audio.txActive, audio.talker, audio.notice, svc.call) { transmitting, talker, notice, call ->
            _uiState.update {
                it.copy(
                    isPttActive = transmitting,
                    isReceiving = talker != null,
                    statusText =
                        when {
                            notice != null -> notice.text
                            transmitting -> RadioUiState.TRANSMITTING
                            talker != null -> "RX ${svc.transportManager.callsignOf(talker.srcId)}"
                            call != null -> "${call.callsign} is calling"
                            else -> RadioUiState.LISTENING
                        },
                )
            }
        }.launchIn(this)
    }

    private fun showSettings(value: RadioSettings) {
        settings = value
        _uiState.update {
            it.copy(
                isScanning = value.scanEnabled,
                squelchLevel = value.squelch,
                totSeconds = value.totSeconds,
                busyLockout = value.busyLockout,
            )
        }
    }

    private fun showChannel(
        channel: Int,
        room: RoomInfo?,
    ) = _uiState.update {
        it.copy(
            channel = channel,
            channelName = room?.name ?: channelLabel(channel),
            roomName = room?.name,
            roomCode = room?.code,
        )
    }

    // ── Channel ──────────────────────────────────────────────────────────────

    fun incrementChannel() = selectChannel(_uiState.value.channel % MAX_CHANNEL + 1)

    fun decrementChannel() = selectChannel((_uiState.value.channel + MAX_CHANNEL - 2) % MAX_CHANNEL + 1)

    fun selectChannel(channel: Int) {
        if (_uiState.value.isInRoom || channel !in 1..MAX_CHANNEL) return
        val svc = service
        if (svc != null) return svc.setChannel(channel)
        settings = settings.copy(channel = channel)
        showChannel(channel, room = null)
        _uiState.update { it.copy(statusText = RadioUiState.LISTENING) }
    }

    // ── Locked rooms ────────────────────────────────────────────────────────

    /**
     * Joins (or creates) a locked room. Only phones that entered the same name
     * and code can hear each other.
     */
    fun joinRoom(
        name: String,
        code: Int,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || code !in 0..MAX_ROOM_CODE) return
        val svc = service
        if (svc != null) return svc.joinRoom(trimmed, code)
        showChannel(RoomChannels.roomWireChannel(code), RoomInfo(trimmed, "%04d".format(code)))
    }

    /** Leaves the locked room and returns to the last open-net channel. */
    fun leaveRoom() {
        val svc = service
        if (svc != null) return svc.leaveRoom()
        showChannel(settings.channel, room = null)
    }

    // ── PTT ──────────────────────────────────────────────────────────────────

    fun onPttDown() {
        service?.pttDown()
            ?: _uiState.update { it.copy(isPttActive = true, statusText = RadioUiState.TRANSMITTING) }
    }

    fun onPttUp() {
        service?.pttUp()
            ?: _uiState.update { it.copy(isPttActive = false, statusText = RadioUiState.LISTENING) }
    }

    fun sendCall() {
        service?.sendCall()
    }

    // ── Controls ─────────────────────────────────────────────────────────────

    fun toggleScan() = change { it.copy(scanEnabled = !it.scanEnabled) }

    fun toggleBusyLockout() = change { it.copy(busyLockout = !it.busyLockout) }

    fun cycleSquelch() = change { it.copy(squelch = SquelchLevel.entries.after(it.squelch)) }

    fun cycleTimeLimit() = change { it.copy(totSeconds = RadioSettings.TOT_STEPS.after(it.totSeconds)) }

    private fun change(edit: (RadioSettings) -> RadioSettings) {
        service?.settingsRepository?.update(edit) ?: showSettings(edit(settings))
    }

    private fun <T> List<T>.after(current: T): T = this[(indexOf(current) + 1) % size]

    private fun channelLabel(channel: Int): String =
        when (channel) {
            RoomChannels.GUARD_CHANNEL -> "GUARD"
            else -> "SQUAD %02d".format(channel)
        }

    private companion object {
        const val MAX_CHANNEL = RadioSettings.MAX_CHANNEL
        const val MAX_ROOM_CODE = 9999
    }
}
