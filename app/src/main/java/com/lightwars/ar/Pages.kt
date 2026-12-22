package com.lightwars.ar

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.cos
import kotlin.math.sin

/** Semua layar menu. Ukuran dalam dp, dirancang untuk layar landscape setinggi minimal 340dp. */
class Pages(private val v: GameView) {
    private val ui = v.ui
    private val store = v.store
    private val preview = ArenaRenderer(ui)

    private fun header(c: Canvas, title: String) {
        ui.button(c, "back", 16f, 12f, 88f, 30f, "Kembali", Ui.SECONDARY, size = 12f)
        ui.text(c, title, 122f, 36f, 26f, Theme.ink, Theme.display)
    }

    private fun card(c: Canvas, x: Float, y: Float, w: Float, h: Float, fill: Int = Theme.white) {
        ui.fill(c, x + 3f, y + 3f, w, h, Theme.ink)
        ui.fill(c, x, y, w, h, fill)
        ui.stroke(c, x, y, w, h, Theme.ink, 2f)
    }

    private fun color(i: Int) = Theme.spectrum[i.coerceIn(0, Theme.spectrum.size - 1)]

    // ---------------------------------------------------------------- beranda

    fun home(c: Canvas) {
        val W = v.W
        val H = v.H
        prism(c, 330f, W, H)

        ui.text(c, "DuelZ", 36f, 84f, 66f, Theme.ink, Theme.displayItalic)
        ui.text(c, "Duel laser 2 sampai 6 pemain,", 40f, 108f, 13f, Theme.inkSoft)
        ui.text(c, "lewat Wi-Fi atau hotspot yang sama.", 40f, 125f, 13f, Theme.inkSoft)

        ui.button(c, "home.browse", 40f, 142f, 252f, 46f, "Cari room", Ui.PRIMARY, accent = Theme.spectrum[4], size = 17f)
        ui.button(c, "home.create", 40f, 198f, 252f, 46f, "Buat room", Ui.SECONDARY, size = 17f)
        ui.button(c, "home.profile", 40f, 256f, 78f, 34f, "Profil", size = 12f)
        ui.button(c, "home.settings", 126f, 256f, 92f, 34f, "Pengaturan", size = 12f)
        ui.button(c, "home.howto", 226f, 256f, 66f, 34f, "Aturan", size = 12f)

        val y = H - 46f
        val idx = Store.rankIndex(store.xp)
        ui.circle(c, 52f, y + 14f, 11f, color(store.color))
        ui.circle(c, 52f, y + 14f, 11f, Theme.ink, false, 2f)
        ui.text(c, store.name.ifBlank { "Belum bernama" }, 72f, y + 11f, 14f, Theme.ink, Theme.bodyBold)
        ui.text(c, "Pangkat " + Store.RANKS[idx].first, 72f, y + 28f, 11f, Theme.inkSoft)
        ui.progress(c, 190f, y + 10f, 102f, 8f, Store.rankProgress(store.xp), color(store.color))
    }

    /** Elemen khas: satu sinar masuk ke prisma dan terurai menjadi enam warna. */
    private fun prism(c: Canvas, left: Float, W: Float, H: Float) {
        if (W - left < 200f) return
        val cx = left + (W - left) * 0.42f
        val cy = H / 2f
        val r = minOf(92f, H * 0.27f)
        val wob = sin(v.time * 0.8f) * 0.05f
        val grow = Ease.outCubic(v.appear("prism", 0.1f, 0.9f))

        val inX = cx - r * 0.45f
        val inY = cy + r * 0.05f
        val srcX = left
        val srcY = cy + r * 0.85f
        ui.line(c, srcX, srcY, inX, inY, Theme.ink, 7f)
        ui.line(c, srcX, srcY, inX, inY, Theme.white, 2.5f)

        val outX = cx + r * 0.42f
        val outY = cy - r * 0.02f
        for (i in 0 until 6) {
            val a = -0.42f + i * 0.17f + wob
            val len = (W - outX + 40f) * grow
            val ex = outX + cos(a) * len
            val ey = outY + sin(a) * len
            ui.line(c, outX, outY, ex, ey, Theme.spectrum[i], 9f, false)
            val t = (v.time * 0.55f + i * 0.17f) % 1f
            val px = outX + cos(a) * len * t
            val py = outY + sin(a) * len * t
            ui.line(c, px, py, px + cos(a) * 22f, py + sin(a) * 22f, Theme.white, 3f)
        }
        val tri = floatArrayOf(cx, cy - r, cx + r * 0.9f, cy + r * 0.62f, cx - r * 0.9f, cy + r * 0.62f)
        ui.poly(c, tri, Theme.alpha(Theme.white, 0.9f))
        ui.line(c, inX, inY, outX, outY, Theme.ink, 2f)
        ui.poly(c, tri, Theme.ink, false, 3f)
    }

