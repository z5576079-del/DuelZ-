package com.lightwars.ar

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** HUD perang di atas pratinjau kamera: tangan memegang senjata, bidik, penanda target. */
class CamRenderer(private val ui: Ui) {

    private var W = 800f
    private var H = 360f

    private fun color(i: Int) = Theme.spectrum[i.coerceIn(0, Theme.spectrum.size - 1)]

    private fun panel(c: Canvas, x: Float, y: Float, w: Float, h: Float) {
        ui.fill(c, x + 3f, y + 3f, w, h, Theme.ink)
        ui.fill(c, x, y, w, h, Theme.white)
        ui.stroke(c, x, y, w, h, Theme.ink, 2f)
    }

    fun draw(c: Canvas, v: GameView) {
        val s = v.session
        val sim = s.sim ?: return
        val me = sim.players[s.myId] ?: return
        W = v.W
        H = v.H
        val target = v.feed?.target?.takeIf { System.currentTimeMillis() - it.time < 400 }

        if (me.alive) {
            drawTarget(c, v, target)
            drawBeams(c, v)
            drawGun(c, v, me)
            drawCrosshair(c, v, target)
        }
        if ((s.flash[s.myId] ?: 0f) > 0f) {
            ui.fill(c, 0f, 0f, W, H, Theme.alpha(Theme.danger, 0.3f))
            ui.stroke(c, 0f, 0f, W, H, Theme.danger, 16f)
        }
        if (!me.alive) ui.fill(c, 0f, 0f, W, H, Theme.alpha(Theme.ink, 0.72f))

        drawHud(c, v, sim, me)
        drawButtons(c, v, me)

        val err = v.cameraProblem()
        if (err != null) {
            panel(c, W / 2f - 170f, H / 2f - 48f, 340f, 96f)
            ui.text(c, err, W / 2f, H / 2f - 18f, 13f, Theme.ink, Theme.bodyBold, Paint.Align.CENTER)
            ui.button(c, "cam.permit", W / 2f - 80f, H / 2f - 2f, 160f, 34f, "Coba lagi", Ui.PRIMARY, accent = Theme.spectrum[4], size = 13f)
        }

        if (s.screen == Screen.COUNTDOWN) {
            drawCountdown(c, v)
        } else if (!me.alive) {
            val w = 260f
            val x = (W - w) / 2f
            val y = H / 2f - 42f
            panel(c, x, y, w, 80f)
            val out = sim.mode == Rules.MODE_LAST && me.lives <= 0
            ui.text(c, if (out) "Kamu tersingkir" else "Sinarmu padam", W / 2f, y + 30f, 20f, Theme.ink, Theme.display, Paint.Align.CENTER)
            if (out) {
                ui.text(c, "Menepi dulu sampai match selesai.", W / 2f, y + 56f, 12f, Theme.inkSoft, Theme.body, Paint.Align.CENTER)
            } else {
                ui.text(c, "Cari posisi baru, hidup lagi dalam " + ceil(me.respawnT.coerceAtLeast(0f)).toInt(), W / 2f, y + 50f, 12f, Theme.inkSoft, Theme.body, Paint.Align.CENTER)
                ui.progress(c, x + 20f, y + 62f, w - 40f, 8f, 1f - me.respawnT / sim.respawnTime, color(me.color))
            }
        }
    }

