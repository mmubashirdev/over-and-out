package app.overandout.radio.ui.screens.map.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.radio.ui.screens.map.MapTab
import app.overandout.radio.ui.screens.map.PeerMarker
import app.overandout.radio.ui.screens.map.SquadMapUiState
import app.overandout.radio.ui.theme.AlertRed
import app.overandout.radio.ui.theme.GreenIndicator
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.PeerBlue
import app.overandout.radio.ui.theme.RangeRingGreen
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val RINGS = 4
private const val EDGE = 0.88f
private const val DEGREES = 360
private const val HALF_BARS = 3

/**
 * A radar with this phone in the middle. The outer ring is
 * [SquadMapUiState.rangeMeters] away; [heading] is the direction pointing up.
 */
@Composable
fun MapCanvas(
    state: SquadMapUiState,
    heading: Float,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val summary =
        state.peers.joinToString(prefix = "Radar. ") { peer ->
            peer.callsign + (peer.distanceMeters?.let { ", ${formatDistance(it)}" } ?: ", position unknown")
        }
    Canvas(modifier = modifier.semantics { contentDescription = summary }) {
        val radius = min(size.width, size.height) / 2f * EDGE
        drawGrid(measurer, radius, state.rangeMeters, heading)
        if (state.selectedTab == MapTab.SIGNAL_HEATMAP) {
            state.samples.forEach { sample ->
                if (sample.distanceMeters <= state.rangeMeters) {
                    val at = place(sample.distanceMeters / state.rangeMeters, sample.bearingDegrees - heading, radius)
                    drawCircle(signalColor(sample.bars).copy(alpha = 0.35f), 14.dp.toPx(), at)
                }
            }
        } else {
            state.peers.forEach { drawPeer(measurer, it, radius, state.rangeMeters, heading) }
        }
        drawYou(measurer)
    }
}

internal fun formatDistance(meters: Float): String = if (meters < 1_000f) "${meters.toInt()} m" else "%.1f km".format(meters / 1_000f)

private fun signalColor(bars: Int): Color =
    when {
        bars > HALF_BARS -> GreenIndicator
        bars == HALF_BARS -> Color(0xFFFFC107)
        else -> AlertRed
    }

/** Canvas position at [fraction] of the outer ring, [degrees] clockwise from the top. */
private fun DrawScope.place(
    fraction: Float,
    degrees: Float,
    radius: Float,
): Offset {
    val angle = Math.toRadians(degrees.toDouble())
    return center + Offset((sin(angle) * fraction * radius).toFloat(), (-cos(angle) * fraction * radius).toFloat())
}

private fun DrawScope.drawGrid(
    measurer: TextMeasurer,
    radius: Float,
    rangeMeters: Int,
    heading: Float,
) {
    for (ring in 1..RINGS) {
        val fraction = ring.toFloat() / RINGS
        drawCircle(RangeRingGreen, radius * fraction, style = Stroke(1.dp.toPx()))
        label(measurer, formatDistance(rangeMeters * fraction), center + Offset(4.dp.toPx(), -radius * fraction), TextSecondary, 10)
    }
    listOf("N" to 0f, "E" to 90f, "S" to 180f, "W" to 270f).forEach { (name, bearing) ->
        drawLine(RangeRingGreen, center, place(1f, bearing - heading, radius), 1.dp.toPx())
        label(
            measurer,
            name,
            place(1.06f, bearing - heading, radius),
            if (name ==
                "N"
            ) {
                GreenPrimary
            } else {
                TextSecondary
            },
            13,
            centered = true,
        )
    }
}

private fun DrawScope.drawPeer(
    measurer: TextMeasurer,
    peer: PeerMarker,
    radius: Float,
    rangeMeters: Int,
    heading: Float,
) {
    val distance = peer.distanceMeters
    val bearing = peer.bearingDegrees
    if (distance != null && bearing != null) {
        // Farther than the outer ring: pinned to the edge, in the right direction.
        val at = place((distance / rangeMeters).coerceAtMost(1f), bearing - heading, radius)
        drawCircle(PeerBlue, 7.dp.toPx(), at)
        label(measurer, "${peer.callsign}\n${formatDistance(distance)}", at + Offset(10.dp.toPx(), -8.dp.toPx()), TextPrimary, 12)
    } else {
        // No position: a stable but meaningless spot, drawn hollow so it is not mistaken for one.
        val at = place(0.62f, abs(peer.id.hashCode() % DEGREES).toFloat(), radius)
        val dashes = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
        drawCircle(PeerBlue, 7.dp.toPx(), at, style = Stroke(1.5.dp.toPx(), pathEffect = dashes))
        label(measurer, "${peer.callsign}\nno position", at + Offset(10.dp.toPx(), -8.dp.toPx()), TextSecondary, 12)
    }
}

private fun DrawScope.drawYou(measurer: TextMeasurer) {
    val half = 9.dp.toPx()
    val arrow =
        Path().apply {
            moveTo(center.x, center.y - half * 1.3f)
            lineTo(center.x + half, center.y + half)
            lineTo(center.x, center.y + half * 0.5f)
            lineTo(center.x - half, center.y + half)
            close()
        }
    drawPath(arrow, GreenPrimary)
    label(measurer, "You", center + Offset(0f, half * 2.2f), GreenPrimary, 12, centered = true)
}

private fun DrawScope.label(
    measurer: TextMeasurer,
    text: String,
    at: Offset,
    color: Color,
    sizeSp: Int,
    centered: Boolean = false,
) {
    val layout = measurer.measure(text, TextStyle(color = color, fontSize = sizeSp.sp, fontWeight = FontWeight.SemiBold))
    val shift = if (centered) Offset(layout.size.width / 2f, layout.size.height / 2f) else Offset.Zero
    val max = Offset((size.width - layout.size.width).coerceAtLeast(0f), (size.height - layout.size.height).coerceAtLeast(0f))
    val corner = at - shift
    drawText(layout, topLeft = Offset(corner.x.coerceIn(0f, max.x), corner.y.coerceIn(0f, max.y)))
}
