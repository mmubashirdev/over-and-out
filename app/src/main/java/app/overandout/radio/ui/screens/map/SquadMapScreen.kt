package app.overandout.radio.ui.screens.map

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.overandout.radio.R
import app.overandout.radio.ui.components.RadioTitleIcon
import app.overandout.radio.ui.components.SignalBars
import app.overandout.radio.ui.screens.map.components.MapCanvas
import app.overandout.radio.ui.theme.Background
import app.overandout.radio.ui.theme.BorderSubtle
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
 *   - Full-bleed satellite map (placeholder) with Canvas range rings and peer markers
 *   - Compass button (top-left of map)
 *   - Zoom +/- controls (right of map)
 *   - Squad info card (bottom)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SquadMapScreen(
    onNavigateToDiagnostics: () -> Unit,
    viewModel: SquadMapViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = Background,
        topBar         = {
            SquadMapTopBar(onSettingsClick = onNavigateToDiagnostics)
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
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
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(Color(0xFF2C3E2D)),   // satellite-green placeholder
            ) {
                // Map canvas with range rings and peer markers
                MapCanvas(
                    peers    = state.peers,
                    modifier = Modifier.fillMaxSize(),
                )

                // Compass button (top-left)
                Box(
                    modifier         = Modifier
                        .padding(12.dp)
                        .size(40.dp)
                        .background(SurfacePanel.copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                        .align(Alignment.TopStart),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("↑", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }

                // Zoom controls (right)
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ZoomButton(label = "+", onClick = { /* zoom in */ })
                    ZoomButton(label = "−", onClick = { /* zoom out */ })
                }
            }

            // ── Squad info card ───────────────────────────────────────────
            SquadInfoCard(
                squadName    = state.squadName,
                onlineCount  = state.onlineCount,
                signalLevel  = state.signalLevel,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SquadMapTopBar(onSettingsClick: () -> Unit) {
    TopAppBar(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioTitleIcon()
                Spacer(Modifier.width(8.dp))
                Text("Over & Out", fontWeight = FontWeight.Bold, color = TextPrimary)
            }
        },
        navigationIcon = {
            IconButton(onClick = { /* open drawer */ }) {
                Icon(painterResource(R.drawable.ic_menu), "Menu", tint = TextPrimary)
            }
        },
        actions = {
            IconButton(onClick = onSettingsClick) {
                Icon(painterResource(R.drawable.ic_settings), "Diagnostics", tint = TextPrimary)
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
        containerColor   = Background,
        contentColor     = GreenPrimary,
        edgePadding      = 16.dp,
        indicator        = { tabPositions ->
            Box(
                Modifier
                    .tabIndicatorOffset(tabPositions[selectedIndex])
                    .height(2.dp)
                    .background(GreenPrimary)
            )
        },
        divider = {},
    ) {
        tabs.forEachIndexed { index, tab ->
            Tab(
                selected = index == selectedIndex,
                onClick  = { onTabSelected(tab) },
                text     = {
                    Text(
                        text  = tab.label,
                        color = if (index == selectedIndex) GreenPrimary else TextSecondary,
                        fontWeight = if (index == selectedIndex) FontWeight.Bold else FontWeight.Normal,
                    )
                },
            )
        }
    }
}

@Composable
private fun ZoomButton(label: String, onClick: () -> Unit) {
    Box(
        modifier         = Modifier
            .size(36.dp)
            .background(SurfacePanel.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SquadInfoCard(
    squadName: String,
    onlineCount: Int,
    signalLevel: Int,
) {
    Row(
        modifier              = Modifier
            .fillMaxWidth()
            .background(SurfacePanel)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(R.drawable.ic_nav_peers),
                contentDescription = null,
                tint               = TextSecondary,
                modifier           = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    text       = squadName,
                    fontWeight = FontWeight.Bold,
                    color      = TextPrimary,
                    fontSize   = 15.sp,
                )
                Text(
                    text     = "$onlineCount Members Online",
                    color    = TextSecondary,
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
