@file:Suppress("TooManyFunctions") // one composable per card

package app.overandout.radio.ui.screens.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.overandout.core.RadioSettings
import app.overandout.radio.R
import app.overandout.radio.ui.components.CallsignDialog
import app.overandout.radio.ui.components.OooTopBar
import app.overandout.radio.ui.components.SectionCard
import app.overandout.radio.ui.components.SettingsRow
import app.overandout.radio.ui.components.SettingsTrailing
import app.overandout.radio.ui.theme.Background
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.OverAndOutTheme
import app.overandout.radio.ui.theme.SurfacePanel
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

private enum class SettingsDialog { NONE, CALLSIGN, SCAN_LIST, LORA }

/**
 * Settings — Screen 04. Every change is applied at once and saved. Tapping a
 * row with a value moves to the next option or opens a dialog.
 */
@Composable
fun SettingsScreen(
    onNavigateUp: () -> Unit,
    viewModel: SettingsViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    var dialog by rememberSaveable { mutableStateOf(SettingsDialog.NONE) }

    Scaffold(
        containerColor = Background,
        topBar = { OooTopBar(title = "Settings", onNavigateUp = onNavigateUp) },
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
            IdentityCard(state) { dialog = SettingsDialog.CALLSIGN }
            Spacer(Modifier.height(12.dp))
            RadioCard(state.settings, viewModel) { dialog = SettingsDialog.SCAN_LIST }
            Spacer(Modifier.height(12.dp))
            AudioCard(state.settings, viewModel)
            Spacer(Modifier.height(12.dp))
            NetworkCard(state, viewModel) { dialog = SettingsDialog.LORA }
            Spacer(Modifier.height(12.dp))
            AppearanceCard(state.settings, viewModel)
            Spacer(Modifier.height(16.dp))
        }
    }

    val close = { dialog = SettingsDialog.NONE }
    when (dialog) {
        SettingsDialog.NONE -> Unit
        SettingsDialog.CALLSIGN ->
            CallsignDialog(
                initial = state.settings.callsign,
                dismissLabel = "Cancel",
                onSave = {
                    viewModel.setCallsign(it)
                    close()
                },
                onDismiss = close,
            )
        SettingsDialog.SCAN_LIST -> ScanListDialog(state.settings.scanList, viewModel::toggleScanChannel, close)
        SettingsDialog.LORA ->
            LoraDialog(
                devices = viewModel.pairedDevices(),
                selected = state.settings.loraAddress,
                onSelect = { address ->
                    viewModel.change { it.copy(loraAddress = address) }
                    close()
                },
                onDismiss = close,
            )
    }
}

@Composable
private fun IdentityCard(
    state: SettingsUiState,
    onEditCallsign: () -> Unit,
) = SectionCard(icon = painterResource(R.drawable.ic_helmet), title = "Identity") {
    SettingsRow("Callsign", SettingsTrailing.Value(state.settings.callsign.ifBlank { "Not set" }, onEditCallsign))
    SettingsRow("Device ID: ${state.deviceId}", SettingsTrailing.None, showDivider = false)
}

@Composable
private fun RadioCard(
    settings: RadioSettings,
    viewModel: SettingsViewModel,
    onEditScanList: () -> Unit,
) = SectionCard(icon = painterResource(R.drawable.ic_waveform), title = "Radio Settings") {
    SettingsRow(
        "Channel Scan",
        SettingsTrailing.Toggle(settings.scanEnabled) { on -> viewModel.change { it.copy(scanEnabled = on) } },
    )
    val scanLabel = if (settings.scanList.size == RadioSettings.MAX_CHANNEL) "All" else settings.scanList.sorted().joinToString()
    SettingsRow("Scan List", SettingsTrailing.Value(scanLabel, onEditScanList))
    SettingsRow(
        "Priority Channel",
        SettingsTrailing.Value("CH %02d".format(settings.priorityChannel), viewModel::cyclePriorityChannel),
    )
    SettingsRow("Hang Time", SettingsTrailing.Value("${settings.hangTimeSeconds} sec", viewModel::cycleHangTime))
    val heartbeat = if (settings.heartbeatMs == 0L) "Off" else "${settings.heartbeatMs / 1000} sec"
    SettingsRow("Heartbeat", SettingsTrailing.Value(heartbeat, viewModel::cycleHeartbeat))
    SettingsRow("TOT (Time-out Timer)", SettingsTrailing.Value("${settings.totSeconds} sec", viewModel::cycleTimeLimit))
    SettingsRow(
        "Busy Lockout",
        SettingsTrailing.Toggle(settings.busyLockout) { on -> viewModel.change { it.copy(busyLockout = on) } },
        showDivider = false,
    )
}

