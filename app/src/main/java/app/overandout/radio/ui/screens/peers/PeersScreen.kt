package app.overandout.radio.ui.screens.peers

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.overandout.radio.R
import app.overandout.radio.ui.components.RadioTitleIcon
import app.overandout.radio.ui.screens.peers.components.PeerListItem
import app.overandout.radio.ui.theme.Background
import app.overandout.radio.ui.theme.BorderSubtle
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.OverAndOutTheme
import app.overandout.radio.ui.theme.SurfacePanel
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

/**
 * Peers — Screen 03.
 *
 * Layout:
 *   - App bar
 *   - Peers / Squad tabs
 *   - Online Members section header + list
 *   - Last Seen section header + list
 *   - Radio Check button (pinned bottom)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeersScreen(
    viewModel: PeersViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = Background,
        topBar         = { PeersTopBar() },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Background)
                .padding(innerPadding),
        ) {
            // ── Tab row ───────────────────────────────────────────────────
            PeersTabRow(
                selectedTab   = state.selectedTab,
                onTabSelected = viewModel::selectTab,
            )

            // ── List ──────────────────────────────────────────────────────
            LazyColumn(modifier = Modifier.weight(1f)) {
                // Online Members header
                item {
                    SectionHeader(
                        icon  = R.drawable.ic_nav_peers,
                        label = "Online Members (${state.onlineMembers.size})",
                    )
                }
                items(state.onlineMembers) { peer ->
                    PeerListItem(peer = peer)
                    HorizontalDivider(color = BorderSubtle, thickness = 0.5.dp)
                }

                // Last Seen header
                item {
                    Spacer(Modifier.height(8.dp))
                    SectionHeader(
                        icon  = null,
                        label = "Last Seen",
                    )
                }
                items(state.lastSeenMembers) { peer ->
                    PeerListItem(peer = peer)
                    HorizontalDivider(color = BorderSubtle, thickness = 0.5.dp)
                }
            }

            // ── Radio Check button ────────────────────────────────────────
            Button(
                onClick  = viewModel::triggerRadioCheck,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                shape    = RoundedCornerShape(10.dp),
                colors   = ButtonDefaults.buttonColors(containerColor = SurfacePanel),
            ) {
                Icon(
                    painterResource(R.drawable.ic_radio_waves),
                    contentDescription = null,
                    tint               = TextPrimary,
                    modifier           = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "Radio Check",
                    color      = TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize   = 15.sp,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeersTopBar() {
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
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Background),
    )
}

@Composable
private fun PeersTabRow(
    selectedTab: PeersTab,
    onTabSelected: (PeersTab) -> Unit,
) {
    val tabs = PeersTab.entries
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
                        text       = tab.label,
                        color      = if (index == selectedIndex) GreenPrimary else TextSecondary,
                        fontWeight = if (index == selectedIndex) FontWeight.Bold else FontWeight.Normal,
                    )
                },
            )
        }
    }
}

@Composable
private fun SectionHeader(
    label: String,
    icon: Int? = null,
) {
    Row(
        modifier          = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint               = TextSecondary,
                modifier           = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text     = label,
            fontSize = 13.sp,
            color    = TextSecondary,
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0D0D0D)
@Composable
private fun PeersScreenPreview() {
    OverAndOutTheme {
        PeersScreen()
    }
}
