package com.lightwars.ar

import android.content.Context
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.tan

enum class Screen { HOME, BROWSE, LOBBY, MARK, COUNTDOWN, MATCH, RESULT, TRAINING }

/** Arah seorang lawan menurut sensor HP ini. */
class Mark(val yaw: Float, val pitch: Float)
class Feed(val killer: String, val victim: String, val color: Int, val head: Boolean) { var age = 0f }
/** Boneka latihan: arah tempatnya berdiri. */
class Dummy(var yaw: Float, var pitch: Float) { var hp = Rules.HP; var downT = 0f; var flinch = 0f }
class Card(val title: String, val name: String, val color: Int) { var age = 0f }
class Row(val id: Int, val name: String, val color: Int, val kills: Int, val deaths: Int, val team: Int)

/**
 * Lobi, jaringan, dan aturan match. Host menghitung HP dan skor. Kena atau tidaknya ditentukan HP
 * penembak: ada orang di bidik kamera atau tidak. Kalau lawan lebih dari satu, arah sensor dipakai
 * untuk memilih siapa yang sedang dibidik.
 */
class Session(private val context: Context, val store: Store, val sfx: Sfx, val aim: AimSensor) {
    /** Orang yang terlihat kamera sekarang. */
    var seeing: () -> Body? = { null }
    var mapYaw = 0f
    /** Terisi selama kamera dijalankan ARCore. */
    var ar: ArFeed? = null
    var dummy: Dummy? = null
    var trShots = 0
    var trHits = 0
    var trKills = 0
    private var dummyWait = 0f
    var screen = Screen.HOME
    var role = 0 // 1 host, 2 tamu
    private val inbox = ConcurrentLinkedQueue<NetMsg>()
    private var host: NetHost? = null
    private var client: NetClient? = null
    val browse = Discovery(context)
    private var beacon: Discovery? = null

    var myId = 0
    val roster = LinkedHashMap<Int, Player>()
    var mode = Rules.DUEL
    var scoreIdx = 1
    var code = ""
    var hostIp = ""
    var connecting = false

    val marks = HashMap<Int, Mark>()
    var markTarget = -1
    var remarking = false

    var countdown = 0f
    private var lastTick = 0

    var slotIdx = 0
    val ammo = intArrayOf(0, 0)
    var reloadT = 0f
    private var shotCd = 0f
    var scoped = false
    private var trigger = false
    private var triggerUsed = false
    var kick = 0f
    var shots = 0
    private var previewFire = false
    private var reloadStage = 0
    var hitT = 0f
    var headHit = false
    var hurtT = 0f
    var hurtBy = -1
    /** Lawan yang terakhir kena tembakanmu; HP-nya ditampilkan sebentar. */
    var foeId = -1
    var foeT = 0f
    var killT = 0f

    val feed = ArrayList<Feed>()
    var card: Card? = null
    var rows: List<Row> = emptyList()
    var winTitle = ""
    var earned = 0

    var notice = ""
    var noticeAge = 99f

    private var clock = 0f
    private var sendT = 0f
    private var beaconT = 0f
    private var pingT = 0f

    val me: Player? get() = roster[myId]
    val target: Int get() = Rules.SCORES[scoreIdx]
    val gunIndex: Int get() = if (slotIdx == 0) store.primary else store.secondary
    val gun: Gun get() = Guns.of(gunIndex)

    fun team(p: Player) = if (mode == Rules.TEAM) p.slot % 2 else p.id
    fun foes(): List<Player> {
        val self = me ?: return emptyList()
        return roster.values.filter { it !== self && team(it) != team(self) }
    }

    fun teamKills(t: Int) = roster.values.filter { team(it) == t }.sumOf { it.kills }

    fun say(s: String) {
        notice = s
        noticeAge = 0f
    }

    // ------------------------------------------------------------ room

    fun openBrowse() {
        browse.listen()
        screen = Screen.BROWSE
    }