    // ---------------------------------------------------------------- profil

    fun profile(c: Canvas) {
        val W = v.W
        header(c, "Profil")
        val colW = (W - 64f) / 3f
        val x1 = 16f
        val x2 = x1 + colW + 16f
        val x3 = x2 + colW + 16f

        card(c, x1, 58f, colW, 270f)
        ui.text(c, store.name.ifBlank { "Belum bernama" }, x1 + 14f, 90f, 24f, Theme.ink, Theme.display)
        ui.button(c, "profile.name", x1 + 14f, 102f, 110f, 30f, "Ubah nama", size = 12f)
        ui.text(c, "Warna sinar", x1 + 14f, 160f, 12f, Theme.inkSoft)
        swatches(c, "profile.color:", x1 + 14f, 170f, colW - 28f, store.color, emptySet())
        val idx = Store.rankIndex(store.xp)
        ui.text(c, "Pangkat " + Store.RANKS[idx].first, x1 + 14f, 242f, 18f, Theme.ink, Theme.display)
        ui.progress(c, x1 + 14f, 254f, colW - 28f, 12f, Store.rankProgress(store.xp), color(store.color))
        val next = if (idx < Store.RANKS.size - 1) "${store.xp} / ${Store.RANKS[idx + 1].second} XP ke ${Store.RANKS[idx + 1].first}" else "${store.xp} XP, pangkat tertinggi"
        ui.text(c, next, x1 + 14f, 284f, 11f, Theme.inkSoft)

        val rate = if (store.matches == 0) 0 else store.wins * 100 / store.matches
        val stats = listOf(
            "Match dimainkan" to store.matches.toString(),
            "Menang" to store.wins.toString(),
            "Rasio menang" to "$rate%",
            "Lawan dikalahkan" to store.kills.toString(),
            "Kali padam" to store.deaths.toString(),
            "Rentetan terbaik" to store.bestStreak.toString()
        )
        card(c, x2, 58f, colW, 270f)
        for ((i, st) in stats.withIndex()) {
            val y = 92f + i * 42f
            ui.text(c, st.first, x2 + 14f, y, 13f, Theme.inkSoft)
            ui.text(c, st.second, x2 + colW - 14f, y + 2f, 22f, Theme.ink, Theme.display, Paint.Align.RIGHT)
            if (i < stats.size - 1) ui.line(c, x2 + 14f, y + 16f, x2 + colW - 14f, y + 16f, Theme.grid, 1f)
        }

        for ((i, a) in Store.ACH.withIndex()) {
            val got = store.isUnlocked(a)
            val y = 58f + i * 46f
            val slide = (1f - Ease.outCubic(v.appear("ach$i", i * 0.05f, 0.35f))) * 40f
            val x = x3 + slide
            ui.fill(c, x, y, colW, 40f, if (got) Theme.white else Theme.paperDeep)
            if (got) ui.stroke(c, x, y, colW, 40f, Theme.ink, 2f) else ui.dashed(c, x, y, colW, 40f, Theme.inkFaint)
            if (got) ui.iconCheck(c, x + 18f, y + 20f, 10f, Theme.spectrum[2]) else ui.circle(c, x + 18f, y + 20f, 6f, Theme.inkFaint, false, 1.5f)
            ui.text(c, a.title, x + 36f, y + 17f, 12f, if (got) Theme.ink else Theme.inkSoft, Theme.bodyBold)
            ui.text(c, a.desc, x + 36f, y + 32f, 10f, Theme.inkSoft)
        }
    }

