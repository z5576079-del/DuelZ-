package com.lightwars.ar

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Layar perang di atas kamera: menandai, hitung mundur, dan HUD. */
class Hud(private val v: GameView) {
    private val ui = v.ui
    private val s = v.session
    private val store = v.store
    private val mask = Path()
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private var seenShots = 0
    private val born = ArrayList<Float>()

    /** Piksel dp per derajat. Lensa belakang umumnya sekitar 65 derajat mendatar. */
    private fun ppd() = v.W / 65f * (if (s.scoped) 2f else 1f)
    private fun sx(m: Mark) = v.W / 2f + AimSensor.wrap(m.yaw - s.aim.yaw) * ppd()
    private fun sy(m: Mark) = v.H / 2f - (m.pitch - s.aim.pitch) * ppd()

    private fun base(c: Canvas) {
        val problem = v.cameraProblem() ?: return
        c.drawColor(Theme.bg)
        ui.center(c, problem, v.W / 2f, 76f, 13f, Theme.red)
    }

    fun mark(c: Canvas) {
        base(c)
        val w = v.W
        val h = v.H
        tags(c, false)
        val target = s.roster[s.markTarget]
        ui.button(c, "leave", 14f, 10f, 72f, 30f, "Keluar", Theme.alpha(Theme.black, 0.6f), size = 12f)
        if (target != null) {
            banner(c, "Arahkan bidik ke badan ${target.name}", "lalu tekan Tandai", Theme.player(target.color))
            crosshair(c, Theme.player(target.color))
            ui.button(c, "mark", w - 176f, h - 90f, 156f, 62f, "Tandai", Theme.orange, s.aim.available, 24f)
        } else {
            banner(c, "Posisimu sudah siap", "Menunggu pemain lain menandai", Theme.green)
            ui.arc(c, w / 2f, h / 2f, 26f, v.time * 220f, 90f, Theme.text, 4f)
        }
        var y = h - 24f
        for (p in s.roster.values.reversed()) {
            ui.circle(c, 26f, y - 4f, 6f, Theme.player(p.color))
            ui.text(c, p.name + if (p.marked) ": siap" else ": menandai", 40f, y, 12f, Theme.text, Theme.bold)
            y -= 20f
        }
    }

    fun countdown(c: Canvas) {
        base(c)
        gun(c)
        tags(c, false)
        val n = kotlin.math.ceil(s.countdown).toInt().coerceIn(1, 3)
        val frac = s.countdown - kotlin.math.floor(s.countdown)
        ui.arc(c, v.W / 2f, v.H / 2f, 62f, -90f, 360f * frac, Theme.orange, 6f)
        ui.center(c, "$n", v.W / 2f, v.H / 2f + 28f, 80f, Theme.text, Theme.title)
        ui.center(c, "Cari tempat berlindung", v.W / 2f, v.H / 2f + 96f, 16f, Theme.text)
    }

    fun match(c: Canvas) {
        base(c)
        val me = s.me ?: return
        val w = v.W
        val h = v.H

        pickup(c)
        tags(c, true)
        flyingNade(c)
        if (s.scoped && s.gun.cat == SNIPER) scopeOverlay(c) else gun(c)
        if (!s.remarking) crosshair(c, if (s.inCone(s.gun.cone) != null) Theme.red else Theme.text)

        hurt(c)
        if (me.shieldT > 0f) shieldOverlay(c)

        topBar(c, me)
        controls(c, me)

        for ((i, f) in s.feed.takeLast(4).withIndex()) {
            val y = 62f + i * 22f
            val text = "${f.killer} ${if (f.head) "(kepala)" else "»"} ${f.victim}"
            val tw = ui.width(text, 12f)
            ui.fill(c, w - 66f - tw - 14f, y - 14f, tw + 14f, 19f, Theme.alpha(Theme.black, 0.55f))
            ui.fill(c, w - 66f - tw - 14f, y - 14f, 3f, 19f, f.color)
            ui.text(c, text, w - 72f, y, 12f, Theme.text, Theme.bold, Paint.Align.RIGHT)
        }

        if (s.nadeWarn > 0f && (v.time * 8f).toInt() % 2 == 0) {
            ui.center(c, "Granat! Angkat tameng", w / 2f, h * 0.3f, 24f, Theme.red, Theme.title)
        }
        if (s.remarking) {
            val t = s.roster[s.markTarget]
            if (t != null) {
                banner(c, "Arahkan ke posisi baru ${t.name}", "lalu tekan Tandai", Theme.player(t.color))
                crosshair(c, Theme.player(t.color))
                ui.button(c, "mark", w / 2f - 70f, h - 74f, 140f, 48f, "Tandai", Theme.orange, size = 20f)
            }
        }

        if (!me.alive) {
            ui.fill(c, 0f, 0f, w, h, Theme.alpha(Theme.black, 0.55f))
            val left = kotlin.math.ceil(me.respawnT).toInt().coerceAtLeast(1)
            ui.center(c, "Hidup lagi dalam $left", w / 2f, h - 56f, 22f, Theme.text, Theme.title)
        }
        tagCard(c)
    }

