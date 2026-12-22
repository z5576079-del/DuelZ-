package com.lightwars.ar

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan

/**
 * Tampilan orang pertama di atas simulasi arena 2D: tembok di-raycast per kolom,
 * pemain dan item digambar sebagai sprite, sinar diproyeksikan ke layar.
 */
class FpsRenderer(private val ui: Ui) {
    private val mini = ArenaRenderer(ui)
    private val fov = 1.31f // sekitar 75 derajat
    private val eye = 1.0f
    private val wallH = 1.9f
    private val colW = 3f

    private var zbuf = FloatArray(400)
    private var W = 800f
    private var H = 360f
    private var focal = 500f
    private var hor = 180f
    private var camX = 0f
    private var camY = 0f
    private var ca = 1f
    private var sa = 0f
    private var shx = 0f

    private val mirrorColor = Theme.mix(Theme.white, Theme.spectrum[3], 0.45f)

    private fun color(i: Int) = Theme.spectrum[i.coerceIn(0, Theme.spectrum.size - 1)]

    private fun depthOf(x: Float, y: Float) = (x - camX) * ca + (y - camY) * sa
    private fun sideOf(x: Float, y: Float) = -(x - camX) * sa + (y - camY) * ca
    private fun screenX(depth: Float, side: Float) = W / 2f + shx + side / depth * focal
    private fun screenY(depth: Float, height: Float) = hor + (eye - height) / depth * focal

    private fun visibleAt(x: Float, depth: Float): Boolean {
        val i = (x / colW).toInt()
        if (i < 0 || i >= zbuf.size) return false
        return depth < zbuf[i] + 0.3f
    }

    fun draw(c: Canvas, v: GameView) {
        val session = v.session
        val sim = session.sim ?: return
        val me = sim.players[session.myId] ?: return
        W = v.W
        H = v.H
        focal = (W / 2f) / tan(fov / 2f)
        hor = H / 2f
        shx = 0f
        if (session.shake > 0f) {
            shx = sin(v.time * 90f) * session.shake * 8f
            hor += cos(v.time * 77f) * session.shake * 8f
        }

        // tersingkir di mode bertahan: ikut pandangan pemain yang masih hidup
        val out = sim.mode == Rules.MODE_LAST && !me.alive && me.lives <= 0
        val follow = if (out) sim.players.values.firstOrNull { it.alive && it.connected } else null
        val cam = follow ?: me
        val yaw = follow?.shownAngle ?: session.inAim
        camX = cam.shownX
        camY = cam.shownY
        ca = cos(yaw)
        sa = sin(yaw)

        drawSkyFloor(c, sim.map)
        drawWalls(c, sim.map)
        drawSprites(c, v, sim, cam)
        drawBeams(c, v, cam)

        if (!out && me.alive) {
            drawBlaster(c, v, me)
            drawCrosshair(c, v)
        }
        drawDamage(c, v, yaw)
        drawHud(c, v, sim, me)
        drawControls(c, v)

        if (session.screen == Screen.COUNTDOWN) {
            drawCountdown(c, v)
        } else if (out) {
            panel(c, W / 2f - 130f, 62f, 260f, 44f)
            ui.text(c, "Kamu tersingkir", W / 2f, 82f, 16f, Theme.ink, Theme.display, Paint.Align.CENTER)
            ui.text(c, "Menonton " + (follow?.name ?: "arena"), W / 2f, 98f, 11f, Theme.inkSoft, Theme.body, Paint.Align.CENTER)
        } else if (!me.alive) {
            val w = 230f
            val x = (W - w) / 2f
            val y = H / 2f - 40f
            panel(c, x, y, w, 76f)
            ui.text(c, "Sinarmu padam", W / 2f, y + 30f, 20f, Theme.ink, Theme.display, Paint.Align.CENTER)
            ui.text(c, "Muncul lagi dalam " + ceil(me.respawnT.coerceAtLeast(0f)).toInt(), W / 2f, y + 48f, 12f, Theme.inkSoft, Theme.body, Paint.Align.CENTER)
            ui.progress(c, x + 20f, y + 58f, w - 40f, 8f, 1f - me.respawnT / Rules.RESPAWN, color(me.color))
        }
    }

