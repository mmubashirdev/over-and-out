package app.overandout.radio.ui.screens.diagnostics.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.radio.ui.theme.SurfaceRaised
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

/**
 * A small chip showing a metric value and its label.
 * Used for Packet Loss, Jitter, and Latency.
 */
@Composable
fun MetricChip(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier            = modifier
            .background(SurfaceRaised, RoundedCornerShape(8.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text       = value,
            fontWeight = FontWeight.Bold,
            fontSize   = 16.sp,
            color      = TextPrimary,
        )
        Text(
            text     = label,
            fontSize = 11.sp,
            color    = TextSecondary,
        )
    }
}
