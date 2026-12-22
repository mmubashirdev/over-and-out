package app.overandout.radio.ui.navigation

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.overandout.radio.R
import app.overandout.radio.data.IncomingAlert
import app.overandout.radio.data.RoomChannels
import app.overandout.radio.ui.components.CallsignDialog
import app.overandout.radio.ui.theme.AlertRed
import app.overandout.radio.ui.theme.AlertRedSurface
import app.overandout.radio.ui.theme.Background
import app.overandout.radio.ui.theme.BorderSubtle
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.SurfacePanel
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary
import app.overandout.radio.ui.theme.White

/** Screens that live at the bottom-nav level */
private data class BottomNavItem(
    val screen: Screen,
    val label: String,
    val iconRes: Int,
)

/** Four bottom-nav tabs: Radio | Map | Peers | Settings. */
private val bottomNavItems =
    listOf(
        BottomNavItem(Screen.Radio, "Radio", R.drawable.ic_nav_radio),
        BottomNavItem(Screen.Map, "Map", R.drawable.ic_nav_map),
        BottomNavItem(Screen.Peers, "Peers", R.drawable.ic_nav_peers),
        BottomNavItem(Screen.Settings, "Settings", R.drawable.ic_nav_settings),
    )

/** Root screens that show the bottom bar */
private val bottomNavRoutes = bottomNavItems.map { it.screen.route }.toSet()

/** Opens a tab from the bottom bar, or any other screen on top of the current one. */
internal fun NavController.open(screen: Screen) {
    if (currentDestination?.route == screen.route) return
    navigate(screen.route) {
        launchSingleTop = true
        if (screen.route in bottomNavRoutes) {
            popUpTo(Screen.Radio.route) { saveState = true }
            restoreState = true
        }
    }
}

@Composable
fun AppScaffold(
    state: AppUiState,
    actions: AppActions,
) {
    val navController = rememberNavController()
    var confirmEmergency by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        containerColor = Background,
        bottomBar = { AppBottomBar(navController) },
    ) { innerPadding ->
        OverAndOutNavHost(
            navController = navController,
            onEmergency = { confirmEmergency = true },
            onExit = actions.onExit,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
        )
    }

    if (confirmEmergency) {
        ConfirmEmergencyDialog(
            onSend = {
                confirmEmergency = false
                navController.open(Screen.EmergencyAlert)
            },
            onDismiss = { confirmEmergency = false },
        )
    }
    if (state.needsCallsign) {
        CallsignDialog(
            initial = "",
            dismissLabel = "Skip",
            onSave = actions.onCallsign,
            onDismiss = actions.onSkipCallsign,
        )
    }
    state.alert?.let { IncomingAlertDialog(it, actions.onAcknowledgeAlert) }
}

/** Callbacks for dialogs and menu entries that do not belong to one screen. */
class AppActions(
    val onCallsign: (String) -> Unit = {},
    val onSkipCallsign: () -> Unit = {},
    val onAcknowledgeAlert: () -> Unit = {},
    val onExit: () -> Unit = {},
)

@Composable
private fun ConfirmEmergencyDialog(
    onSend: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfacePanel,
        title = { Text("Send emergency alert?", color = TextPrimary) },
        text = { Text("Every phone in range sounds an alarm, on all channels.", color = TextSecondary) },
        confirmButton = {
            TextButton(onClick = onSend) { Text("Send Alert", color = AlertRed, fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = TextSecondary) } },
    )
}

@Composable
private fun IncomingAlertDialog(
    alert: IncomingAlert,
    onAcknowledge: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onAcknowledge,
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        containerColor = AlertRedSurface,
        icon = { Icon(painterResource(R.drawable.ic_warning), null, tint = AlertRed) },
        title = { Text("EMERGENCY", color = White, fontWeight = FontWeight.ExtraBold) },
        text = {
            val where = if (RoomChannels.isRoomChannel(alert.channel)) "a locked room" else "CH %02d".format(alert.channel)
            Text("${alert.callsign} needs help. Last on $where.", color = White)
        },
        confirmButton = {
            TextButton(onClick = onAcknowledge) { Text("Acknowledge", color = White, fontWeight = FontWeight.Bold) }
        },
    )
}

@Composable
private fun AppBottomBar(navController: NavController) {
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    // Only show the bar on the four root tabs
    if (currentRoute !in bottomNavRoutes) return

    NavigationBar(
        containerColor = SurfacePanel,
        tonalElevation = 0.dp,
    ) {
        bottomNavItems.forEach { item ->
            NavigationBarItem(
                selected = currentRoute == item.screen.route,
                onClick = { navController.open(item.screen) },
                icon = { Icon(painterResource(item.iconRes), contentDescription = null) },
                label = { Text(item.label) },
                colors =
                    NavigationBarItemDefaults.colors(
                        selectedIconColor = GreenPrimary,
                        selectedTextColor = GreenPrimary,
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary,
                        indicatorColor = BorderSubtle,
                    ),
            )
        }
    }
}
