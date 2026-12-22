package app.overandout.radio.ui.components

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics

/**
 * Push-to-talk: [onDown] when pressed, [onUp] when released. The release is
 * reported even if the button disappears while held, so the microphone can
 * never stay open.
 */
fun Modifier.holdToTalk(
    onDown: () -> Unit,
    onUp: () -> Unit,
): Modifier =
    composed {
        val down by rememberUpdatedState(onDown)
        val up by rememberUpdatedState(onUp)
        semantics {
            role = Role.Button
            contentDescription = "Push to talk"
        }.pointerInput(Unit) {
            detectTapGestures(
                onPress = {
                    down()
                    try {
                        tryAwaitRelease()
                    } finally {
                        up()
                    }
                },
            )
        }
    }
