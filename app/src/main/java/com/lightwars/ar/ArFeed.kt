package com.lightwars.ar

import android.app.Activity
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import com.google.ar.core.Anchor
import com.google.ar.core.ArCoreApk
import com.google.ar.core.CameraConfigFilter
import com.google.ar.core.Config
import com.google.ar.core.Coordinates2d
import com.google.ar.core.Pose
import com.google.ar.core.TrackingState
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.tan
import com.google.ar.core.Session as ArSession

/**
 * Latar kamera lewat ARCore, untuk HP yang mendukungnya. Posisi HP di ruangan ikut dilacak, jadi
 * boneka latihan bisa ditaruh di satu titik nyata. Kalau tidak didukung, CameraFeed yang dipakai.
 */
class ArFeed(context: Context, private val detector: Detector) : GLSurfaceView(context), GLSurfaceView.Renderer {
    private val activity = context as Activity
    private var session: ArSession? = null
    private var running = false
    private var broken = false
    private var askedInstall = false
    private var sensorOrientation = 90

    var detect = false
    val ready: Boolean get() = !broken && session != null
    /** true kalau pemasangan layanan AR sedang ditunggu. */
    val installing: Boolean get() = askedInstall && session == null
    private var detectedAt = 0L

    @Volatile
    var focalPx = 0f
        private set

    /** Pose kamera searah layar; null selama ARCore belum bisa melacak ruangan. */
    @Volatile
    private var eye: Pose? = null
    val tracking: Boolean get() = eye != null

    private var anchor: Anchor? = null
    private var halfHeight = 0.6f

