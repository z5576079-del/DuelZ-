package com.lightwars.ar

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.sin

/** Semua layar menu. Satuan dp, orientasi landscape. */
class Screens(private val v: GameView) {
    private val ui = v.ui
    private val s = v.session
    private val store = v.store
    private val area = RectF()
    private val smooth = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    /** Gudang hasil render, dipotong tengah agar memenuhi layar. */
    private fun background(c: Canvas, dim: Float = 0.12f) {
        val w = v.W
        val h = v.H
        c.drawColor(Theme.bg)
        val b = Art.get(Art.bg) ?: return
        val k = maxOf(w / b.width, h / b.height) * 1.04f
        val bw = b.width * k
        val bh = b.height * k
        val dx = sin(v.time * 0.25f) * (bw - w) * 0.4f
        area.set((w - bw) / 2f + dx, (h - bh) / 2f, (w + bw) / 2f + dx, (h + bh) / 2f)
        c.drawBitmap(b, null, area, smooth)
        if (dim > 0f) ui.fill(c, 0f, 0f, w, h, Theme.alpha(Theme.black, dim))
    }

    private fun logo(c: Canvas, x: Float, y: Float, size: Float) {
        ui.text(c, "Duel", x + 3f, y + 4f, size, Theme.black, Theme.title)
        ui.text(c, "Duel", x, y, size, Theme.text, Theme.title)
        val zx = x + ui.width("Duel", size, Theme.title) + size * 0.06f
        ui.text(c, "Z", zx + 3f, y + 4f, size * 1.14f, Theme.black, Theme.title)
        ui.text(c, "Z", zx, y, size * 1.14f, Theme.orange, Theme.title)
    }

