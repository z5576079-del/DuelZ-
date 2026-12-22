package com.lightwars.ar

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.hardware.Camera
import android.view.Gravity
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.FrameLayout
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Tubuh yang terlihat kamera. Koordinat dalam gambar tegak berukuran iw x ih. */
class Target(
    val iw: Float, val ih: Float,
    val headX: Float, val headY: Float, val headR: Float,
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    val hue: Float, val sat: Float
) {
    val time = System.currentTimeMillis()

    /** 0 meleset, 1 badan, 2 kepala. Bidik selalu di tengah gambar. */
    fun hitAtCenter(tolFrac: Float): Int {
        val cx = iw / 2f
        val cy = ih / 2f
        val tol = tolFrac * ih
        if (headR > 0f && hypot(cx - headX, cy - headY) <= headR + tol) return 2
        if (cx >= left - tol && cx <= right + tol && cy >= top - tol && cy <= bottom + tol) return 1
        return 0
    }
}

/**
 * Pratinjau kamera belakang sebagai latar perang, plus deteksi tubuh (ML Kit, di perangkat).
 * Gambar tidak disimpan dan tidak dikirim ke mana pun.
 */
@Suppress("DEPRECATION")
class CameraFeed(context: Context) : SurfaceView(context), SurfaceHolder.Callback {

    private var camera: Camera? = null
    private var sensorOrientation = 90
    private var rotation = -1
    private var pw = 640
    private var ph = 480
    private val detector = PoseDetection.getClient(
        PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build()
    )

    @Volatile
    var target: Target? = null
        private set
    var error: String? = null
        private set

    init {
        holder.addCallback(this)
    }

