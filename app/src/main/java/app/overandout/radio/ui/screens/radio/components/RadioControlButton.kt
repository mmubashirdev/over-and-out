package app.overandout.radio.ui.screens.radio.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.radio.ui.theme.BorderMid
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.SurfaceRaised
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

/**
 * Square tactile button used for Scan, Lock, Monitor, Call, and Log.
 *
 * @param label   Text shown below the icon.
 * @param icon    Icon painter.
 * @param active  Whether the button is in an activated/toggled state.
 * @param onClick Click callback.
 */
@Composable
fun RadioControlButton(
    label: String,
    icon: Painter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
) {
    val borderColor = if (active) GreenPrimary else BorderMid
    val iconTint    = if (active) GreenPrimary else TextSecondary

    Column(
        modifier              = modifier
            .size(width = 68.dp, height = 64.dp)
            .background(SurfaceRaised, RoundedCornerShape(8.dp))
            .border(1.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment   = Alignment.CenterHorizontally,
        verticalArrangement   = Arrangement.Center,
    ) {
        Icon(
            painter            = icon,
            contentDescription = label,
            tint               = iconTint,
            modifier           = Modifier.size(22.dp),
        )
        Text(
            text       = label,
            fontSize   = 10.sp,
            fontWeight = FontWeight.Medium,
            color      = if (active) GreenPrimary else TextPrimary,
        )
    }
}
