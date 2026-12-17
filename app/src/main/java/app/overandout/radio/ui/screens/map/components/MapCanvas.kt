package app.overandout.radio.ui.screens.map.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.radio.ui.screens.map.PeerMarker
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.PeerBlue
import app.overandout.radio.ui.theme.RangeRingGreen
import app.overandout.radio.ui.theme.White

/**
 * Renders range rings on a [Canvas] layer, then positions each peer marker
 * using fractional (0f–1f) offsets resolved against the actual layout size
 * via [BoxWithConstraints].  No hardcoded pixel values — scales correctly on
 * every screen density and orientation.
 */
@Composable
fun MapCanvas(
    peers: List<PeerMarker>,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val canvasWidthDp = maxWidth
        val canvasHeightDp = maxHeight
        val density = LocalDensity.current

        // ── Range rings ───────────────────────────────────────────────────
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f

            listOf(0.15f, 0.28f, 0.42f).forEach { fraction ->
                val radius = size.width.coerceAtMost(size.height) * fraction
                drawCircle(
                    color = RangeRingGreen,
                    radius = radius,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                drawCircle(
                    color = RangeRingGreen.copy(alpha = 0.08f),
                    radius = radius,
                    center = Offset(cx, cy),
                )
            }
        }

        // ── Peer markers — fractional offsets resolved to real Dp ─────────
        peers.forEach { peer ->
            val xDp = canvasWidthDp * peer.offsetX
            val yDp = canvasHeightDp * peer.offsetY

            Box(
                modifier = Modifier.offset(x = xDp, y = yDp),
            ) {
                if (peer.isYou) {
                    YouArrow()
                } else {
                    Box(
                        modifier =
                            Modifier
                                .size(12.dp)
                                .background(PeerBlue, CircleShape),
                    )
                }
                Text(
                    text =
                        if (peer.isYou) {
                            "You"
                        } else {
                            "${peer.callsign}\n(${peer.distanceMeters}m)"
                        },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = White,
                    modifier =
                        androidx.compose.ui.Modifier
                            .offset(x = 14.dp, y = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun YouArrow() {
    Canvas(modifier = Modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        val path =
            Path().apply {
                moveTo(w / 2f, 0f)
                lineTo(w, h)
                lineTo(w / 2f, h * 0.75f)
                lineTo(0f, h)
                close()
            }
        drawPath(path, color = GreenPrimary)
    }
}
