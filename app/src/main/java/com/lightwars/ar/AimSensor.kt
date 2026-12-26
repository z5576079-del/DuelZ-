package com.lightwars.ar

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2

/** Arah kamera belakang dari sensor gerak: yaw (kiri-kanan) dan pitch (atas-bawah), dalam derajat. */
class AimSensor(ctx: Context) : SensorEventListener {
    private val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor: Sensor? = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
        ?: sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        ?: sm.getDefaultSensor(Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR)
    private val m = FloatArray(9)
    private var first = true

    var yaw = 0f
        private set
    var pitch = 0f
        private set

    val available: Boolean get() = sensor != null

    /** Kompas saja (tanpa gyroscope) lebih goyang, jadi diperhalus. */
    private val compassOnly = sensor?.type == Sensor.TYPE_GEOMAGNETIC_ROTATION_VECTOR

    val label: String
        get() = when {
            sensor == null -> "tidak ada"
            compassOnly -> "kompas"
            else -> "gyroscope"
        }

    fun start() {
        first = true
        sensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() = sm.unregisterListener(this)

    override fun onSensorChanged(e: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(m, e.values)
        // kamera belakang menghadap sumbu -Z perangkat
        val fx = -m[2]
        val fy = -m[5]
        val fz = -m[8]
        val y = Math.toDegrees(atan2(fx, fy).toDouble()).toFloat()
        val p = Math.toDegrees(asin(fz.coerceIn(-1f, 1f)).toDouble()).toFloat()
        val k = if (first) 1f else if (compassOnly) 0.18f else 0.6f
        first = false
        val dy = wrap(y - yaw)
        yaw = wrap(yaw + if (abs(dy) > 60f) dy else dy * k)
        pitch += (p - pitch) * k
    }

    override fun onAccuracyChanged(s: Sensor?, a: Int) {}

    companion object {
        fun wrap(a: Float): Float {
            var x = a
            while (x > 180f) x -= 360f
            while (x < -180f) x += 360f
            return x
        }
    }
}
