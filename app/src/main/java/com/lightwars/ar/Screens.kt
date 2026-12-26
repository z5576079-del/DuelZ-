package com.lightwars.ar

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.sin

/** Semua layar menu. Satuan dp, orientasi landscape. */
class Screens(private val v: GameView) {
    private val ui = v.ui
    private val s = v.session
    private val store = v.store

    /** Hanggar: garis dinding, lampu sorot, lantai berstrip, dan debu melayang. */
    private fun background(c: Canvas) {
        val w = v.W
        val h = v.H
        val floor = h * 0.72f
        c.drawColor(Theme.bg)
        var x = 30f
        while (x < w) {
            ui.line(c, x, 0f, x, floor, Theme.bgLine, 1.5f)
            ui.circle(c, x + 7f, 62f, 2f, Theme.bgLine)
            x += 94f
        }
        for ((i, lx) in floatArrayOf(w * 0.24f, w * 0.52f, w * 0.8f).withIndex()) {
            val sway = sin(v.time * 0.7f + i * 2f) * 16f
            ui.poly(c, floatArrayOf(lx - 14f, 0f, lx + 14f, 0f, lx + 90f + sway, floor, lx - 90f + sway, floor),
                Theme.alpha(if (i == 1) Theme.orange else Theme.cyan, 0.05f))
        }
        ui.fill(c, 0f, floor, w, h - floor, Theme.panel)
        ui.line(c, 0f, floor, w, floor, Theme.edge, 2f)
        var sx = -20f
        while (sx < w) {
            ui.poly(c, floatArrayOf(sx, floor + 4f, sx + 14f, floor + 4f, sx + 6f, floor + 12f, sx - 8f, floor + 12f), Theme.alpha(Theme.gold, 0.25f))
            sx += 30f
        }
        for (i in 0 until 26) {
            val px = (i * 137.5f + v.time * (4f + i % 5)) % w
            val py = h - ((i * 61f + v.time * (9f + i % 7)) % h)
            ui.circle(c, px, py, 0.8f + i % 3 * 0.5f, Theme.alpha(Theme.text, 0.16f))
        }
    }

    private fun logo(c: Canvas, x: Float, y: Float, size: Float) {
        ui.text(c, "Duel", x + 3f, y + 4f, size, Theme.black, Theme.title)
        ui.text(c, "Duel", x, y, size, Theme.text, Theme.title)
        val zx = x + ui.width("Duel", size, Theme.title) + size * 0.06f
        ui.text(c, "Z", zx + 3f, y + 4f, size * 1.14f, Theme.black, Theme.title)
        ui.text(c, "Z", zx, y, size * 1.14f, Theme.orange, Theme.title)
    }

    fun loading(c: Canvas, p: Float) {
        background(c)
        val w = v.W
        val h = v.H
        for (i in 0 until 3) {
            val t = Ease.back(v.appear("load$i", i * 0.18f, 0.5f))
            val x = w * 0.66f + (i - 1) * 84f
            val y = h * 0.78f + if (i == 1) 10f else -4f
            Avatar.draw(ui, c, x + (1f - t) * w * 0.5f, y, if (i == 1) h * 0.56f else h * 0.46f,
                Theme.player(i), intArrayOf(6, 4, 8)[i], v.time)
        }
        logo(c, 34f, h * 0.42f, 66f)
        ui.text(c, "Perang senjata kamera bareng teman", 38f, h * 0.42f + 26f, 14f, Theme.dim)

        val bw = w - 68f
        val y = h - 40f
        val step = when {
            p < 0.3f -> "Menyiapkan suara"
            p < 0.6f -> "Mengisi gudang senjata"
            p < 0.9f -> "Memeriksa sensor arah"
            else -> "Siap tempur"
        }
        ui.text(c, step, 34f, y - 10f, 13f, Theme.text, Theme.bold)
        ui.text(c, "${(p * 100).toInt()}%", 34f + bw, y - 10f, 13f, Theme.orange, Theme.bold, Paint.Align.RIGHT)
        val n = 34
        for (i in 0 until n) {
            val x = 34f + i * bw / n
            ui.poly(c, floatArrayOf(x + 5f, y, x + bw / n - 2f + 5f, y, x + bw / n - 2f, y + 10f, x, y + 10f),
                if (i < p * n) Theme.orange else Theme.black)
        }
        ui.text(c, "v${GameView.VERSION}", w - 16f, 22f, 11f, Theme.faint, Theme.bold, Paint.Align.RIGHT)
    }

