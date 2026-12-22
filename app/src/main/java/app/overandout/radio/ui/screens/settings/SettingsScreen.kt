package app.overandout.radio.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.overandout.radio.R
import app.overandout.radio.ui.components.OooTopBar
import app.overandout.radio.ui.components.SectionCard
import app.overandout.radio.ui.components.SettingsRow
import app.overandout.radio.ui.components.SettingsTrailing
import app.overandout.radio.ui.theme.Background
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.OverAndOutTheme
import app.overandout.radio.ui.theme.TextSecondary

/**
 * Settings — Screen 04.
 *
 * Split into four [SectionCard]s:
 *   1. Radio Settings
 *   2. Audio
 *   3. Network & Transport
 *   4. Appearance
 *
 * Toggles feed directly into the ViewModel; navigable rows (Scan List,
 * Priority Channel, etc.) will navigate deeper in a later iteration.
 */
@Composable
fun SettingsScreen(
    onNavigateUp: () -> Unit,
    viewModel: SettingsViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = Background,
        topBar = {
            OooTopBar(
                title = "Settings",
                onNavigateUp = onNavigateUp,
                actions = {
                    IconButton(onClick = { /* search settings */ }) {
                        Icon(
                            painterResource(R.drawable.ic_search),
                            "Search",
                            tint = TextSecondary,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(Background)
                    .padding(innerPadding)
                    .padding(horizontal = 16.dp)
                    .verticalScroll(rememberScrollState()),
        ) {
            Spacer(Modifier.height(8.dp))

            // ── 1. Radio Settings ─────────────────────────────────────────
            SectionCard(
                icon = painterResource(R.drawable.ic_waveform),
                title = "Radio Settings",
            ) {
                SettingsRow(
                    label = "Channel Scan",
                    trailing =
                        SettingsTrailing.Toggle(
                            checked = state.channelScanEnabled,
                            onCheckedChange = viewModel::setChannelScan,
                        ),
                )
                SettingsRow(
                    label = "Scan List",
                    trailing = SettingsTrailing.Value(state.scanList),
                )
                SettingsRow(
                    label = "Priority Channel",
                    trailing = SettingsTrailing.Value("CH %02d".format(state.priorityChannel)),
                )
                SettingsRow(
                    label = "Hang Time",
                    trailing = SettingsTrailing.Value("${state.hangTimeSeconds} sec"),
                )
                SettingsRow(
                    label = "Heartbeat",
                    trailing =
                        SettingsTrailing.Value(
                            text = state.heartbeatLabel,
                            onClick = viewModel::cycleHeartbeat,
                        ),
                )
                SettingsRow(
                    label = "TOT (Time-out Timer)",
                    trailing = SettingsTrailing.Value("${state.totSeconds} sec"),
                )
                SettingsRow(
                    label = "Busy Lockout",
                    trailing =
                        SettingsTrailing.Toggle(
                            checked = state.busyLockout,
                            onCheckedChange = viewModel::setBusyLockout,
                        ),
                    showDivider = false,
                )
            }

            Spacer(Modifier.height(12.dp))

            // ── 2. Audio ──────────────────────────────────────────────────
            SectionCard(
                icon = painterResource(R.drawable.ic_volume),
                title = "Audio",
            ) {
                SettingsRow(
                    label = "Squelch Level",
                    trailing = SettingsTrailing.Value(state.squelchLevel),
                )
                // Cue Volume slider row
                SettingsRow(
                    label = "Cue Volume",
                    trailing = SettingsTrailing.None,
                    showDivider = false,
                )
                Slider(
                    value = state.cueVolume,
                    onValueChange = viewModel::setCueVolume,
                    modifier = Modifier.padding(vertical = 4.dp),
                    colors =
                        SliderDefaults.colors(
                            thumbColor = GreenPrimary,
                            activeTrackColor = GreenPrimary,
                            inactiveTrackColor = TextSecondary.copy(alpha = 0.3f),
                        ),
                )
                SettingsRow(
                    label = "Voice Filter",
                    trailing =
                        SettingsTrailing.Toggle(
                            checked = state.voiceFilter,
                            onCheckedChange = viewModel::setVoiceFilter,
                        ),
                    showDivider = false,
                )
            }

            Spacer(Modifier.height(12.dp))

            // ── 3. Network & Transport ───────────────────────────────────
            SectionCard(
                icon = painterResource(R.drawable.ic_network),
                title = "Network & Transport",
            ) {
                SettingsRow(
                    label = "Wi-Fi Network",
                    trailing = SettingsTrailing.Value(state.wifiSsid ?: "Not connected"),
                )
                SettingsRow(
                    label = "Wi-Fi Aware (NAN)",
                    trailing =
                        SettingsTrailing.Value(
                            if (state.wifiAwareAvailable) "Available" else "Unavailable",
                        ),
                )
                SettingsRow(
                    label = "Phone Relay",
                    trailing =
                        SettingsTrailing.Toggle(
                            checked = state.phoneRelayEnabled,
                            onCheckedChange = viewModel::setPhoneRelay,
                        ),
                    showDivider = false,
                )
            }

            Spacer(Modifier.height(12.dp))

            // ── 4. Appearance ─────────────────────────────────────────────
            SectionCard(
                icon = painterResource(R.drawable.ic_appearance),
                title = "Appearance",
            ) {
                SettingsRow(
                    label = "Theme",
                    trailing = SettingsTrailing.Value(state.theme),
                )
                SettingsRow(
                    label = "Vibration",
                    trailing =
                        SettingsTrailing.Toggle(
                            checked = state.vibration,
                            onCheckedChange = viewModel::setVibration,
                        ),
                    showDivider = false,
                )
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0D0D0D)
@Composable
private fun SettingsScreenPreview() {
    OverAndOutTheme {
        SettingsScreen(onNavigateUp = {})
    }
}
