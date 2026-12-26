package com.lightwars.ar

import android.app.AlertDialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import kotlin.math.min

enum class Page { NONE, ARMORY, SETTINGS, HOWTO }

/** Satu-satunya View aplikasi: menggambar semua layar dan menangani sentuhan. */
class GameView(ctx: Context, val store: Store, val sfx: Sfx, val session: Session) : View(ctx) {
    val ui = Ui()
    private val screens = Screens(this)
    private val hud = Hud(this)
    var feed: CameraFeed? = null
    var onNeedCamera: () -> Unit = {}

    companion object {
        const val VERSION = "7.0"
        private const val LOAD_TIME = 2.4f
        private const val VERSUS_TIME = 2.8f
    }

    private var versusAt = -99f
    var page = Page.NONE
    var picked = store.primary
    var W = 800f
    var H = 360f
    var time = 0f
    val firing: Boolean get() = firePointer != -1

    private var d = 1f
    private var lastNs = 0L
    private var lastScreen = Screen.HOME
    private var lastKey = ""
    private var enter = 1f
    private var firePointer = -1
    private var pressPointer = -1
    private val values = HashMap<String, Float>()
    private val born = HashMap<String, Float>()
    private var dt = 0.016f

    /** Nilai 0..target yang bergerak halus. Kunci baru mulai dari 0. */
    fun tw(key: String, target: Float, dur: Float): Float {
        val cur = values[key] ?: 0f
        val next = if (cur < target) min(target, cur + dt / dur) else target
        values[key] = next
        return next
    }

    /** Kemajuan 0..1 animasi masuk, dihitung sejak kunci ini pertama digambar di layar ini. */
    fun appear(key: String, delay: Float, dur: Float): Float {
        val start = born.getOrPut(key) { time }
        return ((time - start - delay) / dur).coerceIn(0f, 1f)
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        d = resources.displayMetrics.density
        W = w / d
        H = h / d
    }

    private var skipIntro = false

    fun preview(name: String) {
        if (name == "loading") return
        skipIntro = true
        time = 10f
        when (name) {
            "home" -> {}
            "armory" -> page = Page.ARMORY
            else -> session.preview(name)
        }
    }

    val battle: Boolean
        get() = session.screen == Screen.MARK || session.screen == Screen.COUNTDOWN || session.screen == Screen.MATCH

    fun cameraProblem(): String? {
        val granted = context.checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        return if (!granted) "Izin kamera belum diberikan" else feed?.error
    }

    /** Kamera dan sensor hanya menyala selama perang; izin diminta sejak di lobi. */
    private fun syncDevices() {
        val want = if (battle) VISIBLE else GONE
        feed?.let {
            if (it.visibility != want) {
                it.visibility = want
                if (battle) session.aim.start() else session.aim.stop()
            }
            val zoom = if (session.scoped) 2f else 1f
            if (it.scaleX != zoom) {
                it.scaleX = zoom
                it.scaleY = zoom
            }
        }
        if (session.screen != lastScreen) {
            if (session.screen == Screen.LOBBY) {
                page = Page.NONE
                if (cameraProblem() != null) onNeedCamera()
            }
            if (!battle) firePointer = -1
            if (session.screen == Screen.MARK && !skipIntro) versusAt = time
            lastScreen = session.screen
        }
    }

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        dt = if (lastNs == 0L) 0.016f else min(0.05f, (now - lastNs) / 1_000_000_000f)
        lastNs = now
        time += dt
        session.update(dt)
        syncDevices()

        val key = "${session.screen}/$page"
        if (key != lastKey) {
            lastKey = key
            enter = 0f
            born.clear()
        }
        enter = min(1f, enter + dt / 0.25f)

