package app.overandout.radio.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.overandout.radio.ui.theme.GreenIndicator
import app.overandout.radio.ui.theme.SurfaceRaised

/**
 * Reusable signal-strength bar component (1–5 bars).
 *
 * @param level     Number of filled bars (0–5).
 * @param maxBars   Total bar count (default 5).
 * @param barWidth  Width of each bar.
 * @param activeColor Colour of filled bars.
 * @param inactiveColor Colour of empty bars.
 */
@Composable
fun SignalBars(
    level: Int,
    modifier: Modifier = Modifier,
    maxBars: Int = 5,
    barWidth: Dp = 4.dp,
    gap: Dp = 2.dp,
    maxBarHeight: Dp = 16.dp,
    activeColor: Color = GreenIndicator,
    inactiveColor: Color = SurfaceRaised,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.Bottom,
    ) {
        for (i in 1..maxBars) {
            val barHeight = maxBarHeight * (i.toFloat() / maxBars)
            Box(
                modifier =
                    Modifier
                        .width(barWidth)
                        .height(barHeight)
                        .background(
                            color = if (i <= level) activeColor else inactiveColor,
                            shape = RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp),
                        ),
            )
        }
    }
}