    /** Pengantar sebelum menandai: barisan pemain saling berhadapan. */
    fun versus(c: Canvas, t: Float) {
        background(c)
        val w = v.W
        val h = v.H
        val me = s.me ?: return
        val mine = s.roster.values.filter { s.team(it) == s.team(me) }
        val foes = s.foes()
        val slide = (1f - Ease.out(t / 0.5f)) * w * 0.5f
        ui.poly(c, floatArrayOf(-slide, 0f, w * 0.55f - slide, 0f, w * 0.45f - slide, h, -slide, h), Theme.alpha(Theme.cyan, 0.12f))
        ui.poly(c, floatArrayOf(w * 0.55f + slide, 0f, w + slide, 0f, w + slide, h, w * 0.45f + slide, h), Theme.alpha(Theme.orange, 0.12f))
        fun line(list: List<Player>, center: Float, off: Float) {
            val n = list.size.coerceAtLeast(1)
            val gap = minOf(96f, w * 0.4f / n)
            for ((i, p) in list.withIndex()) {
                val x = center + (i - (n - 1) / 2f) * gap + off
                Avatar.draw(ui, c, x, h - 62f, h * 0.55f, Theme.player(p.color), p.gun, v.time)
                ui.center(c, p.name, x, h - 36f, 14f, Theme.text)
            }
        }
        line(mine, w * 0.24f, -slide)
        line(foes, w * 0.76f, slide)
        val pop = Ease.back((t - 0.35f) / 0.4f)
        if (t > 0.35f) {
            ui.center(c, "VS", w / 2f + 3f, h / 2f + 24f, 68f * pop, Theme.black, Theme.title)
            ui.center(c, "VS", w / 2f, h / 2f + 20f, 68f * pop, Theme.orange, Theme.title)
        }
        val label = if (s.mode == Rules.TEAM) "Perang tim" else "Semua lawan"
        ui.center(c, "$label, ${s.duration / 60} menit", w / 2f, 34f, 18f, Theme.text, Theme.title)
    }

    fun connecting(c: Canvas) {
        ui.hits.clear()
        ui.fill(c, 0f, 0f, v.W, v.H, Theme.alpha(Theme.black, 0.8f))
        val x = v.W / 2f
        val y = v.H / 2f - 20f
        ui.arc(c, x, y, 34f, v.time * 260f, 100f, Theme.orange, 6f)
        ui.arc(c, x, y, 22f, -v.time * 200f, 100f, Theme.cyan, 5f)
        ui.center(c, "Menghubungkan ke room", x, y + 72f, 17f, Theme.text)
        ui.button(c, "cancel", x - 60f, y + 88f, 120f, 34f, "Batal", size = 13f)
    }

    private fun header(c: Canvas, title: String, back: String = "back") {
        ui.button(c, back, 14f, 10f, 78f, 32f, "Kembali", size = 13f)
        ui.text(c, title, 106f, 35f, 24f, Theme.text, Theme.title)
        ui.text(c, "${store.coins} koin", v.W - 16f, 33f, 15f, Theme.gold, Theme.bold, Paint.Align.RIGHT)
        ui.fill(c, 14f, 50f, v.W - 28f, 2f, Theme.edge)
    }

