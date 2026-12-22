package app.overandout.radio.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import app.overandout.core.AppTheme

/** The colours that differ between themes. */
internal class Palette(
    val primary: Color,
    val dim: Color,
    val indicator: Color,
    val dark: Color,
    val lcdBackground: Color,
    val lcdText: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val peer: Color,
)

private val TacticalPalette =
    Palette(
        primary = Color(0xFF39FF14),
        dim = Color(0xFF4CAF50),
        indicator = Color(0xFF00C853),
        dark = Color(0xFF1B5E20),
        lcdBackground = Color(0xFF9CB867),
        lcdText = Color(0xFF1A2B00),
        textPrimary = Color(0xFFEEEEEE),
        textSecondary = Color(0xFF9E9E9E),
        peer = Color(0xFF2196F3),
    )

/** Red only, so the screen does not spoil night vision. */
private val NightRedPalette =
    Palette(
        primary = Color(0xFFFF4438),
        dim = Color(0xFFC62828),
        indicator = Color(0xFFFF5349),
        dark = Color(0xFF5C1010),
        lcdBackground = Color(0xFF4A0D0A),
        lcdText = Color(0xFFFF8A80),
        textPrimary = Color(0xFFFFB3AB),
        textSecondary = Color(0xFFC0726B),
        peer = Color(0xFFFF8A65),
    )

internal var palette by mutableStateOf(TacticalPalette)
    private set

internal fun selectPalette(theme: AppTheme) {
    palette =
        when (theme) {
            AppTheme.TACTICAL_DARK -> TacticalPalette
            AppTheme.NIGHT_RED -> NightRedPalette
        }
}

// ── Background family ───────────────────────────────────────────────────────
val Background = Color(0xFF0D0D0D) // near-black body
val SurfacePanel = Color(0xFF1A1A1A) // card / panel surface
val SurfaceElevated = Color(0xFF232323) // slightly lifted surface
val SurfaceRaised = Color(0xFF2C2C2C) // button faces

// ── Accent (green, or red in the night theme) ───────────────────────────────
val GreenPrimary: Color get() = palette.primary
val GreenDim: Color get() = palette.dim
val GreenIndicator: Color get() = palette.indicator
val GreenDark: Color get() = palette.dark

// ── LCD display ─────────────────────────────────────────────────────────────
val LcdBackground: Color get() = palette.lcdBackground
val LcdText: Color get() = palette.lcdText
val LcdBorder: Color get() = palette.lcdText.copy(alpha = 0.5f)

// ── Emergency / alert red ───────────────────────────────────────────────────
val AlertRed = Color(0xFFFF5449)
val AlertRedDark = Color(0xFF8B0000)
val AlertRedSurface = Color(0xFF3D0000)

// ── Text ────────────────────────────────────────────────────────────────────
val TextPrimary: Color get() = palette.textPrimary
val TextSecondary: Color get() = palette.textSecondary
val TextDisabled = Color(0xFF555555)

// ── Border / divider ────────────────────────────────────────────────────────
val BorderSubtle = Color(0xFF2E2E2E)
val BorderMid = Color(0xFF3A3A3A)

// ── Peer / map colours ──────────────────────────────────────────────────────
val PeerBlue: Color get() = palette.peer
val RangeRingGreen: Color get() = palette.primary.copy(alpha = 0.3f)

// ── Utility ─────────────────────────────────────────────────────────────────
val White = Color(0xFFFFFFFF)
val Black = Color(0xFF000000)
