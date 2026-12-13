package app.overandout.radio.ui.screens.radio.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.radio.R
import app.overandout.radio.ui.theme.BorderMid
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.SurfaceRaised
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

/**
 * Channel selector row: [<] [Channel\n03 ▾] [>]
 */
@Composable
fun ChannelSelector(
    channel: Int,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier              = modifier,
        verticalAlignment     = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        // Left arrow
        ArrowButton(
            iconRes     = R.drawable.ic_arrow_left,
            description = "Previous channel",
            onClick     = onDecrement,
        )

        Spacer(Modifier.width(12.dp))

        // Channel label block
        Box(
            modifier          = Modifier
                .width(100.dp)
                .background(SurfaceRaised, RoundedCornerShape(6.dp))
                .border(1.dp, BorderMid, RoundedCornerShape(6.dp))
                .padding(vertical = 8.dp, horizontal = 8.dp),
            contentAlignment  = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text       = "Channel",
                    fontSize   = 10.sp,
                    color      = TextSecondary,
                )
                Text(
                    text       = "%02d  ∨".format(channel),
                    fontSize   = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color      = TextPrimary,
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        // Right arrow
        ArrowButton(
            iconRes     = R.drawable.ic_arrow_right,
            description = "Next channel",
            onClick     = onIncrement,
        )
    }
}

@Composable
private fun ArrowButton(
    iconRes: Int,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        modifier         = Modifier
            .size(40.dp)
            .background(SurfaceRaised, CircleShape)
            .border(1.dp, BorderMid, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter            = painterResource(iconRes),
            contentDescription = description,
            tint               = GreenPrimary,
            modifier           = Modifier.size(20.dp),
        )
    }
}