    private fun swatches(c: Canvas, prefix: String, x: Float, y: Float, w: Float, selected: Int, taken: Set<Int>) {
        val n = Theme.spectrum.size
        val gap = 6f
        val s = minOf(32f, (w - gap * (n - 1)) / n)
        for (i in 0 until n) {
            val sx = x + i * (s + gap)
            val used = i in taken
            ui.fill(c, sx, y, s, s, if (used) Theme.paperDeep else Theme.spectrum[i])
            ui.stroke(c, sx, y, s, s, Theme.ink, if (i == selected) 3f else 1f)
            if (used) ui.iconCross(c, sx + s / 2, y + s / 2, s * 0.5f, Theme.spectrum[i])
            if (i == selected) ui.fill(c, sx, y + s + 4f, s, 4f, Theme.ink)
            if (!used) ui.hitArea(prefix + i, sx - 2f, y - 6f, s + 4f, s + 14f)
        }
    }

    // ---------------------------------------------------------------- pengaturan

    fun settings(c: Canvas) {
        header(c, "Pengaturan")
        val w = minOf(520f, v.W - 32f)
        val x = (v.W - w) / 2f
        val rows = listOf(
            Triple("set.sound", "Suara", "Efek tembakan, kena, dan hasil match.") to store.sound,
            Triple("set.vibe", "Getar", "HP bergetar saat kamu kena.") to store.vibrate,
            Triple("set.left", "Mode kidal", "Stik gerak pindah ke kanan, stik bidik ke kiri.") to store.leftHanded
        )
        for ((i, row) in rows.withIndex()) {
            val (info, on) = row
            val y = 58f + i * 70f
            card(c, x, y, w, 58f)
            ui.text(c, info.second, x + 18f, y + 26f, 18f, Theme.ink, Theme.display)
            ui.text(c, info.third, x + 18f, y + 46f, 12f, Theme.inkSoft)
            ui.toggle(c, info.first, x + w - 66f, y + 17f, on, v.tw(info.first, if (on) 1f else 0f, 0.25f, Ease::outBack))
        }
        val y = 58f + 3 * 70f
        card(c, x, y, w, 58f)
        ui.text(c, "Kecepatan toleh", x + 18f, y + 26f, 18f, Theme.ink, Theme.display)
        ui.text(c, "Seberapa cepat pandangan berputar saat digeser.", x + 18f, y + 46f, 12f, Theme.inkSoft)
        ui.button(c, "set.sens", x + w - 112f, y + 14f, 94f, 30f, arrayOf("Pelan", "Sedang", "Cepat")[store.sens.coerceIn(0, 2)], size = 12f)
    }

    // ---------------------------------------------------------------- aturan main

    fun howto(c: Canvas) {
        val W = v.W
        header(c, "Aturan main")
        val colW = (W - 48f) / 2f
        card(c, 16f, 58f, colW, 270f)
        var y = 86f
        val lines = listOf(
            "Satu orang membuat room, yang lain masuk lewat Cari room di Wi-Fi atau hotspot yang sama.",
            "Medan kamera: bidik tubuh teman, tahan Tembak. Kena kepala lebih sakit.",
            "Lebih dari 2 pemain: pakai baju sewarna dengan sinarmu agar dikenali.",
            "Main di ruang yang lapang dan terang. Perhatikan langkahmu, jangan berlari.",
            "Medan arena 3D: jalan dengan stik, cermin memantulkan sinar."
        )
        for (l in lines) {
            ui.fill(c, 30f, y - 8f, 6f, 6f, Theme.ink)
            y += ui.wrap(c, l, 46f, y, colW - 46f, 12f, Theme.ink, lineH = 16f) + 8f
        }

        val x = 32f + colW
        card(c, x, 58f, colW, 270f)
        legend(c, x, 90f, "Perisai", "Menahan satu tembakan.") { cx, cy -> ui.iconShield(c, cx, cy, 10f, Theme.ink) }
        legend(c, x, 138f, "Cepat", "Lari lebih kencang selama 8 detik.") { cx, cy -> ui.iconBolt(c, cx, cy, 11f, Theme.ink) }
        legend(c, x, 186f, "Sinar tiga", "Tiga sinar sekaligus selama 9 detik.") { cx, cy -> ui.iconTriple(c, cx, cy, 10f, Theme.ink) }
        legend(c, x, 234f, "Tembok", "Berlindung di baliknya.") { cx, cy -> ui.fill(c, cx - 11f, cy - 11f, 22f, 22f, Theme.ink) }
        legend(c, x, 282f, "Cermin", "Memantulkan sinar.") { cx, cy ->
            ui.fill(c, cx - 11f, cy - 11f, 22f, 22f, Theme.mix(Theme.white, Theme.spectrum[3], 0.3f))
            ui.line(c, cx - 7f, cy + 7f, cx + 7f, cy - 7f, Theme.spectrum[3], 2f)
            ui.stroke(c, cx - 11f, cy - 11f, 22f, 22f, Theme.ink, 1.5f)
        }
    }