    private fun banner(c: Canvas, title: String, sub: String, color: Int) {
        val bw = maxOf(ui.width(title, 17f), 260f) + 40f
        ui.cut(c, v.W / 2f - bw / 2f, 10f, bw, 52f, Theme.alpha(Theme.black, 0.72f), color)
        ui.center(c, title, v.W / 2f, 33f, 17f, Theme.text)
        ui.center(c, sub, v.W / 2f, 52f, 12f, Theme.dim, Theme.body)
    }

    private fun crosshair(c: Canvas, color: Int) {
        val x = v.W / 2f
        val y = v.H / 2f
        val gap = 7f + s.gun.cone * 0.7f + s.kick * 10f
        for (k in 0 until 4) {
            val dx = if (k == 0) 1f else if (k == 1) -1f else 0f
            val dy = if (k == 2) 1f else if (k == 3) -1f else 0f
            ui.line(c, x + dx * gap, y + dy * gap, x + dx * (gap + 9f), y + dy * (gap + 9f), Theme.black, 5f)
            ui.line(c, x + dx * gap, y + dy * gap, x + dx * (gap + 9f), y + dy * (gap + 9f), color, 2.4f)
        }
        ui.circle(c, x, y, 2f, color)
        if (s.hitT > 0f) {
            val col = if (s.headHit) Theme.gold else Color.WHITE
            for (a in intArrayOf(-1, 1)) for (b in intArrayOf(-1, 1)) ui.line(c, x + a * 9f, y + b * 9f, x + a * 19f, y + b * 19f, col, 3f)
        }
    }

    /** Label nama dan darah lawan di posisi yang ditandai; panah kalau di luar layar. */
    private fun tags(c: Canvas, live: Boolean) {
        val w = v.W
        val h = v.H
        val locked = if (live) s.inCone(s.gun.cone) else null
        for (p in s.foes()) {
            val m = s.marks[p.id] ?: continue
            val x = sx(m)
            val y = sy(m)
            val col = if (p.alive) Theme.player(p.color) else Theme.faint
            if (x < 80f || x > w - 80f || y < 60f || y > h - 40f) {
                val a = atan2(y - h / 2f, x - w / 2f)
                val ex = w / 2f + cos(a) * (w / 2f - 120f)
                val ey = h / 2f + sin(a) * (h / 2f - 66f)
                ui.poly(c, floatArrayOf(ex + cos(a) * 14f, ey + sin(a) * 14f, ex + cos(a + 2.4f) * 11f, ey + sin(a + 2.4f) * 11f,
                    ex + cos(a - 2.4f) * 11f, ey + sin(a - 2.4f) * 11f), col)
                ui.center(c, p.name, ex - cos(a) * 26f, ey - sin(a) * 22f + 4f, 11f, col)
                continue
            }
            val top = y - 46f
            val nw = maxOf(ui.width(p.name, 13f), 52f) + 16f
            ui.cut(c, x - nw / 2f, top - 20f, nw, 27f, Theme.alpha(Theme.black, 0.66f), col, 6f)
            ui.center(c, p.name, x, top - 6f, 13f, Theme.text)
            if (live) ui.bar(c, x - nw / 2f + 8f, top, nw - 16f, 4f, p.hp / Rules.HP.toFloat(), col)
            ui.poly(c, floatArrayOf(x - 5f, top + 10f, x + 5f, top + 10f, x, top + 17f), col)
            if (p === locked) {
                val r = 30f
                for (a in intArrayOf(-1, 1)) for (b in intArrayOf(-1, 1)) {
                    ui.line(c, x + a * r, y + b * r, x + a * (r - 10f), y + b * r, Theme.red, 3f)
                    ui.line(c, x + a * r, y + b * r, x + a * r, y + b * (r - 10f), Theme.red, 3f)
                }
            }
        }
    }