    fun createRoom() {
        leave(false)
        role = 1
        myId = 0
        hostIp = NetUtil.localIp()
        code = (1..4).map { "ABCDEFGHJKLMNPQRSTUVWXYZ".random() }.joinToString("")
        val h = NetHost(inbox)
        host = h
        h.start { inbox.add(NetMsg(0, "#ERROR $it")) }
        val p = Player(0)
        p.color = store.color
        p.gun = store.primary
        p.vest = store.vest && store.coins >= Rules.VEST_PRICE
        scoreIdx = store.score.coerceIn(0, Rules.SCORES.size - 1)
        roster[0] = p
        beacon = Discovery(context).also { it.startBeacon() }
        screen = Screen.LOBBY
        sendLobby()
    }

    fun join(ip: String) {
        leave(false)
        role = 2
        connecting = true
        hostIp = ip
        store.lastIp = ip
        client = NetClient(inbox).also { it.connect(ip) }
    }

    fun joinByCode(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        if (t.contains('.')) {
            join(t)
            return
        }
        val r = browse.live().firstOrNull { it.code.equals(t, true) }
        if (r != null) join(r.ip) else say("Kode ${t.uppercase()} tidak ditemukan di Wi-Fi ini.")
    }

    fun leave(goHome: Boolean = true) {
        host?.stop()
        host = null
        client?.stop()
        client = null
        beacon?.stop()
        beacon = null
        inbox.clear()
        role = 0
        connecting = false
        roster.clear()
        resetMatch()
        if (goHome) {
            browse.stop()
            screen = Screen.HOME
        }
    }

    fun toggleReady() {
        val m = me ?: return
        m.ready = !m.ready
        if (role == 2) client?.send("READY|${if (m.ready) 1 else 0}")
        sfx.play(Sfx.S.READY)
    }

    fun pickColor(c: Int) {
        if (roster.values.any { it.id != myId && it.color == c }) return
        store.color = c
        if (role == 1) {
            me?.color = c
            sendLobby()
        } else client?.send("COLOR|$c")
    }

    fun toggleMode() {
        if (role != 1) return
        mode = if (mode == Rules.DUEL) Rules.FFA else if (mode == Rules.FFA) Rules.TEAM else Rules.DUEL
        sendLobby()
    }

    fun cycleScore() {
        if (role != 1) return
        scoreIdx = (scoreIdx + 1) % Rules.SCORES.size
        store.score = scoreIdx
        sendLobby()
    }

    fun toggleVest() {
        if (!store.vest && store.coins < Rules.VEST_PRICE) {
            say("Koinmu kurang untuk rompi")
            return
        }
        store.vest = !store.vest
        if (role == 1) {
            me?.vest = store.vest
            sendLobby()
        } else if (role == 2) client?.send("VEST|${if (store.vest) 1 else 0}")
    }

    fun loadoutChanged() {
        me?.gun = store.primary
        if (role == 1) sendLobby() else client?.send("LOAD|${store.primary}")
    }

    fun startReason(): String = when {
        roster.size < 2 -> "Butuh minimal 2 pemain"
        mode == Rules.DUEL && roster.size != 2 -> "Duel hanya untuk 2 pemain: ganti mode"
        mode == Rules.FFA && roster.size > 4 -> "Lebih dari 4 pemain: ganti ke mode tim"
        roster.values.any { it.id != 0 && !it.ready } -> "Menunggu semua siap"
        else -> ""
    }

    private fun sendLobby() {
        if (role != 1) return
        if (screen == Screen.LOBBY) {
            var i = 0
            for (p in roster.values) p.slot = i++
        }
        val list = roster.values.joinToString(";") {
            "${it.id},${it.name},${it.color},${if (it.ready) 1 else 0},${it.ping},${it.gun},${if (it.marked) 1 else 0},${it.slot},${if (it.vest) 1 else 0}"
        }
        host?.broadcast("LOBBY|$mode|$scoreIdx|$code|$list")
        updateBeacon()
    }

    private fun updateBeacon() {
        val label = when (mode) {
            Rules.TEAM -> "tim"
            Rules.DUEL -> "duel 1 vs 1"
            else -> "semua lawan"
        }
        val busy = if (screen == Screen.LOBBY) 0 else 1
        beacon?.setBeacon("$BEACON_TAG|${me?.name ?: ""}|${roster.size}|$MAX_PLAYERS|$label|$busy|$code")
    }

