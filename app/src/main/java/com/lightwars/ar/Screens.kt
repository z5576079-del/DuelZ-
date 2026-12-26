package com.lightwars.ar

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.sin

/** Semua layar menu. Satuan dp, orientasi landscape. */
class Screens(private val v: GameView) {
    private val ui = v.ui
    private val s = v.session
    private val store = v.store

    private fun background(c: Canvas) {
        val w = v.W
        val h = v.H
        c.drawColor(Theme.bg)
        var x = -h
        while (x < w) {
            ui.line(c, x, h, x + h, 0f, Theme.bgLine, 1f)
            x += 46f
        }
        ui.poly(c, floatArrayOf(0f, h - 34f, w * 0.34f, h - 34f, w * 0.38f, h, 0f, h), Theme.alpha(Theme.orange, 0.14f))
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
        val t = v.appear("home", 0f, 0.45f)
        val slide = (1f - Ease.back(t)) * -50f

        ui.text(c, "Duel", 24f + slide, 62f, 52f, Theme.text, Theme.title)
        ui.text(c, "Z", 24f + slide + ui.width("Duel", 52f, Theme.title) + 3f, 62f, 58f, Theme.orange, Theme.title)
        ui.text(c, "Perang senjata kamera bareng teman", 26f + slide, 82f, 13f, Theme.dim)

        // kartu profil
        ui.cut(c, 24f, 96f, 190f, 92f, Theme.panel, Theme.edge)
        ui.fill(c, 24f, 105f, 5f, 83f, Theme.player(store.color))
        ui.text(c, store.name, 40f, 120f, 19f, Theme.text, Theme.bold)
        ui.text(c, "Level ${store.level}", 40f, 140f, 13f, Theme.dim)
        ui.text(c, "${store.coins} koin", 200f, 140f, 13f, Theme.gold, Theme.bold, Paint.Align.RIGHT)
        ui.bar(c, 40f, 148f, 160f, 5f, store.levelProgress, Theme.cyan)
        ui.text(c, "Menang ${store.wins} dari ${store.matches}", 40f, 172f, 12f, Theme.dim)
        ui.text(c, "Ganti nama", 200f, 172f, 12f, Theme.cyan, Theme.bold, Paint.Align.RIGHT)
        ui.hitArea("name", 24f, 96f, 190f, 92f)

        // senjata utama yang dipakai, di tengah
        val mid = (214f + (w - 214f)) / 2f
        val cy = h * 0.55f + sin(v.time * 1.8f) * 4f
        ui.circle(c, mid, h * 0.55f, 92f, Theme.alpha(Theme.orange, 0.08f))
        ui.arc(c, mid, h * 0.55f, 92f, v.time * 25f, 70f, Theme.alpha(Theme.orange, 0.6f), 3f)
        ui.arc(c, mid, h * 0.55f, 92f, v.time * 25f + 180f, 70f, Theme.alpha(Theme.cyan, 0.5f), 3f)
        GunArt.side(ui, c, store.primary, mid, cy, 1.75f)
        ui.center(c, Guns.of(store.primary).name, mid, h * 0.55f + 70f, 18f, Theme.text)
        ui.center(c, "Cadangan: ${Guns.of(store.secondary).name}", mid, h * 0.55f + 88f, 12f, Theme.dim, Theme.body)
        ui.hitArea("armory", mid - 110f, h * 0.55f - 90f, 220f, 180f)

        val bx = w - 214f + (1f - Ease.out(t)) * 90f
        ui.button(c, "create", bx, 26f, 190f, 58f, "Buat room", Theme.orange, size = 21f)
        ui.button(c, "browse", bx, 94f, 190f, 58f, "Gabung room", Theme.cyan, size = 21f)
        ui.button(c, "armory", bx, 162f, 190f, 44f, "Gudang senjata", size = 16f)
        ui.button(c, "howto", bx, 214f, 190f, 44f, "Cara main", size = 16f)
        ui.button(c, "settings", bx, 266f, 190f, 44f, "Setelan", size = 16f)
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
        val host = s.role == 1
        ui.button(c, "back", 14f, 10f, 78f, 32f, "Keluar", size = 13f)
        ui.text(c, "Kode room", 108f, 24f, 11f, Theme.dim)
        ui.text(c, s.code, 108f, 44f, 24f, Theme.orange, Theme.title)
        if (host) ui.text(c, "IP ${s.hostIp}", 200f, 40f, 12f, Theme.dim)

        val rw = 210f
        val lw = w - rw - 40f
        val cw = (lw - 8f) / 2f
        val list = s.roster.values.toList()
        val slots = if (s.mode == Rules.FFA) maxOf(4, list.size) else 6
        for (i in 0 until slots) {
            val x = 14f + (i % 2) * (cw + 8f)
            val y = 56f + (i / 2) * 66f
            val p = list.getOrNull(i)
            if (p == null) {
                ui.cut(c, x, y, cw, 58f, Theme.alpha(Theme.panel, 0.5f), Theme.alpha(Theme.edge, 0.5f))
                ui.center(c, "Menunggu pemain", x + cw / 2f, y + 34f, 13f, Theme.faint, Theme.body)
                continue
            }
            ui.cut(c, x, y, cw, 58f, Theme.panel, if (p.id == s.myId) Theme.text else Theme.edge)
            ui.fill(c, x, y + 9f, 6f, 49f, Theme.player(p.color))
            ui.text(c, p.name, x + 16f, y + 22f, 16f, Theme.text, Theme.bold)
            val team = if (s.mode == Rules.TEAM) (if (p.slot % 2 == 0) "Tim A, " else "Tim B, ") else ""
            ui.text(c, team + Guns.of(p.gun).name, x + 16f, y + 40f, 11f, Theme.dim)
            GunArt.side(ui, c, p.gun.coerceIn(0, Guns.all.size - 1), x + cw - 50f, y + 24f, 0.55f)
            val status = if (p.id == 0) "Host" else if (p.ready) "Siap, ${p.ping} ms" else "Belum siap"
            ui.text(c, status, x + cw - 10f, y + 50f, 11f, if (p.id == 0 || p.ready) Theme.green else Theme.faint, Theme.bold, Paint.Align.RIGHT)
        }

        val x = w - rw - 14f
        ui.button(c, "mode", x, 12f, rw, 34f, "Mode: " + if (s.mode == Rules.TEAM) "tim" else "semua lawan", enabled = host, size = 13f)
        ui.button(c, "dur", x, 56f, rw, 34f, "Waktu: ${s.duration / 60} menit", enabled = host, size = 13f)
        ui.text(c, "Warnamu", x, 110f, 11f, Theme.dim)
        for (i in Theme.players.indices) {
            val cx = x + 16f + i * 35.5f
            val taken = s.roster.values.any { it.id != s.myId && it.color == i }
            ui.circle(c, cx, 130f, 13f, Theme.alpha(Theme.players[i], if (taken) 0.2f else 1f))
            if (s.me?.color == i) ui.circle(c, cx, 130f, 16f, Theme.text, false, 2f)
            ui.hitArea("color$i", cx - 17f, 113f, 34f, 34f)
        }
        ui.button(c, "armory", x, 156f, rw, 36f, "Senjata: ${Guns.of(store.primary).name}", size = 13f)

        val camera = v.cameraProblem()
        val warn = when {
            !s.aim.available -> "HP ini tidak punya sensor arah"
            camera != null -> camera
            else -> "Sensor ${s.aim.label} dan kamera siap"
        }
        ui.text(c, warn, x, 214f, 11f, if (!s.aim.available || camera != null) Theme.red else Theme.dim)

        if (host) {
            val reason = s.startReason()
            ui.button(c, "start", x, 228f, rw, 62f, "Mulai perang", Theme.orange, reason.isEmpty() && s.aim.available, 22f)
            ui.center(c, reason, x + rw / 2f, 312f, 11f, Theme.dim, Theme.body)
        } else {
            val ready = s.me?.ready == true
            ui.button(c, "ready", x, 228f, rw, 62f, if (ready) "Batal siap" else "Siap", if (ready) Theme.panelHi else Theme.green, s.aim.available, 22f)
            ui.center(c, if (ready) "Menunggu host" else "", x + rw / 2f, 312f, 11f, Theme.dim, Theme.body)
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
            // sosok pemain
            val top = base - hh
            ui.circle(c, x, top - 58f, 13f, col)
            ui.poly(c, floatArrayOf(x - 18f, top - 4f, x - 14f, top - 42f, x + 14f, top - 42f, x + 18f, top - 4f), Theme.mix(col, Theme.bg, 0.3f))
            GunArt.side(ui, c, s.roster[r.id]?.gun ?: 4, x + 6f, top - 26f, 0.6f)
            ui.center(c, r.name, x, top - 78f, 14f, Theme.text)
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
