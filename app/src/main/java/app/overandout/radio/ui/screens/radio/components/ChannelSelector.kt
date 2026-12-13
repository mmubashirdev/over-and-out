package app.overandout.radio.ui.screens.radio.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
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
import app.overandout.radio.ui.theme.BorderMid
import app.overandout.radio.ui.theme.SurfaceRaised
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

// Chassis dark recessed background for the selector bar
private val ChassisDark   = Color(0xFF1A1A1A)
private val ButtonFace    = Color(0xFF2E2E2E)
private val ButtonBorder  = Color(0xFF484848)

/**
 * Channel selector row matching the reference image:
 *
 *   ┌────────────────────────────────────────────────────┐
 *   │  [◀]       Channel 03  ▾        [▶]               │
 *   └────────────────────────────────────────────────────┘
 *
 * The outer bar has a dark recessed look. Arrow buttons are rounded pills.
 * The centre label is a wider rounded pill with a dropdown chevron.
 */
@Composable
fun ChannelSelector(
    channel: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(ChassisDark, RoundedCornerShape(10.dp))
            .border(1.dp, ButtonBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Row(
            modifier              = Modifier.fillMaxWidth(),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            // Left arrow pill
            SelectorArrowButton(
                iconRes     = R.drawable.ic_arrow_left,
                description = "Previous channel",
                onClick     = onDecrement,
            )

            // Centre channel label pill
            Box(
                modifier = Modifier
                    .background(ButtonFace, RoundedCornerShape(8.dp))
                    .border(1.dp, ButtonBorder, RoundedCornerShape(8.dp))
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text       = "Channel %02d".format(channel),
                        fontSize   = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        color      = TextPrimary,
                    )
                    Text(
                        text     = "  ▾",
                        fontSize = 14.sp,
                        color    = TextSecondary,
                    )
                }
            }

            // Right arrow pill
            SelectorArrowButton(
                iconRes     = R.drawable.ic_arrow_right,
                description = "Next channel",
                onClick     = onIncrement,
            )
        }
    }
}

@Composable
private fun SelectorArrowButton(
    iconRes: Int,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(width = 56.dp, height = 44.dp)
            .background(ButtonFace, RoundedCornerShape(8.dp))
            .border(1.dp, ButtonBorder, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter            = painterResource(iconRes),
            contentDescription = description,
            tint               = TextPrimary,
            modifier           = Modifier.size(22.dp),
        )
    }
}
