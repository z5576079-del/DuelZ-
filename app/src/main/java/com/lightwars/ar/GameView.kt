package com.lightwars.ar

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

enum class Page { NONE, PROFILE, SETTINGS, HOWTO }

/** Satu-satunya View aplikasi: menggambar semua layar dan menangani sentuhan. */
class GameView(ctx: Context, val store: Store, val sfx: Sfx, val session: Session) : View(ctx) {
    val ui = Ui()
    private val arena = FpsRenderer(ui)
    private val camArena = CamRenderer(ui)
    var feed: CameraFeed? = null
    var onNeedCamera: () -> Unit = {}
    private var lastScreen = Screen.HOME
    private val pages = Pages(this)

    var page = Page.NONE
    var W = 800f
    var H = 360f
    var time = 0f
    private var d = 1f
    private var lastNs = 0L
    private var lastKey = ""
    private val wipe = Tween(1f)
    private val tweens = HashMap<String, Tween>()
    private val armed = HashMap<String, Float>()
    private val born = HashMap<String, Float>()

    // stik layar
    val stickR = 48f
    var moveId = -1
    var moveCx = 0f
    var moveCy = 0f
    var moveX = 0f
    var moveY = 0f
    var lookId = -1
    private var lookX = 0f
    var fireId = -1
    private var fireX = 0f
    val fireR = 40f
    val fireCx: Float get() = if (store.leftHanded) 86f else W - 86f
    val fireCy: Float get() = H - 92f
    private var pressPointer = -1
    private val bgPaint = Paint()

    init {
        isFocusable = true
    }

    /** Nilai animasi per kunci yang bergerak halus menuju target. */
    fun tw(key: String, target: Float, dur: Float = 0.2f, easing: (Float) -> Float = Ease::outCubic): Float {
        val t = tweens.getOrPut(key) { Tween(target) }
        t.go(target, dur, easing)
        return t.value
    }

    /** Kemajuan 0..1 animasi masuk, dihitung sejak pertama kali kunci ini digambar di layar ini. */
    fun appear(key: String, delay: Float, dur: Float): Float {
        val start = born.getOrPut(key) { time }
        return ((time - start - delay) / dur).coerceIn(0f, 1f)
    }

    fun forget(key: String) {
        born.remove(key)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        d = resources.displayMetrics.density
        W = w / d
        H = h / d
    }

    private fun cameraBattle() = inMatch() && session.medium == 0

    fun cameraProblem(): String? {
        val granted = context.checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
        return if (!granted) "Izin kamera belum diberikan." else feed?.error
    }

    /** Kamera hanya menyala selama perang; izin diminta sejak di lobi. */
    private fun syncCamera() {
        val want = if (cameraBattle()) View.VISIBLE else View.GONE
        feed?.let { if (it.visibility != want) it.visibility = want }
        if (session.screen != lastScreen) {
            if (session.screen == Screen.LOBBY && cameraProblem() != null) onNeedCamera()
            lastScreen = session.screen
        }
    }

    /** Stik gerak relatif terhadap arah pandang, diubah ke koordinat arena. */
    private fun applyMove() {
        if (session.medium == 0) {
            session.inMx = 0f
            session.inMy = 0f
            return
        }
        val a = session.inAim
        val fwd = -moveY / stickR
        val side = moveX / stickR
        session.inMx = cos(a) * fwd - sin(a) * side
        session.inMy = sin(a) * fwd + cos(a) * side
    }

    private fun turn(dx: Float) {
        val k = floatArrayOf(0.005f, 0.008f, 0.012f)[store.sens.coerceIn(0, 2)]
        var a = session.inAim + dx * k
        val tau = (2 * Math.PI).toFloat()
        while (a > Math.PI) a -= tau
        while (a < -Math.PI) a += tau
        session.inAim = a
    }

    // ---------------------------------------------------------------- gambar

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (lastNs == 0L) 0.016f else min(0.05f, (now - lastNs) / 1_000_000_000f)
        lastNs = now
        time += dt
        applyMove()
        session.update(dt)
        syncCamera()
        if (cameraBattle() && fireId != -1) session.pullTrigger(feed?.target?.takeIf { System.currentTimeMillis() - it.time < 400 })
        for (t in tweens.values) t.step(dt)
        for (k in armed.keys.toList()) if ((armed[k] ?: 0f) <= time) armed.remove(k)

        val key = "${session.screen}/$page"
        if (key != lastKey) {
            if (lastKey.isNotEmpty()) {
                wipe.jump(0f)
                wipe.go(1f, 0.5f, Ease::inOutCubic)
            }
            lastKey = key
            born.clear()
        }
        wipe.step(dt)

        canvas.save()
        canvas.scale(d, d)
        ui.hits.clear()
        if (!cameraBattle()) drawBackground(canvas)

