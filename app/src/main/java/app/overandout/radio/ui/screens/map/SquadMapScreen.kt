package app.overandout.radio.ui.screens.map

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import app.overandout.radio.R
import app.overandout.radio.ui.components.RadioTitleIcon
import app.overandout.radio.ui.components.SignalBars
import app.overandout.radio.ui.screens.map.components.MapCanvas
import app.overandout.radio.ui.screens.map.components.rememberHeading
import app.overandout.radio.ui.theme.Background
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.OverAndOutTheme
import app.overandout.radio.ui.theme.SurfacePanel
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

/**
 * Squad Map — Screen 02.
 *
 * Layout:
 *   - App bar with title and settings action
 *   - Squad Map / Signal Heatmap tab row
 *   - Offline radar with range rings and peer markers
 *   - Compass button (top-left): north up, or the direction you face up
 *   - Zoom +/- controls (right of map)
 *   - Squad info card (bottom)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SquadMapScreen(
    onNavigateToDiagnostics: () -> Unit,
    viewModel: SquadMapViewModel = viewModel(),
    menu: @Composable () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    val heading by rememberHeading(state.headingUp)
    val context = LocalContext.current
    val askLocation =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
            if (granted.values.any { it }) viewModel.setSharing(true)
        }
    val onShare = {
        if (state.sharingLocation || hasLocationPermission(context)) {
            viewModel.setSharing(!state.sharingLocation)
        } else {
            askLocation.launch(locationPermissions)
        }
    }

    Scaffold(
        containerColor = Background,
        topBar = {
            SquadMapTopBar(onDiagnosticsClick = onNavigateToDiagnostics, menu = menu)
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Background)
                    .padding(innerPadding),
        ) {
            // ── Tab row ───────────────────────────────────────────────────
            MapTabRow(
                selectedTab = state.selectedTab,
                onTabSelected = viewModel::selectTab,
            )

            // ── Map area ──────────────────────────────────────────────────
            Box(
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color(0xFF0A120A)),
            ) {
                // Map canvas with range rings and peer markers
                MapCanvas(
                    state = state,
                    heading = heading,
                    modifier = Modifier.fillMaxSize(),
                )

                // Compass button (top-left)
                Box(
                    modifier =
                        Modifier
                            .padding(12.dp)
                            .size(40.dp)
                            .background(SurfacePanel.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                            .align(Alignment.TopStart)
                            .clickable(onClick = viewModel::toggleHeadingUp)
                            .semantics {
                                contentDescription = if (state.headingUp) "Facing direction up" else "North up"
                            },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (state.headingUp) "↑" else "N",
                        color = if (state.headingUp) GreenPrimary else TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }

                // Zoom controls (right)
                Column(
                    modifier =
                        Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ZoomButton(label = "+", onClick = viewModel::zoomIn)
                    ZoomButton(label = "−", onClick = viewModel::zoomOut)
                }
            }

            LocationBar(state = state, onToggle = onShare)

            // ── Squad info card ───────────────────────────────────────────
            SquadInfoCard(
                squadName = state.netName,
                onlineCount = state.onlineCount,
                signalLevel = state.signalLevel,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SquadMapTopBar(
    onDiagnosticsClick: () -> Unit,
    menu: @Composable () -> Unit,
) {
    TopAppBar(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioTitleIcon()
                Spacer(Modifier.width(8.dp))
                Text("Over & Out", fontWeight = FontWeight.Bold, color = TextPrimary)
            }
        },
        navigationIcon = menu,
        actions = {
            IconButton(onClick = onDiagnosticsClick) {
                Icon(painterResource(R.drawable.ic_nav_diagnostics), "Diagnostics", tint = TextPrimary)
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Background),
    )
}

@Composable
private fun MapTabRow(
    selectedTab: MapTab,
    onTabSelected: (MapTab) -> Unit,
) {
    val tabs = MapTab.entries
    val selectedIndex = tabs.indexOf(selectedTab)

    ScrollableTabRow(
        selectedTabIndex = selectedIndex,
        containerColor = Background,
        contentColor = GreenPrimary,
        edgePadding = 16.dp,
        indicator = { tabPositions ->
            Box(
                Modifier
                    .tabIndicatorOffset(tabPositions[selectedIndex])
                    .height(2.dp)
                    .background(GreenPrimary),
            )
        },
        divider = {},
    ) {
        tabs.forEachIndexed { index, tab ->
            Tab(
                selected = index == selectedIndex,
                onClick = { onTabSelected(tab) },
                text = {
                    Text(
                        text = tab.label,
                        color = if (index == selectedIndex) GreenPrimary else TextSecondary,
                        fontWeight = if (index == selectedIndex) FontWeight.Bold else FontWeight.Normal,
                    )
                },
            )
        }
    }
}

@Composable
private fun ZoomButton(
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .size(36.dp)
                .background(SurfacePanel.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

/** Explains what is missing for real positions and turns sharing on or off. */
@Composable
private fun LocationBar(
    state: SquadMapUiState,
    onToggle: () -> Unit,
) {
    val text =
        when {
            !state.sharingLocation -> "Share your position to see distances."
            !state.hasFix -> "Waiting for GPS. This works best outdoors."
            state.selectedTab == MapTab.SIGNAL_HEATMAP -> "Walk around to map the Wi-Fi signal."
            else -> "Sharing your position with phones in range."
        }
    Row(
        modifier = Modifier.fillMaxWidth().background(SurfacePanel).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, color = TextSecondary, fontSize = 12.sp, modifier = Modifier.weight(1f))
        TextButton(onClick = onToggle) {
            Text(if (state.sharingLocation) "Stop" else "Share", color = GreenPrimary)
        }
    }
}

private val locationPermissions =
    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

private fun hasLocationPermission(context: Context) =
    locationPermissions.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

@Composable
private fun SquadInfoCard(
    squadName: String,
    onlineCount: Int,
    signalLevel: Int,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .background(SurfacePanel)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(R.drawable.ic_nav_peers),
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text = squadName,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary,
                    fontSize = 15.sp,
                )
                Text(
                    text = if (onlineCount == 1) "1 phone in range" else "$onlineCount phones in range",
                    color = TextSecondary,
                    fontSize = 12.sp,
                )
            }
        }
        SignalBars(level = signalLevel)
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0D0D0D)
@Composable
private fun SquadMapScreenPreview() {
    OverAndOutTheme {
        SquadMapScreen(onNavigateToDiagnostics = {})
    }
}
