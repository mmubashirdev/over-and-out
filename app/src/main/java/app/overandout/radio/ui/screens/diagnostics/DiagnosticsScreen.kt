package app.overandout.radio.ui.screens.diagnostics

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import app.overandout.radio.ui.components.OooTopBar
import app.overandout.radio.ui.components.SectionCard
import app.overandout.radio.ui.components.SignalBars
import app.overandout.radio.ui.screens.diagnostics.components.LatencyChart
import app.overandout.radio.ui.screens.diagnostics.components.MetricChip
import app.overandout.radio.ui.theme.Background
import app.overandout.radio.ui.theme.GreenIndicator
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.OverAndOutTheme
import app.overandout.radio.ui.theme.SurfacePanel
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

/**
 * Diagnostics — Screen 06.
 *
 * Layout:
 *   - Top bar (back + share)
 *   - Network Status card: connected badge, signal, 3 metric chips, latency chart
 *   - Device Info card: model, Android version, battery
 *   - Transport card: Multicast, Wi-Fi Direct
 */
@Composable
fun DiagnosticsScreen(
    onNavigateUp: () -> Unit,
    viewModel: DiagnosticsViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    Scaffold(
        containerColor = Background,
        topBar         = {
            OooTopBar(
                title        = "Diagnostics",
                onNavigateUp = onNavigateUp,
                actions      = {
                    IconButton(onClick = { /* export diagnostics */ }) {
                        Icon(
                            painterResource(R.drawable.ic_share),
                            "Share report",
                            tint = TextSecondary,
                        )
                    }
                },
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
        ) {
            Spacer(Modifier.height(8.dp))

            // ── Network Status ────────────────────────────────────────────
            SectionCard(
                icon  = painterResource(R.drawable.ic_network),
                title = "Network Status",
            ) {
                Spacer(Modifier.height(10.dp))

                // Connected row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier          = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(
                                    if (state.networkStatus.isConnected) GreenIndicator
                                    else TextSecondary,
                                    CircleShape,
                                ),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(
                                if (state.networkStatus.isConnected) "Connected" else "Disconnected",
                                fontWeight = FontWeight.SemiBold,
                                color      = if (state.networkStatus.isConnected) GreenIndicator else TextSecondary,
                                fontSize   = 14.sp,
                            )
                            Text(
                                state.networkStatus.connectionType,
                                color    = TextSecondary,
                                fontSize = 12.sp,
                            )
                        }
                    }
                    SignalBars(level = state.networkStatus.signalLevel)
                }

                Spacer(Modifier.height(12.dp))

                // Metric chips row
                Row(
                    modifier              = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MetricChip(
                        value    = "${"%.1f".format(state.networkStatus.packetLoss)}%",
                        label    = "Packet Loss",
                        modifier = Modifier.weight(1f),
                    )
                    MetricChip(
                        value    = "${state.networkStatus.jitterMs} ms",
                        label    = "Jitter",
                        modifier = Modifier.weight(1f),
                    )
                    MetricChip(
                        value    = "${state.networkStatus.latencyMs} ms",
                        label    = "Latency",
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(12.dp))

                // Latency chart
                LatencyChart(samples = state.latencySamples)

                Spacer(Modifier.height(4.dp))
            }

            Spacer(Modifier.height(12.dp))

            // ── Device Info ───────────────────────────────────────────────
            SectionCard(
                icon  = painterResource(R.drawable.ic_device),
                title = "Device Info",
            ) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier              = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    DeviceInfoColumn("Model",   state.deviceInfo.model)
                    DeviceInfoColumn("Android", state.deviceInfo.androidVersion.toString())
                    DeviceInfoColumn("Battery", "${state.deviceInfo.batteryPercent}% 🔋")
                }
                Spacer(Modifier.height(4.dp))
            }

            Spacer(Modifier.height(12.dp))

            // ── Transport ─────────────────────────────────────────────────
            SectionCard(
                icon  = painterResource(R.drawable.ic_transport),
                title = "Transport",
            ) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier              = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                ) {
                    TransportItem(
                        label     = "Multicast",
                        available = state.transport.multicastSupported,
                        badge     = if (state.transport.multicastSupported) "Supported" else "Unavailable",
                    )
                    TransportItem(
                        label     = "Wi-Fi Direct",
                        available = state.transport.wifiDirectAvailable,
                        badge     = if (state.transport.wifiDirectAvailable) "Available" else "Unavailable",
                    )
                    TransportItem(
                        label     = "Wi-Fi Aware",
                        available = state.transport.wifiAwareAvailable,
                        badge     = if (state.transport.wifiAwareAvailable) "Available" else "Unavailable",
                    )
                }
                Spacer(Modifier.height(4.dp))
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DeviceInfoColumn(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 11.sp, color = TextSecondary)
        Text(value, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 14.sp)
    }
}

@Composable
private fun TransportItem(
    label: String,
    available: Boolean,
    badge: String,
) {
    Column {
        Text(label, fontSize = 13.sp, color = TextPrimary, fontWeight = FontWeight.Medium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                badge,
                fontSize = 13.sp,
                color    = if (available) GreenPrimary else TextSecondary,
            )
            Spacer(Modifier.width(4.dp))
            if (available) {
                Text("✓", color = GreenPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0D0D0D)
@Composable
private fun DiagnosticsScreenPreview() {
    OverAndOutTheme {
        DiagnosticsScreen(onNavigateUp = {})
    }
}
