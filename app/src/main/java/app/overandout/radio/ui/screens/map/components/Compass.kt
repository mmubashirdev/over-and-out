package app.overandout.radio.ui.screens.map.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.awaitCancellation
import kotlin.math.abs

private const val MIN_CHANGE_DEGREES = 2f

/** Where the top of the phone points, in degrees from north; 0 while disabled. */
@Composable
fun rememberHeading(enabled: Boolean): State<Float> {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return produceState(0f, enabled, lifecycle) {
        if (!enabled) {
            value = 0f
            return@produceState
        }
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return@produceState
        val listener =
            object : SensorEventListener {
                private val matrix = FloatArray(9)
                private val angles = FloatArray(3)

                override fun onSensorChanged(event: SensorEvent) {
                    SensorManager.getRotationMatrixFromVector(matrix, event.values)
                    SensorManager.getOrientation(matrix, angles)
                    val degrees = Math.toDegrees(angles[0].toDouble()).toFloat()
                    if (abs(degrees - value) > MIN_CHANGE_DEGREES) value = degrees
                }

                override fun onAccuracyChanged(
                    sensor: Sensor,
                    accuracy: Int,
                ) = Unit
            }
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
            try {
                awaitCancellation()
            } finally {
                manager.unregisterListener(listener)
            }
        }
    }
}
