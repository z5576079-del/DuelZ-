package com.lightwars.ar

import android.content.Context
import android.hardware.Camera
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlin.math.abs

/** Pratinjau kamera belakang sederhana, dipakai di Mode Sensor (HP tanpa ARCore). */
@Suppress("DEPRECATION")
class CameraPreview(context: Context, private val onSize: (Int, Int) -> Unit) :
    SurfaceView(context), SurfaceHolder.Callback {

    private var camera: Camera? = null

    init {
        holder.addCallback(this)
    }

    override fun surfaceCreated(h: SurfaceHolder) {
        start(h)
    }

    override fun surfaceChanged(h: SurfaceHolder, format: Int, w: Int, hh: Int) {}

    override fun surfaceDestroyed(h: SurfaceHolder) {
        stop()
    }

    fun ensureStarted() {
        if (camera == null && holder.surface.isValid) start(holder)
    }

    private fun start(h: SurfaceHolder) {
        if (camera != null) return
        var c: Camera? = null
        try {
            c = Camera.open()
            val p = c.parameters
            val dm = resources.displayMetrics
            val target = dm.heightPixels.toFloat() / dm.widthPixels
            var best: Camera.Size? = null
            var bestScore = Float.MAX_VALUE
            for (s in p.supportedPreviewSizes) {
                if (s.width > 1920 || s.width < 640) continue
                val score = abs(s.width.toFloat() / s.height - target) - s.width * 1e-6f
                if (score < bestScore) {
                    bestScore = score
                    best = s
                }
            }
            if (best != null) p.setPreviewSize(best.width, best.height)
            val modes = p.supportedFocusModes
            if (modes != null && modes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE)) {
                p.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
            }
            c.parameters = p
            c.setDisplayOrientation(90)
            c.setPreviewDisplay(h)
            c.startPreview()
            camera = c
            val ps = c.parameters.previewSize
            onSize(ps.width, ps.height)
        } catch (e: Exception) {
            try {
                c?.release()
            } catch (e2: Exception) {
                // abaikan
            }
            camera = null
        }
    }

    fun stop() {
        try {
            camera?.stopPreview()
        } catch (e: Exception) {
            // abaikan
        }
        try {
            camera?.release()
        } catch (e: Exception) {
            // abaikan
        }
        camera = null
    }
}
