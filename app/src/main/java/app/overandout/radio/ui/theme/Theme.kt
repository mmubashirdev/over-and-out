package app.overandout.radio.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val TacticalDarkColorScheme = darkColorScheme(
    primary            = GreenPrimary,
    onPrimary          = Black,
    primaryContainer   = GreenDark,
    onPrimaryContainer = GreenPrimary,
    secondary          = GreenDim,
    onSecondary        = Black,
    tertiary           = PeerBlue,
    onTertiary         = White,
    background         = Background,
    onBackground       = TextPrimary,
    surface            = SurfacePanel,
    onSurface          = TextPrimary,
    surfaceVariant     = SurfaceElevated,
    onSurfaceVariant   = TextSecondary,
    outline            = BorderMid,
    outlineVariant     = BorderSubtle,
    error              = AlertRed,
    onError            = White,
    errorContainer     = AlertRedSurface,
    onErrorContainer   = Color(0xFFFFB3AE),
)

@Composable
fun OverAndOutTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = TacticalDarkColorScheme,
        typography  = OverAndOutTypography,
        content     = content,
    )
}
