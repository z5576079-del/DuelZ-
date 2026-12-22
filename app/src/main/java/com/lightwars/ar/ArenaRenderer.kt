package com.lightwars.ar

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Menggambar arena dari atas, HUD, dan stik layar. */
class ArenaRenderer(private val ui: Ui) {

    private val mirrorFill = Theme.mix(Theme.white, Theme.spectrum[3], 0.22f)

    /** Peta di dalam kotak (dipakai arena dan pratinjau di lobi). */
    fun drawMap(c: Canvas, map: MapDef, x: Float, y: Float, w: Float, h: Float) {
        val s = min(w / map.w, h / map.h)
        ui.fill(c, x, y, map.w * s, map.h * s, Theme.white)
        var gx = 2f
        while (gx < map.w) {
            ui.line(c, x + gx * s, y, x + gx * s, y + map.h * s, Theme.paper, 1f, false)
            gx += 2f
        }
        var gy = 2f
        while (gy < map.h) {
            ui.line(c, x, y + gy * s, x + map.w * s, y + gy * s, Theme.paper, 1f, false)
            gy += 2f
        }
        for (r in map.rects) {
            val rx = x + r.x * s
            val ry = y + r.y * s
            val rw = r.w * s
            val rh = r.h * s
            if (r.mirror) {
                ui.fill(c, rx, ry, rw, rh, mirrorFill)
                c.save()
                c.clipRect(rx, ry, rx + rw, ry + rh)
                val step = maxOf(5f, s * 0.6f)
                var d = 0f
                while (d < rw + rh) {
                    ui.line(c, rx + d, ry, rx + d - rh, ry + rh, Theme.spectrum[3], 1f, false)
                    d += step
                }
                c.restore()
                ui.stroke(c, rx, ry, rw, rh, Theme.ink, 1.5f)
            } else {
                ui.fill(c, rx, ry, rw, rh, Theme.ink)
            }
        }
        ui.stroke(c, x, y, map.w * s, map.h * s, Theme.ink, 2f)
    }