    private fun applyLobby(f: List<String>) {
        mode = f[1].toInt()
        scoreIdx = f[2].toInt().coerceIn(0, Rules.SCORES.size - 1)
        code = f[3]
        val seen = HashSet<Int>()
        for (rec in f[4].split(';')) {
            val a = rec.split(',')
            if (a.size < 9) continue
            val id = a[0].toInt()
            seen.add(id)
            val p = roster.getOrPut(id) { Player(id) }
            p.color = a[2].toInt()
            p.ready = a[3] == "1"
            p.ping = a[4].toInt()
            p.gun = a[5].toInt()
            p.marked = a[6] == "1"
            p.slot = a[7].toInt()
            p.vest = a[8] == "1"
        }
        roster.keys.retainAll(seen)
        marks.keys.retainAll(seen)
    }

    // ------------------------------------------------------------ menandai lawan

    private fun resetMatch() {
        marks.clear()
        markTarget = -1
        remarking = false
        feed.clear()
        card = null
        dummy = null
        foeT = 0f
        killT = 0f
        trigger = false
        scoped = false
        hurtT = 0f
        hitT = 0f
    }

    fun startMarking() {
        if (role != 1 || startReason().isNotEmpty()) return
        for (p in roster.values) p.marked = false
        sendLobby()
        if (roster.size == 2) {
            host?.broadcast("GO")
            beginCountdown()
        } else {
            host?.broadcast("MARK")
            beginMarking()
        }
    }

    private fun beginMarking() {
        resetMatch()
        screen = Screen.MARK
        markTarget = others().firstOrNull()?.id ?: -1
        updateBeacon()
    }

    /** Semua pemain lain, termasuk teman satu tim supaya tidak tertukar dengan lawan. */
    fun others(): List<Player> = roster.values.filter { it.id != myId }

    /** Simpan arah bidik sekarang sebagai posisi lawan yang diminta. */
    fun markNow() {
        if (markTarget < 0 || !aim.available) return
        marks[markTarget] = Mark(aim.yaw, aim.pitch)
        sfx.play(Sfx.S.PICK)
        sfx.buzz(40)
        if (remarking) {
            remarking = false
            markTarget = -1
            say("Posisi diperbarui")
            return
        }
        nextMark()
    }

    private fun nextMark() {
        markTarget = others().firstOrNull { it.id !in marks }?.id ?: -1
        if (markTarget != -1 || screen != Screen.MARK) return
        me?.marked = true
        if (role == 1) {
            sendLobby()
            checkAllMarked()
        } else client?.send("MARKED")
    }

    /** Lawan yang sedang ditandai keluar dari room. */
    private fun dropTarget() {
        if (markTarget < 0 || markTarget in roster) return
        remarking = false
        nextMark()
    }

    /** Saat match: tandai ulang lawan yang tandanya paling dekat dengan bidik. */
    fun startRemark() {
        if (screen != Screen.MATCH || roster.size <= 2) return
        if (remarking) {
            remarking = false
            markTarget = -1
            return
        }
        val target = others().minByOrNull { p -> marks[p.id]?.let { distance(it) } ?: 999f } ?: return
        markTarget = target.id
        remarking = true
        scoped = false
    }

    private fun checkAllMarked() {
        if (role != 1 || screen != Screen.MARK) return
        if (roster.values.all { it.marked }) {
            host?.broadcast("GO")
            beginCountdown()
        }
    }

    private fun beginCountdown() {
        val direct = screen == Screen.LOBBY
        if (direct) resetMatch()
        for (p in roster.values) {
            p.hp = Rules.HP
            p.armor = if (p.vest) Rules.ARMOR else 0
            p.alive = true
            p.kills = 0
            p.deaths = 0
            p.nextShot = 0f
        }
        if (me?.vest == true) store.coins = maxOf(0, store.coins - Rules.VEST_PRICE)
        screen = Screen.COUNTDOWN
        // duel langsung mulai, jadi pengantar VS dapat waktunya sendiri
        countdown = if (direct) 6f else 3.5f
        lastTick = 4
        slotIdx = 0
        refill()
        shotCd = 0f
        updateBeacon()
    }

    // ------------------------------------------------------------ latihan

    fun startTraining() {
        leave(false)
        screen = Screen.TRAINING
        slotIdx = 0
        refill()
        shotCd = 0f
        trShots = 0
        trHits = 0
        trKills = 0
        dummyWait = 0.8f
    }