    private fun pickup(c: Canvas) {
        val box = s.pickup ?: return
        val x = sx(box)
        val y = sy(box) + sin(v.time * 3f) * 5f
        if (x < -40f || x > v.W + 40f || y < -40f || y > v.H + 40f) return
        ui.circle(c, x, y, 28f, Theme.alpha(Theme.cyan, 0.25f))
        ui.arc(c, x, y, 28f, v.time * 90f, 260f, Theme.cyan, 3f)
        ui.poly(c, floatArrayOf(x - 11f, y - 12f, x + 11f, y - 12f, x + 11f, y + 2f, x, y + 14f, x - 11f, y + 2f), Theme.cyan)
        ui.center(c, "Tembak untuk armor", x, y + 46f, 11f, Theme.text)
    }

    private fun gun(c: Canvas) {
        val me = s.me ?: return
        if (!me.alive) return
        val lower = if (s.reloadT > 0f) sin((1f - s.reloadT / s.gun.reload) * Math.PI.toFloat()) else 0f
        val swap = 1f - v.tw("swap${s.slotIdx}", 1f, 0.3f)
        casings(c)
        GunArt.held(ui, c, s.gunIndex, v.W, v.H, v.time, s.kick, maxOf(lower, swap), s.scoped, store.leftHanded)
    }

    /** Selongsong terlempar dari senjata tiap kali menembak. */
    private fun casings(c: Canvas) {
        if (s.shots != seenShots) {
            seenShots = s.shots
            born.add(v.time)
        }
        born.removeAll { v.time - it > 0.5f }
        val dir = if (store.leftHanded) -1f else 1f
        for (t0 in born) {
            val t = v.time - t0
            val x = v.W * (0.5f + dir * (0.13f + t * 0.55f))
            val y = v.H * 0.74f - t * v.H * 0.9f + t * t * v.H * 2.4f
            c.save()
            c.rotate(t * 900f, x, y)
            ui.fill(c, x - 6f, y - 2.5f, 12f, 5f, Theme.gold)
            ui.fill(c, x + 3f, y - 2.5f, 3f, 5f, Color.parseColor("#9C7420"))
            c.restore()
        }
    }

    private fun scopeOverlay(c: Canvas) {
        val x = v.W / 2f
        val y = v.H / 2f
        val r = v.H * 0.44f
        mask.reset()
        mask.fillType = Path.FillType.EVEN_ODD
        mask.addRect(0f, 0f, v.W, v.H, Path.Direction.CW)
        mask.addCircle(x, y, r, Path.Direction.CW)
        ui.p.style = Paint.Style.FILL
        ui.p.color = Theme.alpha(Theme.black, 0.94f)
        c.drawPath(mask, ui.p)
        ui.circle(c, x, y, r, Theme.edge, false, 5f)
        ui.line(c, x - r, y, x - 26f, y, Theme.black, 2f)
        ui.line(c, x + 26f, y, x + r, y, Theme.black, 2f)
        ui.line(c, x, y + 26f, x, y + r, Theme.black, 2f)
    }

    private fun flyingNade(c: Canvas) {
        val n = s.nade ?: return
        val t = n.t / Rules.NADE_FUSE
        val fly = minOf(1f, t / 0.75f)
        val x = v.W * 0.3f + (v.W * 0.2f) * fly
        val y = v.H - 40f - (v.H * 0.5f - 40f) * fly - sin(fly * Math.PI.toFloat()) * 90f
        val r = 22f - 13f * fly
        ui.circle(c, x, y, r, Color.parseColor("#4F6B3A"))
        ui.fill(c, x - r * 0.3f, y - r * 1.35f, r * 0.6f, r * 0.5f, Theme.faint)
        ui.circle(c, x, y, r * 0.25f, if ((t * 14f).toInt() % 2 == 0) Theme.red else Theme.gold)
    }

