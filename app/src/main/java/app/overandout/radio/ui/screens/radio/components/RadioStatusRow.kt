package app.overandout.radio.ui.screens.radio.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.radio.R
import app.overandout.radio.ui.screens.radio.SquelchLevel
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

private val RowBackground  = Color(0xFF1E1E1E)
private val DividerColor   = Color(0xFF333333)

/**
 * Bottom status row matching the reference image exactly:
 *
 *   ┌──────────────┬──────────────┬──────────────────────┐
 *   │  ~ Squelch   │   ⏱ TOT    │  ✓ Busy Lockout      │
 *   │  Medium  ▾   │   60s   ▾   │  [toggle ━━●]        │
 *   └──────────────┴──────────────┴──────────────────────┘
 */
@Composable
fun RadioStatusRow(
    squelchLevel: SquelchLevel,
    totSeconds: Int,
    busyLockout: Boolean,
    onCycleSquelch: () -> Unit,
    onToggleBusyLockout: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(RowBackground, RoundedCornerShape(10.dp))
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment     = Alignment.CenterVertically,
    ) {
        // ── Squelch ───────────────────────────────────────────────────────
        StatusDropdownCell(
            icon     = painterResource(R.drawable.ic_waveform),
            label    = "Squelch",
            value    = "${squelchLevel.label}  ▾",
            onClick  = onCycleSquelch,
            modifier = Modifier.weight(1f),
        )

        VerticalDivider()

        // ── TOT ───────────────────────────────────────────────────────────
        StatusDropdownCell(
            icon     = painterResource(R.drawable.ic_scan),
            label    = "TOT",
            value    = "${totSeconds}s  ▾",
            onClick  = { /* future: TOT picker */ },
            modifier = Modifier.weight(1f),
        )

        VerticalDivider()

        // ── Busy Lockout ──────────────────────────────────────────────────
        Column(
            modifier            = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter            = painterResource(R.drawable.ic_scan),
                    contentDescription = null,
                    tint               = TextSecondary,
                    modifier           = Modifier
                        .height(14.dp)
                        .width(14.dp),
                )
                Text(
                    "  Busy Lockout",
                    fontSize = 11.sp,
                    color    = TextSecondary,
                )
            }
            Spacer(Modifier.height(4.dp))
            Switch(
                checked         = busyLockout,
                onCheckedChange = { onToggleBusyLockout() },
                colors          = SwitchDefaults.colors(
                    checkedThumbColor       = Color.White,
                    checkedTrackColor       = GreenPrimary,
                    uncheckedThumbColor     = Color.White,
                    uncheckedTrackColor     = Color(0xFF555555),
                    uncheckedBorderColor    = Color(0xFF555555),
                ),
            )
        }
    }
}

@Composable
private fun StatusDropdownCell(
    icon: androidx.compose.ui.graphics.painter.Painter,
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier            = modifier
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                painter            = icon,
                contentDescription = null,
                tint               = TextSecondary,
                modifier           = Modifier
                    .height(14.dp)
                    .width(14.dp),
            )
            Text(
                "  $label",
                fontSize = 11.sp,
                color    = TextSecondary,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text       = value,
            fontSize   = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color      = TextPrimary,
        )
    }
}

@Composable
private fun VerticalDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(44.dp)
            .background(DividerColor),
    )
}