        when (session.screen) {
            Screen.HOME -> when (page) {
                Page.NONE -> pages.home(canvas)
                Page.PROFILE -> pages.profile(canvas)
                Page.SETTINGS -> pages.settings(canvas)
                Page.HOWTO -> pages.howto(canvas)
            }
            Screen.BROWSE -> pages.browse(canvas)
            Screen.LOBBY -> pages.lobby(canvas)
            Screen.COUNTDOWN, Screen.MATCH -> if (session.medium == 0) camArena.draw(canvas, this) else arena.draw(canvas, this)
            Screen.RESULT -> pages.result(canvas)
        }

        drawWipe(canvas)
        drawNotice(canvas)
        canvas.restore()
        postInvalidateOnAnimation()
    }

    private fun drawBackground(c: Canvas) {
        c.drawColor(Theme.paper)
        bgPaint.color = Theme.grid
        bgPaint.strokeWidth = 1f
        var x = 0f
        while (x < W) {
            c.drawLine(x, 0f, x, H, bgPaint)
            x += 24f
        }
        var y = 0f
        while (y < H) {
            c.drawLine(0f, y, W, y, bgPaint)
            y += 24f
        }
    }

    /** Transisi antar layar: sinar menyapu dari kiri, tepinya terurai jadi enam warna spektrum. */
    private fun drawWipe(c: Canvas) {
        val p = wipe.value
        if (p >= 1f) return
        val band = 6 * 5f
        val x0 = p * (W + band) - band
        c.save()
        c.clipRect(x0 + band, 0f, W, H)
        drawBackground(c)
        c.restore()
        for (i in 0 until 6) {
            ui.fill(c, x0 + i * 5f, 0f, 5f, H, Theme.spectrum[i])
        }
        ui.fill(c, x0 + band, 0f, 2f, H, Theme.ink)
    }

    private fun drawNotice(c: Canvas) {
        val a = session.noticeAge
        if (a > 3.2f || session.notice.isEmpty()) return
        val inT = Ease.outCubic(a / 0.25f)
        val outT = if (a > 2.8f) (a - 2.8f) / 0.4f else 0f
        val w = minOf(W - 40f, ui.measure(session.notice, 14f, Theme.bodyBold) + 36f)
        val x = (W - w) / 2f
        val y = H - 14f - 38f * inT * (1f - outT) + 38f * (outT)
        ui.fill(c, x + 3f, y + 3f, w, 34f, Theme.ink)
        ui.fill(c, x, y, w, 34f, Theme.white)
        ui.stroke(c, x, y, w, 34f, Theme.ink, 2f)
        ui.text(c, session.notice, W / 2f, y + 22f, 14f, Theme.ink, Theme.bodyBold, Paint.Align.CENTER)
    }

    // ---------------------------------------------------------------- tombol

    fun armedNow(key: String): Boolean = (armed[key] ?: 0f) > time

    fun arm(key: String, seconds: Float = 3f) {
        armed[key] = time + seconds
    }

    fun promptText(title: String, initial: String, hint: String, onOk: (String) -> Unit) {
        val act = context as? Activity ?: return
        val et = EditText(act)
        et.setText(initial)
        et.setSelection(et.text.length)
        et.hint = hint
        et.setSingleLine(true)
        et.inputType = InputType.TYPE_CLASS_TEXT
        val pad = (20 * d).toInt()
        et.setPadding(pad, pad / 2, pad, pad / 2)
        AlertDialog.Builder(act, android.R.style.Theme_Material_Light_Dialog_Alert)
            .setTitle(title)
            .setView(et)
            .setPositiveButton("Simpan") { _, _ -> onOk(et.text.toString()) }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun onButton(id: String) {
        val s = session
        sfx.play(Sfx.S.TAP)
        when {
            id == "home.browse" -> s.openBrowse()
            id == "home.create" -> s.createRoom()
            id == "home.profile" -> page = Page.PROFILE
            id == "home.settings" -> page = Page.SETTINGS
            id == "home.howto" -> page = Page.HOWTO
            id == "back" -> onBack()
            id == "browse.manual" -> promptText("Kode room atau IP host", "", "mis. KMTR atau 192.168.1.5") { s.joinByCode(it) }
            id.startsWith("browse.join:") -> s.joinRoom(id.substringAfter(':'))
            id == "lobby.ready" -> s.toggleReady()
            id == "lobby.medium" -> s.toggleMedium()
            id == "cam.reload" -> s.reload()
            id == "cam.shield" -> s.useShield()
            id == "cam.permit" -> {
                onNeedCamera()
                feed?.restart()
            }
            id.startsWith("lobby.weapon:") -> s.pickWeapon(id.substringAfter(':').toInt())
            id == "lobby.start" -> s.startMatch()
            id == "lobby.leave" -> s.leave(true)
            id == "lobby.map-" -> s.cycleMap(-1)
            id == "lobby.map+" -> s.cycleMap(1)
            id == "lobby.mode" -> s.toggleMode()
            id == "lobby.limit" -> s.cycleLimit()
            id == "lobby.pickups" -> s.togglePickups()
            id.startsWith("lobby.color:") -> s.pickColor(id.substringAfter(':').toInt())
            id.startsWith("lobby.chat:") -> s.quick(id.substringAfter(':').toInt())
            id == "match.exit" -> {
                if (armedNow("exit")) s.leave(true) else {
                    arm("exit", 2.5f)
                    s.say("Ketuk Keluar sekali lagi untuk meninggalkan match.")
                }
            }
            id == "result.again" -> s.rematch()
            id == "result.leave" -> s.leave(true)
            id == "profile.name" -> promptText("Nama pemain", store.name, "maks. 12 huruf") { n ->
                if (n.isNotBlank()) store.name = n
            }
            id.startsWith("profile.color:") -> store.color = id.substringAfter(':').toInt()
            id == "set.sound" -> store.sound = !store.sound
            id == "set.vibe" -> store.vibrate = !store.vibrate
            id == "set.left" -> store.leftHanded = !store.leftHanded
            id == "set.sens" -> store.sens = (store.sens + 1) % 3
        }
    }

    /** Dipanggil saat tombol Back. Mengembalikan true jika aplikasi boleh ditutup. */
    fun onBack(): Boolean {
        when (session.screen) {
            Screen.HOME -> {
                if (page != Page.NONE) {
                    page = Page.NONE
                    return false
                }
                return true
            }
            Screen.BROWSE, Screen.LOBBY, Screen.RESULT -> session.leave(true)
            Screen.COUNTDOWN, Screen.MATCH -> onButton("match.exit")
        }
        return false
    }

    // ---------------------------------------------------------------- sentuhan

    private fun inHit(h: Hit, x: Float, y: Float) = x >= h.x && x <= h.x + h.w && y >= h.y && y <= h.y + h.h

    private fun findHit(x: Float, y: Float): Hit? {
        for (i in ui.hits.indices.reversed()) {
            val h = ui.hits[i]
            if (inHit(h, x, y)) return h
        }
        return null
    }

    private fun inMatch() = session.screen == Screen.MATCH || session.screen == Screen.COUNTDOWN

    private fun isMoveZone(x: Float): Boolean = (x < W / 2f) != store.leftHanded

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = e.actionIndex
                down(e.getPointerId(i), e.getX(i) / d, e.getY(i) / d)
            }
            MotionEvent.ACTION_MOVE -> {
                for (i in 0 until e.pointerCount) move(e.getPointerId(i), e.getX(i) / d, e.getY(i) / d)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                val i = e.actionIndex
                up(e.getPointerId(i), e.getX(i) / d, e.getY(i) / d)
            }
            MotionEvent.ACTION_CANCEL -> {
                ui.pressed = null
                pressPointer = -1
                releaseSticks()
            }
        }
        return true
    }

    private fun down(id: Int, x: Float, y: Float) {
        val h = findHit(x, y)
        if (h != null && h.id.startsWith("cam.") && h.id != "cam.permit") {
            sfx.play(Sfx.S.TAP)
            if (h.id == "cam.reload") session.reload() else session.useShield()
            return
        }
        if (h != null && pressPointer == -1) {
            ui.pressed = h.id
            pressPointer = id
            return
        }
        if (inMatch()) {
            if (fireId == -1 && hypot(x - fireCx, y - fireCy) <= fireR + 16f) {
                fireId = id
                fireX = x
                session.inFire = session.medium == 1
            } else if (session.medium == 0) {
                return
            } else if (isMoveZone(x)) {
                if (moveId == -1) {
                    moveId = id
                    moveCx = x
                    moveCy = y
                    moveX = 0f
                    moveY = 0f
                }
            } else if (lookId == -1) {
                lookId = id
                lookX = x
            }
        }
    }

    private fun move(id: Int, x: Float, y: Float) {
        if (id == pressPointer) {
            val pid = ui.pressed
            val h = ui.hits.firstOrNull { it.id == pid }
            if (h == null || !inHit(h, x, y)) ui.pressed = null
        }
        if (id == moveId) {
            val dx = x - moveCx
            val dy = y - moveCy
            val l = hypot(dx, dy)
            val k = if (l > stickR) stickR / l else 1f
            moveX = dx * k
            moveY = dy * k
        }
        if (id == lookId) {
            turn(x - lookX)
            lookX = x
        }
        if (id == fireId) {
            turn(x - fireX)
            fireX = x
        }
    }

    private fun up(id: Int, x: Float, y: Float) {
        if (id == pressPointer) {
            val pid = ui.pressed
            pressPointer = -1
            ui.pressed = null
            if (pid != null) {
                val h = ui.hits.firstOrNull { it.id == pid }
                if (h != null && inHit(h, x, y)) onButton(pid)
            }
        }
        if (id == moveId) {
            moveId = -1
            moveX = 0f
            moveY = 0f
        }
        if (id == lookId) lookId = -1
        if (id == fireId) {
            fireId = -1
            session.inFire = false
        }
    }

    private fun releaseSticks() {
        moveId = -1
        lookId = -1
        fireId = -1
        moveX = 0f
        moveY = 0f
        session.inFire = false
    }
}
