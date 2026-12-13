package app.overandout.radio.ui.screens.radio.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

// Tactile button colours matching the reference dark chassis
private val ButtonFace     = Color(0xFF252525)
private val ButtonBorder   = Color(0xFF404040)
private val ButtonBorderHi = Color(0xFF606060)   // top highlight edge

/**
 * Square tactile control button matching the reference image.
 * Used for Scan (top-left), Call (top-right), Lock (bottom-left), Log (bottom-right).
 *
 * @param label   Text below the icon.
 * @param icon    Icon painter.
 * @param active  Toggled/active state — highlights icon and border in green.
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
    val borderColor = if (active) GreenPrimary else ButtonBorder
    val iconTint    = if (active) GreenPrimary else TextSecondary
    val labelColor  = if (active) GreenPrimary else TextPrimary

    Column(
        modifier = modifier
            .size(72.dp)
            .shadow(4.dp, RoundedCornerShape(10.dp))
            .background(ButtonFace, RoundedCornerShape(10.dp))
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter            = icon,
            contentDescription = label,
            tint               = iconTint,
            modifier           = Modifier.size(26.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text       = label,
            fontSize   = 11.sp,
            fontWeight = FontWeight.Medium,
            color      = labelColor,
        )
    }
}
