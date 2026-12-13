package app.overandout.radio.ui.navigation

/**
 * All top-level destinations.  The route strings are used by NavHost and
 * bottom-nav items; keep them lowercase-hyphenated so they are safe as URI
 * path segments if deep-links are added later.
 */
sealed class Screen(val route: String) {
    // ── Bottom-nav roots ──────────────────────────────────────────────
    data object Radio          : Screen("radio")
    data object Map            : Screen("map")
    data object Peers          : Screen("peers")
    data object Settings       : Screen("settings")

    // ── Secondary / modal screens ────────────────────────────────────
    data object SessionLog     : Screen("session-log")
    data object Diagnostics    : Screen("diagnostics")
    data object EmergencyAlert : Screen("emergency-alert")
    data object MissionProfiles: Screen("mission-profiles")
}