    private fun placeDummy() {
        val side = if (Math.random() < 0.5) -1f else 1f
        val off = if (trKills == 0) 0f else side * (25f + (Math.random() * 55).toFloat())
        val world = ar
        if (world != null && !world.placeDummy(off)) {
            dummyWait = 0.3f
            dummy = null
            return
        }
        dummy = Dummy(AimSensor.wrap(aim.yaw + off), if (trKills == 0) aim.pitch.coerceIn(-20f, 20f) else dummy?.pitch ?: 0f)
    }

    /** Tinggi boneka dalam derajat pandangan. */
    private val dummyDeg = 23f
    private val top = FloatArray(2)
    private val bottom = FloatArray(2)

    /** Ujung atas dan bawah boneka di layar (satuan fokus). false kalau boneka di belakang kamera. */
    fun dummyOnScreen(outTop: FloatArray, outBottom: FloatArray): Boolean {
        val d = dummy ?: return false
        ar?.let { return it.projectDummy(outTop, outBottom) }
        val yw = Math.toRadians(d.yaw.toDouble())
        val pt = Math.toRadians(d.pitch.toDouble())
        val h = tan(Math.toRadians(dummyDeg / 2.0))
        val cx = sin(yw) * cos(pt)
        val cy = cos(yw) * cos(pt)
        val cz = sin(pt)
        // arah tegak boneka di dunia, sehingga tetap tegak walau HP dimiringkan
        val ux = -sin(yw) * sin(pt)
        val uy = -cos(yw) * sin(pt)
        val uz = cos(pt)
        val a = aim.project((cx + ux * h).toFloat(), (cy + uy * h).toFloat(), (cz + uz * h).toFloat(), outTop)
        val b = aim.project((cx - ux * h).toFloat(), (cy - uy * h).toFloat(), (cz - uz * h).toFloat(), outBottom)
        return a && b
    }

    /** 0 meleset, 1 badan, 2 kepala. Posisi dibaca dari gambar boneka (lihat tools/build_assets.py). */
    fun dummyHit(slack: Float): Int {
        val d = dummy ?: return 0
        if (d.downT > 0f || !dummyOnScreen(top, bottom)) return 0
        val ax = bottom[0] - top[0]
        val ay = bottom[1] - top[1]
        val len = ax * ax + ay * ay
        if (len < 0.0001f) return 0
        // posisi bidik (tengah layar) pada gambar boneka: y dari atas, x dari tengah, satuan tinggi gambar
        val y = (-top[0] * ax - top[1] * ay) / len
        val x = (-top[0] * ay + top[1] * ax) / len
        val s = slack / dummyDeg
        if (hypot(x, y - 0.116f) <= 0.066f + s) return 2
        if (abs(x) <= 0.125f + s && y >= 0.20f - s && y <= 0.57f + s) return 1
        if (abs(x) <= 0.02f + s && y > 0.57f && y <= 0.98f) return 1
        return 0
    }

    // ------------------------------------------------------------ senjata

    private fun refill() {
        ammo[0] = Guns.of(store.primary).mag
        ammo[1] = Guns.of(store.secondary).mag
        reloadT = 0f
    }

    fun distance(m: Mark): Float = hypot(AimSensor.wrap(m.yaw - aim.yaw), m.pitch - aim.pitch)

    /** Siapa yang dianggap sedang dibidik kalau kamera melihat orang. */
    private fun aimedPlayer(): Player? {
        val list = others().filter { it.alive }
        if (roster.size <= 2) return list.firstOrNull()
        return list.minByOrNull { p -> marks[p.id]?.let { distance(it) } ?: 999f }
    }

    /** Kelonggaran bidik dalam piksel gambar kamera. */
    private fun slack() = gun.cone * (if (scoped) 1.2f else 2.2f)

    /** 0 = tidak ada orang di bidik, 1 = badan, 2 = kepala. */
    fun onTarget(): Int = if (screen == Screen.TRAINING) dummyHit(gun.cone * 0.08f) else seeing()?.hit(slack()) ?: 0

    fun setTrigger(on: Boolean) {
        trigger = on
        if (!on) triggerUsed = false else shoot()
    }

