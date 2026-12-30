package app.matthieu.cairngps.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.core.content.getSystemService
import app.matthieu.cairngps.demo.DemoGpsSource
import app.matthieu.cairngps.demo.DemoMode
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emptyFlow

/**
 * A single compass reading derived from the device's orientation sensors.
 *
 * @property azimuthMagneticDegrees Heading of the top of the device relative to *magnetic* north,
 *                                  clockwise, normalized to 0..360. The declination toward true
 *                                  north is applied downstream since it depends on GPS position.
 * @property accuracy One of the `SensorManager.SENSOR_STATUS_*` constants. Low values
 *                    (`SENSOR_STATUS_UNRELIABLE`, `SENSOR_STATUS_ACCURACY_LOW`) mean the
 *                    magnetometer needs the figure-of-eight calibration gesture.
 */
data class CompassReading(
    val azimuthMagneticDegrees: Float,
    val accuracy: Int,
)

/**
 * Single source of truth for compass heading, wrapping [SensorManager].
 *
 * Prefers [Sensor.TYPE_ROTATION_VECTOR]: it is already gravity-compensated and tilt-corrected by the
 * platform sensor-fusion, so it is the most stable source. Devices without a gyroscope often don't
 * expose it, so this falls back to [Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR] (optional for
 * manufacturers), then to combining the raw accelerometer and magnetometer.
 */
class CompassRepository internal constructor(context: Context, private val demo: DemoGpsSource?) {

    constructor(context: Context) : this(
        context,
        // Screenshot/screencast demo mode (debug builds only): the heading follows the simulated
        // walk instead of the magnetometer, so the dial and the position on screen agree. See DemoMode.
        demo = if (DemoMode.isEnabled) DemoGpsSource() else null,
    )

    private val sensorManager: SensorManager =
        requireNotNull(context.applicationContext.getSystemService()) {
            "SensorManager service is unavailable on this device"
        }

    private val rotationVectorSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)

    private val accelerometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val magnetometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

    /** Whether this device has any sensor combination a heading can be derived from. */
    val isSensorAvailable: Boolean
        get() = demo != null ||
            rotationVectorSensor != null ||
            (accelerometer != null && magnetometer != null)

    /**
     * Cold [Flow] of compass readings. A listener is registered per collector and unregistered
     * automatically when collection stops, so listening follows the collector's lifecycle
     * (typically ON_START → ON_STOP). Emits nothing if [isSensorAvailable] is false.
     */
    fun headingUpdates(): Flow<CompassReading> {
        if (demo != null) return demo.headingUpdates()
        if (rotationVectorSensor != null) return rotationVectorUpdates(rotationVectorSensor)
        if (accelerometer != null && magnetometer != null) {
            return accelerometerMagnetometerUpdates(accelerometer, magnetometer)
        }
        return emptyFlow()
    }

    private fun rotationVectorUpdates(sensor: Sensor): Flow<CompassReading> = callbackFlow {
        // Reused across callbacks to avoid allocating on every sensor event.
        val rotationMatrix = FloatArray(9)
        val orientation = FloatArray(3)

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                trySend(CompassReading(azimuthDegrees(rotationMatrix, orientation), event.accuracy))
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
                // Accuracy is also carried on every SensorEvent, so nothing to do here.
            }
        }

        // SENSOR_DELAY_UI (~60 ms) is smooth enough for a compass while staying easy on the
        // battery; the low-pass filter in the ViewModel removes the remaining jitter.
        sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)

        awaitClose { sensorManager.unregisterListener(listener) }
    }
        // Keep only the latest reading if a slow collector falls behind.
        .conflate()

    private fun accelerometerMagnetometerUpdates(
        accelerometer: Sensor,
        magnetometer: Sensor,
    ): Flow<CompassReading> = callbackFlow {
        val rotationMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        var hasGravity = false
        var hasGeomagnetic = false

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    smooth(event.values, gravity, seeded = hasGravity)
                    hasGravity = true
                    return
                }
                smooth(event.values, geomagnetic, seeded = hasGeomagnetic)
                hasGeomagnetic = true

                // Emitting on magnetometer events only keeps the same rate as the rotation vector,
                // which the ViewModel's low-pass filter is tuned for. getRotationMatrix() fails when
                // the vectors are unusable (free fall, field parallel to gravity).
                if (hasGravity &&
                    SensorManager.getRotationMatrix(rotationMatrix, null, gravity, geomagnetic)
                ) {
                    trySend(CompassReading(azimuthDegrees(rotationMatrix, orientation), event.accuracy))
                }
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }

        sensorManager.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
        sensorManager.registerListener(listener, magnetometer, SensorManager.SENSOR_DELAY_UI)

        awaitClose { sensorManager.unregisterListener(listener) }
    }
        .conflate()

    /** Heading of the top of the device relative to magnetic north, normalized to 0..360. */
    private fun azimuthDegrees(rotationMatrix: FloatArray, orientation: FloatArray): Float {
        SensorManager.getOrientation(rotationMatrix, orientation)
        val azimuthDeg = Math.toDegrees(orientation[0].toDouble()).toFloat()
        return (azimuthDeg % 360f + 360f) % 360f
    }

    /** Low-pass filters [input] into [output] in place; the first sample is copied as is. */
    private fun smooth(input: FloatArray, output: FloatArray, seeded: Boolean) {
        for (i in output.indices) {
            output[i] = if (seeded) output[i] + RAW_SMOOTHING_ALPHA * (input[i] - output[i]) else input[i]
        }
    }

    companion object {
        /** Raw sensors have no platform fusion to reject hand shake, hence this extra filtering. */
        private const val RAW_SMOOTHING_ALPHA = 0.3f

        /**
         * A [CompassRepository] permanently backed by [DemoGpsSource], regardless of [DemoMode].
         * Used by the onboarding tour so the dial follows the simulated walk on the real Compass
         * screen without registering a real sensor listener.
         */
        fun simulated(context: Context): CompassRepository = CompassRepository(context, DemoGpsSource())
    }
}
