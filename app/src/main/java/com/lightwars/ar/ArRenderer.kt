package com.lightwars.ar

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.google.ar.core.TrackingState
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class ArRenderer(private val activity: MainActivity, private val game: Game) : GLSurfaceView.Renderer {
    private val bg = BackgroundRenderer()
    private val shapes = ShapeRenderer()

    private var viewportChanged = false
    private var vw = 0
    private var vh = 0
    private var texSet = false

    private val proj = FloatArray(16)
    private val view = FloatArray(16)
    private val vp = FloatArray(16)
    private val model = FloatArray(16)

    private var lastNs = 0L
    private var time = 0f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        bg.init()
        shapes.initGl()
        texSet = false
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES20.glViewport(0, 0, width, height)
        vw = width
        vh = height
        viewportChanged = true
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        if (activity.sensorMode) {
            drawSensorFrame()
            return
        }
        val session = activity.session ?: return

        if (!texSet) {
            session.setCameraTextureName(bg.textureId)
            texSet = true
        }
        if (viewportChanged) {
            session.setDisplayGeometry(activity.displayRotation(), vw, vh)
            viewportChanged = false
        }

        val frame = try {
            session.update()
        } catch (e: Exception) {
            return
        }

        bg.draw(frame)

        val now = System.nanoTime()
        val dt = if (lastNs == 0L) 0.016f else min(0.1f, (now - lastNs) / 1_000_000_000f)
        lastNs = now
        time += dt

        val camera = frame.camera
        val tracking = camera.trackingState == TrackingState.TRACKING
        val pose = camera.displayOrientedPose
        val cp = floatArrayOf(pose.tx(), pose.ty(), pose.tz())
        val z = pose.zAxis
        val fwd = floatArrayOf(-z[0], -z[1], -z[2])
        val right = pose.xAxis
        val up = pose.yAxis

        game.update(dt, cp, fwd, right, up, tracking)
        if (!tracking) return

        camera.getProjectionMatrix(proj, 0, 0.05f, 100f)
        camera.getViewMatrix(view, 0)
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        drawScene(cp)
    }

    private fun drawScene(cp: FloatArray) {
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glLineWidth(3f)

        if (game.showOpponent()) drawOpponent(cp)
        for (b in game.beams) drawBeam(b)

        GLES20.glDisable(GLES20.GL_BLEND)
    }

    private val rot = FloatArray(9)

    /** Mode Sensor: arah bidik dari gyroscope, posisi tetap di titik kalibrasi. */
    private fun drawSensorFrame() {
        if (!activity.readRotationMatrix(rot)) return
        val now = System.nanoTime()
        val dt = if (lastNs == 0L) 0.016f else min(0.1f, (now - lastNs) / 1_000_000_000f)
        lastNs = now
        time += dt

        // ENU (timur, utara, atas) -> dunia GL (timur, atas, selatan)
        val right = floatArrayOf(rot[0], rot[6], -rot[3])
        val up = floatArrayOf(rot[1], rot[7], -rot[4])
        val back = floatArrayOf(rot[2], rot[8], -rot[5])
        val fwd = floatArrayOf(-back[0], -back[1], -back[2])
        val cp = floatArrayOf(0f, 0f, 0f)

        game.update(dt, cp, fwd, right, up, true)

        Matrix.perspectiveM(proj, 0, 62f, vw.toFloat() / max(1, vh).toFloat(), 0.05f, 100f)
        view[0] = right[0]; view[1] = up[0]; view[2] = back[0]; view[3] = 0f
        view[4] = right[1]; view[5] = up[1]; view[6] = back[1]; view[7] = 0f
        view[8] = right[2]; view[9] = up[2]; view[10] = back[2]; view[11] = 0f
        view[12] = 0f; view[13] = 0f; view[14] = 0f; view[15] = 1f
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        drawScene(cp)
    }

    private fun drawOpponent(cp: FloatArray) {
        val p = game.oppWorld

        // inti berputar
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, p[0], p[1], p[2])
        Matrix.rotateM(model, 0, time * 90f, 0f, 1f, 0f)
        Matrix.rotateM(model, 0, 35f, 1f, 0f, 1f)
        Matrix.scaleM(model, 0, 0.2f, 0.2f, 0.2f)
        shapes.draw(vp, model, 1f, 0.2f, 0.8f, 0.35f, false)
        shapes.draw(vp, model, 1f, 0.6f, 0.95f, 1f, true)

        // cangkang luar
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, p[0], p[1], p[2])
        Matrix.rotateM(model, 0, -time * 50f, 0f, 1f, 0f)
        Matrix.rotateM(model, 0, time * 30f, 1f, 0f, 0f)
        Matrix.scaleM(model, 0, 0.36f, 0.36f, 0.36f)
        shapes.draw(vp, model, 0.3f, 0.9f, 1f, 0.8f, true)

        // bar HP (selalu menghadap pemain)
        val toCam = V.norm(floatArrayOf(cp[0] - p[0], 0f, cp[2] - p[2]))
        val up = floatArrayOf(0f, 1f, 0f)
        val right = V.norm(V.cross(up, toCam))
        val center = floatArrayOf(p[0], p[1] + 0.38f, p[2])
        val frac = game.oppHpFraction()

        V.basis(model, center, right, up, toCam)
        Matrix.scaleM(model, 0, 0.5f, 0.045f, 0.01f)
        shapes.draw(vp, model, 1f, 1f, 1f, 0.8f, true)

        V.basis(model, center, right, up, toCam)
        Matrix.scaleM(model, 0, 0.5f * frac, 0.03f, 0.01f)
        shapes.draw(vp, model, 1f - frac, frac, 0.2f, 0.9f, false)
    }

    private fun drawBeam(b: Beam) {
        val dx = b.b[0] - b.a[0]
        val dy = b.b[1] - b.a[1]
        val dz = b.b[2] - b.a[2]
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 0.01f) return
        val d = floatArrayOf(dx / len, dy / len, dz / len)
        val c = floatArrayOf(b.a[0] + dx / 2f, b.a[1] + dy / 2f, b.a[2] + dz / 2f)
        val k = b.life / Beam.LIFE
        val r = if (b.mine) 0.2f else 1f
        val g = if (b.mine) 0.95f else 0.25f
        val bl = if (b.mine) 1f else 0.6f

        V.basisFromDir(model, c, d)
        Matrix.scaleM(model, 0, 0.05f, 0.05f, len)
        shapes.draw(vp, model, r, g, bl, 0.30f * k, false)

        V.basisFromDir(model, c, d)
        Matrix.scaleM(model, 0, 0.012f, 0.012f, len)
        shapes.draw(vp, model, 1f, 1f, 1f, 0.95f * k, false)
    }
}