    /** Kurung sudut di sekeliling tubuh yang terdeteksi; memerah saat bidik mengenainya. */
    private fun drawTarget(c: Canvas, v: GameView, t: Target?) {
        if (t == null) return
        val k = max(W / t.iw, H / t.ih)
        val ox = (W - t.iw * k) / 2f
        val oy = (H - t.ih * k) / 2f
        val l = ox + t.left * k
        val r = ox + t.right * k
        val top = oy + (if (t.headR > 0f) t.headY - t.headR else t.top) * k
        val b = oy + t.bottom * k
        val locked = t.hitAtCenter(Weapons.of(v.session.me?.weapon ?: 0).camTol) > 0
        val col = if (locked) Theme.danger else Theme.white
        val len = max(10f, (r - l) * 0.22f)
        for ((x, y, dx, dy) in listOf(
            floatArrayOf(l, top, 1f, 1f), floatArrayOf(r, top, -1f, 1f),
            floatArrayOf(l, b, 1f, -1f), floatArrayOf(r, b, -1f, -1f)
        )) {
            ui.line(c, x, y, x + dx * len, y, Theme.ink, 6f)
            ui.line(c, x, y, x, y + dy * len, Theme.ink, 6f)
            ui.line(c, x, y, x + dx * len, y, col, 3f)
            ui.line(c, x, y, x, y + dy * len, col, 3f)
        }
        val who = v.session.identify(t)
        val label = who?.name ?: "Tidak dikenal"
        val tw = ui.measure(label, 12f, Theme.bodyBold)
        val cx = (l + r) / 2f
        ui.fill(c, cx - tw / 2f - 8f, top - 24f, tw + 16f, 18f, Theme.white)
        if (who != null) ui.fill(c, cx - tw / 2f - 8f, top - 24f, 4f, 18f, color(who.color))
        ui.text(c, label, cx, top - 11f, 12f, Theme.ink, Theme.bodyBold, Paint.Align.CENTER)
        if (who != null) {
            ui.fill(c, cx - 30f, top - 5f, 60f, 4f, Theme.white)
            ui.fill(c, cx - 30f, top - 5f, 60f * who.hp / 100f, 4f, color(who.color))
        }
    }

    private fun muzzle(v: GameView): FloatArray {
        val dir = if (v.store.leftHanded) -1f else 1f
        return floatArrayOf(W / 2f + dir * 62f, H - 128f)
    }

    private fun drawBeams(c: Canvas, v: GameView) {
        val s = v.session
        val k = s.kick
        if (k <= 0.35f) return
        val a = (k - 0.35f) / 0.65f
        val col = color(s.me?.color ?: 0)
        val m = muzzle(v)
        val ends = if (s.me?.weapon == 1) listOf(-46f, -22f, 0f, 22f, 46f) else listOf(0f)
        val wide = if (s.me?.weapon == 2) 14f else 8f
        for (dx in ends) {
            val ex = W / 2f + dx
            val ey = H / 2f
            ui.line(c, m[0], m[1], ex, ey, Theme.alpha(col, 0.35f * a), wide * 2.4f)
            ui.line(c, m[0], m[1], ex, ey, Theme.alpha(col, a), wide)
            ui.line(c, m[0], m[1], ex, ey, Theme.alpha(Theme.white, a), wide * 0.35f)
            ui.circle(c, ex, ey, 14f * (1f - a) + 4f, Theme.alpha(col, a), false, 3f)
        }
    }

    /** Dua tangan memegang penembak sinar, digambar dari sudut pandang pemegangnya. */
    private fun drawGun(c: Canvas, v: GameView, me: Player) {
        val s = v.session
        val dir = if (v.store.leftHanded) -1f else 1f
        val sway = sin(v.time * 1.7f) * 2.5f
        val recoil = s.kick * 14f
        val reload = if (s.reloadT > 0f) sin((1f - s.reloadT / Session.RELOAD) * Math.PI.toFloat()) * 70f else 0f
        val bx = W / 2f + dir * 62f
        val by = H - 128f + sway + recoil + reload
        val col = color(me.color)
        val skin = Theme.mix(Theme.ink, Theme.inkSoft, 0.6f) // sarung tangan
        fun pts(vararg a: Float): FloatArray = FloatArray(a.size) { i -> if (i % 2 == 0) bx + dir * a[i] else by + a[i] }
        fun part(fill: Int, vararg a: Float) {
            val p = pts(*a)
            ui.poly(c, p, fill)
            ui.poly(c, p, Theme.ink, false, 2.5f)
        }

        // lengan belakang dan lengan depan
        part(skin, 96f, 104f, 134f, 86f, 250f, 170f, 176f, 200f)
        part(skin, -4f, 66f, 20f, 92f, -96f, 190f, -168f, 160f)

        // badan senjata
        if (me.weapon == 2) part(Theme.ink, -9f, -4f, 4f, -10f, 46f, 36f, 30f, 46f)
        if (me.weapon == 1) {
            part(col, -34f, 2f, 22f, -24f, 130f, 84f, 74f, 120f)
        } else {
            part(col, -12f, 8f, 16f, -8f, 132f, 82f, 92f, 116f)
        }
        part(Theme.white, 16f, -8f, 34f, -2f, 132f, 82f, 112f, 76f)
        part(Theme.inkSoft, -4f, 2f, 14f, -8f, 26f, 4f, 8f, 16f)
        // alat bidik
        part(Theme.ink, 40f, 12f, 50f, -6f, 64f, 8f, 62f, 30f)
        // gagang
        part(Theme.ink, 92f, 104f, 126f, 90f, 150f, 146f, 112f, 158f)
        // jari tangan depan dan belakang
        part(skin, -8f, 44f, 30f, 36f, 40f, 58f, 30f, 82f, -2f, 84f)
        part(skin, 92f, 112f, 136f, 98f, 150f, 120f, 130f, 140f, 100f, 138f)
        for (i in 0 until 3) {
            val p = pts(-6f + i * 4f, 52f + i * 10f, 34f + i * 1f, 46f + i * 11f)
            ui.line(c, p[0], p[1], p[2], p[3], Theme.ink, 2f)
        }
        // indikator peluru di badan senjata
        val mag = Weapons.of(me.weapon).mag
        for (i in 0 until mag) {
            val t = i / mag.toFloat()
            val p = pts(40f + t * 70f, 40f + t * 50f)
            ui.circle(c, p[0], p[1], 3f, if (i < s.ammo) Theme.white else Theme.ink)
        }
    }