    private var texture = 0
    private var program = 0
    private var viewW = 0
    private var viewH = 0
    private var sizeChanged = false
    private val quad = floats(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
    private val uv = floats(FloatArray(8))
    private val projection = FloatArray(16)

    init {
        preserveEGLContextOnPause = true
        setEGLContextClientVersion(2)
        setRenderer(this)
    }

    /** true kalau HP ini mendukung ARCore dan tidak pernah gagal dibuka. */
    fun usable(): Boolean = !broken && try {
        ArCoreApk.getInstance().checkAvailability(context).isSupported
    } catch (e: Throwable) {
        false
    }

    /** Minta pemasangan Layanan Google Play untuk AR kalau perlu, lalu buka sesi. false = pakai kamera biasa. */
    fun prepare(): Boolean {
        if (!usable()) return false
        if (session != null) return true
        return try {
            if (ArCoreApk.getInstance().requestInstall(activity, !askedInstall) == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                askedInstall = true
                return false
            }
            val s = ArSession(activity)
            s.configure(Config(s).apply {
                updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                focusMode = Config.FocusMode.AUTO
                planeFindingMode = Config.PlaneFindingMode.DISABLED
                lightEstimationMode = Config.LightEstimationMode.DISABLED
            })
            // gambar untuk pendeteksi orang: yang lebarnya paling dekat 1280
            s.getSupportedCameraConfigs(CameraConfigFilter(s))
                .minByOrNull { abs(it.imageSize.width - 1280) }
                ?.let { s.cameraConfig = it }
            val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            sensorOrientation = manager.getCameraCharacteristics(s.cameraConfig.cameraId)
                .get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 90
            session = s
            true
        } catch (e: Throwable) {
            fail(e)
            false
        }
    }

    private fun fail(e: Throwable) {
        Log.w("DuelZ", "ARCore tidak bisa dipakai, pindah ke kamera biasa", e)
        broken = true
        stop()
    }

    fun start() {
        if (running) return
        val s = session ?: return
        try {
            s.resume()
            running = true
            sizeChanged = true
            onResume()
        } catch (e: Throwable) {
            fail(e)
        }
    }

    fun stop() {
        if (!running) return
        running = false
        eye = null
        // utas gambar dihentikan dulu, baru sesinya
        onPause()
        try {
            session?.pause()
        } catch (e: Throwable) {
            Log.w("DuelZ", "ARCore gagal dijeda", e)
        }
    }

    fun close() {
        stop()
        clearDummy()
        session?.close()
        session = null
    }

    // ------------------------------------------------------------ boneka di dunia nyata

    fun clearDummy() {
        anchor?.detach()
        anchor = null
    }

    /** Taruh boneka 3 meter di depan, digeser [yawOffset] derajat. */
    fun placeDummy(yawOffset: Float): Boolean {
        val s = session ?: return false
        val pose = eye ?: return false
        val f = pose.rotateVector(floatArrayOf(0f, 0f, -1f))
        val n = hypot(f[0], f[2])
        if (n < 0.2f) return false // HP menghadap lantai atau langit
        val a = Math.toRadians(yawOffset.toDouble())
        val x = (f[0] * cos(a) - f[2] * sin(a)).toFloat() / n
        val z = (f[0] * sin(a) + f[2] * cos(a)).toFloat() / n
        val at = Pose.makeTranslation(pose.tx() + x * DISTANCE, pose.ty() - 0.15f, pose.tz() + z * DISTANCE)
        return try {
            clearDummy()
            anchor = s.createAnchor(at)
            halfHeight = DISTANCE * tan(Math.toRadians(11.5)).toFloat()
            true
        } catch (e: Throwable) {
            false
        }
    }

    /** Ujung atas dan bawah boneka dalam satuan panjang fokus. */
    fun projectDummy(top: FloatArray, bottom: FloatArray): Boolean {
        val pose = eye ?: return false
        val c = anchor?.pose ?: return false
        val inverse = pose.inverse()
        val a = project(inverse, c.tx(), c.ty() + halfHeight, c.tz(), top)
        val b = project(inverse, c.tx(), c.ty() - halfHeight, c.tz(), bottom)
        return a && b
    }

    private fun project(inverse: Pose, x: Float, y: Float, z: Float, out: FloatArray): Boolean {
        val p = inverse.transformPoint(floatArrayOf(x, y, z))
        val depth = -p[2]
        out[0] = p[0] / max(depth, 0.3f)
        out[1] = p[1] / max(depth, 0.3f)
        return depth > 0.3f
    }

    // ------------------------------------------------------------ gambar kamera

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        val t = IntArray(1)
        GLES20.glGenTextures(1, t, 0)
        texture = t[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        program = GLES20.glCreateProgram()
        GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER,
            "attribute vec4 p; attribute vec2 t; varying vec2 v; void main() { gl_Position = p; v = t; }"))
        GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER,
            "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 v; uniform samplerExternalOES s; void main() { gl_FragColor = texture2D(s, v); }"))
        GLES20.glLinkProgram(program)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewW = width
        viewH = height
        sizeChanged = true
        GLES20.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        val s = session ?: return
        if (!running) return
        try {
            @Suppress("DEPRECATION")
            val rotation = activity.windowManager.defaultDisplay.rotation
            if (sizeChanged) {
                s.setDisplayGeometry(rotation, viewW, viewH)
            }
            s.setCameraTextureName(texture)
            val frame = s.update()
            if (sizeChanged || frame.hasDisplayGeometryChanged()) {
                quad.position(0)
                uv.position(0)
                frame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, quad, Coordinates2d.TEXTURE_NORMALIZED, uv)
                sizeChanged = false
            }
            val camera = frame.camera
            camera.getProjectionMatrix(projection, 0, 0.1f, 50f)
            focalPx = projection[0] * viewW / 2f
            eye = if (camera.trackingState == TrackingState.TRACKING) camera.displayOrientedPose else null
            if (frame.timestamp == 0L) return
            draw()
            val now = SystemClock.elapsedRealtime()
            if (detect && !detector.busy && now - detectedAt >= 90L) {
                detectedAt = now
                val degrees = when (rotation) {
                    Surface.ROTATION_90 -> 90
                    Surface.ROTATION_180 -> 180
                    Surface.ROTATION_270 -> 270
                    else -> 0
                }
                try {
                    detector.process(frame.acquireCameraImage(), (sensorOrientation - degrees + 360) % 360)
                } catch (e: Exception) {
                    // gambar belum tersedia di bingkai ini
                }
            }
        } catch (e: Throwable) {
            Log.w("DuelZ", "bingkai ARCore dilewati", e)
        }
    }

    private fun draw() {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(program)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, texture)
        val p = GLES20.glGetAttribLocation(program, "p")
        val t = GLES20.glGetAttribLocation(program, "t")
        quad.position(0)
        uv.position(0)
        GLES20.glVertexAttribPointer(p, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glVertexAttribPointer(t, 2, GLES20.GL_FLOAT, false, 0, uv)
        GLES20.glEnableVertexAttribArray(p)
        GLES20.glEnableVertexAttribArray(t)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
    }

    private fun shader(type: Int, code: String): Int {
        val id = GLES20.glCreateShader(type)
        GLES20.glShaderSource(id, code)
        GLES20.glCompileShader(id)
        return id
    }

    private fun floats(a: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(a)
            position(0)
        }

    private companion object {
        const val DISTANCE = 3f
    }
}
