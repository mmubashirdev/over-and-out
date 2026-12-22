@file:Suppress("FunctionNaming", "TooManyFunctions") // Compose file: PascalCase composables

package app.overandout.radio.ui.screens.radio

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.overandout.radio.R
import app.overandout.radio.ui.components.RadioTitleIcon
import app.overandout.radio.ui.components.SignalBars
import app.overandout.radio.ui.components.holdToTalk
import app.overandout.radio.ui.theme.AlertRed
import app.overandout.radio.ui.theme.Background
import app.overandout.radio.ui.theme.GreenIndicator
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.LcdBackground
import app.overandout.radio.ui.theme.LcdText
import app.overandout.radio.ui.theme.OverAndOutTheme
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

// ── Image intrinsic aspect ratio ──────────────────────────────────────────────
// Image is 851 × 1426 px. We always render it at its natural aspect ratio
// (height = width × H/W) so it is never stretched.
private const val IMG_ASPECT = 1426f / 851f // H / W = 1.6757

// ── Hotspot geometry ──────────────────────────────────────────────────────────
// All fractions measured from the transparent-hole pixels in the RGBA image.
// sx/sy = top-left, ex/ey = bottom-right, as fractions of image W and H.

private data class Spot(
    val sx: Float,
    val sy: Float,
    val ex: Float,
    val ey: Float,
)

// Transparent holes – rendered with rounded corners matching the physical cutout
private val HOLE_LCD = Spot(0.0834f, 0.1872f, 0.9166f, 0.4530f) // LCD + status header
private val HOLE_CHANNEL = Spot(0.2961f, 0.4670f, 0.7051f, 0.5273f) // channel dropdown
private val HOLE_STATUS = Spot(0.0423f, 0.8443f, 0.9600f, 0.9776f) // squelch/TOT/busy

// Corner radii measured from actual pixel curvature in the image:
//   Hole 1 (LCD):     ~33px over 1426H → 2.3% of H
//   Hole 2 (channel): ~20px over 1426H → 1.4% of H
//   Hole 3 (status):  ~36px over 1426H → 2.5% of H
// We store as a fraction of image HEIGHT and multiply by rendered imgH at runtime.
private const val CORNER_LCD = 0.023f
private const val CORNER_CHANNEL = 0.014f
private const val CORNER_STATUS = 0.025f

// Physical button hotspots (invisible tap targets over opaque image buttons)
private val BTN_CH_LEFT = Spot(0.0000f, 0.4523f, 0.2526f, 0.5330f)
private val BTN_CH_RIGHT = Spot(0.7474f, 0.4523f, 1.0000f, 0.5330f)
private val BTN_SCAN = Spot(0.0000f, 0.5680f, 0.2468f, 0.6872f)
private val BTN_CALL = Spot(0.7532f, 0.5680f, 1.0000f, 0.6872f)
private val BTN_LOCK = Spot(0.0000f, 0.6872f, 0.2468f, 0.8100f)
private val BTN_LOG = Spot(0.7532f, 0.6872f, 1.0000f, 0.8100f)
private val BTN_PTT = Spot(0.2056f, 0.5435f, 0.7944f, 0.8415f)
private val BTN_EMERGENCY = Spot(0.0000f, 0.2250f, 0.0800f, 0.3600f) // orange side button

// ── Screen ────────────────────────────────────────────────────────────────────

