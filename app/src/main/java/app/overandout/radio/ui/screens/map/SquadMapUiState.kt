package app.overandout.radio.ui.screens.map

/**
 * UI state for the Squad Map screen.
 */
data class SquadMapUiState(
    val selectedTab: MapTab = MapTab.SQUAD_MAP,
    val peers: List<PeerMarker> = emptyList(),
    val netName: String = "GUARD",
    val signalLevel: Int = 0,
    val rangeMeters: Int = DEFAULT_RANGE,
    val headingUp: Boolean = false,
    val sharingLocation: Boolean = false,
    val hasFix: Boolean = false,
    val samples: List<SignalSample> = emptyList(),
) {
    val onlineCount: Int get() = peers.size

    companion object {
        const val DEFAULT_RANGE = 200
        val RANGES = listOf(50, 100, 200, 500, 1_000, 2_000, 5_000)
    }
}

enum class MapTab(
    val label: String,
) {
    SQUAD_MAP("Squad Map"),
    SIGNAL_HEATMAP("Signal Heatmap"),
}

/**
 * One phone in range. Distance and bearing are measured from this phone and are
 * null unless both phones share a GPS position.
 */
data class PeerMarker(
    val id: String,
    val callsign: String,
    val distanceMeters: Float?,
    val bearingDegrees: Float?,
)

/** Wi-Fi signal measured where the user walked, relative to where they are now. */
data class SignalSample(
    val distanceMeters: Float,
    val bearingDegrees: Float,
    val bars: Int,
)
