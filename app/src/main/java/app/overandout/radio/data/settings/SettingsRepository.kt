package app.overandout.radio.data.settings

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.overandout.core.RadioSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.IOException
import java.util.Locale
import java.util.UUID

private val Context.radioStore by preferencesDataStore("radio_settings")

/**
 * Keeps [RadioSettings] in memory for instant reads and saves each change to
 * DataStore. One instance per process, so every part of the app agrees.
 */
class SettingsRepository private constructor(
    context: Context,
) {
    private val store = context.applicationContext.radioStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state: MutableStateFlow<RadioSettings>

    /** Random per installation, stable across restarts. */
    val deviceId: String

    val state: StateFlow<RadioSettings>

    init {
        // A few milliseconds once per process; everything downstream needs these values.
        val saved = runBlocking(Dispatchers.IO) { runCatching { store.data.first() }.getOrNull() }
        deviceId = saved?.get(Keys.DEVICE_ID) ?: newDeviceId()
        _state = MutableStateFlow(saved?.let(::read) ?: RadioSettings())
        state = _state.asStateFlow()
        scope.launch {
            if (saved?.get(Keys.DEVICE_ID) == null) save { it[Keys.DEVICE_ID] = deviceId }
            state.drop(1).collect { value -> save { write(it, value) } }
        }
    }

    fun update(change: (RadioSettings) -> RadioSettings) = _state.update(change)

    private suspend fun save(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        try {
            store.edit { block(it) }
        } catch (e: IOException) {
            Log.w("SettingsRepository", "Settings not saved: ${e.message}")
        }
    }

    private fun newDeviceId() =
        UUID
            .randomUUID()
            .toString()
            .take(DEVICE_ID_LENGTH)
            .uppercase(Locale.ROOT)

    private fun read(p: Preferences): RadioSettings {
        val d = RadioSettings()
        return RadioSettings(
            callsign = p[Keys.CALLSIGN] ?: d.callsign,
            channel = (p[Keys.CHANNEL] ?: d.channel).coerceIn(1, RadioSettings.MAX_CHANNEL),
            scanEnabled = p[Keys.SCAN] ?: d.scanEnabled,
            scanList =
                p[Keys.SCAN_LIST]
                    ?.split(',')
                    ?.mapNotNull { it.toIntOrNull() }
                    ?.toSet() ?: d.scanList,
            priorityChannel = p[Keys.PRIORITY] ?: d.priorityChannel,
            hangTimeSeconds = p[Keys.HANG] ?: d.hangTimeSeconds,
            totSeconds = p[Keys.TOT] ?: d.totSeconds,
            busyLockout = p[Keys.LOCKOUT] ?: d.busyLockout,
            squelch = enumOr(p[Keys.SQUELCH], d.squelch),
            cueVolume = p[Keys.CUE_VOLUME] ?: d.cueVolume,
            voiceFilter = p[Keys.VOICE_FILTER] ?: d.voiceFilter,
            silentMode = p[Keys.SILENT] ?: d.silentMode,
            echoTest = p[Keys.ECHO] ?: d.echoTest,
            theme = enumOr(p[Keys.THEME], d.theme),
            vibration = p[Keys.VIBRATION] ?: d.vibration,
            heartbeatMs = p[Keys.HEARTBEAT] ?: d.heartbeatMs,
            phoneRelay = p[Keys.RELAY] ?: d.phoneRelay,
            wifiDirect = p[Keys.WIFI_DIRECT] ?: d.wifiDirect,
            shareLocation = p[Keys.LOCATION] ?: d.shareLocation,
            loraAddress = p[Keys.LORA]?.ifBlank { null },
            missionProfileId = p[Keys.MISSION] ?: d.missionProfileId,
        )
    }

    private fun write(
        p: androidx.datastore.preferences.core.MutablePreferences,
        s: RadioSettings,
    ) {
        p[Keys.CALLSIGN] = s.callsign
        p[Keys.CHANNEL] = s.channel
        p[Keys.SCAN] = s.scanEnabled
        p[Keys.SCAN_LIST] = s.scanList.joinToString(",")
        p[Keys.PRIORITY] = s.priorityChannel
        p[Keys.HANG] = s.hangTimeSeconds
        p[Keys.TOT] = s.totSeconds
        p[Keys.LOCKOUT] = s.busyLockout
        p[Keys.SQUELCH] = s.squelch.name
        p[Keys.CUE_VOLUME] = s.cueVolume
        p[Keys.VOICE_FILTER] = s.voiceFilter
        p[Keys.SILENT] = s.silentMode
        p[Keys.ECHO] = s.echoTest
        p[Keys.THEME] = s.theme.name
        p[Keys.VIBRATION] = s.vibration
        p[Keys.HEARTBEAT] = s.heartbeatMs
        p[Keys.RELAY] = s.phoneRelay
        p[Keys.WIFI_DIRECT] = s.wifiDirect
        p[Keys.LOCATION] = s.shareLocation
        p[Keys.LORA] = s.loraAddress.orEmpty()
        p[Keys.MISSION] = s.missionProfileId
    }

    private inline fun <reified T : Enum<T>> enumOr(
        name: String?,
        fallback: T,
    ): T = enumValues<T>().firstOrNull { it.name == name } ?: fallback

    private object Keys {
        val DEVICE_ID = stringPreferencesKey("device_id")
        val CALLSIGN = stringPreferencesKey("callsign")
        val CHANNEL = intPreferencesKey("channel")
        val SCAN = booleanPreferencesKey("scan")
        val SCAN_LIST = stringPreferencesKey("scan_list")
        val PRIORITY = intPreferencesKey("priority_channel")
        val HANG = intPreferencesKey("hang_seconds")
        val TOT = intPreferencesKey("tot_seconds")
        val LOCKOUT = booleanPreferencesKey("busy_lockout")
        val SQUELCH = stringPreferencesKey("squelch")
        val CUE_VOLUME = floatPreferencesKey("cue_volume")
        val VOICE_FILTER = booleanPreferencesKey("voice_filter")
        val SILENT = booleanPreferencesKey("silent")
        val ECHO = booleanPreferencesKey("echo_test")
        val THEME = stringPreferencesKey("theme")
        val VIBRATION = booleanPreferencesKey("vibration")
        val HEARTBEAT = longPreferencesKey("heartbeat_ms")
        val RELAY = booleanPreferencesKey("phone_relay")
        val WIFI_DIRECT = booleanPreferencesKey("wifi_direct")
        val LOCATION = booleanPreferencesKey("share_location")
        val LORA = stringPreferencesKey("lora_address")
        val MISSION = stringPreferencesKey("mission_profile")
    }

    companion object {
        private const val DEVICE_ID_LENGTH = 8

        @Volatile private var instance: SettingsRepository? = null

        fun get(context: Context): SettingsRepository =
            instance ?: synchronized(this) { instance ?: SettingsRepository(context).also { instance = it } }
    }
}
