package app.overandout.radio.ui.screens.radio.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.overandout.radio.R
import app.overandout.radio.ui.theme.GreenPrimary
import app.overandout.radio.ui.theme.White

// PTT-specific colours matching the reference
private val PttRingIdle    = Color(0xFF39FF14)   // bright neon green ring
private val PttRingActive  = Color(0xFF80FF50)
private val PttFace        = Color(0xFF1C1C1C)   // very dark button face
private val PttFaceActive  = Color(0xFF252525)
private val PttRingOuter   = Color(0xFF2A2A2A)   // thick dark outer ring
private val PttRingGlow    = Color(0x6639FF14)   // translucent glow halo

/**
 * Large circular PTT button matching the reference image:
 * - Dark outer thick ring
 * - Neon green glowing inner ring
 * - Dark concave button face
 * - White mic icon + "PUSH TO TALK" label
 * - Press = scale down + ring brightens
 */
@Composable
fun PttButton(
    isActive: Boolean,
    onPttDown: () -> Unit,
    onPttUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ringColor by animateColorAsState(
        targetValue   = if (isActive) PttRingActive else PttRingIdle,
        animationSpec = tween(120),
        label         = "pttRing",
    )
    val scale by animateFloatAsState(
        targetValue   = if (isActive) 0.94f else 1f,
        animationSpec = tween(100),
        label         = "pttScale",
    )

    // Outer dark ring (recessed chassis look)
    Box(
        contentAlignment = Alignment.Center,
        modifier         = modifier
            .size(164.dp)
            .scale(scale)
            .shadow(
                elevation = if (isActive) 32.dp else 12.dp,
                shape     = CircleShape,
                clip      = false,
                ambientColor   = PttRingGlow,
                spotColor      = PttRingGlow,
            )
            .background(PttRingOuter, CircleShape),
    ) {
        // Green glowing ring layer
        Box(
            contentAlignment = Alignment.Center,
            modifier         = Modifier
                .size(152.dp)
                .border(5.dp, ringColor, CircleShape)
                .background(PttFace, CircleShape)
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
                    modifier           = Modifier.size(42.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text          = "PUSH TO TALK",
                    fontSize      = 10.sp,
                    fontWeight    = FontWeight.ExtraBold,
                    color         = White,
                    letterSpacing = 1.5.sp,
                    textAlign     = TextAlign.Center,
                )
            }
        }
    }
}
