package com.lightwars.ar

import android.content.Context
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.hypot

enum class Screen { HOME, BROWSE, LOBBY, MARK, COUNTDOWN, MATCH, RESULT }

/** Arah seorang lawan menurut sensor HP ini. */
class Mark(val yaw: Float, val pitch: Float)
class Feed(val killer: String, val victim: String, val color: Int, val head: Boolean) { var age = 0f }
class Card(val title: String, val name: String, val color: Int) { var age = 0f }
class Nade(val target: Int) { var t = 0f }
class Row(val id: Int, val name: String, val color: Int, val kills: Int, val deaths: Int, val team: Int)

/**
 * Lobi, jaringan, dan aturan match. Host menghitung HP dan skor. Kena atau tidaknya ditentukan
 * HP penembak dari arah sensor terhadap posisi lawan yang sudah ditandai.
 */
class Session(private val context: Context, val store: Store, val sfx: Sfx, val aim: AimSensor) {
    var screen = Screen.HOME
    var role = 0 // 1 host, 2 tamu
    private val inbox = ConcurrentLinkedQueue<NetMsg>()
    private var host: NetHost? = null
    private var client: NetClient? = null
    val browse = Discovery(context)
    private var beacon: Discovery? = null

    var myId = 0
    val roster = LinkedHashMap<Int, Player>()
    var mode = Rules.FFA
    var durIdx = 1
    var code = ""
    var hostIp = ""
    var connecting = false

    val marks = HashMap<Int, Mark>()
    var markTarget = -1
    var remarking = false

    var timeLeft = 0f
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
    private var previewMarks = 0f
    private var reloadStage = 0
    var hitT = 0f
    var headHit = false
    var hurtT = 0f
    var hurtBy = -1
    var nadeCd = 0f
    var shieldCd = 0f
    var nadeWarn = 0f
    var nade: Nade? = null
    var pickup: Mark? = null
    private var pickupT = 12f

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
    val duration: Int get() = Rules.DURATIONS[durIdx]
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

