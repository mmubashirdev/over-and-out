package app.overandout.radio.ui.screens.emergency.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.radio.ui.theme.AlertRed
import app.overandout.radio.ui.theme.AlertRedDark
import app.overandout.radio.ui.theme.White

/**
 * Circular countdown ring drawn with Canvas arcs.
 *
 * @param secondsRemaining  Current countdown value.
 * @param totalSeconds      Initial countdown value (used to calculate the arc sweep).
 * @param size              Diameter of the ring.
 */
@Composable
fun CountdownRing(
    secondsRemaining: Int,
    totalSeconds: Int,
    modifier: Modifier = Modifier,
    size: Dp = 160.dp,
    trackColor: Color = AlertRedDark,
    progressColor: Color = AlertRed,
) {
    val fraction = if (totalSeconds > 0) secondsRemaining.toFloat() / totalSeconds else 0f
    val sweepAngle = 360f * fraction

    Box(
        contentAlignment = Alignment.Center,
        modifier         = modifier.size(size),
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val strokeWidth = 10.dp.toPx()
            val inset       = strokeWidth / 2f
            val arcRect     = Size(this.size.width - strokeWidth, this.size.height - strokeWidth)
            val topLeft     = Offset(inset, inset)

            // Track (background ring)
            drawArc(
                color      = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter  = false,
                topLeft    = topLeft,
                size       = arcRect,
                style      = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )

            // Progress arc
            drawArc(
                color      = progressColor,
                startAngle = -90f,
                sweepAngle = sweepAngle,
                useCenter  = false,
                topLeft    = topLeft,
                size       = arcRect,
                style      = Stroke(width = strokeWidth, cap = StrokeCap.Round),
            )
        }

        // Centre text
        androidx.compose.foundation.layout.Column(
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text       = secondsRemaining.toString(),
                fontSize   = 52.sp,
                fontWeight = FontWeight.Bold,
                color      = White,
            )
            Text(
                text     = "s",
                fontSize = 16.sp,
                color    = White.copy(alpha = 0.7f),
            )
        }
    }
}