    private fun legend(c: Canvas, x: Float, y: Float, title: String, desc: String, icon: (Float, Float) -> Unit) {
        icon(x + 28f, y)
        ui.text(c, title, x + 54f, y - 2f, 14f, Theme.ink, Theme.bodyBold)
        ui.text(c, desc, x + 54f, y + 14f, 11f, Theme.inkSoft)
    }

    // ---------------------------------------------------------------- cari room

    fun browse(c: Canvas) {
        val W = v.W
        val s = v.session
        header(c, "Cari room")
        ui.button(c, "browse.manual", W - 156f, 12f, 138f, 30f, "Masukkan kode", size = 12f)

        if (s.connecting) {
            radar(c, W / 2f, 180f)
            ui.text(c, "Menghubungkan ke " + s.hostIp, W / 2f, 288f, 15f, Theme.ink, Theme.bodyBold, Paint.Align.CENTER)
            return
        }
        val rooms = s.browse.live().take(4)
        if (rooms.isEmpty()) {
            radar(c, W / 2f, 160f)
            ui.text(c, "Belum ada room di jaringan ini", W / 2f, 260f, 18f, Theme.ink, Theme.display, Paint.Align.CENTER)
            ui.text(c, "Pastikan Wi-Fi atau hotspot sama, lalu minta teman membuat room.", W / 2f, 284f, 12f, Theme.inkSoft, Theme.body, Paint.Align.CENTER)
            ui.text(c, "IP HP ini: " + NetUtil.localIp(), W / 2f, 306f, 12f, Theme.inkSoft, Theme.body, Paint.Align.CENTER)
            return
        }
        val w = minOf(600f, W - 32f)
        val x = (W - w) / 2f
        for ((i, r) in rooms.withIndex()) {
            val y = 60f + i * 68f
            val slide = (1f - Ease.outBack(v.appear("room" + r.ip, 0f, 0.4f))) * 60f
            card(c, x + slide, y, w, 56f)
            ui.text(c, r.name, x + slide + 16f, y + 24f, 18f, Theme.ink, Theme.display)
            ui.text(c, "Kode " + r.code + ", peta " + r.map + ", " + r.players + " dari " + r.max + " pemain", x + slide + 16f, y + 44f, 11f, Theme.inkSoft)
            val open = !r.inMatch && r.players < r.max
            val label = if (r.inMatch) "Sedang main" else if (r.players >= r.max) "Penuh" else "Gabung"
            ui.button(c, "browse.join:" + r.ip, x + slide + w - 124f, y + 11f, 108f, 32f, label, Ui.PRIMARY, open, Theme.spectrum[4], 13f)
        }
    }

    private fun radar(c: Canvas, cx: Float, cy: Float) {
        for (i in 0 until 3) {
            val t = (v.time * 0.6f + i / 3f) % 1f
            ui.circle(c, cx, cy, 10f + t * 62f, Theme.alpha(Theme.ink, 1f - t), false, 2f)
        }
        val a = v.time * 2.4f
        ui.line(c, cx, cy, cx + cos(a) * 68f, cy + sin(a) * 68f, Theme.spectrum[4], 3f)
        ui.circle(c, cx, cy, 8f, Theme.ink)
    }

    // ---------------------------------------------------------------- lobi