    private fun panel(c: Canvas, x: Float, y: Float, w: Float, h: Float) {
        ui.fill(c, x + 4f, y + 4f, w, h, Theme.ink)
        ui.fill(c, x, y, w, h, Theme.white)
        ui.stroke(c, x, y, w, h, Theme.ink, 2f)
    }

    // ---------------------------------------------------------------- dunia

    private fun drawSkyFloor(c: Canvas, map: MapDef) {
        ui.fill(c, 0f, 0f, W, hor, Theme.paper)
        ui.fill(c, 0f, hor, W, H - hor, Theme.paperDeep)
        var x = 0f
        while (x <= map.w) {
            floorLine(c, x, 0f, x, map.h)
            x += 2f
        }
        var y = 0f
        while (y <= map.h) {
            floorLine(c, 0f, y, map.w, y)
            y += 2f
        }
    }

    private fun floorLine(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float) {
        var d1 = depthOf(x1, y1)
        var d2 = depthOf(x2, y2)
        var s1 = sideOf(x1, y1)
        var s2 = sideOf(x2, y2)
        val near = 0.25f
        if (d1 < near && d2 < near) return
        if (d1 < near) {
            val t = (near - d1) / (d2 - d1)
            s1 += (s2 - s1) * t
            d1 = near
        } else if (d2 < near) {
            val t = (near - d2) / (d1 - d2)
            s2 += (s1 - s2) * t
            d2 = near
        }
        ui.line(c, screenX(d1, s1), screenY(d1, 0f), screenX(d2, s2), screenY(d2, 0f), Theme.grid, 1.5f, false)
    }

    private fun drawWalls(c: Canvas, map: MapDef) {
        val n = ceil(W / colW).toInt()
        if (zbuf.size != n) zbuf = FloatArray(n)
        var lastKey = Int.MIN_VALUE
        for (i in 0 until n) {
            val x = i * colW
            val rel = atan((x + colW / 2f - W / 2f - shx) / focal)
            val yawCos = cos(rel)
            val yawSin = sin(rel)
            val dx = ca * yawCos - sa * yawSin
            val dy = sa * yawCos + ca * yawSin

            val tx = if (dx > 1e-6f) (map.w - camX) / dx else if (dx < -1e-6f) -camX / dx else 1e9f
            val ty = if (dy > 1e-6f) (map.h - camY) / dy else if (dy < -1e-6f) -camY / dy else 1e9f
            var best = min(tx, ty)
            var id = if (tx < ty) -2 else -3
            var sideFace = tx < ty
            var mirror = false

            for ((ri, r) in map.rects.withIndex()) {
                var tmin = -1e9f
                var tmax = 1e9f
                var vertical = false
                if (abs(dx) < 1e-7f) {
                    if (camX < r.x || camX > r.x + r.w) continue
                } else {
                    val a = (r.x - camX) / dx
                    val b = (r.x + r.w - camX) / dx
                    val lo = min(a, b)
                    if (lo > tmin) {
                        tmin = lo
                        vertical = true
                    }
                    tmax = min(tmax, max(a, b))
                }
                if (abs(dy) < 1e-7f) {
                    if (camY < r.y || camY > r.y + r.h) continue
                } else {
                    val a = (r.y - camY) / dy
                    val b = (r.y + r.h - camY) / dy
                    val lo = min(a, b)
                    if (lo > tmin) {
                        tmin = lo
                        vertical = false
                    }
                    tmax = min(tmax, max(a, b))
                }
                if (tmax >= tmin && tmin > 0.01f && tmin < best) {
                    best = tmin
                    id = ri
                    sideFace = vertical
                    mirror = r.mirror
                }
            }

            val depth = max(0.1f, best * yawCos)
            zbuf[i] = depth
            val top = screenY(depth, wallH)
            val bottom = screenY(depth, 0f)
            val fog = (depth / 34f).coerceIn(0f, 0.75f)
            var base = when {
                id < 0 -> Theme.inkFaint
                mirror -> mirrorColor
                else -> Theme.inkSoft
            }
            if (sideFace) base = Theme.mix(base, Theme.ink, if (mirror) 0.18f else 0.45f)
            ui.fill(c, x, top, colW + 0.6f, bottom - top, Theme.mix(base, Theme.paper, fog))

            // garis tinta di tepi atas dan di pergantian sisi
            ui.fill(c, x, top, colW + 0.6f, 1.6f, Theme.mix(Theme.ink, Theme.paper, fog))
            if (mirror) {
                val h = bottom - top
                ui.fill(c, x, top + h * 0.3f, colW + 0.6f, 2f, Theme.mix(Theme.white, Theme.paper, fog))
                ui.fill(c, x, top + h * 0.42f, colW + 0.6f, 1f, Theme.mix(Theme.spectrum[3], Theme.paper, fog))
            }
            val key = id * 2 + if (sideFace) 1 else 0
            if (lastKey != Int.MIN_VALUE && key != lastKey) {
                ui.fill(c, x, top, 1.6f, bottom - top, Theme.mix(Theme.ink, Theme.paper, fog))
            }
            lastKey = key
        }
    }