        canvas.save()
        canvas.scale(d, d)
        ui.hits.clear()
        if (time < LOAD_TIME) {
            screens.loading(canvas, Ease.out(time / (LOAD_TIME - 0.2f)))
        } else when (session.screen) {
            Screen.HOME, Screen.LOBBY -> when (page) {
                Page.ARMORY -> screens.armory(canvas)
                Page.SETTINGS -> screens.settings(canvas)
                Page.HOWTO -> screens.howto(canvas)
                Page.NONE -> if (session.screen == Screen.HOME) screens.home(canvas) else screens.lobby(canvas)
            }
            Screen.BROWSE -> screens.browse(canvas)
            Screen.MARK -> if (time - versusAt < VERSUS_TIME) screens.versus(canvas, time - versusAt) else hud.mark(canvas)
            Screen.COUNTDOWN -> hud.countdown(canvas)
            Screen.MATCH -> hud.match(canvas)
            Screen.RESULT -> screens.result(canvas)
        }
        // dua panel membuka saat pindah layar menu
        if (enter < 1f && !battle) {
            val gap = Ease.out(enter) * (W / 2f + 40f)
            ui.poly(canvas, floatArrayOf(-40f, 0f, W / 2f - gap + 20f, 0f, W / 2f - gap - 20f, H, -40f, H), Theme.panelHi)
            ui.poly(canvas, floatArrayOf(W / 2f + gap + 20f, 0f, W + 40f, 0f, W + 40f, H, W / 2f + gap - 20f, H), Theme.panelHi)
        }
        if (session.connecting && time >= LOAD_TIME) screens.connecting(canvas)
        drawNotice(canvas)
        canvas.restore()
        postInvalidateOnAnimation()
    }

    private fun drawNotice(c: Canvas) {
        val age = session.noticeAge
        if (age > 2.5f) return
        val a = min(1f, min(age / 0.15f, (2.5f - age) / 0.3f))
        val tw = ui.width(session.notice, 13f) + 32f
        val y = if (battle) H * 0.2f else H - 40f
        ui.cut(c, W / 2f - tw / 2f, y, tw, 30f, Theme.alpha(Theme.black, 0.85f * a), Theme.alpha(Theme.orange, a))
        ui.center(c, session.notice, W / 2f, y + 20f, 13f, Theme.alpha(Theme.text, a))
    }

    // ------------------------------------------------------------ sentuhan

    private fun hitAt(x: Float, y: Float): Hit? = ui.hits.lastOrNull { x >= it.x && x <= it.x + it.w && y >= it.y && y <= it.y + it.h }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex
        val pid = e.getPointerId(i)
        val x = e.getX(i) / d
        val y = e.getY(i) / d
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val hit = hitAt(x, y) ?: return true
                if (session.screen == Screen.MATCH && hit.id != "leave") {
                    // kontrol perang bereaksi saat disentuh
                    when (hit.id) {
                        "fire" -> {
                            firePointer = pid
                            session.setTrigger(true)
                        }
                        "aim" -> {
                            session.scoped = !session.scoped
                            sfx.play(Sfx.S.TAP)
                        }
                        "nade" -> session.throwNade()
                        "shield" -> session.raiseShield()
                        "swap" -> session.swap()
                        "reload" -> session.reload()
                        "remark" -> session.startRemark()
                        "mark" -> session.markNow()
                    }
                } else {
                    pressPointer = pid
                    ui.pressed = hit.id
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (pid == firePointer) {
                    firePointer = -1
                    session.setTrigger(false)
                }
                if (pid == pressPointer) {
                    val id = ui.pressed
                    ui.pressed = null
                    pressPointer = -1
                    if (id != null && hitAt(x, y)?.id == id) click(id)
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                firePointer = -1
                pressPointer = -1
                ui.pressed = null
                session.setTrigger(false)
            }
        }
        return true
    }

    private fun click(id: String) {
        sfx.play(if (id == "back") Sfx.S.BACK else Sfx.S.TAP)
        when {
            id == "back" -> back()
            id == "cancel" -> {
                session.leave(false)
                session.openBrowse()
            }
            id == "leave" -> confirmLeave()
            id == "create" -> session.createRoom()
            id == "browse" -> session.openBrowse()
            id == "armory" -> {
                picked = store.primary
                page = Page.ARMORY
            }
            id == "howto" -> page = Page.HOWTO
            id == "settings" -> page = Page.SETTINGS
            id == "name" -> prompt("Nama pemain", store.name, "Maksimal 12 huruf", "Simpan") { if (it.isNotBlank()) store.name = it }
            id == "sound" -> store.sound = !store.sound
            id == "vibrate" -> store.vibrate = !store.vibrate
            id == "left" -> store.leftHanded = !store.leftHanded
            id.startsWith("gun") -> picked = id.removePrefix("gun").toInt()
            id == "buy" -> if (store.buy(picked)) {
                sfx.play(Sfx.S.PICK)
                session.say("${Guns.of(picked).name} jadi milikmu")
            }
            id == "primary" -> {
                store.primary = picked
                if (store.secondary == picked) store.secondary = 0
                if (session.role != 0) session.loadoutChanged()
            }
            id == "secondary" -> {
                if (store.primary == picked) session.say("Itu sudah senjata utama") else store.secondary = picked
            }
            id == "code" -> prompt("Kode room atau IP", "", "ABCD atau 192.168.x.x", "Gabung") { session.joinByCode(it) }
            id == "last" -> session.join(store.lastIp)
            id.startsWith("room") -> session.browse.live().getOrNull(id.removePrefix("room").toInt())?.let { session.join(it.ip) }
            id == "mode" -> session.toggleMode()
            id == "dur" -> session.cycleDuration()
            id.startsWith("color") -> session.pickColor(id.removePrefix("color").toInt())
            id == "ready" -> session.toggleReady()
            id == "start" -> session.startMarking()
            id == "mark" -> session.markNow()
            id == "again" -> session.backToLobby()
        }
    }

    private fun confirmLeave() {
        AlertDialog.Builder(context)
            .setTitle("Keluar dari room?")
            .setMessage(if (session.role == 1) "Kamu host, jadi room akan bubar." else "Kamu akan meninggalkan perang.")
            .setPositiveButton("Keluar") { _, _ -> session.leave(true) }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun prompt(title: String, initial: String, hint: String, ok: String, onOk: (String) -> Unit) {
        val input = EditText(context)
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        input.setText(initial)
        input.hint = hint
        input.setSingleLine()
        AlertDialog.Builder(context)
            .setTitle(title)
            .setView(input)
            .setPositiveButton(ok) { _, _ -> onOk(input.text.toString()) }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun back() {
        when {
            page != Page.NONE -> page = Page.NONE
            session.connecting -> {
                session.leave(false)
                session.openBrowse()
            }
            session.screen == Screen.BROWSE -> session.leave(true)
            battle -> confirmLeave()
            session.screen != Screen.HOME -> session.leave(true)
        }
    }

    /** true = biarkan sistem menutup aplikasi. */
    fun onBack(): Boolean {
        if (session.screen == Screen.HOME && page == Page.NONE) return true
        back()
        return false
    }
}
