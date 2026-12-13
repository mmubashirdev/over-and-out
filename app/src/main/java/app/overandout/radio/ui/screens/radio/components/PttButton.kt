package app.overandout.radio.ui.screens.radio.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.radio.R
import app.overandout.radio.ui.theme.GreenDark
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.GreenPTT
import app.overandout.radio.ui.theme.White

/**
 * The large circular push-to-talk button with a glowing ring and press animation.
 *
 * Uses [pointerInput] with [detectTapGestures] to distinguish press-down from
 * release, so the ViewModel can track transmitting state precisely.
 */
@Composable
fun PttButton(
    isActive: Boolean,
    onPttDown: () -> Unit,
    onPttUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ringColor by animateColorAsState(
        targetValue  = if (isActive) GreenPrimary else GreenDark,
        animationSpec = tween(150),
        label        = "pttRing",
    )
    val faceColor by animateColorAsState(
        targetValue  = if (isActive) GreenPrimary else GreenPTT,
        animationSpec = tween(150),
        label        = "pttFace",
    )
    val scale by animateFloatAsState(
        targetValue  = if (isActive) 0.93f else 1f,
        animationSpec = tween(100),
        label        = "pttScale",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier         = modifier
            .size(140.dp)
            .scale(scale)
            // Shadow must come BEFORE clip/background so it renders outside the shape
            .shadow(if (isActive) 24.dp else 8.dp, CircleShape, clip = false)
            .border(6.dp, ringColor, CircleShape)
            .background(
                brush = Brush.radialGradient(
                    colors = listOf(faceColor, GreenDark),
                ),
                shape = CircleShape,
            )
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = {
                        onPttDown()
                        tryAwaitRelease()
                        onPttUp()
                    },
                )
            },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                painter            = painterResource(R.drawable.ic_mic),
                contentDescription = "Push to talk",
                tint               = White,
                modifier           = Modifier.size(36.dp),
            )
            Text(
                text       = "PUSH TO TALK",
                fontSize   = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                color      = White,
                letterSpacing = 1.sp,
                textAlign  = TextAlign.Center,
            )
        }
    }
}
