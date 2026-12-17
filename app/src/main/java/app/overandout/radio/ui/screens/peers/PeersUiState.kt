package app.overandout.radio.ui.screens.peers

/**
 * UI state for the Peers screen.
 */
data class PeersUiState(
    val selectedTab: PeersTab = PeersTab.PEERS,
    val onlineMembers: List<Peer> = defaultOnline(),
    val lastSeenMembers: List<Peer> = defaultLastSeen(),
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

private fun defaultOnline() =
    listOf(
        Peer("You", "Alpha-01", 5, true),
        Peer("Bravo", "Alpha-02", 5, true),
        Peer("Charlie", "Alpha-03", 4, true),
        Peer("Delta", "Alpha-04", 4, true),
    )

private fun defaultLastSeen() =
    listOf(
        Peer("Echo", "Alpha-05", 0, false, "2 min ago"),
        Peer("Foxtrot", "Alpha-06", 0, false, "3 min ago"),
    )