    fun swap() {
        slotIdx = 1 - slotIdx
        reloadT = 0f
        shotCd = 0.35f
        scoped = false
        sfx.foley(Sfx.F.SLIDE)
    }

    fun reload() {
        if (reloadT > 0f || ammo[slotIdx] >= gun.mag) return
        reloadT = gun.reload
        reloadStage = 0
        scoped = false
        sfx.foley(if (gun.cat == SHOTGUN) Sfx.F.SHELL else Sfx.F.MAG_OUT)
    }

    private fun shoot() {
        val training = screen == Screen.TRAINING
        if (!training) {
            val self = me ?: return
            if (screen != Screen.MATCH || !self.alive) return
        }
        if (shotCd > 0f || reloadT > 0f || remarking) return
        val g = gun
        if (!g.auto && triggerUsed) return
        triggerUsed = true
        if (ammo[slotIdx] <= 0) {
            sfx.play(Sfx.S.EMPTY)
            reload()
            return
        }
        ammo[slotIdx]--
        shotCd = g.cd
        kick = 1f
        shots++
        sfx.shot(gunIndex)
        if (gunIndex == 6) sfx.foley(Sfx.F.RACK, 380L)
        if (g.cat == SNIPER) sfx.foley(Sfx.F.BOLT, 550L)
        sfx.buzz(if (g.auto) 12 else 30)

        val zone = onTarget()
        val head = zone == 2 && g.cat != SHOTGUN
        val dmg = if (head) g.dmg * 3 / 2 else g.dmg
        if (training) {
            trShots++
            val d = dummy
            if (zone > 0 && d != null) {
                trHits++
                d.hp -= dmg
                d.flinch = 1f
                hitT = 0.3f
                headHit = head
                sfx.play(Sfx.S.TICK, 0.8f)
                if (d.hp <= 0) {
                    d.hp = 0
                    d.downT = 1.4f
                    trKills++
                    killT = 1f
                    sfx.play(Sfx.S.KILL)
                }
            }
        } else {
            val self = me ?: return
            val t = if (zone > 0) aimedPlayer() else null
            val id = t?.id ?: -1
            if (role == 1) hostShot(self, gunIndex, id, head) else client?.send("SHOT|$gunIndex|$id|${if (head) 1 else 0}")
        }
        if (ammo[slotIdx] == 0) reload()
    }

    // ------------------------------------------------------------ aturan (host)

    private fun hostShot(p: Player, g: Int, targetId: Int, head: Boolean) {
        if (screen != Screen.MATCH || !p.alive) return
        val gun = Guns.of(g)
        if (clock < p.nextShot) return
        p.nextShot = clock + gun.cd * 0.6f
        val v = roster[targetId] ?: return
        damage(p, v, if (head) gun.dmg * 3 / 2 else gun.dmg, head)
    }

    private fun damage(by: Player, v: Player, amount: Int, head: Boolean) {
        if (screen != Screen.MATCH || !v.alive || team(by) == team(v)) return
        val soaked = minOf(v.armor, amount)
        v.armor -= soaked
        v.hp -= amount - soaked
        val killed = v.hp <= 0
        if (killed) {
            v.hp = 0
            v.alive = false
            v.respawnT = Rules.RESPAWN
            v.deaths++
            by.kills++
        }
        sendState()
        event("HIT|${v.id}|${by.id}|$amount|${if (head) 1 else 0}")
        if (!killed) return
        event("KILL|${by.id}|${v.id}|${if (head) 1 else 0}")
        val score = if (mode == Rules.TEAM) teamKills(team(by)) else by.kills
        if (score >= target) finish()
    }

    private fun event(e: String) {
        host?.broadcast("EV|$e")
        handleEvent(e.split('|'))
    }

