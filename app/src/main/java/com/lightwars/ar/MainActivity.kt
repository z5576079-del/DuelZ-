package com.lightwars.ar

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.opengl.GLSurfaceView
import android.os.Bundle
import android.os.Vibrator
import android.content.pm.PackageManager
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.google.ar.core.exceptions.UnavailableException

class MainActivity : Activity(), GameUi {

    /** Dibaca thread GL; hanya terisi saat sesi AR sedang berjalan. */
    @Volatile
    var session: Session? = null

    private var sessionObj: Session? = null
    private var installRequested = false
    private var askedPermission = false

    @Volatile
    var sensorMode = false

    @Volatile
    private var rotVec: FloatArray? = null
    private var sensorManager: SensorManager? = null
    private lateinit var camView: CameraPreview
    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(e: SensorEvent) {
            rotVec = e.values.clone()
        }

        override fun onAccuracyChanged(s: Sensor?, a: Int) {}
    }

    private lateinit var glView: GLSurfaceView
    private lateinit var game: Game

    private lateinit var menuLayer: View
    private lateinit var menuInfo: TextView
    private lateinit var ipInput: EditText
    private lateinit var hudLayer: LinearLayout
    private lateinit var myBar: ProgressBar
    private lateinit var oppBar: ProgressBar
    private lateinit var scoreText: TextView
    private lateinit var msgText: TextView
    private lateinit var calibBtn: Button
    private lateinit var exitBtn: Button
    private lateinit var crosshair: View
    private lateinit var flash: View

    private var tone: ToneGenerator? = null

    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        game = Game(this)
        try {
            tone = ToneGenerator(AudioManager.STREAM_MUSIC, 60)
        } catch (e: Exception) {
            tone = null
        }

        glView = GLSurfaceView(this)
        glView.setEGLContextClientVersion(2)
        glView.preserveEGLContextOnPause = true
        glView.setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        glView.setZOrderMediaOverlay(true)
        glView.holder.setFormat(PixelFormat.TRANSLUCENT)
        val r = ArRenderer(this, game)
        glView.setRenderer(r)
        glView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        glView.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_MOVE ->
                    game.firing = true
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> game.firing = false
            }
            true
        }

        buildUi()
    }

    // ---------------------------------------------------------------- UI

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun makeButton(text: String, color: Int, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = text
        b.setAllCaps(false)
        b.setTextColor(Color.WHITE)
        b.textSize = 16f
        b.setBackgroundColor(color)
        b.setPadding(dp(16), dp(12), dp(16), dp(12))
        b.setOnClickListener { onClick() }
        return b
    }

    private fun label(text: String, size: Float, color: Int): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = size
        t.setTextColor(color)
        t.setShadowLayer(4f, 0f, 0f, Color.BLACK)
        return t
    }

    private fun buildUi() {
        val root = FrameLayout(this)
        camView = CameraPreview(this) { pw, ph -> layoutCamera(pw, ph) }
        camView.visibility = View.GONE
        root.addView(camView, FrameLayout.LayoutParams(MATCH, MATCH))
        root.addView(glView, FrameLayout.LayoutParams(MATCH, MATCH))

        // kilat merah saat terkena
        flash = View(this)
        flash.setBackgroundColor(Color.rgb(255, 0, 40))
        flash.alpha = 0f
        root.addView(flash, FrameLayout.LayoutParams(MATCH, MATCH))

        crosshair = CrosshairView(this)
        crosshair.visibility = View.GONE
        root.addView(crosshair, FrameLayout.LayoutParams(MATCH, MATCH))

        // HUD atas
        hudLayer = LinearLayout(this)
        hudLayer.orientation = LinearLayout.VERTICAL
        hudLayer.setPadding(dp(14), dp(36), dp(14), 0)
        hudLayer.visibility = View.GONE

        myBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        myBar.max = Game.MAX_HP
        myBar.progress = Game.MAX_HP
        myBar.progressTintList = ColorStateList.valueOf(Color.rgb(34, 230, 255))
        oppBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        oppBar.max = Game.MAX_HP
        oppBar.progress = Game.MAX_HP
        oppBar.progressTintList = ColorStateList.valueOf(Color.rgb(255, 46, 166))

        val bars = LinearLayout(this)
        bars.orientation = LinearLayout.HORIZONTAL
        val myCol = LinearLayout(this)
        myCol.orientation = LinearLayout.VERTICAL
        myCol.addView(label("KAMU", 12f, Color.rgb(34, 230, 255)))
        myCol.addView(myBar, LinearLayout.LayoutParams(MATCH, WRAP))
        val oppCol = LinearLayout(this)
        oppCol.orientation = LinearLayout.VERTICAL
        oppCol.addView(label("LAWAN", 12f, Color.rgb(255, 46, 166)))
        oppCol.addView(oppBar, LinearLayout.LayoutParams(MATCH, WRAP))
        val lpL = LinearLayout.LayoutParams(0, WRAP, 1f)
        val lpR = LinearLayout.LayoutParams(0, WRAP, 1f)
        lpR.leftMargin = dp(16)
        bars.addView(myCol, lpL)
        bars.addView(oppCol, lpR)
        hudLayer.addView(bars, LinearLayout.LayoutParams(MATCH, WRAP))

        scoreText = label("", 16f, Color.WHITE)
        scoreText.gravity = Gravity.CENTER
        hudLayer.addView(scoreText, LinearLayout.LayoutParams(MATCH, WRAP))

        msgText = label("", 18f, Color.WHITE)
        msgText.gravity = Gravity.CENTER
        val lpMsg = LinearLayout.LayoutParams(MATCH, WRAP)
        lpMsg.topMargin = dp(12)
        hudLayer.addView(msgText, lpMsg)
        root.addView(hudLayer, FrameLayout.LayoutParams(MATCH, WRAP))

        // tombol kalibrasi
        calibBtn = makeButton("KALIBRASI", Color.rgb(0, 150, 200)) {
            glView.queueEvent { game.calibrateRequested = true }
        }
        calibBtn.visibility = View.GONE
        val lpCal = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        lpCal.bottomMargin = dp(48)
        root.addView(calibBtn, lpCal)

        // tombol keluar
        exitBtn = makeButton("KELUAR", Color.argb(200, 90, 20, 40)) {
            glView.queueEvent { game.toMenu() }
        }
        exitBtn.visibility = View.GONE
        val lpExit = FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.START)
        lpExit.leftMargin = dp(12)
        lpExit.bottomMargin = dp(20)
        root.addView(exitBtn, lpExit)

        // menu utama
        val scroll = ScrollView(this)
        scroll.isFillViewport = true
        scroll.setBackgroundColor(Color.argb(235, 5, 8, 15))
        scroll.isClickable = true
        val menu = LinearLayout(this)
        menu.orientation = LinearLayout.VERTICAL
        menu.gravity = Gravity.CENTER
        menu.setPadding(dp(28), dp(40), dp(28), dp(40))

        val title = label("DUELZ", 32f, Color.rgb(34, 230, 255))
        title.gravity = Gravity.CENTER
        title.setTypeface(title.typeface, android.graphics.Typeface.BOLD)
        menu.addView(title, LinearLayout.LayoutParams(MATCH, WRAP))
        val sub = label("Duel laser dalam dunia nyata. Pemenang: yang lebih dulu 3 poin.", 14f, Color.LTGRAY)
        sub.gravity = Gravity.CENTER
        val lpSub = LinearLayout.LayoutParams(MATCH, WRAP)
        lpSub.topMargin = dp(8)
        menu.addView(sub, lpSub)

        menuInfo = label("", 14f, Color.rgb(255, 210, 80))
        menuInfo.gravity = Gravity.CENTER
        val lpInfo = LinearLayout.LayoutParams(MATCH, WRAP)
        lpInfo.topMargin = dp(16)
        menu.addView(menuInfo, lpInfo)

        fun addBlock(v: View) {
            val lp = LinearLayout.LayoutParams(MATCH, WRAP)
            lp.topMargin = dp(14)
            menu.addView(v, lp)
        }

        addBlock(makeButton("LATIHAN vs BOT", Color.rgb(40, 110, 60)) {
            glView.queueEvent { game.startBot() }
        })
        addBlock(makeButton("BUAT ROOM (HOST)", Color.rgb(0, 120, 170)) {
            glView.queueEvent { game.startHost() }
        })

        ipInput = EditText(this)
        ipInput.hint = "IP host, mis. 192.168.1.5"
        ipInput.setHintTextColor(Color.GRAY)
        ipInput.setTextColor(Color.WHITE)
        ipInput.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        ipInput.setSingleLine(true)
        addBlock(ipInput)
        addBlock(makeButton("GABUNG ROOM", Color.rgb(170, 30, 120)) {
            val ip = ipInput.text.toString().trim()
            if (ip.isEmpty()) {
                Toast.makeText(this, "Isi IP host dulu", Toast.LENGTH_SHORT).show()
            } else {
                glView.queueEvent { game.startJoin(ip) }
            }
        })

        val help = label(
            "Cara main 2 pemain: kedua HP di Wi-Fi/hotspot yang sama. Satu orang BUAT ROOM, " +
                "yang lain GABUNG pakai IP yang tampil. Lalu berdiri di titik yang sama, hadap arah " +
                "yang sama, ketuk KALIBRASI bersamaan, dan mulai bertarung. Sentuh layar untuk menembak.",
            12f, Color.GRAY
        )
        help.gravity = Gravity.CENTER
        val lpHelp = LinearLayout.LayoutParams(MATCH, WRAP)
        lpHelp.topMargin = dp(24)
        menu.addView(help, lpHelp)

        scroll.addView(menu, FrameLayout.LayoutParams(MATCH, WRAP))
        menuLayer = scroll
        root.addView(menuLayer, FrameLayout.LayoutParams(MATCH, MATCH))

        setContentView(root)
    }

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
        }
    }

    // ---------------------------------------------------------------- GameUi

    override fun onHud(s: HudState) {
        runOnUiThread {
            val inMenu = s.phase == Phase.MENU
            menuLayer.visibility = if (inMenu) View.VISIBLE else View.GONE
            hudLayer.visibility = if (inMenu) View.GONE else View.VISIBLE
            exitBtn.visibility = if (inMenu) View.GONE else View.VISIBLE
            calibBtn.visibility = if (s.phase == Phase.CALIBRATE && !s.calibrated) View.VISIBLE else View.GONE
            crosshair.visibility =
                if (s.phase == Phase.PLAYING || s.phase == Phase.ROUND_END) View.VISIBLE else View.GONE
            myBar.progress = s.myHp
            oppBar.progress = s.oppHp
            scoreText.text = "${s.myScore}  :  ${s.oppScore}"
            msgText.text = s.msg
            if (inMenu) menuInfo.text = s.msg
        }
    }

    @Suppress("DEPRECATION")
    private fun buzz() {
        val v = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        v?.vibrate(90L)
    }

    override fun onSfx(kind: Int) {
        try {
            when (kind) {
                Game.SFX_SHOOT -> tone?.startTone(ToneGenerator.TONE_PROP_BEEP, 40)
                Game.SFX_HIT_OPP -> tone?.startTone(ToneGenerator.TONE_PROP_ACK, 90)
                Game.SFX_HIT_ME -> {
                    buzz()
                    runOnUiThread {
                        flash.alpha = 0.45f
                        flash.animate().alpha(0f).setDuration(250).start()
                    }
                }
            }
        } catch (e: Exception) {
            // abaikan error audio/getar
        }
    }

    // ---------------------------------------------------------------- AR session

    @Suppress("DEPRECATION")
    fun displayRotation(): Int = windowManager.defaultDisplay.rotation

    private fun toast(msg: String) {
        runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
    }

    private fun enableSensorMode(reason: String) {
        sensorMode = true
        game.sensorMode = true
        camView.visibility = View.VISIBLE
        toast("$reason Memakai Mode Sensor (kamera + gyroscope).")
    }

    fun readRotationMatrix(out: FloatArray): Boolean {
        val v = rotVec ?: return false
        SensorManager.getRotationMatrixFromVector(out, v)
        return true
    }

    private fun layoutCamera(pw: Int, ph: Int) {
        val dm = resources.displayMetrics
        val sw = dm.widthPixels.toFloat()
        val sh = dm.heightPixels.toFloat()
        // pratinjau diputar 90 derajat: lebar tampil = ph, tinggi tampil = pw
        val scale = maxOf(sw / ph, sh / pw)
        camView.layoutParams = FrameLayout.LayoutParams(
            (ph * scale).toInt(), (pw * scale).toInt(), Gravity.CENTER
        )
    }

    private fun startSensorMode() {
        val sm = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        sensorManager = sm
        val s = sm.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (s == null) {
            toast("HP ini tidak punya sensor gerak, game tidak bisa dimainkan.")
        } else {
            sm.registerListener(sensorListener, s, SensorManager.SENSOR_DELAY_GAME)
        }
        camView.ensureStarted()
    }

    private fun ensureSession(): Boolean {
        if (sessionObj != null) return true
        try {
            val avail = ArCoreApk.getInstance().checkAvailability(this)
            if (avail == ArCoreApk.Availability.UNSUPPORTED_DEVICE_NOT_CAPABLE) {
                enableSensorMode("HP ini tidak mendukung ARCore.")
                return false
            }
            val st = ArCoreApk.getInstance().requestInstall(this, !installRequested)
            if (st == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                installRequested = true
                return false
            }
            val s = Session(this)
            val cfg = Config(s)
            cfg.updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
            cfg.planeFindingMode = Config.PlaneFindingMode.DISABLED
            cfg.lightEstimationMode = Config.LightEstimationMode.DISABLED
            s.configure(cfg)
            sessionObj = s
            return true
        } catch (e: UnavailableException) {
            enableSensorMode("ARCore tidak tersedia.")
        } catch (e: Exception) {
            enableSensorMode("Gagal memulai AR.")
        }
        return false
    }

    override fun onResume() {
        super.onResume()
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            if (!askedPermission) {
                askedPermission = true
                requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
            }
            return
        }
        if (!sensorMode && !ensureSession() && !sensorMode) return
        if (sensorMode) {
            startSensorMode()
            glView.onResume()
            return
        }
        try {
            sessionObj?.resume()
        } catch (e: CameraNotAvailableException) {
            toast("Kamera sedang dipakai aplikasi lain.")
            sessionObj = null
            return
        }
        session = sessionObj
        glView.onResume()
    }

    override fun onPause() {
        super.onPause()
        game.firing = false
        session = null
        sensorManager?.unregisterListener(sensorListener)
        camView.stop()
        glView.onPause()
        sessionObj?.pause()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (results.isEmpty() || results[0] != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Izin kamera dibutuhkan untuk bermain AR", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun onBackPressed() {
        if (game.phase != Phase.MENU) {
            glView.queueEvent { game.toMenu() }
        } else {
            super.onBackPressed()
        }
    }

    override fun onDestroy() {
        game.shutdown()
        sessionObj?.close()
        sessionObj = null
        tone?.release()
        super.onDestroy()
    }
}

/** Bidik di tengah layar. */
class CrosshairView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(220, 34, 230, 255)
        style = Paint.Style.STROKE
        strokeWidth = 3f * context.resources.displayMetrics.density
    }

    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density
        val cx = width / 2f
        val cy = height / 2f
        canvas.drawCircle(cx, cy, 14f * d, paint)
        canvas.drawLine(cx - 28f * d, cy, cx - 8f * d, cy, paint)
        canvas.drawLine(cx + 8f * d, cy, cx + 28f * d, cy, paint)
        canvas.drawLine(cx, cy - 28f * d, cx, cy - 8f * d, paint)
        canvas.drawLine(cx, cy + 8f * d, cx, cy + 28f * d, paint)
    }
}
