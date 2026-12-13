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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.radio.R
import app.overandout.radio.ui.components.SignalBars
import app.overandout.radio.ui.theme.LcdBackground
import app.overandout.radio.ui.theme.LcdBorder
import app.overandout.radio.ui.theme.LcdText

/**
 * Photo-realistic green LCD panel matching the reference image.
 *
 * Layout:
 *   ┌──────────────────────────────────────────┐
 *   │  ▌▌▌▌▌  │   CH 03   │  🔒              │  ← top row with vertical dividers
 *   ├──────────────────────────────────────────┤  ← horizontal divider
 *   │           Listening...                   │  ← status text
 *   └──────────────────────────────────────────┘
 */
@Composable
fun LcdDisplay(
    channel: Int,
    signalLevel: Int,
    isLocked: Boolean,
    statusText: String,
    modifier: Modifier = Modifier,
) {
    val dividerColor = LcdText.copy(alpha = 0.35f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(LcdBackground, RoundedCornerShape(6.dp))
            .border(2.dp, LcdBorder, RoundedCornerShape(6.dp))
            .padding(0.dp),
    ) {
        Column {
            // ── Top row: signal | CH XX | lock ────────────────────────────
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        // Vertical divider after signal section
                        val x1 = size.width * 0.28f
                        drawLine(
                            color       = dividerColor,
                            start       = Offset(x1, 0f),
                            end         = Offset(x1, size.height),
                            strokeWidth = 1.5f,
                        )
                        // Vertical divider before lock section
                        val x2 = size.width * 0.72f
                        drawLine(
                            color       = dividerColor,
                            start       = Offset(x2, 0f),
                            end         = Offset(x2, size.height),
                            strokeWidth = 1.5f,
                        )
                    }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                // Signal bars — left third
                Box(
                    modifier         = Modifier.width(68.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    SignalBars(
                        level         = signalLevel,
                        maxBarHeight  = 22.dp,
                        activeColor   = LcdText,
                        inactiveColor = LcdText.copy(alpha = 0.20f),
                    )
                }

                // Channel number — centre third
                Text(
                    text          = "CH %02d".format(channel),
                    fontFamily    = FontFamily.Monospace,
                    fontWeight    = FontWeight.Bold,
                    fontSize      = 38.sp,
                    color         = LcdText,
                    letterSpacing = 2.sp,
                )

                // Lock icon — right third
                Box(
                    modifier         = Modifier.width(68.dp),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Icon(
                        painter            = painterResource(R.drawable.ic_lock),
                        contentDescription = if (isLocked) "Locked" else "Unlocked",
                        tint               = if (isLocked) LcdText else LcdText.copy(alpha = 0.30f),
                        modifier           = Modifier.size(26.dp),
                    )
                }
            }

            // ── Horizontal divider ────────────────────────────────────────
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(dividerColor),
            )

            // ── Status text row ───────────────────────────────────────────
            Box(
                modifier         = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text          = statusText,
                    fontFamily    = FontFamily.Monospace,
                    fontSize      = 15.sp,
                    color         = LcdText,
                    letterSpacing = 1.sp,
                )
            }
        }
    }
}