    /** p = kemajuan 0..1. Angka naik per sepuluh. */
    fun loading(c: Canvas, p: Float) {
        background(c, 0.2f)
        val w = v.W
        val h = v.H
        val step = (p * 10f).toInt().coerceIn(0, 10)

        // bara api naik pelan
        for (i in 0 until 40) {
            val t = (v.time * (0.05f + (i % 7) * 0.012f) + i * 0.137f) % 1f
            val x = w * ((i * 0.618f) % 1f) + sin(v.time + i) * 14f
            ui.circle(c, x, h * (1f - t), 1f + (i % 3), Theme.alpha(Theme.orange, 0.7f * (1f - t)))
        }

        // operator berputar di panggung
        val enter = Ease.out(v.appear("load", 0f, 0.8f))
        val ox = w * 0.68f + (1f - enter) * 160f
        Avatar.pad(ui, c, ox, h - 62f, 220f, Theme.orange, true)
        Avatar.draw(ui, c, ox, h - 62f, h * 0.76f, Theme.player(store.color), store.primary, v.time, angle = sin(v.time * 0.6f) * 55f)

        logo(c, 34f, h * 0.34f, 74f)
        ui.text(c, "Perang senjata kamera bareng teman", 38f, h * 0.34f + 28f, 15f, Theme.dim)

        val tips = arrayOf("Bidik kepala: damage lebih besar.", "Rompi 20 koin menahan 50 damage.",
            "Geser karakter untuk memutarnya.", "Coba skin baru di gudang senjata.")
        ui.text(c, tips[(v.time / 2.5f).toInt() % tips.size], 38f, h * 0.34f + 62f, 13f, Theme.text, Theme.body)

        ui.text(c, "${step * 10}%", 34f, h - 56f, 64f, Theme.text, Theme.title)
        val label = when {
            step < 3 -> "Menyiapkan suara"
            step < 6 -> "Mengisi gudang senjata"
            step < 9 -> "Menyalakan kamera dan sensor"
            step < 10 -> "Hampir siap"
            else -> "Siap tempur"
        }
        ui.text(c, label, 184f, h - 58f, 15f, Theme.orange, Theme.bold)

        val bw = w - 68f
        val y = h - 40f
        val seg = bw / 10f
        for (i in 0 until 10) {
            val x = 34f + i * seg
            val on = i < step
            val part = if (i == step) (p * 10f - step).coerceIn(0f, 1f) else 0f
            ui.poly(c, floatArrayOf(x + 6f, y, x + seg - 2f, y, x + seg - 8f, y + 12f, x, y + 12f), if (on) Theme.orange else Theme.alpha(Theme.black, 0.75f))
            if (part > 0f) ui.fill(c, x + 5f, y + 3f, (seg - 14f) * part, 6f, Theme.alpha(Theme.orange, 0.7f))
            ui.center(c, "${(i + 1) * 10}", x + seg / 2f - 2f, y + 29f, 11f, if (on) Theme.text else Theme.faint)
        }
        ui.button(c, "skip", w - 122f, 14f, 108f, 36f, "Lewati", Theme.alpha(Theme.black, 0.65f), size = 15f)
        ui.text(c, "v${GameView.VERSION}", w - 16f, h - 50f, 11f, Theme.faint, Theme.bold, Paint.Align.RIGHT)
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
            for ((i, p) in list.withIndex()) {
                val y = h / 2f + (i - (n - 1) / 2f) * 54f
                ui.cut(c, center - 80f + off, y - 20f, 160f, 42f, Theme.alpha(Theme.black, 0.75f), Theme.player(p.color))
                ui.center(c, if (p.id == s.myId) "Kamu" else p.name, center + off, y + 8f, 20f, Theme.text, Theme.title)
            }
        }
        line(mine, w * 0.24f, -slide)
        line(foes, w * 0.76f, slide)
        val pop = Ease.back((t - 0.35f) / 0.4f)
        if (t > 0.35f) {
            ui.center(c, "VS", w / 2f + 3f, h / 2f + 24f, 68f * pop, Theme.black, Theme.title)
            ui.center(c, "VS", w / 2f, h / 2f + 20f, 68f * pop, Theme.orange, Theme.title)
        }
        ui.center(c, "${modeName()}, target ${s.target}", w / 2f, 34f, 18f, Theme.text, Theme.title)
    }

    private fun modeName() = when (s.mode) {
        Rules.TEAM -> "Perang tim"
        Rules.DUEL -> "Duel 1 vs 1"
        else -> "Semua lawan"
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
        ui.text(c, "Level ${store.level}", 30f, 34f, 17f, Theme.text, Theme.bold)
        ui.bar(c, 30f, 43f, 180f, 7f, store.levelProgress, Theme.cyan)

        ui.cut(c, w - 224f, 14f, 96f, 36f, Theme.panel, Theme.edge)
        ui.circle(c, w - 208f, 32f, 7f, Theme.gold)
        ui.text(c, "${store.coins}", w - 194f, 38f, 16f, Theme.gold, Theme.bold)
        ui.button(c, "howto", w - 118f, 14f, 48f, 34f, "", icon = "help")
        ui.button(c, "settings", w - 62f, 14f, 48f, 34f, "", icon = "gear")

        logo(c, 18f - (1f - t) * 80f, 122f, 56f)
        ui.text(c, "Menang ${store.wins} dari ${store.matches} perang", 22f, 144f, 12f, Theme.dim)

        // operator di atas panggung
        Avatar.pad(ui, c, mid, h - 36f, 190f, Theme.player(store.color), true)
        Avatar.draw(ui, c, mid, h - 36f, minOf(h - 98f, 290f) * (0.85f + 0.15f * t), Theme.player(store.color), store.primary, v.time, angle = v.charYaw)
        ui.center(c, "Geser untuk memutar", mid, h - 8f, 11f, Theme.dim)
        ui.hitArea("spin", mid - 90f, 64f, 180f, h - 84f)

        // kartu senjata
        val gy = h - 112f
        ui.cut(c, 14f, gy, 206f, 92f, Theme.panel, Theme.edge)
        GunArt.side(ui, c, store.primary, 117f, gy + 36f, 1.2f, store.skin(store.primary), v.time)
        ui.text(c, Guns.of(store.primary).name, 26f, gy + 80f, 16f, Theme.text, Theme.title)
        ui.text(c, "Ganti senjata", 208f, gy + 80f, 11f, Theme.cyan, Theme.bold, Paint.Align.RIGHT)
        ui.hitArea("armory", 14f, gy, 206f, 92f)

        val bx = right + (1f - t) * 120f
        ui.button(c, "create", bx, 64f, 208f, 62f, "Buat room", Theme.orange, size = 23f, icon = "plus")
        ui.button(c, "browse", bx, 134f, 208f, 62f, "Gabung room", Theme.cyan, size = 22f, icon = "join")
        ui.button(c, "training", bx, 204f, 208f, 48f, "Latihan", Theme.green, size = 18f, icon = "aim")
        ui.button(c, "armory", bx, 260f, 208f, 46f, "Senjata dan skin", size = 16f, icon = "gun")
        ui.text(c, "v${GameView.VERSION}", w - 16f, h - 8f, 11f, Theme.faint, Theme.bold, Paint.Align.RIGHT)
    }

    fun armory(c: Canvas) {
        background(c, 0.55f)
        header(c, if (v.skinTab) "Skin ${Guns.of(v.picked).name}" else "Gudang senjata")
        val w = v.W
        ui.button(c, "tabGun", w - 310f, 12f, 92f, 30f, "Senjata", if (!v.skinTab) Theme.orange else Theme.panelHi, size = 13f)
        ui.button(c, "tabSkin", w - 210f, 12f, 92f, 30f, "Skin", if (v.skinTab) Theme.orange else Theme.panelHi, size = 13f)
        if (v.skinTab) {
            skins(c)
            return
        }
        val cw = (w - 28f - 4 * 6f) / 5f
        for ((i, g) in Guns.all.withIndex()) {
            val x = 14f + (i % 5) * (cw + 6f)
            val y = 58f + (i / 5) * 72f
            val sel = i == v.picked
            ui.cut(c, x, y, cw, 66f, if (sel) Theme.panelHi else Theme.panel, if (sel) Theme.orange else Theme.edge)
            GunArt.side(ui, c, i, x + cw / 2f, y + 26f, 0.72f, store.skin(i), v.time)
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
        GunArt.side(ui, c, i, 112f, y + h - 44f, 1.35f, store.skin(i), v.time)

        val sx = 230f
        val sw = (w - sx - 210f).coerceAtLeast(120f)
        stat(c, "Daya", g.dmg / 85f, sx, y + 22f, sw)
        stat(c, "Kecepatan tembak", (0.09f / g.cd), sx, y + 48f, sw)
        stat(c, "Peluru", g.mag / 60f, sx, y + 74f, sw)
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

    private fun skins(c: Canvas) {
        val w = v.W
        val gun = v.picked
        val cw = (w - 28f - 4 * 6f) / 5f
        for ((i, k) in Skins.all.withIndex()) {
            val x = 14f + (i % 5) * (cw + 6f)
            val y = 58f + (i / 5) * 72f
            val sel = i == v.pickedSkin
            val edge = if (sel) Theme.orange else if (k.price >= 2000) Theme.gold else if (k.price >= 500) Theme.cyan else Theme.edge
            ui.cut(c, x, y, cw, 66f, if (sel) Theme.panelHi else Theme.panel, edge)
            GunArt.side(ui, c, gun, x + cw / 2f, y + 25f, 0.7f, i, v.time)
            val tag = if (store.skin(gun) == i) "dipakai" else if (store.ownsSkin(i)) "punya" else "${k.price}"
            ui.center(c, "${k.name}, $tag", x + cw / 2f, y + 59f, 11f, if (store.ownsSkin(i)) Theme.text else Theme.faint)
            ui.hitArea("skin$i", x, y, cw, 66f)
        }
        val i = v.pickedSkin
        val k = Skins.of(i)
        val y = 208f
        val h = v.H - y - 10f
        ui.cut(c, 14f, y, w - 28f, h, Theme.panel, Theme.edge)
        GunArt.side(ui, c, gun, 140f, y + h / 2f, 1.75f, i, v.time)
        ui.text(c, k.name, 280f, y + 30f, 22f, Theme.text, Theme.title)
        val tier = if (k.price >= 2000) "Kelas legenda" else if (k.price >= 500) "Dengan efek tembakan" else "Cat saja"
        ui.text(c, tier, 280f, y + 50f, 12f, if (k.price >= 2000) Theme.gold else if (k.price >= 500) Theme.cyan else Theme.dim)
        var line = ""
        var ly = y + 74f
        for (word in k.about.split(' ')) {
            if (ui.width("$line $word", 12f, Theme.body) > w - 480f && line.isNotEmpty()) {
                ui.text(c, line, 280f, ly, 12f, Theme.dim, Theme.body)
                ly += 16f
                line = word
            } else line = if (line.isEmpty()) word else "$line $word"
        }
        ui.text(c, line, 280f, ly, 12f, Theme.dim, Theme.body)
        val bx = w - 190f
        if (store.ownsSkin(i)) {
            ui.button(c, "useSkin", bx, y + 24f, 160f, 44f, if (store.skin(gun) == i) "Sedang dipakai" else "Pakai skin", Theme.orange, store.skin(gun) != i)
        } else {
            val can = store.coins >= k.price
            ui.button(c, "buySkin", bx, y + 24f, 160f, 44f, "Beli ${k.price} koin", Theme.gold, can)
            if (!can) ui.center(c, "Kurang ${k.price - store.coins} koin", bx + 80f, y + 88f, 12f, Theme.dim, Theme.body)
        }
    }

    private fun stat(c: Canvas, label: String, f: Float, x: Float, y: Float, w: Float) {
        ui.text(c, label, x, y, 11f, Theme.dim)
        ui.bar(c, x, y + 5f, w, 7f, f.coerceIn(0.06f, 1f), Theme.orange)
    }

    fun settings(c: Canvas) {
        background(c, 0.55f)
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
        background(c, 0.55f)
        header(c, "Cara main")
        val steps = listOf(
            "Semua pemain di Wi-Fi atau hotspot yang sama" to "Satu orang buat room, yang lain gabung pakai kode 4 huruf.",
            "Cari lawanmu lewat kamera" to "Taruh bidik di badan orangnya lalu tekan Tembak. Kepala lebih sakit.",
            "Sampai target skor" to "Yang pertama mencapai 5 sampai 25 kali menjatuhkan menang.",
            "Lebih dari 2 pemain" to "Tandai arah tiap pemain dulu. Kalau mereka pindah, tekan Tandai ulang."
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
        background(c, 0.55f)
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
            ui.text(c, "Room pemain ${r.name}", 30f, y + 27f, 18f, Theme.text, Theme.bold)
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
        ui.button(c, "mode", w - 292f, 12f, 150f, 34f, modeName(), enabled = host, size = 13f)
        ui.button(c, "score", w - 132f, 12f, 118f, 34f, "Target ${s.target}", enabled = host, size = 14f)

        // barisan operator
        val list = s.roster.values.toList()
        val slots = if (s.mode == Rules.DUEL) maxOf(2, list.size) else if (s.mode == Rules.FFA) maxOf(4, list.size) else 6
        val cw = (w - 28f) / slots
        val feet = h - 124f
        val tall = minOf(feet - 68f, 190f)
        for (i in 0 until slots) {
            val x = 14f + cw * i + cw / 2f
            val p = list.getOrNull(i)
            val col = if (p == null) Theme.edge else Theme.player(p.color)
            val ready = p != null && (p.id == 0 || p.ready)
            Avatar.pad(ui, c, x, feet, cw - 12f, col, ready)
            val pop = if (p == null) 1f else Ease.back(v.appear("join${p.id}", 0f, 0.45f))
            Avatar.draw(ui, c, x, feet, tall * pop, col, p?.gun ?: 4, v.time, p == null, if (p != null && p.id == s.myId) v.charYaw else 0f)
            if (p != null && p.id == s.myId) ui.hitArea("spin", x - cw / 2f, 66f, cw, feet - 66f)
            if (p == null) {
                ui.center(c, "+", x, feet - tall * 0.45f, 28f, Theme.faint)
                ui.center(c, "Kosong", x, feet + 26f, 12f, Theme.faint, Theme.body)
                continue
            }
            val tw = cw - 8f
            ui.cut(c, x - tw / 2f, feet + 12f, tw, 34f, Theme.alpha(Theme.black, 0.75f), if (p.id == s.myId) Theme.text else 0, 6f)
            ui.center(c, if (p.id == s.myId) "Kamu" else p.name, x, feet + 26f, 13f, Theme.text)
            val team = if (s.mode == Rules.TEAM) (if (p.slot % 2 == 0) "A, " else "B, ") else ""
            val status = (if (p.id == 0) "Host" else if (p.ready) "Siap" else "Belum siap") + (if (p.vest) ", rompi" else "")
            ui.center(c, team + status, x, feet + 40f, 10f, if (ready) Theme.green else Theme.faint)
        }

        val camera = v.cameraProblem()
        val warn = when {
            !s.aim.available && s.roster.size > 2 -> "HP ini tidak punya sensor arah"
            camera != null -> camera
            host && s.startReason().isNotEmpty() -> s.startReason()
            !host && s.me?.ready == true -> "Menunggu host memulai"
            else -> "Kamera siap"
        }
        val ww = ui.width(warn, 12f) + 24f
        ui.cut(c, w / 2f - ww / 2f, h - 73f, ww, 18f, Theme.alpha(Theme.black, 0.8f))
        ui.center(c, warn, w / 2f, h - 60f, 12f, if (camera != null) Theme.red else Theme.text)

        // bilah bawah
        val by = h - 50f
        for (i in Theme.players.indices) {
            val cx = 28f + i * 32f
            val taken = s.roster.values.any { it.id != s.myId && it.color == i }
            ui.circle(c, cx, by + 20f, 12f, Theme.alpha(Theme.players[i], if (taken) 0.2f else 1f))
            if (s.me?.color == i) ui.circle(c, cx, by + 20f, 15f, Theme.text, false, 2f)
            ui.hitArea("color$i", cx - 16f, by, 32f, 40f)
        }
        val mid = maxOf(220f, w - 430f)
        ui.button(c, "armory", 216f, by, mid * 0.5f - 4f, 40f, Guns.of(store.primary).name, size = 14f, icon = "gun")
        ui.button(c, "vest", 216f + mid * 0.5f + 2f, by, mid * 0.5f - 4f, 40f, if (store.vest) "Rompi dipakai" else "Rompi 20 koin",
            if (store.vest) Theme.green else Theme.panelHi, size = 13f)
        if (host) {
            ui.button(c, "start", w - 196f, by - 4f, 182f, 44f, "Mulai perang", Theme.orange, s.startReason().isEmpty(), 19f)
        } else {
            val ready = s.me?.ready == true
            ui.button(c, "ready", w - 196f, by - 4f, 182f, 44f, if (ready) "Batal siap" else "Siap", if (ready) Theme.panelHi else Theme.green, true, 19f)
        }
    }

    fun result(c: Canvas) {
        background(c, 0.55f)
        val w = v.W
        val h = v.H
        ui.center(c, s.winTitle, w / 2f, 40f, 30f, Theme.text, Theme.title)
        ui.center(c, "+${s.earned} koin", w / 2f, 60f, 14f, Theme.gold)

        val rows = s.rows
        val base = h - 62f
        val heights = floatArrayOf(150f, 112f, 86f)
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
            ui.center(c, if (r.id == s.myId) "Kamu" else r.name, x, base - hh - 10f, 16f, Theme.text)
        }

        val tx = w - 250f
        ui.text(c, "Pemain", tx, 90f, 11f, Theme.dim)
        ui.text(c, "Jatuhkan", tx + 160f, 90f, 11f, Theme.dim, align = Paint.Align.RIGHT)
        ui.text(c, "Jatuh", tx + 224f, 90f, 11f, Theme.dim, align = Paint.Align.RIGHT)
        for ((i, r) in rows.withIndex()) {
            val y = 112f + i * 26f
            ui.fill(c, tx - 10f, y - 13f, 4f, 16f, Theme.player(r.color))
            ui.text(c, if (r.id == s.myId) "Kamu" else r.name, tx, y, 14f, if (r.id == s.myId) Theme.orange else Theme.text, Theme.bold)
            ui.text(c, "${r.kills}", tx + 160f, y, 14f, Theme.text, Theme.bold, Paint.Align.RIGHT)
            ui.text(c, "${r.deaths}", tx + 224f, y, 14f, Theme.dim, Theme.bold, Paint.Align.RIGHT)
        }

        if (s.role == 1) ui.button(c, "again", w / 2f - 170f, h - 52f, 160f, 40f, "Main lagi", Theme.orange)
        else ui.center(c, "Menunggu host", w / 2f - 90f, h - 27f, 14f, Theme.dim)
        ui.button(c, "back", w / 2f + 10f, h - 52f, 160f, 40f, "Keluar")
    }
}
