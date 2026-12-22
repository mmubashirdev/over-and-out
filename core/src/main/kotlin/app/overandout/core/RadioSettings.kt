package app.overandout.core

/** How much synthesized channel hiss is let through. OPEN also hisses while idle. */
enum class SquelchLevel(
    val label: String,
    val noiseLevel: Double,
) {
    LOW("Low", 0.020),
    MEDIUM("Medium", 0.008),
    HIGH("High", 0.0),
    OPEN("Open", 0.014),
}

enum class AppTheme(
    val label: String,
) {
    TACTICAL_DARK("Tactical Dark"),
    NIGHT_RED("Night Red"),
}

/** Every user-adjustable radio setting. Persisted by the app module. */
data class RadioSettings(
    val callsign: String = "",
    val channel: Int = 1,
    val scanEnabled: Boolean = false,
    val scanList: Set<Int> = (1..MAX_CHANNEL).toSet(),
    val priorityChannel: Int = 1,
    val hangTimeSeconds: Int = 4,
    val totSeconds: Int = 60,
    val busyLockout: Boolean = true,
    val squelch: SquelchLevel = SquelchLevel.MEDIUM,
    val cueVolume: Float = 0.6f,
    val voiceFilter: Boolean = true,
    val silentMode: Boolean = false,
    val echoTest: Boolean = false,
    val theme: AppTheme = AppTheme.TACTICAL_DARK,
    val vibration: Boolean = true,
    val heartbeatMs: Long = 10_000L,
    val phoneRelay: Boolean = true,
    val wifiDirect: Boolean = false,
    val shareLocation: Boolean = false,
    val loraAddress: String? = null,
    val missionProfileId: String = "campus",
) {
    companion object {
        const val MAX_CHANNEL = 11
        const val MIN_CALLSIGN = 3
        const val MAX_CALLSIGN = 12
        val TOT_STEPS = listOf(30, 60, 90, 120)
        val HANG_RANGE = 1..10
        val HEARTBEAT_STEPS = listOf(10_000L, 30_000L, 60_000L, 0L)

        /** Keeps letters, digits, dash and space so a callsign is safe on the wire. */
        fun cleanCallsign(raw: String): String =
            raw
                .filter { (it.isLetterOrDigit() && it.code < ASCII_LIMIT) || it == '-' || it == ' ' }
                .trimStart()
                .take(MAX_CALLSIGN)

        fun isValidCallsign(value: String): Boolean = value.trim().length in MIN_CALLSIGN..MAX_CALLSIGN

        private const val ASCII_LIMIT = 128
    }
}

/** Presets that change several settings at once. */
enum class MissionPreset(
    val id: String,
    val title: String,
    val description: String,
    val features: List<String>,
    val apply: (RadioSettings) -> RadioSettings,
) {
    CAMPUS(
        "campus",
        "Campus Mode",
        "General communication",
        listOf("Single channel, no scanning", "60 s talk limit", "Busy lockout on"),
        {
            it.copy(
                scanEnabled = false,
                totSeconds = 60,
                busyLockout = true,
                squelch = SquelchLevel.MEDIUM,
                silentMode = false,
                heartbeatMs = 10_000L,
            )
        },
    ),
    SECURITY(
        "security",
        "Security Mode",
        "Scans every channel",
        listOf("Scans all channels", "Priority channel CH 01", "30 s talk limit"),
        {
            it.copy(
                scanEnabled = true,
                scanList = (1..RadioSettings.MAX_CHANNEL).toSet(),
                priorityChannel = 1,
                totSeconds = 30,
                busyLockout = true,
                squelch = SquelchLevel.HIGH,
                silentMode = false,
                heartbeatMs = 10_000L,
            )
        },
    ),
    EMERGENCY(
        "emergency",
        "Emergency Mode",
        "CH 01, loudest cues, long talk time",
        listOf("Tunes to CH 01", "120 s talk limit", "Busy lockout off", "Full cue volume"),
        {
            it.copy(
                channel = 1,
                scanEnabled = false,
                totSeconds = 120,
                busyLockout = false,
                cueVolume = 1f,
                vibration = true,
                silentMode = false,
                heartbeatMs = 10_000L,
            )
        },
    ),
    SILENT(
        "silent",
        "Silent Mode",
        "Vibration only",
        listOf("No sound from the speaker", "Vibrates on incoming traffic"),
        { it.copy(silentMode = true, vibration = true, scanEnabled = false) },
    ),
    ;

    fun applyTo(settings: RadioSettings): RadioSettings = apply(settings).copy(missionProfileId = id)

    companion object {
        fun byId(id: String): MissionPreset = entries.firstOrNull { it.id == id } ?: CAMPUS
    }
}
