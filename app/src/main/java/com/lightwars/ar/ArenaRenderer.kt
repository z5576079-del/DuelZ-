package com.lightwars.ar

import android.graphics.Canvas
import kotlin.math.min

/** Menggambar peta dari atas: pratinjau di lobi dan peta mini saat main. */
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
}