    fun home(c: Canvas) {
        background(c)
        val w = v.W
        val h = v.H
        val t = Ease.out(v.appear("home", 0f, 0.45f))
        val right = w - 224f
        val mid = (226f + right) / 2f

        // profil di kiri atas
        ui.cut(c, 14f, 10f, 214f, 50f, Theme.panel, Theme.edge)
        ui.fill(c, 14f, 19f, 5f, 41f, Theme.player(store.color))
        ui.text(c, store.name, 30f, 30f, 17f, Theme.text, Theme.bold)
        ui.text(c, "Level ${store.level}", 30f, 48f, 12f, Theme.dim)
        ui.bar(c, 92f, 41f, 74f, 6f, store.levelProgress, Theme.cyan)
        ui.text(c, "Ganti", 218f, 30f, 11f, Theme.cyan, Theme.bold, Paint.Align.RIGHT)
        ui.hitArea("name", 14f, 10f, 214f, 50f)

        ui.cut(c, w - 224f, 14f, 96f, 36f, Theme.panel, Theme.edge)
        ui.circle(c, w - 208f, 32f, 7f, Theme.gold)
        ui.text(c, "${store.coins}", w - 194f, 38f, 16f, Theme.gold, Theme.bold)
        ui.button(c, "howto", w - 118f, 14f, 48f, 34f, "", icon = "help")
        ui.button(c, "settings", w - 62f, 14f, 48f, 34f, "", icon = "gear")

        logo(c, 18f - (1f - t) * 80f, 122f, 56f)
        ui.text(c, "Menang ${store.wins} dari ${store.matches} perang", 22f, 144f, 12f, Theme.dim)

        // operator di atas panggung
        Avatar.pad(ui, c, mid, h - 36f, 190f, Theme.player(store.color), true)
        Avatar.draw(ui, c, mid, h - 36f, minOf(h - 108f, 270f) * (0.85f + 0.15f * t), Theme.player(store.color), store.primary, v.time)
        ui.hitArea("armory", mid - 80f, 80f, 160f, h - 110f)

        // kartu senjata
        val gy = h - 112f
        ui.cut(c, 14f, gy, 206f, 92f, Theme.panel, Theme.edge)
        GunArt.side(ui, c, store.primary, 117f, gy + 36f, 1.15f)
        ui.text(c, Guns.of(store.primary).name, 26f, gy + 80f, 16f, Theme.text, Theme.title)
        ui.text(c, "Ganti senjata", 208f, gy + 80f, 11f, Theme.cyan, Theme.bold, Paint.Align.RIGHT)
        ui.hitArea("armory", 14f, gy, 206f, 92f)

        val bx = right + (1f - t) * 120f
        ui.button(c, "create", bx, 74f, 208f, 68f, "Buat room", Theme.orange, size = 23f, icon = "plus")
        ui.button(c, "browse", bx, 154f, 208f, 68f, "Gabung room", Theme.cyan, size = 22f, icon = "join")
        ui.button(c, "armory", bx, 234f, 208f, 50f, "Gudang senjata", size = 16f, icon = "gun")
        ui.text(c, "v${GameView.VERSION}", w - 16f, h - 8f, 11f, Theme.faint, Theme.bold, Paint.Align.RIGHT)
    }

    fun armory(c: Canvas) {
        background(c)
        header(c, "Gudang senjata")
        val w = v.W
        val cw = (w - 28f - 4 * 6f) / 5f
        for ((i, g) in Guns.all.withIndex()) {
            val x = 14f + (i % 5) * (cw + 6f)
            val y = 58f + (i / 5) * 72f
            val sel = i == v.picked
            ui.cut(c, x, y, cw, 66f, if (sel) Theme.panelHi else Theme.panel, if (sel) Theme.orange else Theme.edge)
            GunArt.side(ui, c, i, x + cw / 2f, y + 26f, 0.72f)
            ui.center(c, g.name, x + cw / 2f, y + 59f, 11f, if (store.owns(i)) Theme.text else Theme.faint)
            if (i == store.primary) ui.fill(c, x + 6f, y + 6f, 8f, 8f, Theme.orange)
            if (i == store.secondary) ui.fill(c, x + 6f, y + 6f, 8f, 8f, Theme.cyan)
            ui.hitArea("gun$i", x, y, cw, 66f)
        }

        val i = v.picked
        val g = Guns.of(i)
        val y = 208f
        val h = v.H - y - 10f
        ui.cut(c, 14f, y, w - 28f, h, Theme.panel, Theme.edge)
        ui.text(c, g.name, 30f, y + 28f, 22f, Theme.text, Theme.title)
        ui.text(c, CATEGORY[g.cat] + if (g.auto) ", otomatis" else ", satu-satu", 30f, y + 46f, 12f, Theme.dim)
        GunArt.side(ui, c, i, 110f, y + h - 46f, 1.15f)

        val sx = 230f
        val sw = (w - sx - 210f).coerceAtLeast(120f)
        stat(c, "Daya", g.dmg / 85f, sx, y + 22f, sw)
        stat(c, "Kecepatan tembak", (0.09f / g.cd), sx, y + 48f, sw)
        stat(c, "Peluru", g.mag / 36f, sx, y + 74f, sw)
        stat(c, "Mudah kena", g.cone / 16f, sx, y + 100f, sw)

        val bx = w - 190f
        if (store.owns(i)) {
            ui.button(c, "primary", bx, y + 14f, 160f, 38f, if (store.primary == i) "Senjata utama" else "Jadikan utama", Theme.orange, store.primary != i)
            if (g.secondaryOk) ui.button(c, "secondary", bx, y + 62f, 160f, 38f, if (store.secondary == i) "Cadanganmu" else "Jadikan cadangan", Theme.cyan, store.secondary != i)
        } else {
            val can = store.coins >= g.price
            ui.button(c, "buy", bx, y + 14f, 160f, 44f, "Beli ${g.price} koin", Theme.gold, can)
            if (!can) ui.center(c, "Kurang ${g.price - store.coins} koin", bx + 80f, y + 80f, 12f, Theme.dim, Theme.body)
        }
    }

