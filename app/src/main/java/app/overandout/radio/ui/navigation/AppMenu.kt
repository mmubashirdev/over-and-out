package app.overandout.radio.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.painterResource
import app.overandout.radio.R
import app.overandout.radio.ui.theme.AlertRed
import app.overandout.radio.ui.theme.SurfaceElevated
import app.overandout.radio.ui.theme.TextPrimary

private val menuItems =
    listOf(
        "Mission Profiles" to Screen.MissionProfiles,
        "Session Log" to Screen.SessionLog,
        "Diagnostics" to Screen.Diagnostics,
        "Settings" to Screen.Settings,
    )

/** The menu icon shown on the main tabs. */
@Composable
fun AppMenu(
    onOpen: (Screen) -> Unit,
    onEmergency: () -> Unit,
    onExit: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val close = { action: () -> Unit ->
        expanded = false
        action()
    }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.ic_menu), "Menu", tint = TextPrimary)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, containerColor = SurfaceElevated) {
            menuItems.forEach { (label, screen) ->
                DropdownMenuItem(text = { Text(label, color = TextPrimary) }, onClick = { close { onOpen(screen) } })
            }
            DropdownMenuItem(text = { Text("Emergency Alert", color = AlertRed) }, onClick = { close(onEmergency) })
            DropdownMenuItem(text = { Text("Turn Radio Off", color = TextPrimary) }, onClick = { close(onExit) })
        }
    }
}