    private fun hurt(c: Canvas) {
        val me = s.me ?: return
        val low = if (me.alive && me.hp < 35) 0.3f + 0.15f * sin(v.time * 5f) else 0f
        val a = maxOf(s.hurtT / 0.6f * 0.75f, low)
        if (a <= 0f) return
        glow.shader = RadialGradient(v.W / 2f, v.H / 2f, v.W * 0.58f,
            intArrayOf(0, 0, Theme.alpha(Theme.red, a)), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, v.W, v.H, glow)
        val m = s.marks[s.hurtBy] ?: return
        if (s.hurtT > 0f) {
            val dx = AimSensor.wrap(m.yaw - s.aim.yaw)
            val dy = -(m.pitch - s.aim.pitch)
            val ang = if (abs(dx) + abs(dy) < 4f) -90f else Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
            ui.arc(c, v.W / 2f, v.H / 2f, 70f, ang - 25f, 50f, Theme.red, 8f)
        }
    }

    private fun shieldOverlay(c: Canvas) {
        val w = v.W
        val h = v.H
        ui.fill(c, 0f, 0f, w, h, Theme.alpha(Theme.cyan, 0.13f))
        val r = 34f
        var row = 0
        var y = 0f
        while (y < h + r) {
            var x = if (row % 2 == 0) 0f else r * 0.87f
            while (x < w + r) {
                val edge = abs(x - w / 2f) / (w / 2f)
                if (edge > 0.45f) {
                    val pts = FloatArray(12)
                    for (k in 0 until 6) {
                        val a = Math.PI / 3 * k + Math.PI / 6
                        pts[k * 2] = x + (cos(a) * r * 0.5).toFloat()
                        pts[k * 2 + 1] = y + (sin(a) * r * 0.5).toFloat()
                    }
                    ui.poly(c, pts, Theme.alpha(Theme.cyan, (edge - 0.4f) * 0.9f), false, 1.5f)
                }
                x += r * 1.74f
            }
            y += r * 1.5f
            row++
        }
    }

    private fun topBar(c: Canvas, me: Player) {
        val w = v.W
        val t = s.timeLeft.toInt()
        ui.cut(c, w / 2f - 70f, 6f, 140f, 34f, Theme.alpha(Theme.black, 0.7f), if (t <= 10) Theme.red else Theme.edge)
        ui.center(c, "%d:%02d".format(t / 60, t % 60), w / 2f, 31f, 23f, if (t <= 10) Theme.red else Theme.text, Theme.title)
        if (s.mode == Rules.TEAM) {
            val mine = s.team(me)
            ui.text(c, "Kita ${s.teamKills(mine)}", w / 2f - 80f, 29f, 15f, Theme.cyan, Theme.bold, Paint.Align.RIGHT)
            ui.text(c, "Lawan ${s.teamKills(1 - mine)}", w / 2f + 80f, 29f, 15f, Theme.orange, Theme.bold)
        } else {
            val best = s.roster.values.filter { it.id != me.id }.maxOfOrNull { it.kills } ?: 0
            ui.text(c, "Kamu ${me.kills}", w / 2f - 80f, 29f, 15f, Theme.cyan, Theme.bold, Paint.Align.RIGHT)
            ui.text(c, "Teratas $best", w / 2f + 80f, 29f, 15f, Theme.orange, Theme.bold)
        }

        ui.cut(c, 10f, 8f, 176f, 40f, Theme.alpha(Theme.black, 0.62f))
        ui.fill(c, 10f, 17f, 4f, 31f, Theme.player(me.color))
        ui.text(c, me.name, 22f, 24f, 13f, Theme.text, Theme.bold)
        ui.text(c, "${me.hp}", 176f, 24f, 14f, if (me.hp < 35) Theme.red else Theme.text, Theme.bold, Paint.Align.RIGHT)
        ui.bar(c, 22f, 30f, 154f, 8f, me.hp / Rules.HP.toFloat(), if (me.hp < 35) Theme.red else Theme.green)
        if (me.armor > 0) ui.bar(c, 22f, 40f, 154f, 4f, me.armor / Rules.ARMOR.toFloat(), Theme.cyan)

        ui.button(c, "leave", 10f, 54f, 58f, 26f, "Keluar", Theme.alpha(Theme.black, 0.55f), size = 11f)
        ui.button(c, "remark", 76f, 54f, 92f, 26f, if (s.remarking) "Batal" else "Tandai ulang", Theme.alpha(Theme.black, 0.55f), size = 11f)
    }