    private fun handleEvent(f: List<String>) {
        when (f[0]) {
            "HIT" -> {
                val v = f[1].toInt()
                val by = f[2].toInt()
                if (v == myId) {
                    hurtT = 0.8f
                    hurtBy = by
                    sfx.play(Sfx.S.HIT)
                    sfx.buzz(120)
                } else if (by == myId) {
                    hitT = 0.3f
                    foeId = v
                    foeT = 1.6f
                    headHit = f[4] == "1"
                    sfx.play(Sfx.S.TICK, 0.8f)
                }
            }
            "KILL" -> {
                val k = roster[f[1].toInt()] ?: return
                val v = roster[f[2].toInt()] ?: return
                val head = f[3] == "1"
                feed.add(Feed(k.name, v.name, Theme.player(k.color), head))
                if (k.id == myId) {
                    card = Card(if (head) "TEMBAKAN KEPALA" else "KAMU MENJATUHKAN", v.name, Theme.player(v.color))
                    sfx.play(Sfx.S.KILL)
                } else if (v.id == myId) {
                    card = Card("DIJATUHKAN OLEH", k.name, Theme.player(k.color))
                    sfx.play(Sfx.S.LOSE)
                }
            }
        }
    }

    private fun sendState() {
        val list = roster.values.joinToString(";") {
            "${it.id},${it.hp},${it.armor},${if (it.alive) 1 else 0},${it.kills},${it.deaths},${it.respawnT}"
        }
        host?.broadcast("ST|$list")
    }

    private fun applyState(f: List<String>) {
        for (rec in f[1].split(';')) {
            val a = rec.split(',')
            if (a.size < 7) continue
            val p = roster[a[0].toInt()] ?: continue
            p.hp = a[1].toInt()
            p.armor = a[2].toInt()
            p.alive = a[3] == "1"
            p.kills = a[4].toInt()
            p.deaths = a[5].toInt()
            p.respawnT = a[6].toFloat()
        }
    }

    private fun finish() {
        val list = roster.values.joinToString(";") { "${it.id},${it.name},${it.color},${it.kills},${it.deaths},${team(it)}" }
        host?.broadcast("END|$list")
        applyEnd(list)
    }

    private fun applyEnd(list: String) {
        rows = list.split(';').map { it.split(',') }.filter { it.size >= 6 }
            .map { Row(it[0].toInt(), it[1], it[2].toInt(), it[3].toInt(), it[4].toInt(), it[5].toInt()) }
            .sortedWith(compareByDescending<Row> { it.kills }.thenBy { it.deaths })
        val mine = rows.firstOrNull { it.id == myId }
        val top = rows.firstOrNull()
        var won = false
        if (mode == Rules.TEAM) {
            val a = rows.filter { it.team == 0 }.sumOf { it.kills }
            val b = rows.filter { it.team == 1 }.sumOf { it.kills }
            winTitle = if (a == b) "SERI" else if (a > b) "TIM A MENANG" else "TIM B MENANG"
            won = a != b && mine?.team == (if (a > b) 0 else 1)
        } else if (top != null) {
            val tie = rows.size > 1 && rows[1].kills == top.kills && rows[1].deaths == top.deaths
            winTitle = if (tie) "SERI" else if (top.id == myId) "KAMU MENANG" else "${top.name.uppercase()} MENANG"
            won = !tie && top.id == myId
        }
        earned = if (mine != null) store.record(won, mine.kills, mine.deaths) else 0
        screen = Screen.RESULT
        trigger = false
        scoped = false
        card = null
        sfx.play(if (won) Sfx.S.WIN else Sfx.S.LOSE)
    }

    fun backToLobby() {
        if (role != 1) return
        host?.broadcast("BACK")
        toLobby()
        sendLobby()
    }

    private fun toLobby() {
        resetMatch()
        for (p in roster.values) {
            p.ready = false
            p.marked = false
        }
        screen = Screen.LOBBY
    }

    // ------------------------------------------------------------ pratinjau untuk tangkapan layar

    private var autoStart = false

    fun preview(name: String) {
        if (name == "hosttest") {
            createRoom()
            autoStart = true
            return
        }
        if (name == "training" || name == "sniper") {
            if (name == "sniper") {
                startTraining()
                store.primary = 8
                refill()
                scoped = true
            } else startTraining()
            return
        }
        role = 1
        myId = 0
        code = "KTRW"
        hostIp = "192.168.43.1"
        roster.clear()
        val guns = intArrayOf(4, 5)
        for (i in 0 until 2) {
            val p = Player(i)
            p.color = i
            p.slot = i
            p.gun = guns[i]
            p.ready = true
            p.vest = i == 0
            p.kills = 9 - i * 2
            p.deaths = 2 + i
            roster[i] = p
        }
        when (name) {
            "lobby" -> screen = Screen.LOBBY
            "match", "ads", "fire" -> {
                screen = Screen.MATCH
                refill()
                ammo[0] = 21
                me?.armor = 34
                me?.hp = 72
                roster[1]?.hp = 45
                foeId = 1
                foeT = 999f
                if (name == "ads") scoped = true
                if (name == "fire") {
                    store.setSkin(4, 7)
                    previewFire = true
                }
            }
            "result" -> {
                winTitle = "KAMU MENANG"
                earned = 225
                rows = roster.values.map { Row(it.id, it.name, it.color, it.kills, it.deaths, it.id) }
                screen = Screen.RESULT
            }
        }
    }

