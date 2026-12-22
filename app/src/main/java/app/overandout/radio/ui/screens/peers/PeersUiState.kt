package app.overandout.radio.ui.screens.peers

/**
 * UI state for the Peers screen.
 */
data class PeersUiState(
    val selectedTab: PeersTab = PeersTab.PEERS,
    val channel: Int = 1,
    val peers: List<Peer> = emptyList(),
) {
    /** Everyone, or only those on our channel when the Squad tab is selected. */
    private val shown: List<Peer>
        get() = if (selectedTab == PeersTab.SQUAD) peers.filter { it.channel == channel } else peers

    val onlineMembers: List<Peer> get() = shown.filter { it.isOnline }
    val lastSeenMembers: List<Peer> get() = shown.filterNot { it.isOnline }
}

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
    val isYou: Boolean = false,
    val channel: Int = 1,
    val seenAtMs: Long = 0L,
    val via: String = "",
)