    fun draw(c: Canvas, v: GameView) {
        val session = v.session
        val sim = session.sim ?: return
        val W = v.W
        val H = v.H
        val top = 44f
        val map = sim.map
        val s = min((W - 16f) / map.w, (H - top - 6f) / map.h)
        val aw = map.w * s
        val ah = map.h * s
        var ox = (W - aw) / 2f
        var oy = top + (H - top - 6f - ah) / 2f
        if (session.shake > 0f) {
            ox += sin(v.time * 90f) * session.shake * 6f
            oy += cos(v.time * 77f) * session.shake * 6f
        }
        drawMap(c, map, ox, oy, aw, ah)

        fun sx(x: Float) = ox + x * s
        fun sy(y: Float) = oy + y * s

        drawPickups(c, v, sim, s, ox, oy)

        // sinar
        for (b in session.beams) {
            val k = b.life / BeamFx.LIFE
            val owner = session.roster[b.owner]
            val col = Theme.spectrum[(owner?.color ?: 0).coerceIn(0, Theme.spectrum.size - 1)]
            var i = 0
            while (i + 3 < b.pts.size) {
                val x1 = sx(b.pts[i])
                val y1 = sy(b.pts[i + 1])
                val x2 = sx(b.pts[i + 2])
                val y2 = sy(b.pts[i + 3])
                ui.line(c, x1, y1, x2, y2, Theme.alpha(col, 0.28f * k), s * 0.7f * k + 2f)
                ui.line(c, x1, y1, x2, y2, Theme.alpha(col, k), s * 0.26f)
                ui.line(c, x1, y1, x2, y2, Theme.alpha(Theme.white, k), s * 0.09f)
                if (i + 4 < b.pts.size) ui.circle(c, x2, y2, s * 0.35f * k, Theme.alpha(col, k), false, 2f)
                i += 2
            }
        }

        val meId = session.myId
        for (p in sim.players.values) {
            if (!p.alive || !p.connected) continue
            val col = Theme.spectrum[p.color.coerceIn(0, Theme.spectrum.size - 1)]
            val px = sx(p.shownX)
            val py = sy(p.shownY)
            val r = Rules.RADIUS * s
            val a = p.shownAngle
            val self = p.id == meId

            if (self) {
                // garis bidik pendek
                var i = 1
                while (i <= 7) {
                    val d = r + 4f + i * s * 0.55f
                    ui.circle(c, px + cos(a) * d, py + sin(a) * d, 1.6f, Theme.alpha(Theme.ink, 0.55f - i * 0.06f))
                    i++
                }
                ui.circle(c, px, py, r + 5f, Theme.ink, false, 1.5f)
            }
            ui.circle(c, px + 2f, py + 3f, r, Theme.alpha(Theme.ink, 0.25f))
            ui.line(c, px, py, px + cos(a) * r * 1.6f, py + sin(a) * r * 1.6f, Theme.ink, r * 0.55f, false)
            ui.circle(c, px, py, r, col)
            ui.circle(c, px, py, r, Theme.ink, false, 2f)
            if ((session.flash[p.id] ?: 0f) > 0f) ui.circle(c, px, py, r, Theme.white)

            if (p.spawnShield > 0f) {
                for (i in 0 until 8) {
                    val g = v.time * 4f + i * (Math.PI.toFloat() / 4f)
                    ui.circle(c, px + cos(g) * (r + 8f), py + sin(g) * (r + 8f), 2f, col)
                }
            }
            if (p.shield) ui.circle(c, px, py, r + 6f, Theme.ink, false, 2.5f)
            if (p.speedT > 0f) ui.iconBolt(c, px + r + 6f, py + r, 5f, Theme.ink)
            if (p.tripleT > 0f) ui.iconTriple(c, px - r - 6f, py + r, 5f, Theme.ink)

            val bw = 34f
            val by = py - r - 9f
            ui.fill(c, px - bw / 2, by, bw, 4f, Theme.paperDeep)
            ui.fill(c, px - bw / 2, by, bw * (p.hp / 100f), 4f, col)
            ui.stroke(c, px - bw / 2 - 1f, by - 1f, bw + 2f, 6f, Theme.ink, 1f)
            val tag = if (self) "Kamu" else p.name
            val team = if (sim.mode == Rules.MODE_TEAM) (if (sim.team(p) == 0) " (A)" else " (B)") else ""
            ui.text(c, tag + team, px, by - 4f, 10f, Theme.ink, Theme.bodyBold, Paint.Align.CENTER)
        }

        for (rg in session.rings) {
            val t = rg.age / 0.7f
            ui.circle(c, sx(rg.x), sy(rg.y), s * (0.6f + Ease.outCubic(t) * 2.4f), Theme.alpha(rg.color, 1f - t), false, 4f * (1f - t) + 1f)
        }
        for (f in session.floats) {
            val t = f.age / 1.1f
            ui.text(c, f.text, sx(f.x), sy(f.y) - 24f * Ease.outCubic(t), 14f, Theme.alpha(f.color, 1f - t * t), Theme.bodyBold, Paint.Align.CENTER)
        }

        drawHud(c, v, sim)
        drawSticks(c, v)

        val me = sim.players[meId]
        if (session.screen == Screen.COUNTDOWN) {
            drawCountdown(c, v)
        } else if (me != null && !me.alive) {
            val w = 230f
            val x = (W - w) / 2f
            val y = H / 2f - 40f
            ui.fill(c, x + 4f, y + 4f, w, 76f, Theme.ink)
            ui.fill(c, x, y, w, 76f, Theme.white)
            ui.stroke(c, x, y, w, 76f, Theme.ink, 2f)
            ui.text(c, "Sinarmu padam", W / 2f, y + 30f, 20f, Theme.ink, Theme.display, Paint.Align.CENTER)
            ui.text(c, "Muncul lagi dalam " + ceil(me.respawnT.coerceAtLeast(0f)).toInt(), W / 2f, y + 48f, 12f, Theme.inkSoft, Theme.body, Paint.Align.CENTER)
            ui.progress(c, x + 20f, y + 58f, w - 40f, 8f, 1f - me.respawnT / Rules.RESPAWN, Theme.spectrum[me.color.coerceIn(0, 5)])
        }
    }

    private fun drawPickups(c: Canvas, v: GameView, sim: Sim, s: Float, ox: Float, oy: Float) {
        for (pk in sim.pickups) {
            if (!pk.active) continue
            val x = ox + pk.x * s
            val y = oy + pk.y * s + sin(v.time * 3f + pk.x) * 2f
            val r = s * 0.7f
            ui.poly(c, floatArrayOf(x, y - r, x + r, y, x, y + r, x - r, y), Theme.white)
            ui.poly(c, floatArrayOf(x, y - r, x + r, y, x, y + r, x - r, y), Theme.ink, false, 2f)
            when (pk.type) {
                0 -> ui.iconShield(c, x, y, r * 0.4f, Theme.ink)
                1 -> ui.iconBolt(c, x, y, r * 0.5f, Theme.ink)
                else -> ui.iconTriple(c, x, y, r * 0.45f, Theme.ink)
            }
        }
    }

