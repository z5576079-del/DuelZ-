package com.lightwars.ar

import android.app.Activity
import android.content.Context
import android.hardware.Camera
import android.view.Gravity
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.max

/** Pratinjau kamera belakang sebagai latar perang. Tidak ada pemrosesan atau penyimpanan gambar. */
@Suppress("DEPRECATION")
class CameraFeed(context: Context) : SurfaceView(context), SurfaceHolder.Callback {
    private var camera: Camera? = null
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
            c.startPreview()
            camera = c
            error = null
            val size = c.parameters.previewSize
            fit(if (rot % 180 == 0) size.width else size.height, if (rot % 180 == 0) size.height else size.width)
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
    private fun fit(iw: Int, ih: Int) {
        val parent = parent as? FrameLayout ?: return
        val sw = parent.width.toFloat()
        val sh = parent.height.toFloat()
        if (sw <= 0f || sh <= 0f) return
        val s = max(sw / iw, sh / ih)
        post { layoutParams = FrameLayout.LayoutParams((iw * s).toInt(), (ih * s).toInt(), Gravity.CENTER) }
    }

    fun stop() {
        val c = camera ?: return
        camera = null
        try {
            c.stopPreview()
            c.release()
        } catch (e: Exception) {
            // abaikan
        }
    }
}