    /** Menggambar sprite hanya pada kolom yang tidak tertutup tembok. */
    private inline fun occluded(c: Canvas, left: Float, right: Float, depth: Float, block: () -> Unit) {
        var i = max(0, (left / colW).toInt())
        val end = min(zbuf.size - 1, (right / colW).toInt())
        while (i <= end) {
            if (depth < zbuf[i] + 0.2f) {
                var j = i
                while (j + 1 <= end && depth < zbuf[j + 1] + 0.2f) j++
                c.save()
                c.clipRect(i * colW, 0f, (j + 1) * colW, H)
                block()
                c.restore()
                i = j + 1
            } else {
                i++
            }
        }
    }

    private class Sprite(val depth: Float, val x: Float, val player: Player?, val pickup: Pickup?)

    private fun drawSprites(c: Canvas, v: GameView, sim: Sim, cam: Player) {
        val list = ArrayList<Sprite>()
        for (p in sim.players.values) {
            if (p === cam || !p.alive || !p.connected) continue
            val d = depthOf(p.shownX, p.shownY)
            if (d > 0.3f) list.add(Sprite(d, screenX(d, sideOf(p.shownX, p.shownY)), p, null))
        }
        for (pk in sim.pickups) {
            if (!pk.active) continue
            val d = depthOf(pk.x, pk.y)
            if (d > 0.4f) list.add(Sprite(d, screenX(d, sideOf(pk.x, pk.y)), null, pk))
        }
        list.sortByDescending { it.depth }
        for (s in list) {
            val u = focal / s.depth
            if (s.x < -u * 2 || s.x > W + u * 2) continue
            val p = s.player
            if (p != null) {
                occluded(c, s.x - u, s.x + u, s.depth) { drawEnemy(c, v, sim, p, s.x, s.depth, u) }
            } else if (s.pickup != null) {
                occluded(c, s.x - u * 0.6f, s.x + u * 0.6f, s.depth) { drawItem(c, v, s.pickup, s.x, s.depth, u) }
            }
        }
    }

