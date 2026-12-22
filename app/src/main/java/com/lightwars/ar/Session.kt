package com.lightwars.ar

import android.content.Context
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.random.Random

enum class Screen { HOME, BROWSE, LOBBY, COUNTDOWN, MATCH, RESULT }

class ChatLine(val who: String, val color: Int, val text: String) {
    var age = 0f
}

class FeedLine(val text: String, val color: Int) {
    var age = 0f
}

class Ring(val x: Float, val y: Float, val color: Int) {
    var age = 0f
}

class FloatText(val x: Float, val y: Float, val text: String, val color: Int) {
    var age = 0f
}

class ResultRow(
    val id: Int, val name: String, val color: Int,
    val score: Int, val deaths: Int, val streak: Int, val team: Int
)

class ResultData(val rows: List<ResultRow>, val winLabel: String, val iWon: Boolean, val mvpId: Int)

/** Alur lobby, jaringan, dan match. Tidak menggambar apa pun; GameView hanya membaca state di sini. */
class Session(private val ctx: Context, val store: Store, val sfx: Sfx) {
    companion object {
        val QUICK = listOf("Siap?", "Ayo mulai", "Tunggu dulu", "GG", "Mantap", "Sini kalau berani")
        val LIMITS = intArrayOf(5, 10, 15)
        const val STEP = 1f / 60f
    }

    var screen = Screen.HOME
    var role = 0 // 0 tidak ada, 1 host, 2 klien
    private val inbox = ConcurrentLinkedQueue<NetMsg>()
    private var host: NetHost? = null
    private var client: NetClient? = null
    val browse = Discovery(ctx)
    private var beacon: Discovery? = null

    var myId = 0
    val roster = LinkedHashMap<Int, Player>()
    var mapIdx = 0
    var mode = Rules.MODE_FFA
    var limitIdx = 0
    var pickupsOn = true
    var roomName = ""
    var hostIp = ""

    var sim: Sim? = null
    val chat = ArrayList<ChatLine>()
    val feed = ArrayList<FeedLine>()
    val beams = ArrayList<BeamFx>()
    val rings = ArrayList<Ring>()
    val floats = ArrayList<FloatText>()
    val flash = HashMap<Int, Float>()
    var shake = 0f
    var countdown = 0f
    private var lastTick = 99
    var notice = ""
    var noticeAge = 99f
    var result: ResultData? = null
    var newAch: List<Achievement> = emptyList()
    var connecting = false

    // input pemain lokal (diisi GameView)
    var inMx = 0f
    var inMy = 0f
    var inAim = 0f
    var inFire = false

    private var acc = 0f
    private var snapCount = 0
    private var sendT = 0f
    private var beaconT = 0f
    private var pingT = 0f

    val me: Player? get() = roster[myId]
    val limit: Int get() = LIMITS[limitIdx]
    val map: MapDef get() = Maps.all[mapIdx]

    // ---------------------------------------------------------------- navigasi

    fun say(text: String) {
        notice = text
        noticeAge = 0f
    }

    private fun clean(s: String): String {
        val t = s.replace(Regex("[|;,\\n\\r]"), "_").trim().take(12)
        return if (t.isEmpty()) "Pemain" else t
    }

    private fun freshPlayer(id: Int, name: String, color: Int): Player {
        val p = Player(id)
        p.name = clean(name)
        p.color = color
        return p
    }

    fun openBrowse() {
        browse.listen()
        screen = Screen.BROWSE
    }

    fun createRoom() {
        leave(false)
        role = 1
        myId = 0
        roomName = clean(store.name) + " punya room"
        hostIp = NetUtil.localIp()
        val h = NetHost(inbox)
        host = h
        h.start { err ->
            inbox.add(NetMsg(0, "#ERROR $err"))
        }
        roster.clear()
        roster[0] = freshPlayer(0, store.name, store.color)
        val b = Discovery(ctx)
        b.startBeacon()
        beacon = b
        screen = Screen.LOBBY
        sfx.play(Sfx.S.TAP)
    }

    fun joinRoom(ip: String) {
        leave(false)
        role = 2
        connecting = true
        hostIp = ip
        store.lastIp = ip
        val c = NetClient(inbox)
        client = c
        c.connect(ip)
    }