    fun lobby(c: Canvas) {
        val W = v.W
        val s = v.session
        val isHost = s.role == 1
        ui.button(c, "lobby.leave", 16f, 12f, 88f, 30f, "Keluar", Ui.DANGER, size = 12f)
        ui.text(c, s.roomName, 122f, 34f, 22f, Theme.ink, Theme.display)
        ui.text(c, s.roomCode, W - 18f, 36f, 28f, Theme.ink, Theme.display, Paint.Align.RIGHT, 0.18f)
        ui.text(c, "Kode room", W - 122f, 33f, 11f, Theme.inkSoft, Theme.body, Paint.Align.RIGHT)

        val colW = (W - 64f) / 3f
        val x1 = 16f
        val x2 = x1 + colW + 16f
        val x3 = x2 + colW + 16f

        // ---- kolom pemain
        val list = s.roster.values.toList()
        for (i in 0 until MAX_PLAYERS) {
            val y = 52f + i * 37f
            val p = list.getOrNull(i)
            if (p == null) {
                ui.dashed(c, x1, y, colW, 31f, Theme.inkFaint)
                val dots = ".".repeat((v.time * 2f).toInt() % 4)
                ui.text(c, "Menunggu pemain$dots", x1 + 16f, y + 20f, 11f, Theme.inkFaint)
                continue
            }
            val pop = Ease.outBack(v.appear("slot" + p.id, i * 0.05f, 0.4f))
            val x = x1 - (1f - pop) * 70f
            card(c, x, y, colW, 31f)
            ui.fill(c, x, y, 10f, 31f, color(p.color))
            ui.stroke(c, x, y, 10f, 31f, Theme.ink, 2f)
            val me = p.id == s.myId
            val team = if (s.mode == Rules.MODE_TEAM) (if (p.slot % 2 == 0) "Tim A" else "Tim B") else null
            val sub = listOfNotNull(Weapons.of(p.weapon).name, if (p.id == 0) "host" else "${p.ping} ms", team).joinToString(", ")
            ui.text(c, p.name + if (me) " (kamu)" else "", x + 17f, y + 14f, 12f, Theme.ink, Theme.bodyBold)
            ui.text(c, sub, x + 17f, y + 26f, 9f, Theme.inkSoft)
            val bx = x + colW - 18f
            if (p.id == 0) {
                ui.iconCrown(c, bx, y + 15f, 8f, Theme.spectrum[1])
            } else if (p.ready) {
                val k = Ease.outElastic(v.appear("ready" + p.id, 0f, 0.6f))
                ui.circle(c, bx, y + 15f, 10f * k, Theme.spectrum[2])
                ui.circle(c, bx, y + 15f, 10f * k, Theme.ink, false, 1.5f)
                ui.iconCheck(c, bx, y + 15f, 8f * k, Theme.white)
            } else {
                v.forget("ready" + p.id)
                ui.circle(c, bx, y + 15f, 6f, Theme.inkFaint, false, 1.5f)
            }
        }
        val mine = s.me
        ui.text(c, "Warna sinarmu", x1, 286f, 11f, Theme.inkSoft)
        val taken = s.roster.values.filter { it.id != s.myId }.map { it.color }.toSet()
        swatches(c, "lobby.color:", x1, 292f, colW, mine?.color ?: 0, taken)

        // ---- kolom medan perang
        val map = s.map
        val ph = minOf(colW * map.h / map.w, 134f)
        val pw = ph * map.w / map.h
        if (s.medium == 1) {
            preview.drawMap(c, map, x2 + (colW - pw) / 2f, 54f, pw, ph)
            if (isHost) {
                ui.button(c, "lobby.map-", x2 + 6f, 60f, 30f, 28f, "<", size = 14f)
                ui.button(c, "lobby.map+", x2 + colW - 39f, 60f, 30f, 28f, ">", size = 14f)
            }
            val label = "Peta " + map.name
            val lw = ui.measure(label, 13f, Theme.display) + 18f
            ui.fill(c, x2 + (colW - lw) / 2f, 54f + ph - 24f, lw, 20f, Theme.white)
            ui.text(c, label, x2 + colW / 2f, 54f + ph - 9f, 13f, Theme.ink, Theme.display, Paint.Align.CENTER)
        } else {
            cameraArt(c, x2, 54f, colW, 134f)
        }
        val ny = 196f
        val opts = listOf(
            "lobby.medium" to (if (s.medium == 0) "Medan: kamera" else "Medan: arena 3D"),
            "lobby.mode" to arrayOf("Mode: semua lawan", "Mode: tim", "Mode: bertahan terakhir")[s.mode.coerceIn(0, 2)],
            "lobby.limit" to (if (s.mode == Rules.MODE_LAST) "Nyawa: ${s.limit}" else "Target skor: ${s.limit}"),
            "lobby.pickups" to (if (s.medium == 0) (if (s.pickupsOn) "Perisai: boleh" else "Perisai: dilarang") else (if (s.pickupsOn) "Item: nyala" else "Item: mati"))
        )
        for ((i, o) in opts.withIndex()) {
            val y = ny + i * 36f
            if (isHost) {
                ui.button(c, o.first, x2, y, colW, 28f, o.second, size = 12f)
            } else {
                ui.fill(c, x2, y, colW, 28f, Theme.paperDeep)
                ui.text(c, o.second, x2 + colW / 2f, y + 19f, 12f, Theme.ink, Theme.bodyBold, Paint.Align.CENTER)
            }
        }

        // ---- kolom obrolan dan mulai
        val ww = (colW - 12f) / 3f
        for ((i, wp) in Weapons.all.withIndex()) {
            val sel = (mine?.weapon ?: 0) == i
            ui.button(c, "lobby.weapon:$i", x3 + i * (ww + 6f), 52f, ww - 2f, 28f, wp.name, if (sel) Ui.PRIMARY else Ui.SECONDARY, true, Theme.ink, 11f)
        }
        ui.text(c, Weapons.of(mine?.weapon ?: 0).desc, x3, 96f, 10f, Theme.inkSoft)
        ui.fill(c, x3, 102f, colW, 84f, Theme.white)
        ui.stroke(c, x3, 102f, colW, 84f, Theme.ink, 1.5f)
        if (s.chat.isEmpty()) {
            ui.text(c, "Sapa lawanmu dengan tombol di bawah.", x3 + 10f, 120f, 11f, Theme.inkFaint)
        }
        var cy = 118f
        for (line in s.chat.takeLast(4)) {
            val slide = (1f - Ease.outCubic(line.age / 0.25f)) * 24f
            ui.fill(c, x3 + 8f + slide, cy - 9f, 4f, 11f, color(line.color))
            ui.text(c, line.who + ": " + line.text, x3 + 18f + slide, cy, 11f, Theme.ink)
            cy += 19f
        }
        val bw = (colW - 8f) / 2f
        for ((i, q) in Session.QUICK.withIndex()) {
            val bx = x3 + (i % 2) * (bw + 8f)
            val by = 192f + (i / 2) * 31f
            ui.button(c, "lobby.chat:$i", bx, by, bw - 2f, 24f, q, size = 10f)
        }

        val by = 292f
        if (isHost) {
            ui.button(c, "lobby.start", x3, by, colW - 3f, 42f, "Mulai match", Ui.PRIMARY, s.canStart(), Theme.spectrum[0], 16f)
            ui.text(c, s.startReason(), x3 + colW / 2f, by + 58f, 10f, Theme.inkSoft, Theme.body, Paint.Align.CENTER)
        } else {
            val ready = mine?.ready == true
            ui.button(c, "lobby.ready", x3, by, colW - 3f, 42f, if (ready) "Batal siap" else "Saya siap", if (ready) Ui.SECONDARY else Ui.PRIMARY, true, Theme.spectrum[2], 16f)
            if (ready) ui.text(c, "Menunggu host memulai.", x3 + colW / 2f, by + 58f, 10f, Theme.inkSoft, Theme.body, Paint.Align.CENTER)
        }
    }