    override fun surfaceCreated(h: SurfaceHolder) = start(h)
    override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, hh: Int) {}
    override fun surfaceDestroyed(h: SurfaceHolder) = stop()

    fun restart() {
        stop()
        if (holder.surface.isValid) start(holder)
    }

    private fun displayDegrees(): Int {
        val r = (context as Activity).windowManager.defaultDisplay.rotation
        return when (r) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
    }

    /** Layar landscape bisa dibalik 180 derajat saat main, jadi arah kamera dicek terus. */
    private fun updateRotation(c: Camera) {
        val r = (sensorOrientation - displayDegrees() + 360) % 360
        if (r != rotation) {
            rotation = r
            c.setDisplayOrientation(r)
        }
    }

    private fun start(h: SurfaceHolder) {
        if (camera != null) return
        var c: Camera? = null
        try {
            val info = Camera.CameraInfo()
            var id = 0
            for (i in 0 until Camera.getNumberOfCameras()) {
                Camera.getCameraInfo(i, info)
                if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK) {
                    id = i
                    break
                }
            }
            Camera.getCameraInfo(id, info)
            sensorOrientation = info.orientation
            c = Camera.open(id)
            val p = c.parameters
            var best: Camera.Size? = null
            var bestScore = Float.MAX_VALUE
            for (s in p.supportedPreviewSizes) {
                val score = abs(s.width - 1280).toFloat() + abs(s.width.toFloat() / s.height - 16f / 9f) * 600f
                if (score < bestScore) {
                    bestScore = score
                    best = s
                }
            }
            if (best != null) p.setPreviewSize(best.width, best.height)
            val modes = p.supportedFocusModes
            if (modes != null && modes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO)) {
                p.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO
            }
            c.parameters = p
            val size = c.parameters.previewSize
            pw = size.width
            ph = size.height
            rotation = -1
            updateRotation(c)
            c.setPreviewDisplay(h)
            val bytes = pw * ph * 3 / 2
            c.addCallbackBuffer(ByteArray(bytes))
            c.setPreviewCallbackWithBuffer { data, cam -> analyze(data, cam) }
            c.startPreview()
            camera = c
            error = null
            fitToScreen()
        } catch (e: Exception) {
            try {
                c?.release()
            } catch (e2: Exception) {
                // abaikan
            }
            camera = null
            error = "Kamera tidak bisa dibuka."
        }
    }

    /** Perbesar pratinjau sampai menutup layar, dipotong rata di tengah. */
    private fun fitToScreen() {
        val parent = parent as? FrameLayout ?: return
        val sw = parent.width.toFloat()
        val sh = parent.height.toFloat()
        if (sw <= 0f || sh <= 0f) return
        val iw = if (rotation % 180 == 0) pw else ph
        val ih = if (rotation % 180 == 0) ph else pw
        val s = max(sw / iw, sh / ih)
        post { layoutParams = FrameLayout.LayoutParams((iw * s).toInt(), (ih * s).toInt(), Gravity.CENTER) }
    }

    private fun analyze(data: ByteArray, cam: Camera) {
        try {
            updateRotation(cam)
            val rot = rotation
            val image = InputImage.fromByteArray(data, pw, ph, rot, InputImage.IMAGE_FORMAT_NV21)
            detector.process(image)
                .addOnSuccessListener { pose -> target = toTarget(pose, data, rot) }
                .addOnCompleteListener {
                    if (camera === cam) cam.addCallbackBuffer(data)
                }
        } catch (e: Exception) {
            if (camera === cam) cam.addCallbackBuffer(data)
        }
    }

    private fun toTarget(pose: Pose, data: ByteArray, rot: Int): Target? {
        fun point(type: Int): FloatArray? {
            val l = pose.getPoseLandmark(type) ?: return null
            if (l.inFrameLikelihood < 0.6f) return null
            return floatArrayOf(l.position.x, l.position.y)
        }

        val iw = (if (rot % 180 == 0) pw else ph).toFloat()
        val ih = (if (rot % 180 == 0) ph else pw).toFloat()
        val ls = point(PoseLandmark.LEFT_SHOULDER) ?: return null
        val rs = point(PoseLandmark.RIGHT_SHOULDER) ?: return null
        val span = max(hypot(ls[0] - rs[0], ls[1] - rs[1]), ih * 0.03f)
        val lh = point(PoseLandmark.LEFT_HIP)
        val rh = point(PoseLandmark.RIGHT_HIP)
        val left = min(ls[0], rs[0]) - span * 0.1f
        val right = max(ls[0], rs[0]) + span * 0.1f
        val top = min(ls[1], rs[1])
        val bottom = if (lh != null && rh != null) max(lh[1], rh[1]) else top + span * 1.4f
        val nose = point(PoseLandmark.NOSE)

        // warna baju: rata-rata rona piksel berwarna di dada
        var vx = 0.0
        var vy = 0.0
        var satSum = 0f
        var n = 0
        val hsv = FloatArray(3)
        for (i in 1..6) for (j in 1..6) {
            val x = left + (right - left) * (0.2f + 0.6f * i / 7f)
            val y = top + (bottom - top) * (0.1f + 0.6f * j / 7f)
            if (x < 0f || y < 0f || x >= iw || y >= ih) continue
            val rawX: Int
            val rawY: Int
            when (rot) {
                90 -> {
                    rawX = y.toInt()
                    rawY = ph - 1 - x.toInt()
                }
                180 -> {
                    rawX = pw - 1 - x.toInt()
                    rawY = ph - 1 - y.toInt()
                }
                270 -> {
                    rawX = pw - 1 - y.toInt()
                    rawY = x.toInt()
                }
                else -> {
                    rawX = x.toInt()
                    rawY = y.toInt()
                }
            }
            if (rawX < 0 || rawY < 0 || rawX >= pw || rawY >= ph) continue
            val yy = data[rawY * pw + rawX].toInt() and 0xFF
            val uvi = pw * ph + (rawY / 2) * pw + (rawX / 2) * 2
            if (uvi + 1 >= data.size) continue
            val vv = (data[uvi].toInt() and 0xFF) - 128
            val uu = (data[uvi + 1].toInt() and 0xFF) - 128
            val r = (yy + 1.402f * vv).toInt().coerceIn(0, 255)
            val g = (yy - 0.344f * uu - 0.714f * vv).toInt().coerceIn(0, 255)
            val b = (yy + 1.772f * uu).toInt().coerceIn(0, 255)
            Color.RGBToHSV(r, g, b, hsv)
            n++
            satSum += hsv[1]
            if (hsv[1] > 0.3f && hsv[2] > 0.18f) {
                val a = Math.toRadians(hsv[0].toDouble())
                vx += cos(a) * hsv[1]
                vy += sin(a) * hsv[1]
            }
        }
        var hue = Math.toDegrees(atan2(vy, vx)).toFloat()
        if (hue < 0f) hue += 360f
        val sat = if (n == 0) 0f else satSum / n

        return Target(
            iw, ih,
            nose?.get(0) ?: 0f, nose?.get(1) ?: 0f, if (nose != null) span * 0.3f else 0f,
            left, top, right, bottom, hue, sat
        )
    }

    fun stop() {
        target = null
        val c = camera ?: return
        camera = null
        try {
            c.setPreviewCallbackWithBuffer(null)
            c.stopPreview()
            c.release()
        } catch (e: Exception) {
            // abaikan
        }
    }

    fun close() {
        stop()
        detector.close()
    }
}