@Composable
private fun AudioCard(
    settings: RadioSettings,
    viewModel: SettingsViewModel,
) = SectionCard(icon = painterResource(R.drawable.ic_volume), title = "Audio") {
    SettingsRow("Squelch Level", SettingsTrailing.Value(settings.squelch.label, viewModel::cycleSquelch))
    SettingsRow("Cue Volume", SettingsTrailing.None, showDivider = false)
    Slider(
        value = settings.cueVolume,
        onValueChange = { volume -> viewModel.change { it.copy(cueVolume = volume) } },
        modifier = Modifier.padding(vertical = 4.dp),
        colors =
            SliderDefaults.colors(
                thumbColor = GreenPrimary,
                activeTrackColor = GreenPrimary,
                inactiveTrackColor = TextSecondary.copy(alpha = 0.3f),
            ),
    )
    SettingsRow(
        "Voice Filter",
        SettingsTrailing.Toggle(settings.voiceFilter) { on -> viewModel.change { it.copy(voiceFilter = on) } },
    )
    SettingsRow(
        "Silent Mode (vibrate only)",
        SettingsTrailing.Toggle(settings.silentMode) { on -> viewModel.change { it.copy(silentMode = on) } },
    )
    SettingsRow(
        "Echo Test (replay my voice)",
        SettingsTrailing.Toggle(settings.echoTest) { on -> viewModel.change { it.copy(echoTest = on) } },
        showDivider = false,
    )
}

@Composable
private fun NetworkCard(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    onPickLora: () -> Unit,
) = SectionCard(icon = painterResource(R.drawable.ic_network), title = "Network & Transport") {
    val context = LocalContext.current
    val settings = state.settings
    SettingsRow(
        "Wi-Fi Network",
        SettingsTrailing.Value(state.wifiSsid ?: "Open settings") { openSystem(context, Settings.ACTION_WIFI_SETTINGS) },
    )
    SettingsRow(
        "Hotspot",
        SettingsTrailing.Value("Open settings") {
            openSystem(context, "android.settings.TETHER_SETTINGS", Settings.ACTION_WIRELESS_SETTINGS)
        },
    )
    if (state.wifiDirectSupported) {
        SettingsRow(
            if (state.wifiDirectConnected) "Wi-Fi Direct (connected)" else "Wi-Fi Direct",
            SettingsTrailing.Toggle(settings.wifiDirect) { on -> viewModel.change { it.copy(wifiDirect = on) } },
        )
    }
    SettingsRow("Wi-Fi Aware: ${if (state.wifiAwareAvailable) "available" else "not available"}", SettingsTrailing.None)
    val lora =
        when {
            settings.loraAddress == null -> "Off"
            state.loraConnected -> "Connected"
            else -> "Connecting…"
        }
    SettingsRow("LoRa Bridge", SettingsTrailing.Value(lora, onPickLora))
    SettingsRow(
        "Phone Relay",
        SettingsTrailing.Toggle(settings.phoneRelay) { on -> viewModel.change { it.copy(phoneRelay = on) } },
        showDivider = false,
    )
}

@Composable
private fun AppearanceCard(
    settings: RadioSettings,
    viewModel: SettingsViewModel,
) = SectionCard(icon = painterResource(R.drawable.ic_appearance), title = "Appearance") {
    SettingsRow("Theme", SettingsTrailing.Value(settings.theme.label, viewModel::cycleTheme))
    SettingsRow(
        "Vibration",
        SettingsTrailing.Toggle(settings.vibration) { on -> viewModel.change { it.copy(vibration = on) } },
        showDivider = false,
    )
}

/** Opens the first of [actions] this phone has a screen for. */
private fun openSystem(
    context: Context,
    vararg actions: String,
) {
    actions.firstOrNull { action ->
        try {
            context.startActivity(Intent(action))
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}

@Composable
private fun ScanListDialog(
    selected: Set<Int>,
    onToggle: (Int) -> Unit,
    onDismiss: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = SurfacePanel,
    title = { Text("Channels to scan", color = TextPrimary) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            for (channel in 1..RadioSettings.MAX_CHANNEL) {
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { onToggle(channel) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = channel in selected, onCheckedChange = { onToggle(channel) })
                    Text(if (channel == 1) "CH 01 (GUARD)" else "CH %02d".format(channel), color = TextPrimary)
                }
            }
        }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = GreenPrimary) } },
)

@Composable
private fun LoraDialog(
    devices: List<Pair<String, String>>,
    selected: String?,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) = AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = SurfacePanel,
    title = { Text("LoRa bridge", color = TextPrimary) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(
                "Pair the Bluetooth module in Android settings first. LoRa carries alerts, calls and " +
                    "presence. It is too slow for voice.",
                color = TextSecondary,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(8.dp))
            (listOf<Pair<String?, String>>(null to "Off") + devices).forEach { (address, name) ->
                TextButton(onClick = { onSelect(address) }) {
                    Text(name, color = if (address == selected) GreenPrimary else TextPrimary)
                }
            }
        }
    },
    confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = TextSecondary) } },
)

@Preview(showBackground = true, backgroundColor = 0xFF0D0D0D)
@Composable
private fun SettingsScreenPreview() {
    OverAndOutTheme {
        SettingsScreen(onNavigateUp = {})
    }
}