    private fun drawHud(c: Canvas, v: GameView, sim: Sim) {
        val session = v.session
        val W = v.W
        ui.button(c, "match.exit", 8f, 8f, 70f, 28f, if (v.armedNow("exit")) "Yakin?" else "Keluar", Ui.DANGER, size = 12f)

        // papan skor di tengah atas
        data class Cell(val name: String, val score: Int, val color: Int, val mine: Boolean)

        val cells = ArrayList<Cell>()
        val me = sim.players[session.myId]
        if (sim.mode == Rules.MODE_TEAM) {
            val mt = if (me != null) sim.team(me) else -1
            cells.add(Cell("Tim A", sim.teamScore(0), Theme.spectrum[4], mt == 0))
            cells.add(Cell("Tim B", sim.teamScore(1), Theme.spectrum[0], mt == 1))
        } else {
            for (p in sim.players.values) cells.add(Cell(p.name, p.score, Theme.spectrum[p.color.coerceIn(0, 5)], p.id == session.myId))
        }
        val cw = 104f
        var x = (W - cells.size * (cw + 8f)) / 2f
        for (cell in cells) {
            ui.fill(c, x, 6f, cw, 32f, Theme.white)
            ui.fill(c, x, 6f, 6f, 32f, cell.color)
            ui.stroke(c, x, 6f, cw, 32f, Theme.ink, if (cell.mine) 2.5f else 1f)
            ui.text(c, cell.name.take(9), x + 12f, 27f, 12f, Theme.ink, Theme.body)
            ui.text(c, cell.score.toString(), x + cw - 8f, 29f, 20f, Theme.ink, Theme.display, Paint.Align.RIGHT)
            x += cw + 8f
        }
        ui.text(c, "Target " + sim.limit, W - 10f, 26f, 12f, Theme.inkSoft, Theme.body, Paint.Align.RIGHT)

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
    }

    private fun drawSticks(c: Canvas, v: GameView) {
        val left = v.store.leftHanded
        val restY = v.H - 74f
        val moveRest = if (left) v.W - 78f else 78f
        val aimRest = if (left) 78f else v.W - 78f
        stick(c, v.stickR, if (v.moveId != -1) v.moveCx else moveRest, if (v.moveId != -1) v.moveCy else restY, v.moveX, v.moveY, "Gerak", v.moveId != -1)
        stick(c, v.stickR, if (v.aimId != -1) v.aimCx else aimRest, if (v.aimId != -1) v.aimCy else restY, v.aimX, v.aimY, "Bidik + tembak", v.aimId != -1)
    }

    private fun stick(c: Canvas, r: Float, cx: Float, cy: Float, kx: Float, ky: Float, label: String, active: Boolean) {
        val a = if (active) 0.9f else 0.45f
        ui.circle(c, cx, cy, r, Theme.alpha(Theme.white, a * 0.6f))
        ui.circle(c, cx, cy, r, Theme.alpha(Theme.ink, a), false, 2f)
        ui.circle(c, cx + kx, cy + ky, r * 0.42f, Theme.alpha(Theme.ink, a))
        if (!active) ui.text(c, label, cx, cy + r + 14f, 10f, Theme.inkSoft, Theme.bodyBold, Paint.Align.CENTER)
    }

    private fun drawCountdown(c: Canvas, v: GameView) {
        val cd = v.session.countdown
        val n = ceil(cd).toInt()
        val text = if (n >= 4) "Bersiap" else n.coerceAtLeast(1).toString()
        val frac = cd - (ceil(cd) - 1f)
        val pop = Ease.outBack((1f - frac) * 2.5f)
        val size = if (n >= 4) 44f else 60f + 40f * pop
        val cx = v.W / 2f
        val cy = v.H / 2f
        ui.circle(c, cx, cy, 64f, Theme.alpha(Theme.white, 0.94f))
        ui.circle(c, cx, cy, 64f, Theme.ink, false, 2f)
        for (i in 0 until 6) {
            val g = v.time * 2f + i * (Math.PI.toFloat() / 3f)
            ui.circle(c, cx + cos(g) * 76f, cy + sin(g) * 76f, 5f, Theme.spectrum[i])
        }
        ui.text(c, text, cx, cy + size * 0.33f, if (n >= 4) 28f else size, Theme.ink, Theme.display, Paint.Align.CENTER)
    }
}
