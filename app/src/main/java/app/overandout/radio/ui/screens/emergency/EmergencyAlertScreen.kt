package app.overandout.radio.ui.screens.emergency

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.overandout.radio.R
import app.overandout.radio.ui.components.holdToTalk
import app.overandout.radio.ui.screens.emergency.components.CountdownRing
import app.overandout.radio.ui.theme.AlertRed
import app.overandout.radio.ui.theme.AlertRedDark
import app.overandout.radio.ui.theme.AlertRedSurface
import app.overandout.radio.ui.theme.Black
import app.overandout.radio.ui.theme.OverAndOutTheme
import app.overandout.radio.ui.theme.White
import kotlinx.coroutines.flow.first

/**
 * Emergency Alert — Screen 07.
 *
 * Full-screen takeover.  The radial gradient is computed from the actual canvas
 * size so it always centres correctly.  Hazard stripes are drawn only in the
 * top-banner strip, not over the entire screen.
 */
@Composable
fun EmergencyAlertScreen(
    onClose: () -> Unit,
    viewModel: EmergencyAlertViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsState()

    var started by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (!started) {
            viewModel.startAlert()
            started = true
        }
        // Read the flow itself: the collected state is one frame behind and would close the screen at once.
        viewModel.uiState.first { !it.isActive }
        onClose()
    }
    BackHandler { viewModel.endAlert() }

    Box(
        modifier =
            Modifier
                .fillMaxSize()
                // Gradient background — center computed from actual canvas dimensions
                .drawBehind {
                    val gradientBrush =
                        Brush.radialGradient(
                            colors = listOf(AlertRedDark, AlertRedSurface, Black),
                            // Use real pixel centre of the canvas, not a fixed offset
                            center = Offset(size.width * 0.5f, size.height * 0.3f),
                            radius = size.width.coerceAtLeast(size.height) * 0.9f,
                        )
                    drawRect(brush = gradientBrush)
                },
    ) {
        // Hazard-stripe top banner only (not full screen)
        HazardBanner(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .align(Alignment.TopCenter),
        )

        // Main content centred in the screen
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 32.dp, vertical = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Warning icon
            Icon(
                painter = painterResource(R.drawable.ic_warning),
                contentDescription = "Warning",
                tint = AlertRed,
                modifier = Modifier.size(72.dp),
            )

            Spacer(Modifier.height(24.dp))

            Text(
                text = "EMERGENCY ALERT",
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = AlertRed,
                letterSpacing = 2.sp,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(8.dp))

            Text(
                text =
                    when (state.peerCount) {
                        0 -> "Sending on all channels. No phones in range yet."
                        1 -> "Sending on all channels. 1 phone in range."
                        else -> "Sending on all channels. ${state.peerCount} phones in range."
                    },
                fontSize = 15.sp,
                color = White.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(32.dp))

            CountdownRing(
                secondsRemaining = state.countdownSeconds,
                totalSeconds = EmergencyAlertUiState.ALERT_SECONDS,
            )

            Spacer(Modifier.height(32.dp))

            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(72.dp)
                        .background(if (state.isTalking) AlertRed else White.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                        .holdToTalk(viewModel::onPttDown, viewModel::onPttUp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (state.isTalking) "Talking…" else "Hold to talk",
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = White,
                )
            }

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = viewModel::endAlert,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AlertRedDark),
            ) {
                Text(
                    "✕  Cancel Alert",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = White,
                )
            }
        }
    }
}

/**
 * A thin strip of diagonal red/dark stripes drawn only at the top of the screen.
 * Uses [drawBehind] so the stripe logic stays in the draw phase and never
 * interferes with the composition layout of the content below it.
 */
@Composable
private fun HazardBanner(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.drawBehind { drawHazardStripes() },
    )
}

private fun DrawScope.drawHazardStripes() {
    val stripeW = 24.dp.toPx()
    val h = size.height
    val w = size.width
    var x = -h // start off-screen to allow diagonal clipping
    while (x < w + h) {
        drawRect(
            color = AlertRed.copy(alpha = 0.4f),
            topLeft = Offset(x, 0f),
            size = Size(stripeW, h),
        )
        x += stripeW * 2
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0D0D0D)
@Composable
private fun EmergencyAlertScreenPreview() {
    OverAndOutTheme {
        EmergencyAlertScreen(onClose = {})
    }
}
