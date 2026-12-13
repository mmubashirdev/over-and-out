package app.overandout.radio.ui.screens.radio.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.radio.ui.screens.radio.SquelchLevel
import app.overandout.radio.ui.theme.BorderMid
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.SurfaceRaised
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

/**
 * The bottom control strip showing Squelch / TOT / Busy-Lockout.
 */
@Composable
fun RadioStatusRow(
    squelchLevel: SquelchLevel,
    totSeconds: Int,
    busyLockout: Boolean,
    onCycleSquelch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier              = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment     = Alignment.CenterVertically,
    ) {
        StatusChip(
            topLabel    = "~ Squelch",
            valueLabel  = "${squelchLevel.label} ∨",
            onClick     = onCycleSquelch,
            modifier    = Modifier.weight(1f),
        )
        StatusChip(
            topLabel    = "⏱ TOT",
            valueLabel  = "${totSeconds}s",
            onClick     = {},
            modifier    = Modifier.weight(1f),
        )
        StatusChip(
            topLabel    = "Busy Lockout",
            valueLabel  = if (busyLockout) "ON" else "OFF",
            onClick     = {},
            modifier    = Modifier.weight(1f),
        )
    }
}

@Composable
private fun StatusChip(
    topLabel: String,
    valueLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier            = modifier
            .background(SurfaceRaised, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(topLabel,    fontSize = 10.sp, color = TextSecondary)
        Text(
            text       = valueLabel,
            fontSize   = 12.sp,
            fontWeight = FontWeight.Bold,
            color      = GreenPrimary,
        )
    }
}
