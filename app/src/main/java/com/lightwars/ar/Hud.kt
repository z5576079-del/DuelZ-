package com.lightwars.ar

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.sin

/** Layar di atas kamera: menandai, hitung mundur, perang, dan latihan. */
class Hud(private val v: GameView) {
    private val ui = v.ui
    private val s = v.session
    private val store = v.store
    private val mask = Path()
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pic = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private val top = FloatArray(2)
    private val bottom = FloatArray(2)

    private fun base(c: Canvas) {
        val problem = v.cameraProblem() ?: return
        c.drawColor(Theme.bg)
        ui.center(c, problem, v.W / 2f, 76f, 13f, Theme.red)
    }

    fun mark(c: Canvas) {
        base(c)
        val w = v.W
        val h = v.H
        val target = s.roster[s.markTarget]
        ui.button(c, "leave", 14f, 10f, 72f, 30f, "Keluar", Theme.alpha(Theme.black, 0.6f), size = 12f)
        if (target != null) {
            banner(c, "Arahkan bidik ke badan pemain ${target.name}", "lalu tekan Tandai", Theme.player(target.color))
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
        val zone = if (me.alive) s.onTarget() else 0

        c.save()
        // layar tersentak saat kena
        if (s.hurtT > 0.4f) c.translate(sin(v.time * 90f) * 9f * s.hurtT, sin(v.time * 70f) * 7f * s.hurtT)
        if (s.hitT > 0f) blood(c, w / 2f, h / 2f, s.hitT / 0.3f)
        gun(c)
        sight(c, zone)
        c.restore()

        hurt(c, me)
        topBar(c, me)
        foeBar(c)
        controls(c)

        for ((i, f) in s.feed.takeLast(4).withIndex()) {
            val y = 62f + i * 22f
            val text = "${f.killer} ${if (f.head) "(kepala)" else "»"} ${f.victim}"
            val tw = ui.width(text, 12f)
            ui.fill(c, w - 66f - tw - 14f, y - 14f, tw + 14f, 19f, Theme.alpha(Theme.black, 0.55f))
            ui.fill(c, w - 66f - tw - 14f, y - 14f, 3f, 19f, f.color)
            ui.text(c, text, w - 72f, y, 12f, Theme.text, Theme.bold, Paint.Align.RIGHT)
        }

        if (s.remarking) {
            val t = s.roster[s.markTarget]
            if (t != null) {
                banner(c, "Arahkan ke posisi baru pemain ${t.name}", "lalu tekan Tandai", Theme.player(t.color))
                ui.button(c, "mark", w / 2f - 70f, h - 74f, 140f, 48f, "Tandai", Theme.orange, size = 20f)
            }
        }

        if (!me.alive) {
            ui.fill(c, 0f, 0f, w, h, Theme.alpha(Color.parseColor("#3A0508"), 0.65f))
            val left = kotlin.math.ceil(me.respawnT).toInt().coerceAtLeast(1)
            ui.center(c, "Hidup lagi dalam $left", w / 2f, h - 56f, 22f, Theme.text, Theme.title)
        }
        tagCard(c)
    }

    fun training(c: Canvas) {
        base(c)
        val w = v.W
        val h = v.H
        s.dummy?.let { d ->
            val f = v.focal * (if (s.scoped) v.zoom else 1f)
            val front = s.dummyOnScreen(top, bottom)
            val tx = w / 2f + top[0] * f
            val ty = h / 2f - top[1] * f
            val bx = w / 2f + bottom[0] * f
            val by = h / 2f - bottom[1] * f
            val tall = hypot(bx - tx, by - ty)
            val mx = (tx + bx) / 2f
            val my = (ty + by) / 2f
            if (front && mx > -tall && mx < w + tall && my > -tall && my < h + tall) {
                val b = Art.get(Art.dummy) ?: return@let
                c.save()
                c.rotate(Math.toDegrees(atan2(tx - bx, by - ty).toDouble()).toFloat(), bx, by)
                // goyang saat kena, rebah saat hancur
                val fall = if (d.downT > 0f) ((1.4f - d.downT) / 0.35f).coerceIn(0f, 1f) else 0f
                c.rotate(d.flinch * 4f, bx, by)
                c.scale(1f, 1f - fall * 0.88f, bx, by)
                rect.set(bx - tall / 4f, by - tall, bx + tall / 4f, by)
                c.drawBitmap(b, null, rect, pic)
                c.restore()
                if (d.downT <= 0f) ui.bar(c, tx - 34f, maxOf(46f, ty - 12f), 68f, 6f, d.hp / Rules.HP.toFloat(), Theme.green)
            } else {
                val right = top[0] > 0f
                val ex = if (right) w - 90f else 90f
                val dir = if (right) 1f else -1f
                ui.poly(c, floatArrayOf(ex + dir * 16f, h / 2f, ex - dir * 8f, h / 2f - 14f, ex - dir * 8f, h / 2f + 14f), Theme.orange)
                ui.center(c, "Boneka", ex, h / 2f + 32f, 12f, Theme.text)
            }
        }
        if (s.ar != null && s.dummy == null) ui.center(c, "Gerakkan HP pelan-pelan sambil melihat sekeliling", w / 2f, h * 0.3f, 16f, Theme.text)
        if (s.hitT > 0f) sparks(c, w / 2f, h / 2f, s.hitT / 0.3f)
        gun(c)
        sight(c, s.onTarget())

        ui.button(c, "back", 14f, 10f, 78f, 32f, "Kembali", Theme.alpha(Theme.black, 0.6f), size = 13f)
        ui.cut(c, w / 2f - 130f, 6f, 260f, 34f, Theme.alpha(Theme.black, 0.7f), Theme.edge)
        val acc = if (s.trShots == 0) 0 else s.trHits * 100 / s.trShots
        ui.center(c, "Latihan: ${s.trKills} boneka, akurasi $acc%" + (if (s.ar != null) " (ARCore)" else ""), w / 2f, 29f, 15f, Theme.text)
        if (s.killT > 0f) ui.center(c, "Boneka hancur", w / 2f, h * 0.3f, 26f, Theme.alpha(Theme.gold, s.killT), Theme.title)
        controls(c)
    }

    private fun banner(c: Canvas, title: String, sub: String, color: Int) {
        val bw = maxOf(ui.width(title, 17f), 260f) + 40f
        ui.cut(c, v.W / 2f - bw / 2f, 46f, bw, 52f, Theme.alpha(Theme.black, 0.72f), color)
        ui.center(c, title, v.W / 2f, 69f, 17f, Theme.text)
        ui.center(c, sub, v.W / 2f, 88f, 12f, Theme.dim, Theme.body)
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
    }

    /** Bidik biasa, atau titik bidik di dalam scope sesuai senjata. */
    private fun sight(c: Canvas, zone: Int) {
        val x = v.W / 2f
        val y = v.H / 2f
        val red = Color.parseColor("#FF2A2A")
        if (s.scoped) {
            val cat = s.gun.cat
            val col = if (zone > 0) Color.parseColor("#FF2A2A") else if (cat == RIFLE) Color.parseColor("#3CFF6A") else red
            when (cat) {
                SNIPER -> {
                    val r = v.H * 0.4f
                    ui.line(c, x - r, y, x - 24f, y, Theme.black, 2.5f)
                    ui.line(c, x + 24f, y, x + r, y, Theme.black, 2.5f)
                    ui.line(c, x, y + 24f, x, y + r, Theme.black, 2.5f)
                    ui.line(c, x, y - r, x, y - 24f, Theme.black, 2.5f)
                    for (k in 1..4) ui.line(c, x - 7f, y + 24f + k * 18f, x + 7f, y + 24f + k * 18f, Theme.black, 2f)
                    ui.line(c, x - 14f, y, x + 14f, y, col, 1.5f)
                    ui.line(c, x, y - 14f, x, y + 14f, col, 1.5f)
                }
                RIFLE -> {
                    ui.circle(c, x, y, 17f, col, false, 2f)
                    for (a in intArrayOf(-1, 1)) {
                        ui.line(c, x + a * 17f, y, x + a * 24f, y, col, 2f)
                        ui.line(c, x, y + a * 17f, x, y + a * 24f, col, 2f)
                    }
                    ui.circle(c, x, y, 2.5f, col)
                }
                SHOTGUN -> {
                    ui.circle(c, x, y, 24f, col, false, 2.5f)
                    ui.circle(c, x, y, 3f, col)
                }
                HEAVY -> {
                    ui.line(c, x, y, x - 11f, y + 13f, col, 3f)
                    ui.line(c, x, y, x + 11f, y + 13f, col, 3f)
                }
                else -> {
                    ui.circle(c, x, y, 7f, Theme.alpha(col, 0.35f))
                    ui.circle(c, x, y, 3f, col)
                }
            }
        } else crosshair(c, if (zone > 0) Theme.red else Theme.text)
        if (s.hitT > 0f) {
            val col = if (s.headHit) Theme.gold else Color.WHITE
            for (a in intArrayOf(-1, 1)) for (b in intArrayOf(-1, 1)) ui.line(c, x + a * 9f, y + b * 9f, x + a * 19f, y + b * 19f, col, 3f)
        }
    }

    /** Cipratan darah di titik kena. */
    private fun blood(c: Canvas, x: Float, y: Float, a: Float) {
        val grow = 1.4f - a * 0.4f
        for (i in 0 until 16) {
            val ang = i * 2.4f + s.shots
            val d = (10f + (i * 37 % 46)) * grow
            val r = 2f + (i * 13 % 7) * a
            ui.circle(c, x + kotlin.math.cos(ang) * d, y + sin(ang) * d + (1f - a) * 18f, r, Theme.alpha(Color.parseColor("#B3101A"), a))
        }
    }

    private fun sparks(c: Canvas, x: Float, y: Float, a: Float) {
        for (i in 0 until 12) {
            val ang = i * 2.4f + s.shots
            val d = 14f + (1f - a) * 46f
            ui.line(c, x + kotlin.math.cos(ang) * d, y + sin(ang) * d, x + kotlin.math.cos(ang) * (d + 12f), y + sin(ang) * (d + 12f), Theme.alpha(Theme.gold, a), 2.5f)
        }
    }

    private fun gun(c: Canvas) {
        if (s.screen != Screen.TRAINING && s.me?.alive != true) return
        val lower = if (s.reloadT > 0f) sin((1f - s.reloadT / s.gun.reload) * Math.PI.toFloat()) else 0f
        val swap = 1f - v.tw("swap${s.slotIdx}", 1f, 0.3f)
        val ads = s.scoped && maxOf(lower, swap) < 0.05f
        if (ads && s.gun.cat == SNIPER) surround(c)
        GunArt.held(ui, c, s.gunIndex, v.W, v.H, v.time, s.kick, maxOf(lower, swap), ads, store.leftHanded,
            store.skin(s.gunIndex), s.shots)
    }

    /** Gelap di luar lensa teropong. */
    private fun surround(c: Canvas) {
        val x = v.W / 2f
        val y = v.H / 2f
        mask.reset()
        mask.fillType = Path.FillType.EVEN_ODD
        mask.addRect(0f, 0f, v.W, v.H, Path.Direction.CW)
        mask.addCircle(x, y, v.H * 0.47f, Path.Direction.CW)
        ui.p.style = Paint.Style.FILL
        ui.p.color = Theme.alpha(Theme.black, 0.93f)
        c.drawPath(mask, ui.p)
    }

    /** Efek saat kita yang kena: tepi merah dan percikan darah di layar. */
    private fun hurt(c: Canvas, me: Player) {
        val low = if (me.alive && me.hp < 35) 0.3f + 0.15f * sin(v.time * 5f) else 0f
        val a = maxOf((s.hurtT / 0.8f) * 0.85f, low)
        if (a <= 0f) return
        glow.shader = RadialGradient(v.W / 2f, v.H / 2f, v.W * 0.58f,
            intArrayOf(0, 0, Theme.alpha(Theme.red, a)), floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, v.W, v.H, glow)
        if (s.hurtT <= 0f) return
        val k = s.hurtT / 0.8f
        val blood = Theme.alpha(Color.parseColor("#8E0912"), k)
        for (i in 0 until 7) {
            val x = v.W * ((i * 0.37f + 0.08f) % 1f)
            val y = v.H * (if (i % 2 == 0) 0.14f + i * 0.03f else 0.74f - i * 0.03f)
            val r = 14f + i * 17 % 20
            ui.circle(c, x, y, r, blood)
            ui.circle(c, x + r, y + r * 0.6f, r * 0.4f, blood)
            ui.line(c, x, y, x, y + r * 2.4f * (1.3f - k), blood, r * 0.35f)
        }
        val m = s.marks[s.hurtBy] ?: return
        val dx = AimSensor.wrap(m.yaw - s.aim.yaw)
        val dy = -(m.pitch - s.aim.pitch)
        val ang = if (abs(dx) + abs(dy) < 4f) -90f else Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
        ui.arc(c, v.W / 2f, v.H / 2f, 70f, ang - 25f, 50f, Theme.red, 8f)
    }

    private fun topBar(c: Canvas, me: Player) {
        val w = v.W
        ui.cut(c, w / 2f - 62f, 6f, 124f, 34f, Theme.alpha(Theme.black, 0.7f), Theme.edge)
        ui.center(c, "Target ${s.target}", w / 2f, 29f, 17f, Theme.text, Theme.title)
        if (s.mode == Rules.TEAM) {
            val mine = s.team(me)
            ui.text(c, "Kita ${s.teamKills(mine)}", w / 2f - 72f, 29f, 17f, Theme.cyan, Theme.bold, Paint.Align.RIGHT)
            ui.text(c, "Lawan ${s.teamKills(1 - mine)}", w / 2f + 72f, 29f, 17f, Theme.orange, Theme.bold)
        } else {
            val best = s.roster.values.filter { it.id != me.id }.maxOfOrNull { it.kills } ?: 0
            ui.text(c, "Kamu ${me.kills}", w / 2f - 72f, 29f, 17f, Theme.cyan, Theme.bold, Paint.Align.RIGHT)
            ui.text(c, "Lawan $best", w / 2f + 72f, 29f, 17f, Theme.orange, Theme.bold)
        }

        ui.cut(c, 10f, 8f, 176f, 40f, Theme.alpha(Theme.black, 0.62f))
        ui.fill(c, 10f, 17f, 4f, 31f, Theme.player(me.color))
        ui.text(c, "Darah", 22f, 24f, 13f, Theme.text, Theme.bold)
        ui.text(c, "${me.hp}", 176f, 24f, 14f, if (me.hp < 35) Theme.red else Theme.text, Theme.bold, Paint.Align.RIGHT)
        ui.bar(c, 22f, 29f, 154f, 9f, me.hp / Rules.HP.toFloat(), if (me.hp < 35) Theme.red else Theme.green)
        if (me.armor > 0) {
            ui.bar(c, 22f, 41f, 154f, 4f, me.armor / Rules.ARMOR.toFloat(), Theme.cyan)
            ui.text(c, "Rompi ${me.armor}", 100f, 24f, 11f, Theme.cyan, Theme.bold, Paint.Align.CENTER)
        }

        ui.button(c, "leave", 10f, 54f, 58f, 26f, "Keluar", Theme.alpha(Theme.black, 0.55f), size = 11f)
        if (s.roster.size > 2) ui.button(c, "remark", 76f, 54f, 92f, 26f, if (s.remarking) "Batal" else "Tandai ulang", Theme.alpha(Theme.black, 0.55f), size = 11f)
    }

    /** Darah lawan yang baru kena tembakanmu. */
    private fun foeBar(c: Canvas) {
        val p = s.roster[s.foeId] ?: return
        if (s.foeT <= 0f) return
        val x = v.W / 2f
        ui.cut(c, x - 74f, 46f, 148f, 24f, Theme.alpha(Theme.black, 0.66f), Theme.player(p.color), 6f)
        ui.bar(c, x - 64f, 54f, 98f, 8f, p.hp / Rules.HP.toFloat(), Theme.red)
        ui.text(c, "${p.hp}", x + 64f, 63f, 13f, Theme.text, Theme.bold, Paint.Align.RIGHT)
    }

    private fun ring(c: Canvas, id: String, x: Float, y: Float, r: Float, label: String, color: Int, on: Boolean) {
        ui.circle(c, x, y, r, Theme.alpha(if (on) color else Theme.black, if (on) 0.55f else 0.5f))
        ui.circle(c, x, y, r - 4f, Theme.alpha(color, 0.9f), false, 3f)
        ui.icon(c, if (id == "fire") "bullet" else id, x, y - r * 0.16f, r * 0.34f, Theme.text)
        ui.center(c, label, x, y + r * 0.62f, if (r > 36f) 14f else 10f, Theme.text)
        ui.hitArea(id, x - r - 6f, y - r - 6f, r * 2f + 12f, r * 2f + 12f)
    }

    private fun controls(c: Canvas) {
        val w = v.W
        val h = v.H
        val left = store.leftHanded
        fun mx(x: Float) = if (left) w - x else x

        ring(c, "aim", mx(70f), h - 64f, 46f, "Scope", Theme.cyan, s.scoped)
        ring(c, "fire", mx(w - 78f), h - 70f, 54f, "Tembak", Theme.orange, v.firing)
        ring(c, "swap", mx(w - 162f), h - 42f, 30f, "Ganti", Theme.gold, false)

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
