package app.overandout.radio.ui.screens.peers

/**
 * UI state for the Peers screen.
 */
data class PeersUiState(
    val selectedTab: PeersTab = PeersTab.PEERS,
    val onlineMembers: List<Peer> = emptyList(),
    val lastSeenMembers: List<Peer> = emptyList(),
)

enum class PeersTab(
    val label: String,
) {
    PEERS("Peers"),
    SQUAD("Squad"),
}

/**
 * Represents a peer (online or last-seen).
 */
data class Peer(
    val callsign: String,
    val unitId: String,
    val signalLevel: Int, // 0-5; ignored for last-seen
    val isOnline: Boolean,
    val lastSeenLabel: String = "", // e.g. "2 min ago" – used when !isOnline
)


