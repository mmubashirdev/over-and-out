package app.overandout.radio.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.overandout.core.AppTheme

private fun currentColorScheme(): ColorScheme =
    darkColorScheme(
        primary = GreenPrimary,
        onPrimary = Black,
        primaryContainer = GreenDark,
        onPrimaryContainer = GreenPrimary,
        secondary = GreenDim,
        onSecondary = Black,
        tertiary = PeerBlue,
        onTertiary = White,
        background = Background,
        onBackground = TextPrimary,
        surface = SurfacePanel,
        onSurface = TextPrimary,
        surfaceVariant = SurfaceElevated,
        onSurfaceVariant = TextSecondary,
        outline = BorderMid,
        outlineVariant = BorderSubtle,
        error = AlertRed,
        onError = White,
        errorContainer = AlertRedSurface,
        onErrorContainer = Color(0xFFFFB3AE),
    )

@Composable
fun OverAndOutTheme(
    theme: AppTheme = AppTheme.TACTICAL_DARK,
    content: @Composable () -> Unit,
) {
    selectPalette(theme)
    MaterialTheme(
        colorScheme = currentColorScheme(),
        typography = overAndOutTypography(),
        content = content,
    )
}