    private fun drawEnemy(c: Canvas, v: GameView, sim: Sim, p: Player, x: Float, depth: Float, u: Float) {
        val col = color(p.color)
        val flash = (v.session.flash[p.id] ?: 0f) > 0f
        val body = if (flash) Theme.white else col
        val bob = sin(v.time * 3f + p.id) * 0.04f
        fun y(h: Float) = screenY(depth, h)

        // bayangan
        ui.poly(c, floatArrayOf(x - u * 0.5f, y(0f), x, y(0.08f), x + u * 0.5f, y(0f), x, y(-0.08f)), Theme.alpha(Theme.ink, 0.25f))

        // badan prisma melayang
        val torso = floatArrayOf(
            x - u * 0.48f, y(0.95f + bob), x, y(1.12f + bob), x + u * 0.48f, y(0.95f + bob), x, y(0.18f + bob)
        )
        ui.poly(c, torso, body)
        ui.poly(c, floatArrayOf(x, y(1.12f + bob), x + u * 0.48f, y(0.95f + bob), x, y(0.18f + bob)), Theme.alpha(Theme.ink, 0.22f))
        ui.poly(c, torso, Theme.ink, false, 2f)

        // kepala dan visor mengikuti arah hadap
        val hy = y(1.42f + bob)
        ui.circle(c, x, hy, u * 0.24f, body)
        ui.circle(c, x, hy, u * 0.24f, Theme.ink, false, 2f)
        var rel = p.shownAngle - kotlin.math.atan2(camY - p.shownY, camX - p.shownX)
        while (rel > Math.PI) rel -= (2 * Math.PI).toFloat()
        while (rel < -Math.PI) rel += (2 * Math.PI).toFloat()
        if (abs(rel) < 2.0f) {
            val off = -sin(rel) * u * 0.17f
            val vw = u * 0.15f * max(0.35f, cos(rel))
            ui.fill(c, x + off - vw, hy - u * 0.055f, vw * 2f, u * 0.11f, Theme.ink)
            ui.fill(c, x + off - vw * 0.5f, hy - u * 0.02f, vw, u * 0.04f, Theme.white)
        }

        if (p.shield) ui.circle(c, x, y(0.85f), u * 0.75f, Theme.ink, false, 2.5f)
        if (p.spawnShield > 0f) {
            for (i in 0 until 8) {
                val g = v.time * 4f + i * (Math.PI.toFloat() / 4f)
                ui.circle(c, x + cos(g) * u * 0.7f, y(0.85f) + sin(g) * u * 0.7f, max(1.5f, u * 0.04f), col)
            }
        }

        val bw = max(30f, u * 0.8f)
        val by = y(1.85f)
        ui.fill(c, x - bw / 2, by, bw, 5f, Theme.white)
        ui.fill(c, x - bw / 2, by, bw * (p.hp / 100f), 5f, col)
        ui.stroke(c, x - bw / 2 - 1f, by - 1f, bw + 2f, 7f, Theme.ink, 1f)
        val team = if (sim.mode == Rules.MODE_TEAM) (if (sim.team(p) == 0) " (A)" else " (B)") else ""
        ui.text(c, p.name + team, x, by - 5f, 11f, Theme.ink, Theme.bodyBold, Paint.Align.CENTER)
    }

    private fun drawItem(c: Canvas, v: GameView, pk: Pickup, x: Float, depth: Float, u: Float) {
        val y = screenY(depth, 0.55f + sin(v.time * 3f + pk.x) * 0.08f)
        val r = u * 0.28f
        val pts = floatArrayOf(x, y - r, x + r, y, x, y + r, x - r, y)
        ui.poly(c, floatArrayOf(x - r * 0.7f, screenY(depth, 0f), x, screenY(depth, 0.05f), x + r * 0.7f, screenY(depth, 0f), x, screenY(depth, -0.05f)), Theme.alpha(Theme.ink, 0.22f))
        ui.poly(c, pts, Theme.white)
        ui.poly(c, pts, Theme.ink, false, 2f)
        when (pk.type) {
            0 -> ui.iconShield(c, x, y, r * 0.42f, Theme.ink)
            1 -> ui.iconBolt(c, x, y, r * 0.5f, Theme.ink)
            else -> ui.iconTriple(c, x, y, r * 0.45f, Theme.ink)
        }
    }

    // ---------------------------------------------------------------- sinar

    private fun muzzle(v: GameView): FloatArray {
        val dir = if (v.store.leftHanded) -1f else 1f
        return floatArrayOf(W / 2f + dir * 118f, H - 96f)
    }