    /** Ilustrasi medan kamera: bidik mengunci tubuh teman. */
    private fun cameraArt(c: Canvas, x: Float, y: Float, w: Float, h: Float) {
        ui.fill(c, x, y, w, h, Theme.white)
        val cx = x + w / 2f + sin(v.time * 1.3f) * 16f
        ui.circle(c, cx, y + 36f, 15f, Theme.ink)
        ui.poly(c, floatArrayOf(cx - 30f, y + 58f, cx + 30f, y + 58f, cx + 22f, y + 108f, cx - 22f, y + 108f), color(v.session.me?.color ?: 0))
        val mx = x + w / 2f
        val my = y + 74f
        ui.circle(c, mx, my, 17f, Theme.ink, false, 2f)
        ui.line(c, mx - 28f, my, mx - 9f, my, Theme.ink, 2.5f)
        ui.line(c, mx + 9f, my, mx + 28f, my, Theme.ink, 2.5f)
        ui.line(c, mx, my - 28f, mx, my - 9f, Theme.ink, 2.5f)
        ui.line(c, mx, my + 9f, mx, my + 28f, Theme.ink, 2.5f)
        ui.text(c, "Bidik temanmu lewat kamera", mx, y + h - 8f, 11f, Theme.inkSoft, Theme.body, Paint.Align.CENTER)
        ui.stroke(c, x, y, w, h, Theme.ink, 2f)
    }

    // ---------------------------------------------------------------- hasil