    private fun ring(c: Canvas, id: String, x: Float, y: Float, r: Float, label: String, color: Int, on: Boolean, cooldown: Float) {
        ui.circle(c, x, y, r, Theme.alpha(if (on) color else Theme.black, if (on) 0.55f else 0.5f))
        ui.circle(c, x, y, r - 4f, Theme.alpha(color, 0.9f), false, 3f)
        if (cooldown > 0f) {
            ui.p.style = Paint.Style.FILL
            ui.p.color = Theme.alpha(Theme.black, 0.65f)
            c.drawArc(x - r, y - r, x + r, y + r, -90f, 360f * cooldown.coerceIn(0f, 1f), true, ui.p)
        }
        ui.icon(c, id.let { if (it == "fire") "bullet" else it }, x, y - r * 0.16f, r * 0.34f, Theme.text)
        ui.center(c, label, x, y + r * 0.62f, if (r > 36f) 14f else 10f, Theme.text)
        ui.hitArea(id, x - r - 6f, y - r - 6f, r * 2f + 12f, r * 2f + 12f)
    }

    private fun controls(c: Canvas, me: Player) {
        val w = v.W
        val h = v.H
        val left = store.leftHanded
        fun mx(x: Float) = if (left) w - x else x

        ring(c, "aim", mx(70f), h - 64f, 46f, "Bidik", Theme.cyan, s.scoped, 0f)
        ring(c, "nade", mx(52f), h - 152f, 30f, "Granat", Theme.green, false, s.nadeCd / Rules.NADE_CD)
        ring(c, "shield", mx(132f), h - 134f, 30f, "Tameng", Theme.cyan, me.shieldT > 0f, s.shieldCd / Rules.SHIELD_CD)
        ring(c, "fire", mx(w - 78f), h - 70f, 54f, "Tembak", Theme.orange, v.firing, 0f)
        ring(c, "swap", mx(w - 162f), h - 42f, 30f, "Ganti", Theme.gold, false, 0f)

        // peluru: bilah tegak di tepi kanan, ketuk untuk isi ulang
        val ax = if (left) 14f else w - 46f
        val top = 92f
        val bh = h - 150f - top
        val g = s.gun
        ui.cut(c, ax, top - 24f, 32f, bh + 30f, Theme.alpha(Theme.black, 0.62f))
        val ammo = s.ammo[s.slotIdx]
        val low = ammo <= g.mag / 4
        ui.center(c, if (s.reloadT > 0f) "..." else "$ammo", ax + 16f, top - 7f, 15f, if (low) Theme.red else Theme.text)
        val step = bh / g.mag
        val frac = if (s.reloadT > 0f) 1f - s.reloadT / g.reload else 1f
        for (i in 0 until g.mag) {
            val y = top + bh - (i + 1) * step
            val filled = if (s.reloadT > 0f) i < (g.mag * frac).toInt() else i < ammo
            ui.fill(c, ax + 7f, y + 1f, 18f, maxOf(1f, step - 2f), if (!filled) Theme.alpha(Theme.faint, 0.35f) else if (low) Theme.red else Theme.gold)
        }
        ui.hitArea("reload", ax - 8f, top - 28f, 48f, bh + 36f)
        val nw = ui.width(g.name, 13f) + 18f
        val nx = if (left) mx(w - 140f) - 9f else w - 140f - nw + 9f
        ui.cut(c, nx, h - 112f, nw, 22f, Theme.alpha(Theme.black, 0.65f))
        ui.center(c, g.name, nx + nw / 2f, h - 96f, 13f, Theme.text)
    }

    private fun tagCard(c: Canvas) {
        val card = s.card ?: return
        val w = v.W
        val h = v.H
        val t = Ease.back((card.age / 0.3f).coerceIn(0f, 1f))
        val y = h * 0.5f - 66f
        val off = (1f - t) * -w
        ui.poly(c, floatArrayOf(off + w * 0.12f, y, off + w * 0.92f, y, off + w * 0.88f, y + 96f, off + w * 0.08f, y + 96f), Theme.alpha(card.color, 0.92f))
        ui.poly(c, floatArrayOf(off + w * 0.14f, y + 8f, off + w * 0.9f, y + 8f, off + w * 0.865f, y + 88f, off + w * 0.105f, y + 88f), Theme.alpha(Theme.black, 0.82f))
        ui.center(c, card.title, off + w / 2f, y + 32f, 14f, card.color)
        ui.center(c, card.name, off + w / 2f, y + 72f, 38f, Theme.text, Theme.title)
    }
}
