package com.sal7one.serversocket.data

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.sal7one.protocol.Acceleration
import com.sal7one.protocol.SensorSnapshot
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

internal data class SensorReadings(
    val hasLight: Boolean,
    val hasAccelerometer: Boolean,
    val snapshot: SensorSnapshot = SensorSnapshot()
)

/** The listener and its latest readings belong to one foreground collection. */
internal fun sensorReadings(context: Context): Flow<SensorReadings> = callbackFlow {
    var readings = SensorReadings(false, false)
    val manager = context.getSystemService(SensorManager::class.java)
    if (manager == null) {
        trySend(readings)
        close()
        return@callbackFlow
    }
    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            // Android reuses SensorEvent. Copy the numbers before returning from this callback.
            val values = event.values
            val snapshot = readings.snapshot
            val updated = when (event.sensor.type) {
                Sensor.TYPE_LIGHT -> {
                    val lux = values.firstOrNull() ?: return
                    if (!lux.isFinite() || lux < 0f) return
                    snapshot.copy(light = lux)
                }
                Sensor.TYPE_ACCELEROMETER -> {
                    if (values.size < 3 || (0..2).any { !values[it].isFinite() }) return
                    snapshot.copy(acceleration = Acceleration(values[0], values[1], values[2]))
                }
                else -> return
            }
            readings = readings.copy(snapshot = updated)
            trySend(readings)
        }

        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
    }

    fun register(type: Int): Boolean {
        return try {
            val sensor = manager.getDefaultSensor(type) ?: return false
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        } catch (_: SecurityException) {
            false
        }
    }

    try {
        readings = SensorReadings(
            hasLight = register(Sensor.TYPE_LIGHT),
            hasAccelerometer = register(Sensor.TYPE_ACCELEROMETER)
        )
        trySend(readings)
        awaitClose()
    } finally {
        manager.unregisterListener(listener)
    }
}.conflate()
