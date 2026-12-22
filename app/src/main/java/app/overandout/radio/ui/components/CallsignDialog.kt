package app.overandout.radio.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.core.RadioSettings
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.SurfacePanel
import app.overandout.radio.ui.theme.TextPrimary
import app.overandout.radio.ui.theme.TextSecondary

/** Asks for the name other people see. */
@Composable
fun CallsignDialog(
    initial: String,
    dismissLabel: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by rememberSaveable { mutableStateOf(initial) }
    val valid = RadioSettings.isValidCallsign(value)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfacePanel,
        title = { Text("Your callsign", color = TextPrimary) },
        text = {
            Column {
                Text(
                    "Others see this name when you talk. " +
                        "${RadioSettings.MIN_CALLSIGN} to ${RadioSettings.MAX_CALLSIGN} letters, digits, spaces or dashes.",
                    color = TextSecondary,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = RadioSettings.cleanCallsign(it) },
                    label = { Text("Callsign", color = TextSecondary) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(value.trim()) }, enabled = valid) {
                Text("Save", color = if (valid) GreenPrimary else TextSecondary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(dismissLabel, color = TextSecondary) }
        },
    )
}