    private fun drawBeams(c: Canvas, v: GameView, cam: Player) {
        val session = v.session
        for (b in session.beams) {
            val k = b.life / BeamFx.LIFE
            val col = color(session.roster[b.owner]?.color ?: 0)
            val own = b.owner == cam.id
            var i = 0
            while (i + 3 < b.pts.size) {
                val segs = 14
                var px = 0f
                var py = 0f
                var has = false
                if (own && i == 0) {
                    val m = muzzle(v)
                    px = m[0]
                    py = m[1]
                    has = true
                }
                for (j in (if (own && i == 0) 1 else 0)..segs) {
                    val t = j / segs.toFloat()
                    val wx = b.pts[i] + (b.pts[i + 2] - b.pts[i]) * t
                    val wy = b.pts[i + 1] + (b.pts[i + 3] - b.pts[i + 1]) * t
                    val d = depthOf(wx, wy)
                    if (d < 0.3f) {
                        has = false
                        continue
                    }
                    val x = screenX(d, sideOf(wx, wy))
                    val y = screenY(d, 0.8f)
                    if (has && visibleAt(x, d)) {
                        val wd = (focal / d * 0.11f).coerceIn(2f, 16f)
                        ui.line(c, px, py, x, y, Theme.alpha(col, 0.3f * k), wd * 2.4f)
                        ui.line(c, px, py, x, y, Theme.alpha(col, k), wd)
                        ui.line(c, px, py, x, y, Theme.alpha(Theme.white, k), wd * 0.35f)
                    }
                    px = x
                    py = y
                    has = true
                }
                i += 2
            }
        }
        for (rg in session.rings) {
            val d = depthOf(rg.x, rg.y)
            if (d < 0.5f) continue
            val x = screenX(d, sideOf(rg.x, rg.y))
            if (!visibleAt(x, d)) continue
            val t = rg.age / 0.7f
            val u = focal / d
            ui.circle(c, x, screenY(d, 0.8f), u * (0.3f + Ease.outCubic(t) * 1.3f), Theme.alpha(rg.color, 1f - t), false, 5f * (1f - t) + 1f)
        }
        for (f in session.floats) {
            val d = depthOf(f.x, f.y + 0.9f)
            if (d < 0.5f) continue
            val x = screenX(d, sideOf(f.x, f.y + 0.9f))
            if (!visibleAt(x, d)) continue
            val t = f.age / 1.1f
            ui.text(c, f.text, x, screenY(d, 2.1f) - 24f * Ease.outCubic(t), 14f, Theme.alpha(f.color, 1f - t * t), Theme.bodyBold, Paint.Align.CENTER)
        }
    }

    // ---------------------------------------------------------------- senjata, bidik, HUD

    private fun drawBlaster(c: Canvas, v: GameView, me: Player) {
        val dir = if (v.store.leftHanded) -1f else 1f
        val kick = v.session.kick * 16f
        val walking = if (v.moveId != -1) sin(v.time * 11f) * 4f else sin(v.time * 1.6f) * 1.5f
        val bx = W / 2f + dir * 118f
        val by = H - 96f + kick + walking
        val col = color(me.color)
        fun pts(vararg a: Float): FloatArray = FloatArray(a.size) { i -> if (i % 2 == 0) bx + dir * a[i] else by + a[i] }
        fun part(shape: FloatArray, fill: Int) {
            ui.poly(c, shape, fill)
            ui.poly(c, shape, Theme.ink, false, 2.5f)
        }
        part(pts(14f, 30f, 96f, 110f, 46f, 116f, -2f, 48f), Theme.inkSoft) // gagang
        when (me.weapon) {
            1 -> part(pts(-22f, -8f, 20f, -20f, 92f, 50f, 46f, 80f), col) // Sebar: moncong lebar
            2 -> {
                part(pts(-18f, -24f, -6f, -30f, 40f, 22f, 26f, 30f), Theme.ink) // Tombak: laras panjang
                part(pts(6f, 4f, 34f, -2f, 108f, 76f, 66f, 92f), col)
            }
            else -> part(pts(-6f, -6f, 16f, -14f, 98f, 62f, 58f, 84f), col)
        }
        part(pts(22f, 10f, 40f, 4f, 72f, 36f, 52f, 46f), Theme.white)
        if (v.session.kick > 0.4f) {
            val r = 22f * v.session.kick
            for (i in 0 until 6) {
                val g = i * (Math.PI.toFloat() / 3f) + v.time * 8f
                ui.line(c, bx, H - 96f, bx + cos(g) * r, H - 96f + sin(g) * r, col, 4f)
            }
        }
    }

