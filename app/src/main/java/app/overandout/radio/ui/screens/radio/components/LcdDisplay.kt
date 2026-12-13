package app.overandout.radio.ui.screens.radio.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.radio.R
import app.overandout.radio.ui.components.SignalBars
import app.overandout.radio.ui.theme.GreenIndicator
import app.overandout.radio.ui.theme.LcdBackground
import app.overandout.radio.ui.theme.LcdBorder
import app.overandout.radio.ui.theme.LcdText

/**
 * The green LCD display panel showing channel number, name, signal, and lock.
 */
@Composable
fun LcdDisplay(
    channel: Int,
    channelName: String,
    signalLevel: Int,
    isLocked: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(LcdBackground, RoundedCornerShape(8.dp))
            .border(2.dp, LcdBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Top row: signal bars | channel display | lock
            Row(
                modifier              = Modifier.fillMaxWidth(),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                SignalBars(
                    level         = signalLevel,
                    maxBarHeight  = 20.dp,
                    activeColor   = LcdText,
                    inactiveColor = LcdText.copy(alpha = 0.25f),
                )

                // Large channel number
                Text(
                    text       = "CH %02d".format(channel),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize   = 40.sp,
                    color      = LcdText,
                    letterSpacing = 2.sp,
                )

                // Lock icon or empty placeholder to keep layout symmetric
                if (isLocked) {
                    Icon(
                        painter            = painterResource(R.drawable.ic_lock),
                        contentDescription = "Locked",
                        tint               = LcdText,
                        modifier           = Modifier.size(22.dp),
                    )
                } else {
                    Spacer(Modifier.width(22.dp))
                }
            }

            Spacer(Modifier.height(6.dp))

            // Channel name row
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painter            = painterResource(R.drawable.ic_nav_peers),
                    contentDescription = null,
                    tint               = LcdText.copy(alpha = 0.8f),
                    modifier           = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text       = channelName,
                    fontFamily = FontFamily.Monospace,
                    fontSize   = 14.sp,
                    color      = LcdText,
                    letterSpacing = 1.sp,
                )
            }
        }
    }
}