@Composable
fun RadioMainScreen(
    onNavigateToLog: () -> Unit,
    onNavigateToEmergency: () -> Unit,
    onNavigateToSettings: () -> Unit,
    viewModel: RadioMainViewModel = viewModel(),
    menu: @Composable () -> Unit = {},
) {
    val state by viewModel.uiState.collectAsState()
    var showChannelPicker by remember { mutableStateOf(false) }
    var showRoomDialog by remember { mutableStateOf(false) }

    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Background),
    ) {
        RadioMainHeader(onNavigateToSettings = onNavigateToSettings, menu = menu)

        BoxWithConstraints(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val imgW: Dp = minOf(maxWidth, maxHeight / IMG_ASPECT)
            val imgH: Dp = imgW * IMG_ASPECT

            // The entire image + all overlays live in this fixed-size box.
            Box(modifier = Modifier.size(width = imgW, height = imgH)) {
                Image(
                    painter = painterResource(R.drawable.walkie_talkie_interface),
                    contentDescription = null,
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize(),
                )

                // ── Hole 1: LCD + status header ───────────────────────────
                val lcdCorner = imgH * CORNER_LCD
                HoleBox(
                    spot = HOLE_LCD,
                    imgW = imgW,
                    imgH = imgH,
                    cornerRadius = lcdCorner,
                ) {
                    LcdPanelContent(state = state, cornerRadius = lcdCorner)
                }

                // ── Hole 2: Channel dropdown label ────────────────────────
                val chCorner = imgH * CORNER_CHANNEL
                HoleBox(
                    spot = HOLE_CHANNEL,
                    imgW = imgW,
                    imgH = imgH,
                    cornerRadius = chCorner,
                ) {
                    ChannelLabelContent(
                        state = state,
                        onClick = { if (!state.isInRoom) showChannelPicker = true },
                    )
                }

                // Channel picker – anchored just below the channel hole,
                // constrained so it never overflows the image box.
                if (showChannelPicker && !state.isInRoom) {
                    val ddY = imgH * HOLE_CHANNEL.ey
                    val ddX = imgW * HOLE_CHANNEL.sx
                    val ddW = imgW * (HOLE_CHANNEL.ex - HOLE_CHANNEL.sx)
                    Box(
                        modifier =
                            Modifier
                                .offset(x = ddX, y = ddY)
                                .width(ddW),
                    ) {
                        DropdownMenu(
                            expanded = true,
                            onDismissRequest = { showChannelPicker = false },
                        ) {
                            (1..11).forEach { ch ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (ch == 1) "01 · GUARD" else "Channel %02d".format(ch),
                                            color = if (ch == state.channel) GreenPrimary else TextPrimary,
                                            fontWeight = if (ch == state.channel) FontWeight.Bold else FontWeight.Normal,
                                        )
                                    },
                                    onClick = {
                                        viewModel.selectChannel(ch)
                                        showChannelPicker = false
                                    },
                                )
                            }
                        }
                    }
                }

                // ── Hole 3: Status row ────────────────────────────────────
                val statusCorner = imgH * CORNER_STATUS
                HoleBox(
                    spot = HOLE_STATUS,
                    imgW = imgW,
                    imgH = imgH,
                    cornerRadius = statusCorner,
                ) {
                    StatusRowContent(
                        state = state,
                        onCycleSquelch = viewModel::cycleSquelch,
                        onCycleTimeLimit = viewModel::cycleTimeLimit,
                        onToggleBusyLockout = viewModel::toggleBusyLockout,
                    )
                }

                // ── Button hotspots ───────────────────────────────────────
                Hotspot(BTN_EMERGENCY, imgW, imgH, "Emergency alert", onNavigateToEmergency)
                Hotspot(BTN_CH_LEFT, imgW, imgH, "Previous channel", viewModel::decrementChannel)
                Hotspot(BTN_CH_RIGHT, imgW, imgH, "Next channel", viewModel::incrementChannel)
                Hotspot(BTN_SCAN, imgW, imgH, if (state.isScanning) "Stop scanning" else "Scan channels", viewModel::toggleScan)
                Hotspot(BTN_CALL, imgW, imgH, "Call everyone on this channel", viewModel::sendCall)
                Hotspot(BTN_LOCK, imgW, imgH, "Locked room") { showRoomDialog = true }
                Hotspot(BTN_LOG, imgW, imgH, "Session log", onNavigateToLog)
                PttHotspot(
                    BTN_PTT,
                    imgW,
                    imgH,
                    active = state.isPttActive,
                    onDown = viewModel::onPttDown,
                    onUp = viewModel::onPttUp,
                )
            }
        }
    }

    if (showRoomDialog) {
        RoomDialog(
            state = state,
            onJoin = { name, code ->
                viewModel.joinRoom(name, code)
                showRoomDialog = false
            },
            onLeave = {
                viewModel.leaveRoom()
                showRoomDialog = false
            },
            onDismiss = { showRoomDialog = false },
        )
    }
}

@Composable
private fun RadioMainHeader(
    onNavigateToSettings: () -> Unit,
    menu: @Composable () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(74.dp)
                .padding(horizontal = 8.dp),
    ) {
        Box(Modifier.align(Alignment.CenterStart)) { menu() }

        Row(
            modifier = Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioTitleIcon(size = 28.dp)
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    text = "Over-n-out",
                    color = GreenPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "Offline push to talk radio",
                    color = TextSecondary,
                    fontSize = 11.sp,
                )
            }
        }

        IconButton(
            onClick = onNavigateToSettings,
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_settings),
                contentDescription = "Settings",
                tint = TextPrimary,
            )
        }
    }
}

// ── Hole layout helper ────────────────────────────────────────────────────────