    private fun drawCrosshair(c: Canvas, v: GameView) {
        val cx = W / 2f
        val cy = H / 2f
        val gap = 5f + v.session.kick * 7f
        for ((dx, dy) in listOf(1f to 0f, -1f to 0f, 0f to 1f, 0f to -1f)) {
            ui.line(c, cx + dx * gap, cy + dy * gap, cx + dx * (gap + 9f), cy + dy * (gap + 9f), Theme.white, 5f)
            ui.line(c, cx + dx * gap, cy + dy * gap, cx + dx * (gap + 9f), cy + dy * (gap + 9f), Theme.ink, 2f)
        }
        if (v.session.hitMark > 0f) {
            for ((dx, dy) in listOf(1f to 1f, -1f to 1f, 1f to -1f, -1f to -1f)) {
                ui.line(c, cx + dx * 7f, cy + dy * 7f, cx + dx * 15f, cy + dy * 15f, Theme.danger, 3f)
            }
        }
    }

    /** Bingkai merah dan penunjuk arah penembak. */
    private fun drawDamage(c: Canvas, v: GameView, yaw: Float) {
        val s = v.session
        if ((s.flash[s.myId] ?: 0f) > 0f) ui.stroke(c, 0f, 0f, W, H, Theme.alpha(Theme.danger, 0.7f), 18f)
        if (s.hurtT > 0f) {
            val rel = s.hurtAngle - yaw
            val x = W / 2f + sin(rel) * 74f
            val y = H / 2f - cos(rel) * 74f
            val fx = sin(rel)
            val fy = -cos(rel)
            val a = Theme.alpha(Theme.danger, (s.hurtT / 0.9f).coerceIn(0f, 1f))
            ui.poly(c, floatArrayOf(x + fx * 16f, y + fy * 16f, x - fy * 13f, y + fx * 13f, x + fy * 13f, y - fx * 13f), a)
        }
    }