    private fun clean(s: String) = s.replace(Regex("[|;,\\n\\r]"), "_").trim().take(12).ifEmpty { "Pemain" }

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
        p.name = clean(store.name)
        p.color = store.color
        p.gun = store.primary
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
        mode = 1 - mode
        sendLobby()
    }

    fun cycleDuration() {
        if (role != 1) return
        durIdx = (durIdx + 1) % Rules.DURATIONS.size
        sendLobby()
    }

    fun loadoutChanged() {
        me?.gun = store.primary
        if (role == 1) sendLobby() else client?.send("LOAD|${store.primary}")
    }

    fun startReason(): String = when {
        roster.size < 2 -> "Butuh minimal 2 pemain"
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
            "${it.id},${it.name},${it.color},${if (it.ready) 1 else 0},${it.ping},${it.gun},${if (it.marked) 1 else 0},${it.slot}"
        }
        host?.broadcast("LOBBY|$mode|$durIdx|$code|$list")
        updateBeacon()
    }

    private fun updateBeacon() {
        val label = if (mode == Rules.TEAM) "tim" else "semua lawan"
        val busy = if (screen == Screen.LOBBY) 0 else 1
        beacon?.setBeacon("DUELZ1|${clean(store.name)}|${roster.size}|$MAX_PLAYERS|$label|$busy|$code")
    }

    private fun applyLobby(f: List<String>) {
        mode = f[1].toInt()
        durIdx = f[2].toInt().coerceIn(0, Rules.DURATIONS.size - 1)
        code = f[3]
        val seen = HashSet<Int>()
        for (rec in f[4].split(';')) {
            val a = rec.split(',')
            if (a.size < 8) continue
            val id = a[0].toInt()
            seen.add(id)
            val p = roster.getOrPut(id) { Player(id) }
            p.name = a[1]
            p.color = a[2].toInt()
            p.ready = a[3] == "1"
            p.ping = a[4].toInt()
            p.gun = a[5].toInt()
            p.marked = a[6] == "1"
            p.slot = a[7].toInt()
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
        nade = null
        pickup = null
        trigger = false
        scoped = false
        hurtT = 0f
        hitT = 0f
        nadeWarn = 0f
    }

    fun startMarking() {
        if (role != 1 || startReason().isNotEmpty()) return
        for (p in roster.values) p.marked = false
        sendLobby()
        host?.broadcast("MARK")
        beginMarking()
    }

    private fun beginMarking() {
        resetMatch()
        screen = Screen.MARK
        markTarget = foes().firstOrNull()?.id ?: -1
        updateBeacon()
    }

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
        markTarget = foes().firstOrNull { it.id !in marks }?.id ?: -1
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
        if (screen != Screen.MATCH) return
        if (remarking) {
            remarking = false
            markTarget = -1
            return
        }
        val target = foes().minByOrNull { p -> marks[p.id]?.let { distance(it) } ?: 999f } ?: return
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
        for (p in roster.values) {
            p.hp = Rules.HP
            p.armor = 0
            p.alive = true
            p.kills = 0
            p.deaths = 0
            p.shieldT = 0f
            p.nextShot = 0f
            p.nextNade = 0f
            p.nextShield = 0f
        }
        screen = Screen.COUNTDOWN
        countdown = 3.5f
        lastTick = 4
        timeLeft = duration.toFloat()
        slotIdx = 0
        refill()
        shotCd = 0f
        nadeCd = 0f
        shieldCd = 0f
        pickupT = 12f
    }

    // ------------------------------------------------------------ senjata

    private fun refill() {
        ammo[0] = Guns.of(store.primary).mag
        ammo[1] = Guns.of(store.secondary).mag
        reloadT = 0f
    }

    fun distance(m: Mark): Float = hypot(AimSensor.wrap(m.yaw - aim.yaw), m.pitch - aim.pitch)

    /** Lawan hidup yang berada dalam kerucut bidik, atau null. */
    fun inCone(cone: Float): Player? {
        var best: Player? = null
        var bestD = cone
        for (p in foes()) {
            if (!p.alive) continue
            val m = marks[p.id] ?: continue
            // badan lebih tinggi daripada lebar
            val d = hypot(AimSensor.wrap(m.yaw - aim.yaw), (m.pitch - aim.pitch) * 0.6f)
            if (d <= bestD) {
                bestD = d
                best = p
            }
        }
        return best
    }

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
        val self = me ?: return
        if (screen != Screen.MATCH || !self.alive || shotCd > 0f || reloadT > 0f || remarking) return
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

        val box = pickup
        if (box != null && distance(box) < 9f) {
            pickup = null
            sfx.play(Sfx.S.PICK)
            say("Armor +${Rules.ARMOR}")
            if (role == 1) self.armor = Rules.ARMOR else client?.send("PICK")
        }

        val t = inCone(if (scoped) g.cone * 0.75f else g.cone)
        val m = t?.let { marks[it.id] }
        // bidik sedikit di atas titik tanda dihitung kena kepala
        val head = m != null && g.cat != SHOTGUN &&
            aim.pitch - m.pitch > 3.5f && abs(AimSensor.wrap(m.yaw - aim.yaw)) < 3f
        val id = t?.id ?: -1
        if (role == 1) hostShot(self, gunIndex, id, head) else client?.send("SHOT|$gunIndex|$id|${if (head) 1 else 0}")
        if (ammo[slotIdx] == 0) reload()
    }

    fun throwNade() {
        val self = me ?: return
        if (screen != Screen.MATCH || !self.alive || nadeCd > 0f) return
        nadeCd = Rules.NADE_CD
        val target = inCone(Rules.NADE_CONE)?.id ?: -1
        nade = Nade(target)
        sfx.play(Sfx.S.TICK)
        if (target >= 0) {
            if (role == 1) warnNade(target) else client?.send("THROW|$target")
        }
    }

    fun raiseShield() {
        val self = me ?: return
        if (screen != Screen.MATCH || !self.alive || shieldCd > 0f) return
        shieldCd = Rules.SHIELD_CD
        self.shieldT = Rules.SHIELD_TIME
        sfx.play(Sfx.S.SHIELD)
        if (role == 2) client?.send("SHIELD")
    }

    // ------------------------------------------------------------ aturan (host)

    private fun warnNade(target: Int) {
        if (target == myId) nadeWarn = Rules.NADE_FUSE else host?.sendTo(target, "WARN")
    }

    private fun hostShot(p: Player, g: Int, targetId: Int, head: Boolean) {
        if (screen != Screen.MATCH || !p.alive) return
        val gun = Guns.of(g)
        if (clock < p.nextShot) return
        p.nextShot = clock + gun.cd * 0.6f
        if (p.id != myId) sfx.farShot(g)
        host?.broadcast("FIRE|${p.id}|$g")
        val v = roster[targetId] ?: return
        damage(p, v, if (head) gun.dmg * 3 / 2 else gun.dmg, head)
    }

    private fun damage(by: Player, v: Player, amount: Int, head: Boolean) {
        if (screen != Screen.MATCH || !v.alive || team(by) == team(v)) return
        if (v.shieldT > 0f) {
            event("BLOCK|${v.id}|${by.id}")
            return
        }
        val soaked = minOf(v.armor, amount)
        v.armor -= soaked
        v.hp -= amount - soaked
        event("HIT|${v.id}|${by.id}|$amount|${if (head) 1 else 0}")
        if (v.hp <= 0) {
            v.hp = 0
            v.alive = false
            v.respawnT = Rules.RESPAWN
            v.deaths++
            by.kills++
            event("KILL|${by.id}|${v.id}|${if (head) 1 else 0}")
        }
        sendState()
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
                    hurtT = 0.6f
                    hurtBy = by
                    sfx.play(Sfx.S.HIT)
                    sfx.buzz(70)
                } else if (by == myId) {
                    hitT = 0.3f
                    headHit = f[4] == "1"
                    sfx.play(Sfx.S.TICK, 0.8f)
                }
            }
            "BLOCK" -> {
                val v = f[1].toInt()
                if (v == myId || f[2].toInt() == myId) {
                    sfx.play(Sfx.S.SHIELD, 0.5f)
                    say(if (v == myId) "Tamengmu menahan tembakan" else "Tembakanmu ditahan tameng")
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
                    nade = null
                    sfx.play(Sfx.S.LOSE)
                }
            }
        }
    }

    private fun sendState() {
        val list = roster.values.joinToString(";") {
            "${it.id},${it.hp},${it.armor},${if (it.alive) 1 else 0},${it.kills},${it.deaths},${it.respawnT}"
        }
        host?.broadcast("ST|$timeLeft|$list")
    }

    private fun applyState(f: List<String>) {
        timeLeft = f[1].toFloat()
        for (rec in f[2].split(';')) {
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
            winTitle = if (tie) "SERI" else "${top.name} JUARA"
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

    fun preview(name: String) {
        role = 1
        myId = 0
        code = "KTRW"
        hostIp = "192.168.43.1"
        roster.clear()
        val names = listOf("Raka", "Dimas", "Sinta", "Bayu")
        val guns = intArrayOf(4, 5, 2, 8)
        for (i in 0 until 4) {
            val p = Player(i)
            p.name = names[i]
            p.color = i
            p.slot = i
            p.gun = guns[i]
            p.ready = i != 3
            p.kills = 9 - i * 2
            p.deaths = 2 + i
            roster[i] = p
        }
        when (name) {
            "lobby" -> screen = Screen.LOBBY
            "match", "ads", "reload" -> {
                screen = Screen.MATCH
                timeLeft = 154f
                refill()
                ammo[0] = 21
                previewMarks = 2.5f
                if (name == "ads") scoped = true
                if (name == "reload") reload()
                pickupT = 999f
            }
            "result" -> {
                winTitle = "Raka JUARA"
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

        noticeAge += dt
        if (previewMarks > 0f) {
            previewMarks -= dt
            if (previewMarks <= 0f) {
                marks[1] = Mark(aim.yaw + 4f, aim.pitch + 1f)
                marks[2] = Mark(aim.yaw - 17f, aim.pitch)
                marks[3] = Mark(aim.yaw + 120f, aim.pitch)
            }
        }
        kick = maxOf(0f, kick - dt * 8f)
        hitT = maxOf(0f, hitT - dt)
        hurtT = maxOf(0f, hurtT - dt)
        nadeWarn = maxOf(0f, nadeWarn - dt)
        shotCd = maxOf(0f, shotCd - dt)
        nadeCd = maxOf(0f, nadeCd - dt)
        shieldCd = maxOf(0f, shieldCd - dt)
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
        }
    }

    private fun play(dt: Float) {
        val self = me ?: return
        timeLeft = maxOf(0f, timeLeft - dt)
        if (role == 2) self.shieldT = maxOf(0f, self.shieldT - dt)

        if (reloadT > 0f) {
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
        if (!self.alive) {
            refill()
            scoped = false
        }
        if (trigger) shoot()

        nade?.let {
            it.t += dt
            if (it.t >= Rules.NADE_FUSE) {
                nade = null
                sfx.play(Sfx.S.BOOM)
                if (it.target >= 0) {
                    if (role == 1) roster[it.target]?.let { v -> damage(self, v, Rules.NADE_DMG, false) }
                    else client?.send("NADE|${it.target}")
                }
            }
        }

        // kotak armor muncul di arah acak di sekitar pandangan
        if (pickup == null) {
            pickupT -= dt
            if (pickupT <= 0f) {
                pickupT = 18f
                val side = if (Math.random() < 0.5) -1f else 1f
                pickup = Mark(AimSensor.wrap(aim.yaw + side * (50f + (Math.random() * 90).toFloat())), -12f)
            }
        }

        if (role == 1) {
            for (p in roster.values) {
                p.shieldT = maxOf(0f, p.shieldT - dt)
                if (!p.alive) {
                    p.respawnT -= dt
                    if (p.respawnT <= 0f) {
                        p.alive = true
                        p.hp = Rules.HP
                        p.armor = 0
                        p.shieldT = 1.5f
                    }
                }
            }
            sendT -= dt
            if (sendT <= 0f) {
                sendT = 0.1f
                sendState()
            }
            if (timeLeft <= 0f) finish()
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
        if (f[0] == "JOIN" && f.size >= 4) {
            if (screen != Screen.LOBBY) {
                h.sendTo(m.from, "BUSY")
                return
            }
            var color = (f[2].toIntOrNull() ?: 0).coerceIn(0, Theme.players.size - 1)
            while (roster.values.any { it.color == color }) color = (color + 1) % Theme.players.size
            val p = Player(m.from)
            p.name = clean(f[1])
            p.color = color
            p.gun = f[3].toIntOrNull() ?: 0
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
            "MARKED" -> {
                p.marked = true
                sendLobby()
                checkAllMarked()
            }
            "SHOT" -> if (f.size >= 4) hostShot(p, f[1].toInt(), f[2].toInt(), f[3] == "1")
            "THROW" -> warnNade(f[1].toInt())
            "NADE" -> if (clock >= p.nextNade) {
                p.nextNade = clock + Rules.NADE_CD * 0.7f
                roster[f[1].toInt()]?.let { damage(p, it, Rules.NADE_DMG, false) }
            }
            "SHIELD" -> if (clock >= p.nextShield) {
                p.nextShield = clock + Rules.SHIELD_CD * 0.8f
                p.shieldT = Rules.SHIELD_TIME
            }
            "PICK" -> p.armor = Rules.ARMOR
        }
    }

    // ------------------------------------------------------------ pesan: tamu

    private fun fromHost(line: String) {
        val f = line.split('|')
        when {
            line == "#CONNECTED" -> {
                connecting = false
                client?.send("JOIN|${clean(store.name)}|${store.color}|${store.primary}")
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
            f[0] == "FIRE" -> if (f[1].toInt() != myId) sfx.farShot(f[2].toInt())
            line == "WARN" -> {
                nadeWarn = Rules.NADE_FUSE
                sfx.play(Sfx.S.TICK)
            }
            f[0] == "END" -> applyEnd(f[1])
            line == "BACK" -> toLobby()
        }
    }
}