/**
 * Places [content] inside a rounded box that sits exactly over a transparent
 * hole in the image. The [cornerRadius] matches the physical rounded edge of
 * the cutout so the content blends seamlessly into the walkie-talkie body.
 */
@Composable
private fun HoleBox(
    spot: Spot,
    imgW: Dp,
    imgH: Dp,
    cornerRadius: Dp,
    content: @Composable () -> Unit,
) {
    val x = imgW * spot.sx
    val y = imgH * spot.sy
    val w = imgW * (spot.ex - spot.sx)
    val h = imgH * (spot.ey - spot.sy)
    val shape = RoundedCornerShape(cornerRadius)

    Box(
        modifier =
            Modifier
                .offset(x = x, y = y)
                .size(width = w, height = h)
                .clip(shape),
        // clips content to the rounded shape
    ) {
        content()
    }
}

// ── LCD panel content ─────────────────────────────────────────────────────────

@Composable
private fun LcdPanelContent(
    state: RadioUiState,
    cornerRadius: Dp,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(LcdBackground, RoundedCornerShape(cornerRadius))
                .padding(horizontal = 10.dp, vertical = 6.dp),
    ) {
        // Status bar: Ready · Squad · Peers · Battery
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(9.dp)
                        .background(
                            color = if (state.isConnected) GreenIndicator else Color(0xFF888888),
                            shape = CircleShape,
                        ),
            )
            Text(
                text = if (state.isConnected) "  Ready" else "  No peers",
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = LcdText,
            )
            Text(
                text = "  Net: ${state.channelName}",
                fontSize = 11.sp,
                color = LcdText.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "👥${state.peerCount}  🔋${if (state.batteryPercent < 0) "--" else "${state.batteryPercent}%"}",
                fontSize = 11.sp,
                color = LcdText,
            )
        }

        // Thin divider
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(LcdText.copy(alpha = 0.25f)),
        )
        Spacer(Modifier.height(2.dp))

        // Main LCD: signal | CH XX | lock
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Signal bars – left third
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                SignalBars(
                    level = state.signalLevel,
                    maxBarHeight = 18.dp,
                    activeColor = LcdText,
                    inactiveColor = LcdText.copy(alpha = 0.18f),
                )
            }

            // Vertical divider
            Box(Modifier.width(1.dp).height(28.dp).background(LcdText.copy(alpha = 0.30f)))

            // Channel number – centre
            Text(
                text = if (state.isInRoom) "ROOM" else "CH %02d".format(state.channel),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 30.sp,
                color = LcdText,
                letterSpacing = 2.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(2f),
            )

            // Vertical divider
            Box(Modifier.width(1.dp).height(28.dp).background(LcdText.copy(alpha = 0.30f)))

            // Lock – right third
            Text(
                text = if (state.isLocked) "🔒" else "🔓",
                fontSize = 20.sp,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
            )
        }

        // Status text: Listening… / Transmitting…
        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (state.isScanning && state.statusText == RadioUiState.LISTENING) "Scanning…" else state.statusText,
                maxLines = 1,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = LcdText,
                letterSpacing = 1.sp,
            )
        }
    }
}

// ── Channel label content ─────────────────────────────────────────────────────

@Composable
private fun ChannelLabelContent(
    state: RadioUiState,
    onClick: () -> Unit,
) {
    val label =
        when {
            state.isInRoom -> "🔒 ${state.roomName}"
            state.channel == 1 -> "GUARD ▾"
            else -> "Channel %02d  ▾".format(state.channel)
        }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color(0xFF2A2A2A))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ── Locked room dialog ────────────────────────────────────────────────────────

/**
 * Join/create a locked room: a name plus a 4-digit code. Voice in a room is
 * encrypted with a key made from both, so everyone must enter the same name and
 * code. Shows a Leave button when already inside a room.
 */
private const val MAX_ROOM_NAME_LEN = 24
private const val ROOM_CODE_LEN = 4

