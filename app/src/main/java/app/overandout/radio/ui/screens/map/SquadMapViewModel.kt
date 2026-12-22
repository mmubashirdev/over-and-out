package app.overandout.radio.ui.screens.map

import android.location.Location
import app.overandout.core.PeerInfo
import app.overandout.radio.data.RadioForegroundService
import app.overandout.radio.data.RoomChannels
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
 * Manages [SquadMapUiState]: an offline radar centred on this phone.
 *
 * Positions come from GPS and only from phones that chose to share them. The
 * heatmap is built from the signal this phone measured while moving.
 */
class SquadMapViewModel : RadioServiceViewModel() {
    private class Measurement(
        val latitude: Double,
        val longitude: Double,
        val bars: Int,
    )

    private val _uiState = MutableStateFlow(SquadMapUiState())
    val uiState: StateFlow<SquadMapUiState> = _uiState.asStateFlow()

    private val measurements = ArrayDeque<Measurement>()

    override fun CoroutineScope.observe(svc: RadioForegroundService) {
        svc.settingsRepository.state
            .onEach { s -> _uiState.update { it.copy(sharingLocation = s.shareLocation) } }
            .launchIn(this)
        combine(svc.channel, svc.room) { channel, room -> RoomChannels.displayName(channel, room?.name) }
            .onEach { name -> _uiState.update { it.copy(netName = name) } }
            .launchIn(this)
        combine(svc.transportManager.peers, svc.location.location) { peers, here -> peers to here }
            .onEach { (peers, here) -> show(peers.filter { it.isOnline }, here) }
            .launchIn(this)
    }

    private fun show(
        online: List<PeerInfo>,
        here: Location?,
    ) {
        val bars = online.maxOfOrNull { it.signalBars } ?: 0
        if (here != null && online.any { it.rssi != null }) measure(here, bars)
        _uiState.update { state ->
            state.copy(
                peers = online.map { toMarker(it, here) },
                signalLevel = bars,
                hasFix = here != null,
                samples =
                    if (here == null) {
                        emptyList()
                    } else {
                        measurements.map {
                            val (distance, bearing) = here.vectorTo(it.latitude, it.longitude)
                            SignalSample(distance, bearing, it.bars)
                        }
                    },
            )
        }
    }

    private fun toMarker(
        info: PeerInfo,
        here: Location?,
    ): PeerMarker {
        val latitude = info.latitude
        val longitude = info.longitude
        val vector = if (here != null && latitude != null && longitude != null) here.vectorTo(latitude, longitude) else null
        return PeerMarker(info.peerId, info.callsign, vector?.first, vector?.second)
    }

    private fun measure(
        here: Location,
        bars: Int,
    ) {
        val last = measurements.lastOrNull()
        if (last != null && here.vectorTo(last.latitude, last.longitude).first < SAMPLE_SPACING_METERS) return
        measurements.addLast(Measurement(here.latitude, here.longitude, bars))
        if (measurements.size > MAX_SAMPLES) measurements.removeFirst()
    }

    /** Distance in metres and bearing in degrees. */
    private fun Location.vectorTo(
        latitude: Double,
        longitude: Double,
    ): Pair<Float, Float> {
        val result = FloatArray(2)
        Location.distanceBetween(this.latitude, this.longitude, latitude, longitude, result)
        return result[0] to result[1]
    }

    fun selectTab(tab: MapTab) = _uiState.update { it.copy(selectedTab = tab) }

    fun zoomIn() = zoom(-1)

    fun zoomOut() = zoom(1)

    private fun zoom(step: Int) =
        _uiState.update {
            val ranges = SquadMapUiState.RANGES
            it.copy(rangeMeters = ranges[(ranges.indexOf(it.rangeMeters) + step).coerceIn(ranges.indices)])
        }

    fun toggleHeadingUp() = _uiState.update { it.copy(headingUp = !it.headingUp) }

    fun setSharing(enabled: Boolean) {
        service?.settingsRepository?.update { it.copy(shareLocation = enabled) }
        if (enabled) service?.retryLocation()
    }

    private companion object {
        const val SAMPLE_SPACING_METERS = 4f
        const val MAX_SAMPLES = 300
    }
}