    private fun drawCrosshair(c: Canvas, v: GameView, t: Target?) {
        val cx = W / 2f
        val cy = H / 2f
        val s = v.session
        val locked = t != null && t.hitAtCenter(Weapons.of(s.me?.weapon ?: 0).camTol) > 0
        val col = if (locked) Theme.danger else Theme.white
        val gap = 6f + s.kick * 8f
        for ((dx, dy) in listOf(1f to 0f, -1f to 0f, 0f to 1f, 0f to -1f)) {
            ui.line(c, cx + dx * gap, cy + dy * gap, cx + dx * (gap + 11f), cy + dy * (gap + 11f), Theme.ink, 5f)
            ui.line(c, cx + dx * gap, cy + dy * gap, cx + dx * (gap + 11f), cy + dy * (gap + 11f), col, 2.5f)
        }
        ui.circle(c, cx, cy, 2.2f, col)
        if (s.hitMark > 0f) {
            for ((dx, dy) in listOf(1f to 1f, -1f to 1f, 1f to -1f, -1f to -1f)) {
                ui.line(c, cx + dx * 9f, cy + dy * 9f, cx + dx * 20f, cy + dy * 20f, Theme.danger, 4f)
            }
        }
    }

    private fun drawHud(c: Canvas, v: GameView, sim: Sim, me: Player) {
        val s = v.session
        ui.button(c, "match.exit", 8f, 8f, 70f, 28f, if (v.armedNow("exit")) "Yakin?" else "Keluar", Ui.DANGER, size = 12f)

        data class Cell(val name: String, val value: Int, val color: Int, val mine: Boolean)

        val cells = ArrayList<Cell>()
        if (sim.mode == Rules.MODE_TEAM) {
            cells.add(Cell("Tim A", sim.teamScore(0), Theme.spectrum[4], sim.team(me) == 0))
            cells.add(Cell("Tim B", sim.teamScore(1), Theme.spectrum[0], sim.team(me) == 1))
        } else {
            for (p in sim.players.values) {
                cells.add(Cell(p.name, if (sim.mode == Rules.MODE_LAST) p.lives else p.score, color(p.color), p === me))
            }
        }
        val cw = min(104f, (W - 200f) / max(1, cells.size) - 6f)
        var x = (W - cells.size * (cw + 6f)) / 2f
        for (cell in cells) {
            ui.fill(c, x, 6f, cw, 30f, Theme.white)
            ui.fill(c, x, 6f, 5f, 30f, cell.color)
            ui.stroke(c, x, 6f, cw, 30f, Theme.ink, if (cell.mine) 2.5f else 1f)
            ui.text(c, cell.name.take(if (cw < 80f) 5 else 9), x + 9f, 25f, 11f, Theme.ink)
            ui.text(c, cell.value.toString(), x + cw - 6f, 28f, 18f, Theme.ink, Theme.display, Paint.Align.RIGHT)
            x += cw + 6f
        }

        var fy = 58f
        for (f in s.feed.takeLast(3)) {
            val tw = ui.measure(f.text, 11f, Theme.bodyBold)
            val fx = W - tw - 20f + (1f - Ease.outCubic(f.age / 0.3f)) * 60f
            ui.fill(c, fx, fy - 13f, tw + 14f, 18f, Theme.white)
            ui.fill(c, fx, fy - 13f, 3f, 18f, f.color)
            ui.text(c, f.text, fx + 9f, fy, 11f, Theme.ink, Theme.bodyBold)
            fy += 22f
        }

        // nyawa di kiri bawah (kanan bawah untuk mode kidal)
        val bw = 176f
        val bx = if (v.store.leftHanded) W - bw - 14f else 14f
        val by = H - 44f
        panel(c, bx, by, bw, 30f)
        ui.fill(c, bx + 4f, by + 4f, (bw - 8f) * (me.hp / 100f), 22f, color(me.color))
        ui.text(c, "${me.hp}  ${Weapons.of(me.weapon).name}" + if (me.shield) ", perisai" else "", bx + bw / 2f, by + 20f, 12f, Theme.ink, Theme.bodyBold, Paint.Align.CENTER)
    }

