package app.matthieu.cairngps.data

import android.app.Application
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class CompassRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val sensors = shadowOf(context.getSystemService(SensorManager::class.java))

    private fun addSensor(type: Int): Sensor = ShadowSensor.newInstance(type).also(sensors::addSensor)

    private fun send(sensor: Sensor, vararg values: Float) {
        sensors.sendSensorEventToListeners(
            SensorEventBuilder.newBuilder()
                .setSensor(sensor)
                .setValues(values)
                .setAccuracy(SensorManager.SENSOR_STATUS_ACCURACY_HIGH)
                .build(),
            sensor,
        )
    }

    private fun TestScope.collectReadings(): List<CompassReading> {
        val readings = mutableListOf<CompassReading>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            CompassRepository(context, null).headingUpdates().toList(readings)
        }
        return readings
    }

    @Test
    fun `no sensor means unavailable and no reading`() = runTest {
        assertFalse(CompassRepository(context, null).isSensorAvailable)
        assertTrue(collectReadings().isEmpty())
    }

    @Test
    fun `an accelerometer alone is not enough`() {
        addSensor(Sensor.TYPE_ACCELEROMETER)
        assertFalse(CompassRepository(context, null).isSensorAvailable)
    }

    @Test
    fun `geomagnetic rotation vector is used without a rotation vector`() = runTest {
        val geomagnetic = addSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
        assertTrue(CompassRepository(context, null).isSensorAvailable)

        val readings = collectReadings()
        // Half-angle quaternion of a 90° clockwise turn (seen from above): heading east.
        send(geomagnetic, 0f, 0f, -0.70710677f, 0.70710677f)

        assertEquals(90f, readings.single().azimuthMagneticDegrees, 0.1f)
    }

    @Test
    fun `accelerometer and magnetometer give a heading as a last resort`() = runTest {
        val accelerometer = addSensor(Sensor.TYPE_ACCELEROMETER)
        val magnetometer = addSensor(Sensor.TYPE_MAGNETIC_FIELD)
        assertTrue(CompassRepository(context, null).isSensorAvailable)

        val readings = collectReadings()
        // Flat device whose left side points to magnetic north, i.e. its top faces east.
        send(magnetometer, -20f, 0f, -40f)
        assertTrue(readings.isEmpty())
        send(accelerometer, 0f, 0f, 9.81f)
        send(magnetometer, -20f, 0f, -40f)

        assertEquals(90f, readings.single().azimuthMagneticDegrees, 0.1f)
    }

    @Test
    fun `free fall produces no reading`() = runTest {
        val accelerometer = addSensor(Sensor.TYPE_ACCELEROMETER)
        val magnetometer = addSensor(Sensor.TYPE_MAGNETIC_FIELD)

        val readings = collectReadings()
        send(accelerometer, 0f, 0f, 0f)
        send(magnetometer, 0f, 20f, -40f)

        assertTrue(readings.isEmpty())
    }

    @Test
    fun `rotation vector is preferred over the fallbacks`() = runTest {
        val rotationVector = addSensor(Sensor.TYPE_ROTATION_VECTOR)
        val geomagnetic = addSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)

        val readings = collectReadings()
        send(geomagnetic, 0f, 0f, -0.70710677f, 0.70710677f)
        assertTrue(readings.isEmpty())
        send(rotationVector, 0f, 0f, 0f, 1f)

        assertEquals(0f, readings.single().azimuthMagneticDegrees, 0.1f)
    }
}