    fun result(c: Canvas) {
        val W = v.W
        val s = v.session
        val res = s.result ?: return

        for (i in 0 until 6) {
            val t = Ease.outCubic(v.appear("bar$i", i * 0.05f, 0.6f))
            ui.fill(c, 0f, i * 4f, W * t, 4f, Theme.spectrum[i])
        }
        val pop = Ease.outBack(v.appear("title", 0.1f, 0.5f))
        ui.text(c, res.winLabel, 24f, 72f, 20f + 18f * pop, Theme.ink, Theme.displayItalic)
        ui.text(c, if (res.iWon) "Kerja bagus, arena ini milikmu." else "Belum kali ini. Coba sudut pantulan lain.", 26f, 94f, 12f, Theme.inkSoft)

        val w = (W - 64f) * 0.62f
        ui.text(c, "Skor", 24f + w - 130f, 116f, 10f, Theme.inkSoft, Theme.body, Paint.Align.RIGHT)
        ui.text(c, "Padam", 24f + w - 72f, 116f, 10f, Theme.inkSoft, Theme.body, Paint.Align.RIGHT)
        ui.text(c, "Rentetan", 24f + w - 12f, 116f, 10f, Theme.inkSoft, Theme.body, Paint.Align.RIGHT)
        val top = maxOf(1, res.rows.maxOfOrNull { it.score } ?: 1)
        for ((i, r) in res.rows.withIndex()) {
            val step = minOf(46f, (v.H - 126f) / maxOf(1, res.rows.size))
            val rh = step - 7f
            val y = 122f + i * step
            val t = Ease.outCubic(v.appear("row$i", 0.25f + i * 0.12f, 0.5f))
            val x = 24f - (1f - t) * (w + 40f)
            card(c, x, y, w, rh)
            ui.fill(c, x + 2f, y + rh - 7f, (w - 4f) * (r.score.toFloat() / top) * t, 5f, color(r.color))
            ui.text(c, "${i + 1}. ${r.name}" + if (r.id == s.myId) " (kamu)" else "", x + 12f, y + rh / 2f + 3f, 13f, Theme.ink, Theme.bodyBold)
            if (r.id == res.mvpId) {
                val nameW = ui.measure("${i + 1}. ${r.name}" + if (r.id == s.myId) " (kamu)" else "", 14f, Theme.bodyBold)
                ui.iconCrown(c, x + 28f + nameW, y + rh / 2f - 2f, 7f, Theme.spectrum[1])
            }
            ui.text(c, r.score.toString(), x + w - 130f, y + rh / 2f + 5f, 17f, Theme.ink, Theme.display, Paint.Align.RIGHT)
            ui.text(c, r.deaths.toString(), x + w - 72f, y + rh / 2f + 4f, 13f, Theme.inkSoft, Theme.body, Paint.Align.RIGHT)
            ui.text(c, r.streak.toString(), x + w - 12f, y + rh / 2f + 4f, 13f, Theme.inkSoft, Theme.body, Paint.Align.RIGHT)
        }

        val x = 48f + w
        val rw = W - x - 20f
        if (s.newAch.isEmpty()) {
            val idx = Store.rankIndex(store.xp)
            ui.text(c, "Pangkat " + Store.RANKS[idx].first, x, 136f, 18f, Theme.ink, Theme.display)
            ui.progress(c, x, 148f, rw, 12f, Store.rankProgress(store.xp) * Ease.outCubic(v.appear("xp", 0.6f, 0.9f)), color(store.color))
            ui.text(c, "${store.xp} XP", x, 176f, 11f, Theme.inkSoft)
        } else {
            ui.text(c, "Pencapaian baru", x, 120f, 14f, Theme.ink, Theme.display)
            for ((i, a) in s.newAch.take(3).withIndex()) {
                val y = 130f + i * 44f
                val k = Ease.outBack(v.appear("new$i", 0.7f + i * 0.2f, 0.5f))
                card(c, x + (1f - k) * 80f, y, rw, 36f)
                ui.text(c, a.title, x + (1f - k) * 80f + 10f, y + 22f, 12f, Theme.ink, Theme.bodyBold)
            }
        }

        if (s.role == 1) {
            ui.button(c, "result.again", x, 268f, rw, 34f, "Kembali ke lobi", Ui.PRIMARY, true, Theme.spectrum[4], 14f)
        } else {
            ui.text(c, "Menunggu host membuka lobi.", x, 290f, 11f, Theme.inkSoft)
        }
        ui.button(c, "result.leave", x, 312f, rw, 30f, "Keluar room", size = 12f)
    }
}