    private fun roundButton(c: Canvas, v: GameView, id: String, cx: Float, cy: Float, r: Float, label: String, enabled: Boolean) {
        val down = v.ui.isPressed(id)
        val o = if (down) 3f else 0f
        if (!down) ui.circle(c, cx + 3f, cy + 3f, r, Theme.ink)
        ui.circle(c, cx + o, cy + o, r, if (enabled) Theme.white else Theme.paperDeep)
        ui.circle(c, cx + o, cy + o, r, Theme.ink, false, 2f)
        ui.text(c, label, cx + o, cy + o + 4f, 11f, if (enabled) Theme.ink else Theme.inkFaint, Theme.bodyBold, Paint.Align.CENTER)
        if (enabled) ui.hitArea(id, cx - r, cy - r, r * 2f, r * 2f)
    }

    private fun drawButtons(c: Canvas, v: GameView, me: Player) {
        val s = v.session
        val down = v.fireId != -1
        val o = if (down) 3f else 0f
        if (!down) ui.circle(c, v.fireCx + 3f, v.fireCy + 3f, v.fireR, Theme.ink)
        ui.circle(c, v.fireCx + o, v.fireCy + o, v.fireR, if (down) Theme.spectrum[0] else Theme.white)
        ui.circle(c, v.fireCx + o, v.fireCy + o, v.fireR, Theme.ink, false, 2.5f)
        val label = if (s.reloadT > 0f) "Mengisi" else "Tembak"
        ui.text(c, label, v.fireCx + o, v.fireCy + o + 5f, 14f, if (down) Theme.white else Theme.ink, Theme.bodyBold, Paint.Align.CENTER)

        val side = if (v.store.leftHanded) 1f else -1f
        roundButton(c, v, "cam.reload", v.fireCx + side * 4f, v.fireCy - 82f, 27f, "Isi ${s.ammo}", s.reloadT <= 0f)
        if (s.pickupsOn) {
            val wait = ceil(s.shieldCd).toInt()
            roundButton(c, v, "cam.shield", v.fireCx + side * 78f, v.fireCy - 40f, 27f, if (wait > 0) "$wait" else "Perisai", wait <= 0 && !me.shield && me.alive)
        }
    }

    private fun drawCountdown(c: Canvas, v: GameView) {
        val cd = v.session.countdown
        val n = ceil(cd).toInt()
        val pop = Ease.outBack((1f - (cd - (ceil(cd) - 1f))) * 2.5f)
        val cx = W / 2f
        val cy = H / 2f
        ui.circle(c, cx, cy, 64f, Theme.alpha(Theme.white, 0.94f))
        ui.circle(c, cx, cy, 64f, Theme.ink, false, 2f)
        for (i in 0 until 6) {
            val g = v.time * 2f + i * (Math.PI.toFloat() / 3f)
            ui.circle(c, cx + cos(g) * 76f, cy + sin(g) * 76f, 5f, Theme.spectrum[i])
        }
        if (n >= 4) {
            ui.text(c, "Berpencar", cx, cy + 8f, 24f, Theme.ink, Theme.display, Paint.Align.CENTER)
        } else {
            val size = 60f + 40f * pop
            ui.text(c, n.coerceAtLeast(1).toString(), cx, cy + size * 0.33f, size, Theme.ink, Theme.display, Paint.Align.CENTER)
        }
    }
}
