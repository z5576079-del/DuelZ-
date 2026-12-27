package com.lightwars.ar

import android.app.Activity
import android.content.Context
import android.hardware.Camera
import android.os.SystemClock
import android.view.Gravity
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.tan

/** Pratinjau kamera belakang sebagai latar. Saat perang, bingkainya juga dibaca pendeteksi orang. */
@Suppress("DEPRECATION")
class CameraFeed(context: Context) : SurfaceView(context), SurfaceHolder.Callback {
    private var camera: Camera? = null
    private var iw = 0
    private var ih = 0
    private var imageFocal = 0f
    /** Panjang fokus pratinjau dalam piksel layar; dipakai menempelkan benda ke dunia nyata. */
    var focalPx = 0f
        private set
    val detector = Detector()
    var detect = false
    private var detectedAt = 0L
    var error: String? = null
        private set

    init {
        holder.addCallback(this)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // ukuran layar bisa berubah setelah mode layar penuh aktif
        (parent as? View)?.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) refit()
        }
    }

    override fun surfaceCreated(h: SurfaceHolder) = start(h)
    override fun surfaceChanged(h: SurfaceHolder, f: Int, w: Int, hh: Int) {}
    override fun surfaceDestroyed(h: SurfaceHolder) = stop()

    fun restart() {
        stop()
        if (holder.surface.isValid) start(holder)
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
            c = Camera.open(id)
            val p = c.parameters
            val best = p.supportedPreviewSizes.minByOrNull {
                abs(it.width - 1280).toFloat() + abs(it.width.toFloat() / it.height - 16f / 9f) * 600f
            }
            if (best != null) p.setPreviewSize(best.width, best.height)
            val modes = p.supportedFocusModes
            if (modes != null && modes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO)) {
                p.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO
            }
            c.parameters = p
            val degrees = when ((context as Activity).windowManager.defaultDisplay.rotation) {
                Surface.ROTATION_90 -> 90
                Surface.ROTATION_180 -> 180
                Surface.ROTATION_270 -> 270
                else -> 0
            }
            val rot = (info.orientation - degrees + 360) % 360
            c.setDisplayOrientation(rot)
            c.setPreviewDisplay(h)
            val ps = c.parameters.previewSize
            c.addCallbackBuffer(ByteArray(ps.width * ps.height * 3 / 2))
            c.setPreviewCallbackWithBuffer { data, cam ->
                if (data == null) return@setPreviewCallbackWithBuffer
                val again = { if (camera === cam) cam.addCallbackBuffer(data) }
                val now = SystemClock.elapsedRealtime()
                // paling banyak sekitar 11 deteksi per detik supaya HP tidak cepat panas
                if (detect && !detector.busy && now - detectedAt >= 90L) {
                    detectedAt = now
                    detector.process(data, ps.width, ps.height, rot, again)
                } else postDelayed({ again() }, 30L)
            }
            c.startPreview()
            camera = c
            error = null
            val size = c.parameters.previewSize
            // lebar pandang asli lensa berbeda di tiap HP
            val angle = try {
                c.parameters.horizontalViewAngle
            } catch (e: Exception) {
                0f
            }
            val fov = if (angle in 40f..95f) angle else 65f
            imageFocal = (size.width / 2f) / tan(Math.toRadians(fov / 2.0)).toFloat()
            iw = if (rot % 180 == 0) size.width else size.height
            ih = if (rot % 180 == 0) size.height else size.width
            refit()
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

    /** Perbesar pratinjau sampai menutup layar. */
    private fun refit() {
        if (iw <= 0) return
        post {
            val box = parent as? FrameLayout ?: return@post
            if (box.width <= 0 || box.height <= 0) return@post
            val s = max(box.width.toFloat() / iw, box.height.toFloat() / ih)
            focalPx = imageFocal * s
            layoutParams = FrameLayout.LayoutParams((iw * s).toInt() + 2, (ih * s).toInt() + 2, Gravity.CENTER)
        }
    }

    fun stop() {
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
}
