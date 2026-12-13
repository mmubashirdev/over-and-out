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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.overandout.radio.R
import app.overandout.radio.ui.screens.radio.components.ChannelSelector
import app.overandout.radio.ui.screens.radio.components.LcdDisplay
import app.overandout.radio.ui.screens.radio.components.PttButton
import app.overandout.radio.ui.screens.radio.components.RadioControlButton
import app.overandout.radio.ui.screens.radio.components.RadioStatusRow
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.OverAndOutTheme
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

// ── Colour palette for the walkie-talkie chassis ─────────────────────────────
private val ChassisTop      = Color(0xFF1A1A1A)
private val ChassisBody     = Color(0xFF141414)
private val ChassisDark     = Color(0xFF0D0D0D)
private val ChassisEdge     = Color(0xFF2A2A2A)
private val AppBarBg        = Color(0xFF0F0F0F)
private val StatusHeaderBg  = Color(0xFF1C1C1C)
private val GreenReady      = Color(0xFF39FF14)
private val GreenReadyDim   = Color(0xFF1B5E20)
private val PanelBorder     = Color(0xFF363636)
private val GrilleLine      = Color(0xFF2C2C2C)

/**
 * Radio Main Screen — matches the walkie_talkie_interface.png reference exactly.
 *
 * Layout from top to bottom:
 *   1. App bar  : ≡ hamburger | (()) Over & Out / OFFLINE PUSH-TO-TALK RADIO | ⚙ gear
 *   2. Speaker grille strip (decorative dark bars)
 *   3. Status header: ● Ready  Squad: Alpha  |  👥 3  |  🔋 92%
 *   4. LCD display
 *   5. Channel selector row
 *   6. Control area: [Scan] [PTT] [Call]  /  [Lock]  [   ]  [Log]
 *   7. Status row: Squelch Medium ▾ | TOT 60s ▾ | Busy Lockout ⬛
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBarBg),
    ) {
        // ── 1. App bar ────────────────────────────────────────────────────
        TopAppBar(
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Radio waves icon
                    Icon(
                        painter            = painterResource(R.drawable.ic_radio_waves),
                        contentDescription = null,
                        tint               = GreenPrimary,
                        modifier           = Modifier.size(28.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text       = "Over & Out",
                            fontWeight = FontWeight.Bold,
                            fontSize   = 20.sp,
                            color      = TextPrimary,
                        )
                        Text(
                            text          = "OFFLINE PUSH-TO-TALK RADIO",
                            fontSize      = 9.sp,
                            color         = TextSecondary,
                            letterSpacing = 1.sp,
                        )
                    }
                }
            },
            navigationIcon = {
                IconButton(onClick = { }) {
                    Icon(
                        painter            = painterResource(R.drawable.ic_menu),
                        contentDescription = "Menu",
                        tint               = TextPrimary,
                        modifier           = Modifier.size(26.dp),
                    )
                }
            },
            actions = {
                IconButton(onClick = { }) {
                    Icon(
                        painter            = painterResource(R.drawable.ic_settings),
                        contentDescription = "Settings",
                        tint               = TextSecondary,
                        modifier           = Modifier.size(24.dp),
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = AppBarBg),
        )

        // Green accent line under the app bar (matches reference)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(GreenPrimary),
        )

        // ── Chassis body — everything below the app bar ───────────────────
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(ChassisTop, ChassisBody, ChassisDark),
                    ),
                )
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // ── 2. Decorative speaker grille ──────────────────────────────
            SpeakerGrille(modifier = Modifier.fillMaxWidth())

            // ── Chassis content panel ─────────────────────────────────────
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(10.dp))

                // ── 3. Status header ──────────────────────────────────────
                StatusHeader(
                    isReady       = state.isConnected,
                    squadName     = state.squadName,
                    peerCount     = state.peerCount,
                    batteryPercent = state.batteryPercent,
                )

                Spacer(Modifier.height(10.dp))

                // ── 4. LCD display ────────────────────────────────────────
                LcdDisplay(
                    channel     = state.channel,
                    signalLevel = state.signalLevel,
                    isLocked    = state.isLocked,
                    statusText  = state.statusText,
                )

                Spacer(Modifier.height(12.dp))

                // ── 5. Channel selector ───────────────────────────────────
                ChannelSelector(
                    channel     = state.channel,
                    onDecrement = viewModel::decrementChannel,
                    onIncrement = viewModel::incrementChannel,
                    modifier    = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(16.dp))

                // ── 6. 2×2 control grid around PTT ───────────────────────
                //   Top row:    [Scan]        [PTT centre]      [Call]
                //   Bottom row: [Lock]        [   space  ]      [Log]
                Row(
                    modifier              = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment     = Alignment.CenterVertically,
                ) {
                    // Left column (Scan top / Lock bottom)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        RadioControlButton(
                            label   = "Scan",
                            icon    = painterResource(R.drawable.ic_scan),
                            active  = state.isScanning,
                            onClick = viewModel::toggleScan,
                        )
                        RadioControlButton(
                            label   = "Lock",
                            icon    = painterResource(R.drawable.ic_lock),
                            active  = state.isLocked,
                            onClick = viewModel::toggleLock,
                        )
                    }

                    // Centre — PTT button
                    PttButton(
                        isActive  = state.isPttActive,
                        onPttDown = viewModel::onPttDown,
                        onPttUp   = viewModel::onPttUp,
                    )

                    // Right column (Call top / Log bottom)
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        RadioControlButton(
                            label   = "Call",
                            icon    = painterResource(R.drawable.ic_call),
                            onClick = { /* future */ },
                        )
                        RadioControlButton(
                            label   = "Log",
                            icon    = painterResource(R.drawable.ic_log),
                            onClick = onNavigateToLog,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // ── 7. Status row ─────────────────────────────────────────
                RadioStatusRow(
                    squelchLevel        = state.squelchLevel,
                    totSeconds          = state.totSeconds,
                    busyLockout         = state.busyLockout,
                    onCycleSquelch      = viewModel::cycleSquelch,
                    onToggleBusyLockout = viewModel::toggleBusyLockout,
                    modifier            = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

// ── Private composables ───────────────────────────────────────────────────────

/**
 * Photo-realistic speaker grille: horizontal dark ridges drawn on canvas.
 */
@Composable
private fun SpeakerGrille(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(72.dp)
            .background(Color(0xFF111111))
            .drawBehind {
                val lineCount = 7
                val spacing   = size.height / (lineCount + 1)
                for (i in 1..lineCount) {
                    val y = spacing * i
                    // Dark groove
                    drawLine(
                        color       = Color(0xFF090909),
                        start       = Offset(0f, y),
                        end         = Offset(size.width, y),
                        strokeWidth = 5f,
                    )
                    // Bright highlight edge of ridge
                    drawLine(
                        color       = GrilleLine,
                        start       = Offset(0f, y + 3f),
                        end         = Offset(size.width, y + 3f),
                        strokeWidth = 1.5f,
                    )
                }
            },
    )
}

/**
 * Status header row matching the reference:
 *   ● Ready          👥 3  |  🔋 92%
 *   Squad: Alpha
 */
@Composable
private fun StatusHeader(
    isReady: Boolean,
    squadName: String,
    peerCount: Int,
    batteryPercent: Int,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(StatusHeaderBg, RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment     = Alignment.CenterVertically,
    ) {
        // Left side: status dot + Ready label + Squad name
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Green pulsing-ready dot
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(
                            if (isReady) GreenReady else Color(0xFF555555),
                            CircleShape,
                        ),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text       = if (isReady) "Ready" else "Offline",
                    fontSize   = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color      = if (isReady) GreenReady else TextSecondary,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text     = "Squad: $squadName",
                fontSize = 12.sp,
                color    = TextSecondary,
            )
        }

        // Right side: peer count + battery
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter            = painterResource(R.drawable.ic_nav_peers),
                contentDescription = "Peers",
                tint               = TextSecondary,
                modifier           = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text     = "$peerCount",
                fontSize = 13.sp,
                color    = TextPrimary,
            )

            // Vertical separator
            Box(
                modifier = Modifier
                    .padding(horizontal = 10.dp)
                    .width(1.dp)
                    .height(16.dp)
                    .background(Color(0xFF444444)),
            )

            Icon(
                painter            = painterResource(R.drawable.ic_device),
                contentDescription = "Battery",
                tint               = TextSecondary,
                modifier           = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text     = "$batteryPercent%",
                fontSize = 13.sp,
                color    = TextPrimary,
            )
        }
    }
}

// ── Preview ───────────────────────────────────────────────────────────────────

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