    // ------------------------------------------------------------ loop

    fun update(dt: Float) {
        clock += dt
        while (true) {
            val m = inbox.poll() ?: break
            try {
                if (role == 1) fromClient(m) else if (role == 2) fromHost(m.line)
            } catch (e: Exception) {
                // pesan rusak diabaikan
            }
        }

        if (autoStart && screen == Screen.LOBBY && startReason().isEmpty()) {
            autoStart = false
            startMarking()
        }

        noticeAge += dt
        kick = maxOf(0f, kick - dt * 8f)
        if (previewFire && kick < 0.6f) {
            kick = 1f
            shots++
            hitT = 0.3f
        }
        foeT = maxOf(0f, foeT - dt)
        killT = maxOf(0f, killT - dt)
        hitT = maxOf(0f, hitT - dt)
        hurtT = maxOf(0f, hurtT - dt)
        shotCd = maxOf(0f, shotCd - dt)
        for (x in feed) x.age += dt
        feed.removeAll { it.age > 4f }
        card?.let {
            it.age += dt
            if (it.age > 2.2f) card = null
        }

        if (role == 1) {
            beaconT -= dt
            if (beaconT <= 0f) {
                beaconT = 1f
                updateBeacon()
            }
            pingT -= dt
            if (pingT <= 0f) {
                pingT = 2f
                host?.broadcast("PING|${System.currentTimeMillis()}")
            }
        }

        if (screen == Screen.COUNTDOWN) {
            countdown -= dt
            val n = kotlin.math.ceil(countdown).toInt()
            if (n != lastTick && n in 1..3) {
                lastTick = n
                sfx.play(Sfx.S.TICK)
            }
            if (countdown <= 0f) {
                screen = Screen.MATCH
                sfx.play(Sfx.S.GO)
            }
        } else if (screen == Screen.MATCH) {
            play(dt)
        } else if (screen == Screen.TRAINING) {
            train(dt)
        }
    }

    private fun reloading(dt: Float) {
        if (reloadT <= 0f) return
        reloadT -= dt
        val done = 1f - reloadT / gun.reload
        if (reloadStage == 0 && done > 0.55f) {
            reloadStage = 1
            sfx.foley(if (gun.cat == SHOTGUN) Sfx.F.SHELL else Sfx.F.MAG_IN)
        }
        if (reloadStage == 1 && done > 0.82f) {
            reloadStage = 2
            sfx.foley(if (gun.cat == SHOTGUN) Sfx.F.RACK else if (gun.cat == PISTOL) Sfx.F.SLIDE else Sfx.F.BOLT)
        }
        if (reloadT <= 0f) {
            reloadT = 0f
            ammo[slotIdx] = gun.mag
        }
    }

    private fun train(dt: Float) {
        reloading(dt)
        if (trigger) shoot()
        val d = dummy
        if (d == null) {
            dummyWait -= dt
            if (dummyWait <= 0f) placeDummy()
            return
        }
        d.flinch = maxOf(0f, d.flinch - dt * 6f)
        if (d.downT > 0f) {
            d.downT -= dt
            if (d.downT <= 0f) placeDummy()
        }
    }

    private fun play(dt: Float) {
        val self = me ?: return
        reloading(dt)
        if (!self.alive) {
            refill()
            scoped = false
        }
        if (trigger) shoot()

        if (role == 1) {
            for (p in roster.values) {
                if (!p.alive) {
                    p.respawnT -= dt
                    if (p.respawnT <= 0f) {
                        p.alive = true
                        p.hp = Rules.HP
                        p.armor = if (p.vest) Rules.ARMOR else 0
                    }
                }
            }
            sendT -= dt
            if (sendT <= 0f) {
                sendT = 0.1f
                sendState()
            }
        }
    }

