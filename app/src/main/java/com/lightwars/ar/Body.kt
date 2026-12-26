package com.lightwars.ar

import kotlin.math.hypot

/** Satu titik tubuh dalam piksel gambar kamera yang sudah tegak. ok = terlihat cukup jelas. */
class Joint(val x: Float, val y: Float, val ok: Boolean)

/**
 * Orang yang terlihat kamera. Urutan titik: 0 hidung, 1-2 bahu, 3-4 siku, 5-6 pergelangan,
 * 7-8 pinggul, 9-10 lutut, 11-12 mata kaki.
 */
class Body(private val j: Array<Joint>, private val imgW: Int, private val imgH: Int) {
    private val bones = arrayOf(1 to 3, 3 to 5, 2 to 4, 4 to 6, 7 to 9, 9 to 11, 8 to 10, 10 to 12)

    /**
     * Kena apa kalau ditembak di tengah gambar (tepat di bidik): 0 meleset, 1 badan, 2 kepala.
     * slack = kelonggaran dalam piksel.
     */
    fun hit(slack: Float): Int {
        val cx = imgW / 2f
        val cy = imgH / 2f
        val ls = j[1]
        val rs = j[2]
        if (!ls.ok && !rs.ok) return 0
        val lh = j[7]
        val rh = j[8]
        // ukuran badan: lebar bahu atau tinggi dada, mana yang lebih besar
        val wide = hypot(ls.x - rs.x, ls.y - rs.y)
        val tall = if (lh.ok || rh.ok) hypot((ls.x + rs.x - lh.x - rh.x) / 2f, (ls.y + rs.y - lh.y - rh.y) / 2f) else 0f
        val size = maxOf(wide, tall * 0.7f, 12f)

        val nose = j[0]
        if (nose.ok && hypot(cx - nose.x, cy - nose.y) <= size * 0.34f + slack * 0.5f) return 2

        // batang tubuh: ruas dari tengah bahu ke tengah pinggul
        val sx = (ls.x + rs.x) / 2f
        val sy = (ls.y + rs.y) / 2f
        val hx = if (lh.ok || rh.ok) (lh.x + rh.x) / 2f else sx
        val hy = if (lh.ok || rh.ok) (lh.y + rh.y) / 2f else sy + size * 1.3f
        if (distance(cx, cy, sx, sy, hx, hy) <= size * 0.52f + slack) return 1

        for ((a, b) in bones) {
            if (!j[a].ok || !j[b].ok) continue
            if (distance(cx, cy, j[a].x, j[a].y, j[b].x, j[b].y) <= size * 0.2f + slack) return 1
        }
        return 0
    }

    private fun distance(px: Float, py: Float, ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax
        val dy = by - ay
        val len = dx * dx + dy * dy
        val t = if (len < 1f) 0f else (((px - ax) * dx + (py - ay) * dy) / len).coerceIn(0f, 1f)
        return hypot(px - ax - dx * t, py - ay - dy * t)
    }
}