    /** Keluar dari room dan kembali ke beranda (atau ke daftar room). */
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
        sim = null
        roster.clear()
        chat.clear()
        feed.clear()
        beams.clear()
        rings.clear()
        floats.clear()
        result = null
        if (goHome) {
            browse.stop()
            screen = Screen.HOME
        }
    }

    fun shutdown() {
        leave(true)
    }

    // ---------------------------------------------------------------- aksi lobi

    fun toggleReady() {
        val m = me ?: return
        if (role == 1) return
        m.ready = !m.ready
        client?.send("READY|" + (if (m.ready) 1 else 0))
        sfx.play(Sfx.S.READY)
    }

    fun pickColor(c: Int) {
        val m = me ?: return
        if (roster.values.any { it !== m && it.color == c }) return
        store.color = c
        if (role == 1) {
            m.color = c
            sendLobby()
        } else {
            client?.send("COLOR|$c")
        }
        sfx.play(Sfx.S.TAP)
    }

    fun cycleMap(d: Int) {
        if (role != 1) return
        mapIdx = (mapIdx + d + Maps.all.size) % Maps.all.size
        sendLobby()
        sfx.play(Sfx.S.TAP)
    }

    fun toggleMode() {
        if (role != 1) return
        mode = if (mode == Rules.MODE_FFA) Rules.MODE_TEAM else Rules.MODE_FFA
        sendLobby()
        sfx.play(Sfx.S.TAP)
    }

    fun cycleLimit() {
        if (role != 1) return
        limitIdx = (limitIdx + 1) % LIMITS.size
        sendLobby()
        sfx.play(Sfx.S.TAP)
    }

    fun togglePickups() {
        if (role != 1) return
        pickupsOn = !pickupsOn
        sendLobby()
        sfx.play(Sfx.S.TAP)
    }

    fun canStart(): Boolean {
        if (role != 1 || roster.size < 2) return false
        for (p in roster.values) if (p.id != 0 && !p.ready) return false
        if (mode == Rules.MODE_TEAM && roster.size < 2) return false
        return true
    }

    fun startReason(): String {
        if (role != 1) return ""
        if (roster.size < 2) return "Butuh minimal 2 pemain."
        val waiting = roster.values.filter { it.id != 0 && !it.ready }
        if (waiting.isNotEmpty()) return "Menunggu " + waiting.joinToString(", ") { it.name } + " siap."
        return ""
    }

    fun quick(i: Int) {
        val text = QUICK[i]
        if (role == 1) {
            addChat(myId, text)
            host?.broadcast("CHAT|0|$text")
        } else {
            client?.send("CHAT|$text")
        }
        sfx.play(Sfx.S.TAP)
    }

    private fun addChat(id: Int, text: String) {
        val p = roster[id] ?: return
        chat.add(ChatLine(p.name, p.color, text))
        while (chat.size > 6) chat.removeAt(0)
    }

    // ---------------------------------------------------------------- kirim lobi

    private fun lobbyLine(): String {
        val sb = StringBuilder("LOBBY|$mapIdx|$mode|$limitIdx|${if (pickupsOn) 1 else 0}|$roomName|")
        var first = true
        for (p in roster.values) {
            if (!first) sb.append(';')
            first = false
            sb.append(p.id).append(',').append(p.name).append(',').append(p.color).append(',')
                .append(if (p.ready) 1 else 0).append(',').append(p.ping)
        }
        return sb.toString()
    }

    private fun sendLobby() {
        var i = 0
        for (p in roster.values) p.slot = i++
        host?.broadcast(lobbyLine())
        updateBeacon()
    }

    private fun updateBeacon() {
        beacon?.setBeacon(
            "DUELZ1|$roomName|${roster.size}|$MAX_PLAYERS|${map.name}|${if (screen == Screen.LOBBY) 0 else 1}"
        )
    }

    private fun applyLobby(line: String) {
        val f = line.split('|')
        if (f.size < 7) return
        mapIdx = f[1].toInt().coerceIn(0, Maps.all.size - 1)
        mode = f[2].toInt()
        limitIdx = f[3].toInt().coerceIn(0, LIMITS.size - 1)
        pickupsOn = f[4] == "1"
        roomName = f[5]
        val seen = HashSet<Int>()
        var slot = 0
        for (rec in f[6].split(';')) {
            val a = rec.split(',')
            if (a.size < 5) continue
            val id = a[0].toInt()
            seen.add(id)
            val p = roster.getOrPut(id) { Player(id) }
            p.name = a[1]
            p.color = a[2].toInt()
            p.ready = a[3] == "1"
            p.ping = a[4].toInt()
            p.slot = slot++
        }
        roster.keys.retainAll(seen)
    }

    // ---------------------------------------------------------------- mulai match

    fun startMatch() {
        if (!canStart()) return
        var i = 0
        for (p in roster.values) p.slot = i++
        host?.broadcast("START|$mapIdx|$mode|$limitIdx|${if (pickupsOn) 1 else 0}")
        beginMatch()
        sim?.let { host?.broadcast(it.snapshot()) }
    }

    private fun beginMatch() {
        val s = Sim(map, mode, limit, pickupsOn)
        for (p in roster.values) {
            p.score = 0
            p.deaths = 0
            p.streak = 0
            p.bestStreak = 0
            p.connected = true
            s.addPlayer(p)
        }
        sim = s
        inMx = 0f
        inMy = 0f
        inFire = false
        inAim = me?.aim ?: 0f
        beams.clear()
        rings.clear()
        floats.clear()
        feed.clear()
        result = null
        countdown = 3.6f
        lastTick = 99
        acc = 0f
        screen = Screen.COUNTDOWN
        updateBeacon()
    }

    private fun backToLobby() {
        sim = null
        for (p in roster.values) p.ready = false
        screen = Screen.LOBBY
        if (role == 1) sendLobby()
    }

    fun rematch() {
        if (role == 1) {
            host?.broadcast("BACK")
            backToLobby()
        }
    }

    // ---------------------------------------------------------------- loop

    fun update(dt: Float) {
        while (true) {
            val m = inbox.poll() ?: break
            try {
                if (role == 1) fromClient(m) else if (role == 2) fromHost(m.line)
            } catch (e: Exception) {
                // pesan rusak diabaikan
            }
        }

        noticeAge += dt
        for (c in chat) c.age += dt
        for (c in feed) c.age += dt
        feed.removeAll { it.age > 5f }
        for (b in beams) b.life -= dt
        beams.removeAll { it.life <= 0f }
        for (r in rings) r.age += dt
        rings.removeAll { it.age > 0.7f }
        for (t in floats) t.age += dt
        floats.removeAll { it.age > 1.1f }
        for (k in flash.keys.toList()) {
            val v = (flash[k] ?: 0f) - dt
            if (v <= 0f) flash.remove(k) else flash[k] = v
        }
        shake = maxOf(0f, shake - dt * 3f)

        if (role == 1) {
            beaconT -= dt
            if (beaconT <= 0f) {
                beaconT = 1f
                updateBeacon()
            }
            pingT -= dt
            if (pingT <= 0f) {
                pingT = 2f
                host?.broadcast("PING|" + System.currentTimeMillis())
            }
        }

        when (screen) {
            Screen.COUNTDOWN -> {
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
                sim?.smooth(dt, myId, role == 1)
            }
            Screen.MATCH -> playMatch(dt)
            else -> {}
        }
    }

    private fun playMatch(dt: Float) {
        val s = sim ?: return
        val m = me
        if (m != null) {
            m.mx = inMx
            m.my = inMy
            m.aim = inAim
            m.firing = inFire
        }
        if (role == 1) {
            acc += dt
            while (acc >= STEP) {
                acc -= STEP
                s.step(STEP)
                for (e in s.events) {
                    handleEvent(e)
                    host?.broadcast("E $e")
                }
                s.events.clear()
                snapCount++
                if (snapCount % 3 == 0) host?.broadcast(s.snapshot())
                if (s.over) {
                    finishMatch(s)
                    break
                }
            }
        } else {
            sendT -= dt
            if (sendT <= 0f) {
                sendT = 0.033f
                client?.send("IN|${f2(inMx)}|${f2(inMy)}|${f2(inAim)}|${if (inFire) 1 else 0}")
            }
        }
        s.smooth(dt, myId, role == 1)
    }

    private fun finishMatch(s: Sim) {
        val rows = ArrayList<ResultRow>()
        for (p in s.players.values) {
            rows.add(ResultRow(p.id, p.name, p.color, p.score, p.deaths, p.bestStreak, s.team(p)))
        }
        val sb = StringBuilder("END|")
        var first = true
        for (r in rows) {
            if (!first) sb.append(';')
            first = false
            sb.append(r.id).append(',').append(r.name).append(',').append(r.color).append(',')
                .append(r.score).append(',').append(r.deaths).append(',').append(r.streak).append(',').append(r.team)
        }
        host?.broadcast(sb.toString())
        applyEnd(rows, s.mode)
    }

    private fun applyEnd(rows: List<ResultRow>, md: Int) {
        var winLabel: String
        var iWon: Boolean
        val mine = rows.firstOrNull { it.id == myId }
        if (md == Rules.MODE_TEAM) {
            val a = rows.filter { it.team == 0 }.sumOf { it.score }
            val b = rows.filter { it.team == 1 }.sumOf { it.score }
            val winTeam = if (a >= b) 0 else 1
            winLabel = if (winTeam == 0) "Tim A menang" else "Tim B menang"
            iWon = mine != null && mine.team == winTeam
        } else {
            val top = rows.maxWithOrNull(compareBy<ResultRow> { it.score }.thenBy { -it.deaths })
            winLabel = (top?.name ?: "") + " menang"
            iWon = top != null && top.id == myId
        }
        val mvp = rows.maxWithOrNull(compareBy<ResultRow> { it.score }.thenBy { -it.deaths })?.id ?: -1
        result = ResultData(rows.sortedWith(compareByDescending<ResultRow> { it.score }.thenBy { it.deaths }), winLabel, iWon, mvp)
        if (mine != null) newAch = store.recordMatch(iWon, mine.score, mine.deaths, mine.streak)
        screen = Screen.RESULT
        sfx.play(if (iWon) Sfx.S.WIN else Sfx.S.LOSE)
        updateBeacon()
    }

    // ---------------------------------------------------------------- pesan: host menerima

    private fun fromClient(m: NetMsg) {
        val h = host ?: return
        val line = m.line
        when {
            line == "#LEFT" -> {
                val p = roster[m.from]
                if (p != null) {
                    roster.remove(m.from)
                    if (screen == Screen.LOBBY) {
                        say(p.name + " keluar.")
                        sendLobby()
                    } else {
                        p.connected = false
                        p.alive = false
                        feed.add(FeedLine(p.name + " terputus", Theme.inkSoft))
                        if (sim != null && roster.size < 2 && screen != Screen.RESULT) {
                            val s = sim
                            if (s != null) {
                                s.over = true
                                finishMatch(s)
                            }
                        }
                    }
                }
            }
            line.startsWith("#ERROR") -> {
                say("Room gagal dibuka: " + line.removePrefix("#ERROR").trim())
                leave(true)
            }
            line.startsWith("JOIN|") -> {
                val f = line.split('|')
                if (f.size < 3) return
                if (screen != Screen.LOBBY) {
                    // klien akan memutus sendiri setelah menerima BUSY
                    h.sendTo(m.from, "BUSY")
                    return
                }
                var col = f[2].toIntOrNull() ?: 0
                col = col.coerceIn(0, Theme.spectrum.size - 1)
                while (roster.values.any { it.color == col }) col = (col + 1) % Theme.spectrum.size
                val p = freshPlayer(m.from, f[1], col)
                roster[m.from] = p
                h.sendTo(m.from, "WELCOME|${m.from}")
                sendLobby()
                addChat(m.from, "bergabung")
                h.broadcast("CHAT|${m.from}|bergabung")
                sfx.play(Sfx.S.PICK)
            }
            line.startsWith("READY|") -> {
                val p = roster[m.from] ?: return
                p.ready = line.endsWith("1")
                sendLobby()
            }
            line.startsWith("COLOR|") -> {
                val p = roster[m.from] ?: return
                val c = line.substringAfter('|').toIntOrNull() ?: return
                if (c in Theme.spectrum.indices && roster.values.none { it !== p && it.color == c }) {
                    p.color = c
                    sendLobby()
                }
            }
            line.startsWith("CHAT|") -> {
                val txt = line.substringAfter('|').take(24)
                addChat(m.from, txt)
                h.broadcast("CHAT|${m.from}|$txt")
            }
            line.startsWith("PONG|") -> {
                val p = roster[m.from] ?: return
                val t = line.substringAfter('|').toLongOrNull() ?: return
                p.ping = (System.currentTimeMillis() - t).toInt().coerceIn(0, 999)
            }
            line.startsWith("IN|") -> {
                val p = roster[m.from] ?: return
                val f = line.split('|')
                if (f.size < 5) return
                p.mx = f[1].toFloat().coerceIn(-1f, 1f)
                p.my = f[2].toFloat().coerceIn(-1f, 1f)
                p.aim = f[3].toFloat()
                p.firing = f[4] == "1"
            }
        }
    }

    // ---------------------------------------------------------------- pesan: klien menerima

    private fun fromHost(line: String) {
        when {
            line == "#CONNECTED" -> {
                connecting = false
                client?.send("JOIN|${clean(store.name)}|${store.color}")
            }
            line.startsWith("#ERROR") -> {
                say("Tidak bisa terhubung: " + line.removePrefix("#ERROR").trim())
                leave(false)
                screen = Screen.BROWSE
            }
            line == "#CLOSED" -> {
                say("Koneksi ke host terputus.")
                leave(true)
            }
            line == "FULL" || line == "BUSY" -> {
                say(if (line == "FULL") "Room penuh." else "Match sedang berjalan.")
                leave(false)
                screen = Screen.BROWSE
            }
            line.startsWith("WELCOME|") -> {
                myId = line.substringAfter('|').toInt()
                screen = Screen.LOBBY
                sfx.play(Sfx.S.PICK)
            }
            line.startsWith("LOBBY|") -> applyLobby(line)
            line.startsWith("CHAT|") -> {
                val f = line.split('|', limit = 3)
                if (f.size >= 3) addChat(f[1].toInt(), f[2])
            }
            line.startsWith("PING|") -> client?.send("PONG|" + line.substringAfter('|'))
            line.startsWith("START|") -> {
                val f = line.split('|')
                mapIdx = f[1].toInt().coerceIn(0, Maps.all.size - 1)
                mode = f[2].toInt()
                limitIdx = f[3].toInt().coerceIn(0, LIMITS.size - 1)
                pickupsOn = f[4] == "1"
                beginMatch()
            }
            line.startsWith("SNAP ") -> {
                sim?.applySnapshot(line)
                if (screen == Screen.COUNTDOWN) me?.let { inAim = it.tAngle }
            }
            line.startsWith("E ") -> handleEvent(line.substring(2))
            line.startsWith("END|") -> {
                val rows = ArrayList<ResultRow>()
                for (rec in line.substringAfter('|').split(';')) {
                    val a = rec.split(',')
                    if (a.size < 7) continue
                    rows.add(ResultRow(a[0].toInt(), a[1], a[2].toInt(), a[3].toInt(), a[4].toInt(), a[5].toInt(), a[6].toInt()))
                }
                applyEnd(rows, mode)
            }
            line == "BACK" -> backToLobby()
        }
    }

    // ---------------------------------------------------------------- peristiwa dalam match

    private fun colorOf(id: Int): Int = Theme.spectrum[(roster[id]?.color ?: 0).coerceIn(0, Theme.spectrum.size - 1)]

    private fun handleEvent(e: String) {
        val f = e.split(' ')
        when (f[0]) {
            "B" -> {
                val pts = FloatArray(f.size - 2) { f[it + 2].toFloat() }
                if (pts.size >= 4) beams.add(BeamFx(f[1].toInt(), pts))
                val own = f[1].toInt() == myId
                sfx.play(Sfx.S.ZAP, if (own) 0.55f else 0.3f)
            }
            "H" -> {
                val v = f[1].toInt()
                val by = f[2].toInt()
                flash[v] = 0.18f
                val pv = sim?.players?.get(v)
                if (pv != null) floats.add(FloatText(pv.shownX, pv.shownY - 0.9f, "-" + f[3], Theme.ink))
                if (v == myId) {
                    sfx.play(Sfx.S.HIT)
                    sfx.buzz(60)
                    shake = 0.5f
                } else if (by == myId) {
                    sfx.play(Sfx.S.TICK, 0.7f)
                }
            }
            "S" -> {
                val v = f[1].toInt()
                val pv = sim?.players?.get(v)
                if (pv != null) rings.add(Ring(pv.shownX, pv.shownY, Theme.inkSoft))
                sfx.play(Sfx.S.SHIELD, 0.6f)
            }
            "K" -> {
                val k = f[1].toInt()
                val v = f[2].toInt()
                val kn = roster[k]?.name ?: "?"
                val vn = roster[v]?.name ?: "?"
                feed.add(FeedLine("$kn mengalahkan $vn", colorOf(k)))
                val pv = sim?.players?.get(v)
                if (pv != null) rings.add(Ring(pv.shownX, pv.shownY, colorOf(v)))
                if (k == myId) {
                    sfx.play(Sfx.S.KILL)
                    sfx.buzz(40)
                }
                if (v == myId) sfx.buzz(160)
            }
            "U" -> {
                val i = f[1].toInt()
                val pid = f[2].toInt()
                val type = f[3].toInt()
                val label = arrayOf("Perisai", "Cepat", "Sinar tiga")[type.coerceIn(0, 2)]
                val pv = sim?.players?.get(pid)
                if (pv != null) floats.add(FloatText(pv.shownX, pv.shownY - 0.9f, label, colorOf(pid)))
                if (pid == myId) sfx.play(Sfx.S.PICK)
                if (i >= 0) {
                    // status item dari snapshot
                }
            }
            "R" -> {
                val pid = f[1].toInt()
                rings.add(Ring(f[2].toFloat(), f[3].toFloat(), colorOf(pid)))
            }
        }
    }

    fun randomName(): String = "Pemain" + (100 + Random.nextInt(900))
}
