package app.overandout.radio.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.radio.ui.theme.BorderSubtle
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.SurfaceRaised
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

/**
 * A single settings row that can render one of three trailing widgets:
 *  - [SettingsTrailing.Toggle]  – a Switch (boolean setting)
 *  - [SettingsTrailing.Value]   – a text value + chevron (navigable setting)
 *  - [SettingsTrailing.None]    – no trailing widget
 */
sealed interface SettingsTrailing {
    data class Toggle(
        val checked: Boolean,
        val onCheckedChange: (Boolean) -> Unit,
    ) : SettingsTrailing

    data class Value(
        val text: String,
        val onClick: () -> Unit = {},
    ) : SettingsTrailing

    data object None : SettingsTrailing
}

@Composable
fun SettingsRow(
    label: String,
    trailing: SettingsTrailing,
    modifier: Modifier = Modifier,
    showDivider: Boolean = true,
) {
    val clickModifier =
        when (trailing) {
            is SettingsTrailing.Value -> Modifier.clickable { trailing.onClick() }
            is SettingsTrailing.Toggle -> Modifier
            is SettingsTrailing.None -> Modifier
        }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .then(clickModifier)
                .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 14.sp,
            color = TextPrimary,
        )

        when (trailing) {
            is SettingsTrailing.Toggle ->
                Switch(
                    checked = trailing.checked,
                    onCheckedChange = trailing.onCheckedChange,
                    colors =
                        SwitchDefaults.colors(
                            checkedThumbColor = app.overandout.radio.ui.theme.Black,
                            checkedTrackColor = GreenPrimary,
                            uncheckedThumbColor = TextSecondary,
                            uncheckedTrackColor = SurfaceRaised,
                        ),
                )
            is SettingsTrailing.Value ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(trailing.text, fontSize = 14.sp, color = TextSecondary)
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = TextSecondary,
                    )
                }
            is SettingsTrailing.None -> Unit
        }
    }

    if (showDivider) {
        HorizontalDivider(color = BorderSubtle, thickness = 0.5.dp)
    }
}
