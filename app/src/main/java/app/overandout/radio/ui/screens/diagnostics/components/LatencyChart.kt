package app.overandout.radio.ui.screens.diagnostics.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.SurfacePanel

/**
 * A simple sparkline chart for latency samples.
 *
 * @param samples  List of latency values (ms). Min/max are computed internally.
 * @param lineColor Stroke colour for the line.
 */
@Composable
fun LatencyChart(
    samples: List<Float>,
    modifier: Modifier = Modifier,
    lineColor: Color = GreenPrimary,
) {
    if (samples.size < 2) return

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(100.dp)
                .background(SurfacePanel, RoundedCornerShape(8.dp))
                .padding(horizontal = 8.dp, vertical = 8.dp),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minVal = samples.min()
            val maxVal = samples.max()
            val range = (maxVal - minVal).coerceAtLeast(1f)
            val step = size.width / (samples.size - 1).toFloat()

            val path = Path()
            samples.forEachIndexed { index, value ->
                val x = index * step
                val y = size.height - ((value - minVal) / range) * size.height
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }

            // Fill under the line
            val fillPath =
                Path().apply {
                    addPath(path)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
            drawPath(fillPath, color = lineColor.copy(alpha = 0.12f))

            // Line
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round),
            )

            // Dots at each sample
            samples.forEachIndexed { index, value ->
                val x = index * step
                val y = size.height - ((value - minVal) / range) * size.height
                drawCircle(color = lineColor, radius = 2.dp.toPx(), center = Offset(x, y))
            }
        }
    }
}
