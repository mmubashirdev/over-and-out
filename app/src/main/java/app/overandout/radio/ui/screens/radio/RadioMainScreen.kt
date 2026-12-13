package app.overandout.radio.ui.screens.radio

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.overandout.radio.R
import app.overandout.radio.ui.components.RadioTitleIcon
import app.overandout.radio.ui.components.SignalBars
import app.overandout.radio.ui.screens.radio.components.ChannelSelector
import app.overandout.radio.ui.screens.radio.components.LcdDisplay
import app.overandout.radio.ui.screens.radio.components.PttButton
import app.overandout.radio.ui.screens.radio.components.RadioControlButton
import app.overandout.radio.ui.screens.radio.components.RadioStatusRow
import app.overandout.radio.ui.theme.Background
import app.overandout.radio.ui.theme.GreenIndicator
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.OverAndOutTheme
import app.overandout.radio.ui.theme.SurfacePanel
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

/**
 * Radio Main — Screen 01.
 *
 * Layout mirrors the design image:
 *   - App bar (hamburger | title + subtitle | signal)
 *   - Status bar (Connected | Squad name)
 *   - LCD display (channel number, channel name, signal, lock)
 *   - Channel selector row
 *   - Scan / [PTT] / Call
 *   - Lock / [PTT ring] / Log
 *   - Monitor
 *   - Status row (Squelch / TOT / Busy Lockout)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadioMainScreen(
    onNavigateToLog: () -> Unit,
    onNavigateToEmergency: () -> Unit,
    onNavigateToMissions: () -> Unit,
    viewModel: RadioMainViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = Background,
        topBar         = {
            RadioMainTopBar(
                squadName    = state.squadName,
                signalLevel  = state.signalLevel,
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Background)
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(8.dp))

            // ── Status strip ─────────────────────────────────────────────
            ConnectionStatusBar(
                isConnected = state.isConnected,
                squadName   = state.squadName,
            )

            Spacer(Modifier.height(10.dp))

            // ── LCD ──────────────────────────────────────────────────────
            LcdDisplay(
                channel     = state.channel,
                channelName = state.channelName,
                signalLevel = state.signalLevel,
                isLocked    = state.isLocked,
            )

            Spacer(Modifier.height(12.dp))

            // ── Channel selector — centred in the full width ──────────────
            ChannelSelector(
                channel     = state.channel,
                onDecrement = viewModel::decrementChannel,
                onIncrement = viewModel::incrementChannel,
                modifier    = Modifier.fillMaxWidth(),
            )

            Spacer(Modifier.height(16.dp))

            // ── Control rows: 3 equal columns, PTT centred ───────────────
            // Row 1: Scan | PTT | Call
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment     = Alignment.CenterVertically,
            ) {
                RadioControlButton(
                    label   = "Scan",
                    icon    = painterResource(R.drawable.ic_scan),
                    active  = state.isScanning,
                    onClick = viewModel::toggleScan,
                )
                PttButton(
                    isActive  = state.isPttActive,
                    onPttDown = viewModel::onPttDown,
                    onPttUp   = viewModel::onPttUp,
                )
                RadioControlButton(
                    label   = "Call",
                    icon    = painterResource(R.drawable.ic_call),
                    onClick = { /* future: direct call */ },
                )
            }

            Spacer(Modifier.height(8.dp))

            // Row 2: Lock | (transparent placeholder matching PTT size) | Log
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment     = Alignment.CenterVertically,
            ) {
                RadioControlButton(
                    label   = "Lock",
                    icon    = painterResource(R.drawable.ic_lock),
                    active  = state.isLocked,
                    onClick = viewModel::toggleLock,
                )
                // Invisible spacer matching PTT diameter so columns stay aligned
                Spacer(Modifier.size(140.dp))
                RadioControlButton(
                    label   = "Log",
                    icon    = painterResource(R.drawable.ic_log),
                    onClick = onNavigateToLog,
                )
            }

            Spacer(Modifier.height(8.dp))

            // Row 3: Monitor | (placeholder) | (placeholder)
            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment     = Alignment.CenterVertically,
            ) {
                RadioControlButton(
                    label   = "Monitor",
                    icon    = painterResource(R.drawable.ic_headphones),
                    active  = state.isMonitoring,
                    onClick = viewModel::toggleMonitor,
                )
                // Keep columns symmetric; these placeholders are invisible
                Spacer(Modifier.size(140.dp))
                Spacer(Modifier.size(68.dp))
            }

            Spacer(Modifier.height(12.dp))

            // ── Status strip ─────────────────────────────────────────────
            RadioStatusRow(
                squelchLevel   = state.squelchLevel,
                totSeconds     = state.totSeconds,
                busyLockout    = state.busyLockout,
                onCycleSquelch = viewModel::cycleSquelch,
            )

            Spacer(Modifier.height(8.dp))
        }
    }
}

// ── Private sub-composables ──────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RadioMainTopBar(
    squadName: String,
    signalLevel: Int,
) {
    TopAppBar(
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RadioTitleIcon()
                androidx.compose.foundation.layout.Spacer(
                    Modifier.size(8.dp),
                )
                Column {
                    Text(
                        "Over & Out",
                        fontWeight = FontWeight.Bold,
                        fontSize   = 18.sp,
                        color      = TextPrimary,
                    )
                    Text(
                        "OFFLINE PUSH-TO-TALK RADIO",
                        fontSize  = 9.sp,
                        color     = TextSecondary,
                        letterSpacing = 1.sp,
                    )
                }
            }
        },
        navigationIcon = {
            IconButton(onClick = { /* open drawer */ }) {
                Icon(
                    painterResource(R.drawable.ic_menu),
                    contentDescription = "Menu",
                    tint               = TextPrimary,
                )
            }
        },
        actions = {
            SignalBars(
                level    = signalLevel,
                modifier = Modifier.padding(end = 16.dp),
            )
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Background),
    )
}

@Composable
private fun ConnectionStatusBar(
    isConnected: Boolean,
    squadName: String,
) {
    Row(
        modifier              = Modifier
            .fillMaxWidth()
            .background(SurfacePanel, androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment     = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .background(
                        if (isConnected) GreenIndicator else TextSecondary,
                        androidx.compose.foundation.shape.CircleShape,
                    ),
            )
            androidx.compose.foundation.layout.Spacer(Modifier.size(6.dp))
            Text(
                if (isConnected) "Connected" else "Disconnected",
                fontSize   = 12.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                color      = if (isConnected) GreenIndicator else TextSecondary,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painterResource(R.drawable.ic_nav_peers),
                contentDescription = null,
                tint               = TextSecondary,
                modifier           = Modifier.size(14.dp),
            )
            androidx.compose.foundation.layout.Spacer(Modifier.size(4.dp))
            Text(squadName, fontSize = 12.sp, color = TextSecondary)
        }
    }
}

// ── Preview ──────────────────────────────────────────────────────────────────

@Preview(showBackground = true, backgroundColor = 0xFF0D0D0D)
@Composable
private fun RadioMainScreenPreview() {
    OverAndOutTheme {
        RadioMainScreen(
            onNavigateToLog       = {},
            onNavigateToEmergency = {},
            onNavigateToMissions  = {},
        )
    }
}
