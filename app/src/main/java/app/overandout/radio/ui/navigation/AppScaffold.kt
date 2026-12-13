package app.overandout.radio.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.overandout.radio.R
import app.overandout.radio.ui.theme.Background
import app.overandout.radio.ui.theme.BorderSubtle
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.SurfacePanel
import app.overandout.radio.ui.theme.TextSecondary

/** Screens that live at the bottom-nav level */
private data class BottomNavItem(
    val screen : Screen,
    val label  : String,
    val iconRes: Int,
)

/**
 * Four bottom-nav tabs matching the reference image:
 *   Radio | Peers | Sessions | Diagnostics
 */
private val bottomNavItems = listOf(
    BottomNavItem(Screen.Radio,       "Radio",       R.drawable.ic_nav_radio),
    BottomNavItem(Screen.Peers,       "Peers",       R.drawable.ic_nav_peers),
    BottomNavItem(Screen.SessionLog,  "Sessions",    R.drawable.ic_nav_sessions),
    BottomNavItem(Screen.Diagnostics, "Diagnostics", R.drawable.ic_nav_diagnostics),
)

/** Root screens that show the bottom bar */
private val bottomNavRoutes = bottomNavItems.map { it.screen.route }.toSet()

@Composable
fun AppScaffold() {
    val navController = rememberNavController()

    Scaffold(
        containerColor = Background,
        bottomBar      = { AppBottomBar(navController) },
    ) { innerPadding ->
        OverAndOutNavHost(
            navController = navController,
            modifier      = Modifier.padding(innerPadding),
        )
    }
}

@Composable
private fun AppBottomBar(navController: NavController) {
    val backStack    by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route

    // Only show the bar on the four root tabs
    if (currentRoute !in bottomNavRoutes) return

    NavigationBar(
        containerColor = SurfacePanel,
        tonalElevation = 0.dp,
    ) {
        bottomNavItems.forEach { item ->
            val selected = currentRoute == item.screen.route
            NavigationBarItem(
                selected = selected,
                onClick  = {
                    if (!selected) {
                        navController.navigate(item.screen.route) {
                            popUpTo(Screen.Radio.route) { saveState = true }
                            launchSingleTop = true
                            restoreState    = true
                        }
                    }
                },
                icon = {
                    Icon(
                        painter            = painterResource(item.iconRes),
                        contentDescription = item.label,
                    )
                },
                label  = { Text(item.label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor   = GreenPrimary,
                    selectedTextColor   = GreenPrimary,
                    unselectedIconColor = TextSecondary,
                    unselectedTextColor = TextSecondary,
                    indicatorColor      = BorderSubtle,
                ),
            )
        }
    }
}
