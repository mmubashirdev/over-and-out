package app.overandout.radio.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import app.overandout.radio.ui.screens.diagnostics.DiagnosticsScreen
import app.overandout.radio.ui.screens.emergency.EmergencyAlertScreen
import app.overandout.radio.ui.screens.map.SquadMapScreen
import app.overandout.radio.ui.screens.mission.MissionProfilesScreen
import app.overandout.radio.ui.screens.peers.PeersScreen
import app.overandout.radio.ui.screens.radio.RadioMainScreen
import app.overandout.radio.ui.screens.sessionlog.SessionLogScreen
import app.overandout.radio.ui.screens.settings.SettingsScreen

@Composable
fun OverAndOutNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController    = navController,
        startDestination = Screen.Radio.route,
        modifier         = modifier,
    ) {
        // ── Bottom-nav root tabs ──────────────────────────────────────────
        composable(Screen.Radio.route) {
            RadioMainScreen(
                onNavigateToLog       = { navController.navigate(Screen.SessionLog.route) },
                onNavigateToEmergency = { navController.navigate(Screen.EmergencyAlert.route) },
                onNavigateToMissions  = { navController.navigate(Screen.MissionProfiles.route) },
            )
        }
        composable(Screen.Peers.route) {
            PeersScreen()
        }
        // Sessions and Diagnostics are root tabs — no up button needed
        composable(Screen.SessionLog.route) {
            SessionLogScreen(
                onNavigateUp = { navController.navigateUp() },
            )
        }
        composable(Screen.Diagnostics.route) {
            DiagnosticsScreen(
                onNavigateUp = { navController.navigateUp() },
            )
        }

        // ── Secondary screens (no bottom bar) ────────────────────────────
        composable(Screen.Map.route) {
            SquadMapScreen(
                onNavigateToDiagnostics = { navController.navigate(Screen.Diagnostics.route) },
            )
        }
        composable(Screen.Settings.route) {
            SettingsScreen(
                onNavigateUp = { navController.navigateUp() },
            )
        }
        composable(Screen.EmergencyAlert.route) {
            EmergencyAlertScreen(
                onCancelAlert = { navController.navigateUp() },
            )
        }
        composable(Screen.MissionProfiles.route) {
            MissionProfilesScreen(
                onNavigateUp = { navController.navigateUp() },
            )
        }
    }
}