    private fun drawHud(c: Canvas, v: GameView, sim: Sim, me: Player) {
        val session = v.session
        ui.button(c, "match.exit", 8f, 8f, 70f, 28f, if (v.armedNow("exit")) "Yakin?" else "Keluar", Ui.DANGER, size = 12f)

        // peta mini: diri sendiri, plus teman satu tim
        val mw = 112f
        val mh = mw * sim.map.h / sim.map.w
        mini.drawMap(c, sim.map, 8f, 44f, mw, mh)
        val s = mw / sim.map.w
        for (p in sim.players.values) {
            if (!p.alive || !p.connected) continue
            val self = p === me
            if (!self && sim.team(p) != sim.team(me)) continue
            val px = 8f + p.shownX * s
            val py = 44f + p.shownY * s
            if (self) ui.line(c, px, py, px + cos(session.inAim) * 9f, py + sin(session.inAim) * 9f, Theme.ink, 2f)
            ui.circle(c, px, py, 3.5f, color(p.color))
            ui.circle(c, px, py, 3.5f, Theme.ink, false, 1f)
        }

        // papan skor
        data class Cell(val name: String, val value: Int, val color: Int, val mine: Boolean)

        val cells = ArrayList<Cell>()
        if (sim.mode == Rules.MODE_TEAM) {
            cells.add(Cell("Tim A", sim.teamScore(0), Theme.spectrum[4], sim.team(me) == 0))
            cells.add(Cell("Tim B", sim.teamScore(1), Theme.spectrum[0], sim.team(me) == 1))
        } else {
            for (p in sim.players.values) {
                val value = if (sim.mode == Rules.MODE_LAST) p.lives else p.score
                cells.add(Cell(p.name, value, color(p.color), p === me))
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
        ui.text(c, if (sim.mode == Rules.MODE_LAST) "Nyawa" else "Target " + sim.limit, W - 10f, 25f, 11f, Theme.inkSoft, Theme.body, Paint.Align.RIGHT)

        var fy = 58f
        for (f in session.feed.takeLast(4)) {
            val a = if (f.age > 4f) 1f - (f.age - 4f) else 1f
            val slide = (1f - Ease.outCubic(f.age / 0.3f)) * 60f
            val tw = ui.measure(f.text, 11f, Theme.bodyBold)
            val fx = W - tw - 20f + slide
            ui.fill(c, fx, fy - 13f, tw + 14f, 18f, Theme.alpha(Theme.white, 0.92f * a))
            ui.fill(c, fx, fy - 13f, 3f, 18f, Theme.alpha(f.color, a))
            ui.text(c, f.text, fx + 9f, fy, 11f, Theme.alpha(Theme.ink, a), Theme.bodyBold)
            fy += 22f
        }

        // darah dan senjata
        val bw = 190f
        val bx = (W - bw) / 2f
        val by = H - 30f
        panel(c, bx, by, bw, 22f)
        ui.fill(c, bx + 3f, by + 3f, (bw - 6f) * (me.hp / 100f), 16f, color(me.color))
        val extra = buildString {
            if (me.shield) append(", perisai")
            if (me.speedT > 0f) append(", cepat")
            if (me.tripleT > 0f) append(", sinar tiga")
        }
        ui.text(c, "${me.hp}  ${Weapons.of(me.weapon).name}$extra", W / 2f, by + 15f, 11f, Theme.ink, Theme.bodyBold, Paint.Align.CENTER)
    }

    private fun drawControls(c: Canvas, v: GameView) {
        val moveRest = if (v.store.leftHanded) W - 86f else 86f
        val cx = if (v.moveId != -1) v.moveCx else moveRest
        val cy = if (v.moveId != -1) v.moveCy else H - 80f
        val a = if (v.moveId != -1) 0.9f else 0.5f
        ui.circle(c, cx, cy, v.stickR, Theme.alpha(Theme.white, a * 0.6f))
        ui.circle(c, cx, cy, v.stickR, Theme.alpha(Theme.ink, a), false, 2f)
        ui.circle(c, cx + v.moveX, cy + v.moveY, v.stickR * 0.42f, Theme.alpha(Theme.ink, a))

        val down = v.fireId != -1
        val o = if (down) 3f else 0f
        if (!down) ui.circle(c, v.fireCx + 3f, v.fireCy + 3f, v.fireR, Theme.ink)
        ui.circle(c, v.fireCx + o, v.fireCy + o, v.fireR, if (down) Theme.spectrum[0] else Theme.white)
        ui.circle(c, v.fireCx + o, v.fireCy + o, v.fireR, Theme.ink, false, 2.5f)
        ui.text(c, "Tembak", v.fireCx + o, v.fireCy + o + 5f, 14f, if (down) Theme.white else Theme.ink, Theme.bodyBold, Paint.Align.CENTER)
    }

    private fun drawCountdown(c: Canvas, v: GameView) {
        val cd = v.session.countdown
        val n = ceil(cd).toInt()
        val frac = cd - (ceil(cd) - 1f)
        val pop = Ease.outBack((1f - frac) * 2.5f)
        val cx = W / 2f
        val cy = H / 2f
        ui.circle(c, cx, cy, 64f, Theme.alpha(Theme.white, 0.94f))
        ui.circle(c, cx, cy, 64f, Theme.ink, false, 2f)
        for (i in 0 until 6) {
            val g = v.time * 2f + i * (Math.PI.toFloat() / 3f)
            ui.circle(c, cx + cos(g) * 76f, cy + sin(g) * 76f, 5f, Theme.spectrum[i])
        }
        if (n >= 4) {
            ui.text(c, "Bersiap", cx, cy + 9f, 28f, Theme.ink, Theme.display, Paint.Align.CENTER)
        } else {
            val size = 60f + 40f * pop
            ui.text(c, n.coerceAtLeast(1).toString(), cx, cy + size * 0.33f, size, Theme.ink, Theme.display, Paint.Align.CENTER)
        }
    }
}
