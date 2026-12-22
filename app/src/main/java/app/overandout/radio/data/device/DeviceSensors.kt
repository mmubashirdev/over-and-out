package app.overandout.radio.data.device

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Battery level in percent, or -1 until known. */
class BatteryMonitor(
    private val context: Context,
) {
    private val _percent = MutableStateFlow(-1)
    val percent: StateFlow<Int> = _percent.asStateFlow()

    private val receiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                ctx: Context,
                intent: Intent,
            ) = read(intent)
        }

    fun start() {
        val current =
            ContextCompat.registerReceiver(
                context,
                receiver,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ContextCompat.RECEIVER_EXPORTED,
            )
        current?.let(::read)
    }

    fun stop() {
        runCatching { context.unregisterReceiver(receiver) }
    }

    private fun read(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level >= 0 && scale > 0) _percent.value = level * 100 / scale
    }
}

/**
 * This phone's position from GPS and the network, without Google services.
 * Runs only while location sharing is on.
 */
class LocationTracker(
    private val context: Context,
) {
    private val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
    private var running = false

    private val _location = MutableStateFlow<Location?>(null)
    val location: StateFlow<Location?> = _location.asStateFlow()

    private val listener =
        object : LocationListener {
            override fun onLocationChanged(location: Location) = offer(location)

            override fun onProviderEnabled(provider: String) = Unit

            override fun onProviderDisabled(provider: String) = Unit

            // Called on Android 9 and older, where the interface has no default for it.
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(
                provider: String?,
                status: Int,
                extras: Bundle?,
            ) = Unit
        }

    @SuppressLint("MissingPermission")
    fun setEnabled(enabled: Boolean) {
        if (enabled == running) return
        if (!enabled) {
            running = false
            manager?.removeUpdates(listener)
            _location.value = null
            return
        }
        val source = manager
        if (source == null || !hasPermission()) return
        running = true
        listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER).forEach { provider ->
            runCatching {
                source.getLastKnownLocation(provider)?.takeIf { it.isFresh() }?.let(::offer)
                source.requestLocationUpdates(provider, UPDATE_MS, 0f, listener, Looper.getMainLooper())
            }
        }
    }

    fun hasPermission(): Boolean =
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).any {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }

    private fun offer(candidate: Location) {
        val current = _location.value
        val better = current == null || !current.isFresh() || candidate.accuracy <= current.accuracy * ACCURACY_SLACK
        if (better) _location.value = candidate
    }

    private fun Location.isFresh() = System.currentTimeMillis() - time < FRESH_MS

    private companion object {
        const val UPDATE_MS = 3_000L
        const val FRESH_MS = 60_000L
        const val ACCURACY_SLACK = 2f
    }
}

/** Vibration patterns that mirror the radio cues. */
class Haptics(
    context: Context,
) {
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

    @Volatile var enabled = true

    fun tick() = play(longArrayOf(0, 35))

    fun incoming() = play(longArrayOf(0, 60, 60, 60))

    fun refused() = play(longArrayOf(0, 90, 60, 90))

    fun call() = play(longArrayOf(0, 250, 120, 250, 120, 250))

    fun emergency() = play(longArrayOf(0, 600, 200, 600, 200, 600))

    private fun play(pattern: LongArray) {
        if (enabled) runCatching { vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1)) }
    }
}
