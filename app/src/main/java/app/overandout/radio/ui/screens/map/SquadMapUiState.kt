package app.overandout.radio.ui.screens.map

/**
 * UI state for the Squad Map screen.
 */
data class SquadMapUiState(
    val selectedTab: MapTab         = MapTab.SQUAD_MAP,
    val peers: List<PeerMarker>     = defaultPeers(),
    val squadName: String           = "Squad Alpha",
    val onlineCount: Int            = 4,
    val signalLevel: Int            = 4,
    val userBearing: Float          = 0f,         // degrees, for the "You" arrow
)

enum class MapTab(val label: String) {
    SQUAD_MAP("Squad Map"),
    SIGNAL_HEATMAP("Signal Heatmap"),
}

/**
 * Represents a single peer on the map.
 *
 * [offsetX] and [offsetY] are fractional offsets (0f–1f) relative to the
 * map canvas size, so layout is resolution-independent.
 */
data class PeerMarker(
    val callsign: String,
    val distanceMeters: Int,
    val offsetX: Float,       // 0 = left edge, 1 = right edge
    val offsetY: Float,       // 0 = top,       1 = bottom
    val isYou: Boolean = false,
)

private fun defaultPeers() = listOf(
    PeerMarker("You",    0,   0.50f, 0.52f, isYou = true),
    PeerMarker("Bravo",  78,  0.78f, 0.28f),
    PeerMarker("Charlie",52,  0.18f, 0.46f),
    PeerMarker("Delta",  91,  0.80f, 0.58f),
)