    private fun stat(c: Canvas, label: String, f: Float, x: Float, y: Float, w: Float) {
        ui.text(c, label, x, y, 11f, Theme.dim)
        ui.bar(c, x, y + 5f, w, 7f, f.coerceIn(0.06f, 1f), Theme.orange)
    }

    fun settings(c: Canvas) {
        background(c)
        header(c, "Setelan")
        val items = listOf(
            Triple("sound", "Suara", store.sound),
            Triple("vibrate", "Getar", store.vibrate),
            Triple("left", "Mode kidal", store.leftHanded)
        )
        for ((n, it) in items.withIndex()) {
            val y = 70f + n * 56f
            ui.cut(c, 40f, y, 360f, 46f, Theme.panel, Theme.edge)
            ui.text(c, it.second, 58f, y + 29f, 17f, Theme.text, Theme.bold)
            ui.button(c, it.first, 300f, y + 7f, 86f, 30f, if (it.third) "Nyala" else "Mati", if (it.third) Theme.green else Theme.panelHi)
        }
        ui.text(c, "Sensor arah: ${v.session.aim.label}", 40f, 262f, 13f, Theme.dim)
    }

    fun howto(c: Canvas) {
        background(c)
        header(c, "Cara main")
        val steps = listOf(
            "Semua pemain di Wi-Fi atau hotspot yang sama" to "Satu orang buat room, yang lain gabung pakai kode 4 huruf.",
            "Ambil posisi, lalu tandai lawan" to "Arahkan bidik ke badan tiap lawan dan tekan Tandai.",
            "Tetap di tempat, berlindung, dan tembak" to "Arahkan HP ke tanda lawan. Bidik sedikit ke atas untuk kena kepala.",
            "Lawan pindah tempat?" to "Arahkan ke posisi barunya, tekan Tandai ulang."
        )
        for ((i, step) in steps.withIndex()) {
            val y = 62f + i * 66f
            ui.cut(c, 30f, y, v.W - 60f, 58f, Theme.panel, Theme.edge)
            ui.circle(c, 62f, y + 29f, 16f, Theme.orange)
            ui.center(c, "${i + 1}", 62f, y + 35f, 17f, Theme.black)
            ui.text(c, step.first, 92f, y + 25f, 16f, Theme.text, Theme.bold)
            ui.text(c, step.second, 92f, y + 45f, 12.5f, Theme.dim)
        }
    }