@Composable
private fun RoomDialog(
    state: RadioUiState,
    onJoin: (String, Int) -> Unit,
    onLeave: () -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(state.roomName ?: "") }
    var code by remember { mutableStateOf(state.roomCode ?: "") }
    val codeValue = code.takeIf { it.length == ROOM_CODE_LEN }?.toIntOrNull()
    val canJoin = name.isNotBlank() && codeValue != null

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1A1A1A),
        title = {
            Text(
                if (state.isInRoom) "Locked Room" else "Join Locked Room",
                color = TextPrimary,
            )
        },
        text = {
            RoomDialogBody(
                state = state,
                name = name,
                code = code,
                onNameChange = { name = it.take(MAX_ROOM_NAME_LEN) },
                onCodeChange = { code = it.filter { c -> c in '0'..'9' }.take(ROOM_CODE_LEN) },
            )
        },
        confirmButton = {
            if (state.isInRoom) {
                TextButton(onClick = onLeave) {
                    Text("Leave Room", color = AlertRed)
                }
            } else {
                TextButton(
                    onClick = { codeValue?.let { onJoin(name.trim(), it) } },
                    enabled = canJoin,
                ) {
                    Text("Join", color = if (canJoin) GreenPrimary else TextSecondary)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (state.isInRoom) "Close" else "Cancel", color = TextSecondary)
            }
        },
    )
}

@Composable
private fun RoomDialogBody(
    state: RadioUiState,
    name: String,
    code: String,
    onNameChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
) {
    Column {
        if (state.isInRoom) {
            Text(
                "In room \"${state.roomName}\" (code ${state.roomCode}). " +
                    "Only phones with the same name and code can hear you.",
                color = TextSecondary,
                fontSize = 13.sp,
            )
        } else {
            Text(
                "Rooms are private and encrypted. Everyone must enter the same " +
                    "room name and 4-digit code.",
                color = TextSecondary,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = name,
                onValueChange = onNameChange,
                label = { Text("Room name", color = TextSecondary) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = code,
                onValueChange = onCodeChange,
                label = { Text("4-digit code", color = TextSecondary) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

// ── Status row content ────────────────────────────────────────────────────────

@Composable
private fun StatusRowContent(
    state: RadioUiState,
    onCycleSquelch: () -> Unit,
    onCycleTimeLimit: () -> Unit,
    onToggleBusyLockout: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxSize()
                .background(Color(0xFF1A1A1A))
                .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        StatusCell(
            label = "Squelch",
            value = "${state.squelchLevel.label}  ▾",
            onClick = onCycleSquelch,
            modifier = Modifier.weight(1f),
        )
        Box(Modifier.width(1.dp).height(32.dp).background(Color(0xFF333333)))
        StatusCell(
            label = "TOT",
            value = "${state.totSeconds}s  ▾",
            onClick = onCycleTimeLimit,
            modifier = Modifier.weight(1f),
        )
        Box(Modifier.width(1.dp).height(32.dp).background(Color(0xFF333333)))
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Busy Lockout", fontSize = 10.sp, color = TextSecondary)
            Switch(
                checked = state.busyLockout,
                onCheckedChange = { onToggleBusyLockout() },
                colors =
                    SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = GreenPrimary,
                        uncheckedTrackColor = Color(0xFF555555),
                        uncheckedBorderColor = Color(0xFF555555),
                    ),
            )
        }
    }
}

@Composable
private fun StatusCell(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                ).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, fontSize = 10.sp, color = TextSecondary)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
    }
}

// ── Generic hotspot helpers ───────────────────────────────────────────────────

@Composable
private fun Hotspot(
    spot: Spot,
    imgW: Dp,
    imgH: Dp,
    label: String,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .offset(x = imgW * spot.sx, y = imgH * spot.sy)
                .size(
                    width = imgW * (spot.ex - spot.sx),
                    height = imgH * (spot.ey - spot.sy),
                ).clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = label },
    )
}

@Composable
private fun PttHotspot(
    spot: Spot,
    imgW: Dp,
    imgH: Dp,
    active: Boolean,
    onDown: () -> Unit,
    onUp: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .offset(x = imgW * spot.sx, y = imgH * spot.sy)
                .size(
                    width = imgW * (spot.ex - spot.sx),
                    height = imgH * (spot.ey - spot.sy),
                ).background(
                    brush =
                        Brush.radialGradient(
                            0.0f to Color.Transparent,
                            0.6f to Color.Transparent,
                            0.85f to if (active) AlertRed.copy(alpha = 0.7f) else Color.Transparent,
                            1.0f to Color.Transparent,
                        ),
                    shape = CircleShape,
                ).holdToTalk(onDown, onUp),
    )
}

// ── Preview ───────────────────────────────────────────────────────────────────

@Preview(showBackground = true, backgroundColor = 0xFF000000, heightDp = 820)
@Composable
private fun RadioMainScreenPreview() {
    OverAndOutTheme {
        RadioMainScreen(
            onNavigateToLog = {},
            onNavigateToEmergency = {},
            onNavigateToSettings = {},
        )
    }
}
