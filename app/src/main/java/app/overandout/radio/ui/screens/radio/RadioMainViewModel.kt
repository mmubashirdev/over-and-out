package app.overandout.radio.ui.screens.radio

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.overandout.radio.data.RadioForegroundService
import app.overandout.radio.data.RoomChannels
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
 * When the app binds to [RadioForegroundService], call [attachService] to wire
 * real peer count, signal level, and PTT state through to the UI.
 * Before binding (or in preview), the ViewModel uses sensible defaults.
 */
@Suppress("TooManyFunctions") // channel + room + PTT + toggle surface
class RadioMainViewModel : ViewModel() {
    private val _uiState = MutableStateFlow(RadioUiState())
    val uiState: StateFlow<RadioUiState> = _uiState.asStateFlow()

    private var service: RadioForegroundService? = null

    /** Last open-net (squad/guard) channel, restored when leaving a room. */
    private var squadChannel: Int = RoomChannels.GUARD_CHANNEL

    /** Called by the Activity once the service binding is established. */
    fun attachService(svc: RadioForegroundService) {
        service = svc

        // Sync the radio channel with whatever the UI is already showing
        svc.setChannel(_uiState.value.channel)

        // Live peer count + signal level
        svc.peerRepository.peers
            .onEach { peers ->
                val online = peers.count { it.isOnline }
                val bestRssi = peers.maxOfOrNull { it.rssi ?: Int.MIN_VALUE }
                _uiState.update { state ->
                    state.copy(
                        peerCount = online,
                        signalLevel = rssiToBars(bestRssi),
                        isConnected = online > 1,
                    )
                }
            }.launchIn(viewModelScope)

        // Active transport → channel name shown in LCD
        svc.transportManager.activeTransport
            .onEach { transport ->
                _uiState.update { it.copy(statusText = "via ${transport.name.replace('_', ' ')}") }
            }.launchIn(viewModelScope)

        // TX/RX activity → PTT state + LCD status line
        combine(svc.audioPipeline.txActive, svc.audioPipeline.rxActive) { tx, rx -> tx to rx }
            .onEach { (tx, rx) ->
                _uiState.update {
                    it.copy(
                        isPttActive = tx,
                        statusText =
                            when {
                                tx -> "Transmitting…"
                                rx -> "Receiving…"
                                else -> "Listening…"
                            },
                    )
                }
            }.launchIn(viewModelScope)
    }

    // ── Channel ──────────────────────────────────────────────────────────────

    fun incrementChannel() =
        _uiState.update { state ->
            if (state.isInRoom) return@update state
            val next = if (state.channel >= MAX_CHANNEL) 1 else state.channel + 1
            squadChannel = next
            service?.setChannel(next)
            state.copy(channel = next, channelName = channelLabel(next), statusText = "Listening…")
        }

    fun decrementChannel() =
        _uiState.update { state ->
            if (state.isInRoom) return@update state
            val prev = if (state.channel <= 1) MAX_CHANNEL else state.channel - 1
            squadChannel = prev
            service?.setChannel(prev)
            state.copy(channel = prev, channelName = channelLabel(prev), statusText = "Listening…")
        }

    fun selectChannel(channel: Int) {
        _uiState.update { state ->
            if (state.isInRoom || channel !in 1..MAX_CHANNEL) return@update state
            squadChannel = channel
            service?.setChannel(channel)
            state.copy(channel = channel, channelName = channelLabel(channel), statusText = "Listening…")
        }
    }

    // ── Locked rooms ────────────────────────────────────────────────────────

    /**
     * Joins (or creates) a locked room. The room code deterministically maps
     * to a wire channel in 16..255, so only members with the same code can
     * hear each other — even if other squads use the same channel numbers.
     */
    fun joinRoom(
        name: String,
        code: Int,
    ) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || code !in 0..MAX_ROOM_CODE) return
        val wire = RoomChannels.roomWireChannel(code)
        squadChannel = _uiState.value.channel.takeIf { RoomChannels.isSquadChannel(it) } ?: squadChannel
        service?.setChannel(wire)
        _uiState.update {
            it.copy(
                channel = wire,
                channelName = trimmed,
                roomName = trimmed,
                roomCode = "%04d".format(code),
                isLocked = true,
                statusText = "Room: $trimmed",
            )
        }
    }

    /** Leaves the locked room and returns to the last open-net channel. */
    fun leaveRoom() {
        val back = squadChannel.coerceIn(1, MAX_CHANNEL)
        service?.setChannel(back)
        _uiState.update {
            it.copy(
                channel = back,
                channelName = channelLabel(back),
                roomName = null,
                roomCode = null,
                isLocked = false,
                statusText = "Listening…",
            )
        }
    }

    // ── PTT ──────────────────────────────────────────────────────────────────

    fun onPttDown() {
        service?.pttDown()
            ?: _uiState.update { it.copy(isPttActive = true, statusText = "Transmitting…") }
    }

    fun onPttUp() {
        service?.pttUp()
            ?: _uiState.update { it.copy(isPttActive = false, statusText = "Listening…") }
    }

    // ── Controls ─────────────────────────────────────────────────────────────

    fun toggleScan() = _uiState.update { it.copy(isScanning = !it.isScanning) }

    fun toggleMonitor() = _uiState.update { it.copy(isMonitoring = !it.isMonitoring) }

    fun toggleBusyLockout() = _uiState.update { it.copy(busyLockout = !it.busyLockout) }

    fun cycleSquelch() =
        _uiState.update { state ->
            val levels = SquelchLevel.entries
            val nextIdx = (levels.indexOf(state.squelchLevel) + 1) % levels.size
            state.copy(squelchLevel = levels[nextIdx])
        }

    private fun channelLabel(channel: Int): String =
        when (channel) {
            RoomChannels.GUARD_CHANNEL -> "GUARD"
            else -> "SQUAD %02d".format(channel)
        }

    private fun rssiToBars(rssi: Int?): Int =
        when {
            rssi == null || rssi == Int.MIN_VALUE -> 0
            rssi >= -50 -> 5
            rssi >= -60 -> 4
            rssi >= -70 -> 3
            rssi >= -80 -> 2
            rssi >= -90 -> 1
            else -> 0
        }

    private companion object {
        const val MAX_CHANNEL = 11
        const val MAX_ROOM_CODE = 9999
    }
}