    fun browse(c: Canvas) {
        background(c)
        header(c, "Gabung room")
        val rooms = s.browse.live().take(3)
        val lw = v.W - 260f
        if (rooms.isEmpty()) {
            ui.arc(c, 14f + lw / 2f, 140f, 30f, v.time * 220f, 90f, Theme.cyan, 4f)
            ui.center(c, "Mencari room di Wi-Fi ini", 14f + lw / 2f, 204f, 17f, Theme.text)
            ui.center(c, "Belum muncul? Minta kode atau IP ke pembuat room.", 14f + lw / 2f, 224f, 12f, Theme.dim, Theme.body)
        }
        for ((i, r) in rooms.withIndex()) {
            val y = 62f + i * 72f
            ui.cut(c, 14f, y, lw, 62f, Theme.panel, Theme.edge)
            ui.text(c, "Room ${r.name}", 30f, y + 27f, 18f, Theme.text, Theme.bold)
            ui.text(c, "${r.players}/${r.max} pemain, ${r.map}, kode ${r.code}", 30f, y + 47f, 12f, Theme.dim)
            ui.button(c, "room$i", lw - 92f, y + 13f, 92f, 34f, if (r.inMatch) "Perang" else "Masuk", Theme.cyan, !r.inMatch && !s.connecting)
        }
        val x = v.W - 228f
        ui.button(c, "code", x, 66f, 206f, 54f, "Masukkan kode atau IP", Theme.orange, !s.connecting, 15f)
        if (store.lastIp.isNotEmpty()) ui.button(c, "last", x, 132f, 206f, 40f, "Sambung ke room terakhir", enabled = !s.connecting, size = 13f)
        if (s.connecting) ui.center(c, "Menghubungkan...", x + 103f, 204f, 15f, Theme.cyan)
    }

    fun lobby(c: Canvas) {
        background(c)
        val w = v.W
        val h = v.H
        val host = s.role == 1
        ui.button(c, "back", 14f, 12f, 76f, 34f, "Keluar", size = 13f)
        // kode room sebagai empat petak
        ui.text(c, "Kode room", 104f, 20f, 11f, Theme.dim)
        for ((i, ch) in s.code.withIndex()) {
            val x = 104f + i * 34f
            ui.cut(c, x, 25f, 30f, 34f, Theme.panel, Theme.orange, 6f)
            ui.center(c, ch.toString(), x + 15f, 50f, 22f, Theme.text, Theme.title)
        }
        if (host) ui.text(c, "IP ${s.hostIp}", 250f, 49f, 12f, Theme.dim)
        ui.button(c, "mode", w - 292f, 12f, 150f, 34f, if (s.mode == Rules.TEAM) "Mode: tim" else "Mode: semua lawan", enabled = host, size = 12f)
        ui.button(c, "dur", w - 132f, 12f, 118f, 34f, "${s.duration / 60} menit", enabled = host, size = 14f)

        // barisan operator
        val list = s.roster.values.toList()
        val slots = if (s.mode == Rules.FFA) maxOf(4, list.size) else 6
        val cw = (w - 28f) / slots
        val feet = h - 120f
        val tall = minOf(feet - 68f, 190f)
        for (i in 0 until slots) {
            val x = 14f + cw * i + cw / 2f
            val p = list.getOrNull(i)
            val col = if (p == null) Theme.edge else Theme.player(p.color)
            val ready = p != null && (p.id == 0 || p.ready)
            Avatar.pad(ui, c, x, feet, cw - 12f, col, ready)
            val pop = if (p == null) 1f else Ease.back(v.appear("join${p.id}", 0f, 0.45f))
            Avatar.draw(ui, c, x, feet, tall * pop, col, p?.gun ?: 4, v.time, p == null)
            if (p == null) {
                ui.center(c, "+", x, feet - tall * 0.45f, 28f, Theme.faint)
                ui.center(c, "Kosong", x, feet + 26f, 12f, Theme.faint, Theme.body)
                continue
            }
            val tw = cw - 8f
            ui.cut(c, x - tw / 2f, feet + 12f, tw, 34f, Theme.alpha(Theme.black, 0.75f), if (p.id == s.myId) Theme.text else 0, 6f)
            ui.center(c, p.name, x, feet + 26f, 13f, Theme.text)
            val team = if (s.mode == Rules.TEAM) (if (p.slot % 2 == 0) "A, " else "B, ") else ""
            val status = if (p.id == 0) "Host" else if (p.ready) "Siap" else "Belum siap"
            ui.center(c, team + status, x, feet + 40f, 10f, if (ready) Theme.green else Theme.faint)
        }

        val camera = v.cameraProblem()
        val warn = when {
            !s.aim.available -> "HP ini tidak punya sensor arah"
            camera != null -> camera
            host && s.startReason().isNotEmpty() -> s.startReason()
            !host && s.me?.ready == true -> "Menunggu host memulai"
            else -> "Sensor ${s.aim.label} dan kamera siap"
        }
        ui.center(c, warn, w / 2f, h - 60f, 11f, if (!s.aim.available || camera != null) Theme.red else Theme.dim)

        // bilah bawah
        val by = h - 50f
        for (i in Theme.players.indices) {
            val cx = 28f + i * 32f
            val taken = s.roster.values.any { it.id != s.myId && it.color == i }
            ui.circle(c, cx, by + 20f, 12f, Theme.alpha(Theme.players[i], if (taken) 0.2f else 1f))
            if (s.me?.color == i) ui.circle(c, cx, by + 20f, 15f, Theme.text, false, 2f)
            ui.hitArea("color$i", cx - 16f, by, 32f, 40f)
        }
        ui.button(c, "armory", 216f, by, maxOf(150f, w - 430f), 40f, Guns.of(store.primary).name, size = 14f, icon = "gun")
        if (host) {
            ui.button(c, "start", w - 196f, by - 4f, 182f, 44f, "Mulai perang", Theme.orange, s.startReason().isEmpty() && s.aim.available, 19f)
        } else {
            val ready = s.me?.ready == true
            ui.button(c, "ready", w - 196f, by - 4f, 182f, 44f, if (ready) "Batal siap" else "Siap", if (ready) Theme.panelHi else Theme.green, s.aim.available, 19f)
        }
    }

