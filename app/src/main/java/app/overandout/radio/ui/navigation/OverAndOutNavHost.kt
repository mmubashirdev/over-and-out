package app.overandout.radio.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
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

/**
 * All destinations.
 *
 * The view models must be the activity's: those are the ones connected to the
 * radio service. Inside a destination, `viewModel()` would silently create a
 * second, unconnected instance, so the owner is captured here, outside the graph.
 */
@Composable
fun OverAndOutNavHost(
    navController: NavHostController,
    onEmergency: () -> Unit,
    onExit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val owner = checkNotNull(LocalViewModelStoreOwner.current) { "No activity" }
    val menu = @Composable { AppMenu(onOpen = navController::open, onEmergency = onEmergency, onExit = onExit) }

    NavHost(
        navController = navController,
        startDestination = Screen.Radio.route,
        modifier = modifier,
    ) {
        // ── Bottom-nav root tabs ──────────────────────────────────────────
        composable(Screen.Radio.route) {
            RadioMainScreen(
                onNavigateToLog = { navController.open(Screen.SessionLog) },
                onNavigateToEmergency = onEmergency,
                onNavigateToSettings = { navController.open(Screen.Settings) },
                viewModel = viewModel(owner),
                menu = menu,
            )
        }
        composable(Screen.Map.route) {
            SquadMapScreen(
                onNavigateToDiagnostics = { navController.open(Screen.Diagnostics) },
                viewModel = viewModel(owner),
                menu = menu,
            )
        }
        composable(Screen.Peers.route) {
            PeersScreen(viewModel = viewModel(owner), menu = menu)
        }
        composable(Screen.Settings.route) {
            SettingsScreen(onNavigateUp = dropUnlessResumed { navController.navigateUp() }, viewModel = viewModel(owner))
        }

        // ── Secondary screens (no bottom bar) ─────────────────────────────
        composable(Screen.SessionLog.route) {
            SessionLogScreen(onNavigateUp = dropUnlessResumed { navController.navigateUp() }, viewModel = viewModel(owner))
        }
        composable(Screen.Diagnostics.route) {
            DiagnosticsScreen(onNavigateUp = dropUnlessResumed { navController.navigateUp() }, viewModel = viewModel(owner))
        }
        composable(Screen.EmergencyAlert.route) {
            EmergencyAlertScreen(
                onClose = { navController.popBackStack(Screen.EmergencyAlert.route, inclusive = true) },
                viewModel = viewModel(owner),
            )
        }
        composable(Screen.MissionProfiles.route) {
            MissionProfilesScreen(onNavigateUp = dropUnlessResumed { navController.navigateUp() }, viewModel = viewModel(owner))
        }
    }
}
