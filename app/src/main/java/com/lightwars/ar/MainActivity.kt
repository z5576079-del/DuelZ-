package com.lightwars.ar

import android.Manifest
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout

class MainActivity : Activity() {
    private lateinit var sfx: Sfx
    private lateinit var session: Session
    private lateinit var view: GameView
    private lateinit var feed: CameraFeed
    private lateinit var aim: AimSensor
    private lateinit var arFeed: ArFeed

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // kunci landscape (juga diatur di manifest)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = AudioManager.STREAM_MUSIC
        // isi sampai ke tepi layar, termasuk di samping poni kamera
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.also {
                it.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val store = Store(applicationContext)
        Theme.load(assets)
        Art.init(resources, packageName)
        sfx = Sfx(applicationContext, store)
        aim = AimSensor(applicationContext)
        session = Session(applicationContext, store, sfx, aim)
        view = GameView(this, store, sfx, session)
        feed = CameraFeed(this)
        feed.visibility = View.GONE
        view.feed = feed
        arFeed = ArFeed(this, feed.detector)
        arFeed.visibility = View.GONE
        view.arFeed = arFeed
        arFeed.usable() // pemeriksaan dukungan butuh waktu, mulai sejak awal
        session.seeing = { feed.detector.current() }
        view.onNeedCamera = {
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
            }
        }
        val root = FrameLayout(this)
        root.addView(feed, FrameLayout.LayoutParams(-1, -1))
        root.addView(arFeed, FrameLayout.LayoutParams(-1, -1))
        root.addView(view, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
        // dipakai CI untuk tangkapan layar tiap tampilan
        intent?.getStringExtra("preview")?.let { view.preview(it) }
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (results.isNotEmpty() && results[0] == PackageManager.PERMISSION_GRANTED) feed.restart()
        else session.say("Tanpa izin kamera, latar perang gelap")
    }

    override fun onPause() {
        feed.stop()
        arFeed.stop()
        aim.stop()
        session.setTrigger(false)
        sfx.pauseMusic()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (arFeed.installing) arFeed.prepare()
        if (view.loading) sfx.resumeMusic()
        if (feed.visibility == View.VISIBLE) feed.restart()
        if (arFeed.visibility == View.VISIBLE) arFeed.start()
        if (feed.visibility == View.VISIBLE || arFeed.visibility == View.VISIBLE) aim.start()
    }

    @Suppress("DEPRECATION")
    private fun immersive() {
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) immersive()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        if (view.onBack()) super.onBackPressed()
    }

    override fun onDestroy() {
        session.leave(true)
        feed.stop()
        arFeed.close()
        feed.detector.close()
        aim.stop()
        sfx.release()
        super.onDestroy()
    }
}
