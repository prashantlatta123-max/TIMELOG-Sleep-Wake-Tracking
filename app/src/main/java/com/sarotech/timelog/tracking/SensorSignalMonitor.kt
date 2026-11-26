package com.sarotech.timelog.tracking

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import kotlin.math.sqrt

/**
 * Short, event-triggered accelerometer window after screen-on.
 * Motion is only supporting evidence; it never proves a human touch.
 */
class SensorSignalMonitor(
    context: Context,
    private val onMotionEvidence: (magnitude: Float) -> Unit
) : SensorEventListener {
    private val manager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor = manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val handler = Handler(Looper.getMainLooper())
    private var active = false
    private var lastSignal = 0L

    fun startShortWindow() {
        if (active || sensor == null) return
        active = manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        handler.postDelayed({ stop() }, 12_000L)
    }

    fun stop() {
        if (!active) return
        manager.unregisterListener(this)
        active = false
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val magnitude = sqrt(
            event.values[0] * event.values[0] +
            event.values[1] * event.values[1] +
            event.values[2] * event.values[2]
        ).toFloat()
        val now = System.currentTimeMillis()
        if (kotlin.math.abs(magnitude - SensorManager.GRAVITY_EARTH) > 2.2f &&
            now - lastSignal > 2_000L
        ) {
            lastSignal = now
            onMotionEvidence(magnitude)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
