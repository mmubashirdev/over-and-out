package app.overandout.radio.ui.screens.mission.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.radio.ui.screens.mission.MissionProfile
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.SurfacePanel
import app.overandout.radio.ui.theme.SurfaceRaised
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

/**
 * A selectable mission profile card.
 *
 * Shows the profile's name, description, and a radio-button indicator.
 * When selected the card uses a green border and tinted background.
 */
@Composable
fun ProfileCard(
    profile: MissionProfile,
    isSelected: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (isSelected) GreenPrimary else Color.Transparent
    val backgroundColor = if (isSelected) GreenPrimary.copy(alpha = 0.08f) else SurfacePanel

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(backgroundColor, RoundedCornerShape(10.dp))
                .border(1.5.dp, borderColor, RoundedCornerShape(10.dp))
                .clickable(onClick = onSelect)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Avatar placeholder
        ProfileAvatar(name = profile.name, isSelected = isSelected)

        Spacer(Modifier.width(14.dp))

        // Name + description
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = profile.name,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = if (isSelected) GreenPrimary else TextPrimary,
            )
            Text(
                text = profile.description,
                fontSize = 12.sp,
                color = TextSecondary,
            )
        }

        // Radio button indicator
        RadioIndicator(isSelected = isSelected)
    }
}

@Composable
private fun ProfileAvatar(
    name: String,
    isSelected: Boolean,
) {
    Box(
        modifier =
            Modifier
                .size(42.dp)
                .background(
                    if (isSelected) GreenPrimary.copy(alpha = 0.15f) else SurfaceRaised,
                    CircleShape,
                ).border(1.dp, if (isSelected) GreenPrimary else Color.Transparent, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.take(1),
            color = if (isSelected) GreenPrimary else TextSecondary,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun RadioIndicator(isSelected: Boolean) {
    Box(
        modifier =
            Modifier
                .size(22.dp)
                .border(2.dp, if (isSelected) GreenPrimary else TextSecondary, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (isSelected) {
            Box(
                modifier =
                    Modifier
                        .size(12.dp)
                        .background(GreenPrimary, CircleShape),
            )
        }
    }
}
