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
    var arFeed: ArFeed? = null
    var onNeedCamera: () -> Unit = {}

    companion object {
        const val VERSION = "9.3"
        private const val LOAD_TIME = 10f
        private const val ROOM_LOAD_TIME = 4f
        private const val VERSUS_TIME = 2.8f
    }

    private var versusAt = -99f
    private var loadAt = 0f
    private var loadDur = LOAD_TIME
    var loading = true
        private set

    /** Sudut putar karaktermu di beranda dan lobi. */
    var charYaw = 0f
    private var spinVel = 0f
    private var spinPointer = -1
    private var spinX = 0f
    private var spinMoved = 0f
    var page = Page.NONE
    var picked = store.primary
    var pickedSkin = 0
    var skinTab = false
    /** Panjang fokus kamera dalam dp; perkiraan 65 derajat kalau kamera belum siap. */
    val focal: Float
        get() {
            val px = session.ar?.focalPx ?: feed?.focalPx ?: 0f
            return if (px > 0f) px / d else W * 0.785f
        }

    /** Perbesaran scope sesuai jenis senjata. */
    val zoom: Float
        get() = when (session.gun.cat) {
            SNIPER -> 4f
            RIFLE -> 2f
            HEAVY -> 2.5f
            else -> 1.5f
        }
    var W = 800f
    var H = 360f
    var time = 0f
    val firing: Boolean get() = firePointer != -1

    private var d = 1f
    private var lastNs = 0L
    private var sensing = false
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
        loading = false
        time = 10f
        when (name) {
            "home" -> {}
            "homeback" -> charYaw = 150f
            "armory" -> page = Page.ARMORY
            "skins" -> {
                page = Page.ARMORY
                picked = 5
                skinTab = true
                pickedSkin = 7
            }
            else -> session.preview(name)
        }
    }

    val battle: Boolean
        get() = session.screen == Screen.MARK || session.screen == Screen.COUNTDOWN || session.screen == Screen.MATCH ||
            session.screen == Screen.TRAINING

    fun cameraProblem(): String? {
        val granted = context.checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        return if (!granted) "Izin kamera belum diberikan" else if (session.ar != null) null else feed?.error
    }

    /** Kamera dan sensor hanya menyala selama perang dan latihan; izin diminta sejak di lobi. */
    private fun syncDevices() {
        val granted = context.checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        // sesi ARCore dibuka (dan dipasang kalau perlu) sejak lobi, bukan di tengah perang
        val entering = session.screen != lastScreen && (session.screen == Screen.LOBBY || session.screen == Screen.TRAINING)
        val ar = arFeed
        if (entering && granted) ar?.prepare()
        val useAr = battle && granted && ar?.ready == true
        ar?.let {
            val want = if (useAr) VISIBLE else GONE
            if (it.visibility != want) {
                it.visibility = want
                if (useAr) it.start() else {
                    it.stop()
                    it.clearDummy()
                }
            }
        }
        session.ar = if (useAr && ar?.ready == true) ar else null
        val plain = battle && session.ar == null
        feed?.let {
            val want = if (plain) VISIBLE else GONE
            if (it.visibility != want) it.visibility = want
        }
        // sensor arah tetap dipakai untuk menandai lawan
        if (battle != sensing) {
            sensing = battle
            if (battle) session.aim.start() else session.aim.stop()
        }
        val detecting = session.screen == Screen.MATCH
        feed?.detect = detecting
        arFeed?.detect = detecting
        val z = if (session.scoped) zoom else 1f
        for (view in listOfNotNull<View>(feed, arFeed)) {
            if (view.scaleX != z) {
                view.scaleX = z
                view.scaleY = z
            }
        }
        if (session.screen != lastScreen) {
            // layar loading sebelum masuk lobi room
            if (session.screen == Screen.LOBBY && (lastScreen == Screen.HOME || lastScreen == Screen.BROWSE) && !skipIntro) startLoading(ROOM_LOAD_TIME)
            else if (loading && session.screen != lastScreen && lastScreen == Screen.LOBBY) endLoading()
            if (session.screen == Screen.LOBBY) page = Page.NONE
            if ((session.screen == Screen.LOBBY || session.screen == Screen.TRAINING) && cameraProblem() != null) onNeedCamera()
            if (!battle) firePointer = -1
            if ((session.screen == Screen.MARK || (session.screen == Screen.COUNTDOWN && lastScreen == Screen.LOBBY)) && !skipIntro) versusAt = time
            lastScreen = session.screen
        }
    }

    private fun startLoading(seconds: Float) {
        loading = true
        loadAt = time
        loadDur = seconds
    }

    private fun endLoading() {
        loading = false
        sfx.stopMusic()
        born.clear()
        enter = 0f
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

        if (!dragging) {
            charYaw = (charYaw + spinVel * dt) % 360f
            spinVel *= kotlin.math.exp(-3f * dt)
        }
        // tahan sebentar di 100 persen
        if (loading && time - loadAt > loadDur + 0.5f) endLoading()

        canvas.save()
        canvas.scale(d, d)
        ui.hits.clear()
        if (loading) {
            sfx.startMusic()
            screens.loading(canvas, ((time - loadAt) / loadDur).coerceIn(0f, 1f))
        } else when (session.screen) {
            Screen.HOME, Screen.LOBBY -> when (page) {
                Page.ARMORY -> screens.armory(canvas)
                Page.SETTINGS -> screens.settings(canvas)
                Page.HOWTO -> screens.howto(canvas)
                Page.NONE -> if (session.screen == Screen.HOME) screens.home(canvas) else screens.lobby(canvas)
            }
            Screen.BROWSE -> screens.browse(canvas)
            Screen.MARK -> if (time - versusAt < VERSUS_TIME) screens.versus(canvas, time - versusAt) else hud.mark(canvas)
            Screen.COUNTDOWN -> if (time - versusAt < VERSUS_TIME && session.countdown > 3f) screens.versus(canvas, time - versusAt) else hud.countdown(canvas)
            Screen.TRAINING -> hud.training(canvas)
            Screen.MATCH -> hud.match(canvas)
            Screen.RESULT -> screens.result(canvas)
        }
        // dua panel membuka saat pindah layar menu
        if (enter < 1f && !battle) {
            val gap = Ease.out(enter) * (W / 2f + 40f)
            ui.poly(canvas, floatArrayOf(-40f, 0f, W / 2f - gap + 20f, 0f, W / 2f - gap - 20f, H, -40f, H), Theme.panelHi)
            ui.poly(canvas, floatArrayOf(W / 2f + gap + 20f, 0f, W + 40f, 0f, W + 40f, H, W / 2f + gap - 20f, H), Theme.panelHi)
        }
        if (session.connecting && !loading) screens.connecting(canvas)
        drawNotice(canvas)
        canvas.restore()
        postInvalidateOnAnimation()
    }

    private fun drawNotice(c: Canvas) {
        val age = session.noticeAge
        if (age > 2.5f) return
        val a = min(1f, min(age / 0.15f, (2.5f - age) / 0.3f))
        val tw = ui.width(session.notice, 13f) + 32f
        val y = if (battle) H * 0.24f else H - 40f
        ui.cut(c, W / 2f - tw / 2f, y, tw, 30f, Theme.alpha(Theme.black, 0.85f * a), Theme.alpha(Theme.orange, a))
        ui.center(c, session.notice, W / 2f, y + 20f, 13f, Theme.alpha(Theme.text, a))
    }

    // ------------------------------------------------------------ sentuhan

    private val dragging get() = spinPointer != -1

    private fun hitAt(x: Float, y: Float): Hit? = ui.hits.lastOrNull { x >= it.x && x <= it.x + it.w && y >= it.y && y <= it.y + it.h }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val i = e.actionIndex
        val pid = e.getPointerId(i)
        val x = e.getX(i) / d
        val y = e.getY(i) / d
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val hit = hitAt(x, y) ?: return true
                if (hit.id == "spin") {
                    spinPointer = pid
                    spinX = x
                    spinMoved = 0f
                    spinVel = 0f
                    return true
                }
                if ((session.screen == Screen.MATCH || session.screen == Screen.TRAINING) && hit.id != "leave" && hit.id != "back") {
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
                        "swap" -> {
                            sfx.play(Sfx.S.TAP)
                            session.swap()
                        }
                        "reload" -> session.reload()
                        "remark" -> session.startRemark()
                        "mark" -> session.markNow()
                    }
                } else {
                    pressPointer = pid
                    ui.pressed = hit.id
                    sfx.play(if (hit.id == "back") Sfx.S.BACK else Sfx.S.TAP)
                    sfx.buzz(8)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                val at = e.findPointerIndex(spinPointer)
                if (spinPointer != -1 && at >= 0) {
                    val nx = e.getX(at) / d
                    val turn = (nx - spinX) * 1.1f
                    spinX = nx
                    spinMoved += kotlin.math.abs(turn)
                    charYaw = (charYaw + turn) % 360f
                    spinVel = (turn / maxOf(dt, 0.008f)).coerceIn(-720f, 720f)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                if (pid == spinPointer) {
                    spinPointer = -1
                    // ketukan tanpa geser di beranda membuka gudang senjata
                    if (spinMoved < 8f && session.screen == Screen.HOME) click("armory")
                }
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
                spinPointer = -1
                ui.pressed = null
                session.setTrigger(false)
            }
        }
        return true
    }

    private fun click(id: String) {
        when {
            id == "skip" -> endLoading()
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
                skinTab = false
                page = Page.ARMORY
            }
            id == "howto" -> page = Page.HOWTO
            id == "settings" -> page = Page.SETTINGS
            id == "training" -> session.startTraining()
            id == "tabGun" -> skinTab = false
            id == "tabSkin" -> {
                skinTab = true
                pickedSkin = store.skin(picked)
            }
            id == "useSkin" -> store.setSkin(picked, pickedSkin)
            id == "buySkin" -> if (store.buySkin(pickedSkin)) {
                sfx.play(Sfx.S.PICK)
                store.setSkin(picked, pickedSkin)
                session.say("Skin ${Skins.of(pickedSkin).name} jadi milikmu")
            }
            id == "vest" -> session.toggleVest()
            id.startsWith("skin") -> pickedSkin = id.removePrefix("skin").toInt()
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
            id == "score" -> session.cycleScore()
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
            loading -> endLoading()
            page != Page.NONE -> page = Page.NONE
            session.connecting -> {
                session.leave(false)
                session.openBrowse()
            }
            session.screen == Screen.BROWSE -> session.leave(true)
            session.screen == Screen.TRAINING -> session.leave(true)
            battle -> confirmLeave()
            session.screen != Screen.HOME -> session.leave(true)
        }
    }

    /** true = biarkan sistem menutup aplikasi. */
    fun onBack(): Boolean {
        if (!loading && session.screen == Screen.HOME && page == Page.NONE) return true
        back()
        return false
    }
}
