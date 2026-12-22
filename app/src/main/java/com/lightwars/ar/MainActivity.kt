package com.lightwars.ar

import android.app.Activity
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.Manifest
import android.content.pm.PackageManager

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var sfx: Sfx
    private lateinit var session: Session
    private lateinit var view: GameView
    private lateinit var feed: CameraFeed

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // kunci landscape (juga diatur di manifest)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        volumeControlStream = AudioManager.STREAM_MUSIC

        store = Store(applicationContext)
        if (store.name.isBlank()) store.name = "Pemain" + (100..999).random()
        sfx = Sfx(applicationContext, store)
        session = Session(applicationContext, store, sfx)
        view = GameView(this, store, sfx, session)
        feed = CameraFeed(this)
        feed.visibility = View.GONE
        view.feed = feed
        view.onNeedCamera = {
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
            }
        }
        val root = FrameLayout(this)
        root.addView(feed, FrameLayout.LayoutParams(-1, -1))
        root.addView(view, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        if (results.isNotEmpty() && results[0] == PackageManager.PERMISSION_GRANTED) feed.restart()
        else session.say("Tanpa izin kamera, medan Kamera tidak bisa dipakai.")
    }

    override fun onPause() {
        feed.stop()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (feed.visibility == View.VISIBLE) feed.restart()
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
        session.shutdown()
        feed.close()
        sfx.release()
        super.onDestroy()
    }
}
