package com.lightwars.ar

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.sqrt

/** Arah kamera belakang dari sensor gerak: yaw (kiri-kanan) dan pitch (atas-bawah), dalam derajat. */
class AimSensor(ctx: Context) : SensorEventListener {
    private val displays = ctx.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
    /** Arah depan, kanan, dan atas layar di ruang dunia (timur, utara, atas). */
    private val fwd = floatArrayOf(0f, 1f, 0f)
    private val right = floatArrayOf(1f, 0f, 0f)
    private val up = floatArrayOf(0f, 0f, 1f)
    private var firstBasis = true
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
        firstBasis = true
        sensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
    }

    fun stop() = sm.unregisterListener(this)

    override fun onSensorChanged(e: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(m, e.values)
        basis()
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

    private fun basis() {
        // layar landscape bisa terbalik; sumbu kanan dan atas ikut berputar
        val flip = if (displays.getDisplay(Display.DEFAULT_DISPLAY)?.rotation == Surface.ROTATION_270) -1f else 1f
        val nf = floatArrayOf(-m[2], -m[5], -m[8])
        val nr = floatArrayOf(-m[1] * flip, -m[4] * flip, -m[7] * flip)
        val nu = floatArrayOf(m[0] * flip, m[3] * flip, m[6] * flip)
        var move = 0f
        for (i in 0..2) move += abs(nf[i] - fwd[i]) + abs(nr[i] - right[i])
        // diam: diredam kuat supaya tidak gemetar. Bergerak: ikut tanpa tertinggal
        val k = if (firstBasis) 1f else ((move - 0.002f) / 0.02f).coerceIn(0.08f, 1f)
        firstBasis = false
        for (i in 0..2) {
            fwd[i] += (nf[i] - fwd[i]) * k
            right[i] += (nr[i] - right[i]) * k
            up[i] += (nu[i] - up[i]) * k
        }
        normalize(fwd)
        val d = dot(right, fwd)
        for (i in 0..2) right[i] -= fwd[i] * d
        normalize(right)
        val a = dot(up, fwd)
        val b = dot(up, right)
        for (i in 0..2) up[i] -= fwd[i] * a + right[i] * b
        normalize(up)
    }

    private fun dot(a: FloatArray, b: FloatArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]

    private fun normalize(a: FloatArray) {
        val n = sqrt(dot(a, a))
        if (n > 0.0001f) for (i in 0..2) a[i] /= n
    }

    /**
     * Proyeksikan titik dunia ke layar dalam satuan panjang fokus: out[0] ke kanan, out[1] ke atas.
     * false kalau titik ada di samping atau belakang kamera.
     */
    fun project(x: Float, y: Float, z: Float, out: FloatArray): Boolean {
        val depth = x * fwd[0] + y * fwd[1] + z * fwd[2]
        val r = x * right[0] + y * right[1] + z * right[2]
        val u = x * up[0] + y * up[1] + z * up[2]
        val d = maxOf(depth, 0.35f)
        out[0] = r / d
        out[1] = u / d
        return depth > 0.35f
    }

    companion object {
        fun wrap(a: Float): Float {
            var x = a
            while (x > 180f) x -= 360f
            while (x < -180f) x += 360f
            return x
        }
    }
}