    fun result(c: Canvas) {
        background(c)
        val w = v.W
        val h = v.H
        ui.center(c, s.winTitle, w / 2f, 40f, 30f, Theme.text, Theme.title)
        ui.center(c, "+${s.earned} koin", w / 2f, 60f, 14f, Theme.gold)

        val rows = s.rows
        val base = h - 62f
        val heights = floatArrayOf(108f, 78f, 58f)
        val pos = floatArrayOf(0f, -118f, 118f)
        val left = w * 0.34f
        for (rank in 0 until minOf(3, rows.size)) {
            val r = rows[rank]
            val t = Ease.back(v.appear("podium$rank", 0.15f + (2 - rank) * 0.25f, 0.45f))
            val hh = heights[rank] * t
            val x = left + pos[rank]
            val col = Theme.player(r.color)
            ui.cut(c, x - 54f, base - hh, 108f, hh, Theme.panelHi, col)
            ui.center(c, "${rank + 1}", x, base - hh + 34f, 28f, col, Theme.title)
            val top = base - hh
            val tall = minOf(92f, base - 108f - 76f).coerceAtLeast(64f)
            Avatar.draw(ui, c, x, top, tall, col, s.roster[r.id]?.gun ?: 4, v.time)
            ui.center(c, r.name, x, top - tall - 6f, 14f, Theme.text)
        }

        val tx = w - 250f
        ui.text(c, "Pemain", tx, 90f, 11f, Theme.dim)
        ui.text(c, "Jatuhkan", tx + 160f, 90f, 11f, Theme.dim, align = Paint.Align.RIGHT)
        ui.text(c, "Jatuh", tx + 224f, 90f, 11f, Theme.dim, align = Paint.Align.RIGHT)
        for ((i, r) in rows.withIndex()) {
            val y = 112f + i * 26f
            ui.fill(c, tx - 10f, y - 13f, 4f, 16f, Theme.player(r.color))
            ui.text(c, r.name, tx, y, 14f, if (r.id == s.myId) Theme.orange else Theme.text, Theme.bold)
            ui.text(c, "${r.kills}", tx + 160f, y, 14f, Theme.text, Theme.bold, Paint.Align.RIGHT)
            ui.text(c, "${r.deaths}", tx + 224f, y, 14f, Theme.dim, Theme.bold, Paint.Align.RIGHT)
        }

        if (s.role == 1) ui.button(c, "again", w / 2f - 170f, h - 52f, 160f, 40f, "Main lagi", Theme.orange)
        else ui.center(c, "Menunggu host", w / 2f - 90f, h - 27f, 14f, Theme.dim)
        ui.button(c, "back", w / 2f + 10f, h - 52f, 160f, 40f, "Keluar")
    }
}