    // ------------------------------------------------------------ pesan: host

    private fun fromClient(m: NetMsg) {
        val h = host ?: return
        if (m.line.startsWith("#ERROR")) {
            say("Room gagal dibuka: " + m.line.removePrefix("#ERROR").trim())
            leave(true)
            return
        }
        val f = m.line.split('|')
        if (f[0] == "JOIN" && f.size >= 5) {
            if (screen != Screen.LOBBY) {
                h.sendTo(m.from, "BUSY")
                return
            }
            var color = (f[1].toIntOrNull() ?: 0).coerceIn(0, Theme.players.size - 1)
            while (roster.values.any { it.color == color }) color = (color + 1) % Theme.players.size
            val p = Player(m.from)
            p.color = color
            p.gun = f[2].toIntOrNull() ?: 0
            p.vest = f[3] == "1"
            roster[m.from] = p
            h.sendTo(m.from, "WELCOME|${m.from}")
            sendLobby()
            sfx.play(Sfx.S.PICK)
            return
        }
        val p = roster[m.from] ?: return
        when (f[0]) {
            "#LEFT" -> {
                roster.remove(p.id)
                marks.remove(p.id)
                say("${p.name} keluar")
                sendLobby()
                // kalau tinggal satu pihak, perang tidak bisa lanjut
                val oneSide = roster.values.map { team(it) }.distinct().size < 2
                if (oneSide && screen == Screen.MATCH) finish()
                else if (oneSide && (screen == Screen.MARK || screen == Screen.COUNTDOWN)) backToLobby()
                else {
                    dropTarget()
                    checkAllMarked()
                }
            }
            "READY" -> {
                p.ready = f.getOrNull(1) == "1"
                sendLobby()
            }
            "COLOR" -> {
                val c = f.getOrNull(1)?.toIntOrNull() ?: return
                if (c in Theme.players.indices && roster.values.none { it !== p && it.color == c }) {
                    p.color = c
                    sendLobby()
                }
            }
            "LOAD" -> {
                p.gun = f.getOrNull(1)?.toIntOrNull() ?: return
                sendLobby()
            }
            "PONG" -> {
                val t = f.getOrNull(1)?.toLongOrNull() ?: return
                p.ping = (System.currentTimeMillis() - t).toInt().coerceIn(0, 999)
            }
            "VEST" -> {
                p.vest = f.getOrNull(1) == "1"
                sendLobby()
            }
            "MARKED" -> {
                p.marked = true
                sendLobby()
                checkAllMarked()
            }
            "SHOT" -> if (f.size >= 4) hostShot(p, f[1].toInt(), f[2].toInt(), f[3] == "1")
        }
    }

    // ------------------------------------------------------------ pesan: tamu

    private fun fromHost(line: String) {
        val f = line.split('|')
        when {
            line == "#CONNECTED" -> {
                connecting = false
                client?.send("JOIN|${store.color}|${store.primary}|${if (store.vest && store.coins >= Rules.VEST_PRICE) 1 else 0}|2")
            }
            line.startsWith("#ERROR") -> {
                say("Tidak bisa terhubung ke host")
                leave(false)
                screen = Screen.BROWSE
            }
            line == "#CLOSED" -> {
                say("Koneksi ke host terputus")
                leave(true)
            }
            line == "FULL" || line == "BUSY" -> {
                say(if (line == "FULL") "Room penuh" else "Match sedang berjalan")
                leave(false)
                screen = Screen.BROWSE
            }
            f[0] == "WELCOME" -> {
                myId = f[1].toInt()
                screen = Screen.LOBBY
            }
            f[0] == "LOBBY" -> {
                applyLobby(f)
                dropTarget()
            }
            f[0] == "PING" -> client?.send("PONG|${f[1]}")
            line == "MARK" -> beginMarking()
            line == "GO" -> beginCountdown()
            f[0] == "ST" -> applyState(f)
            f[0] == "EV" -> handleEvent(f.drop(1))
            f[0] == "END" -> applyEnd(f[1])
            line == "BACK" -> toLobby()
        }
    }
}
