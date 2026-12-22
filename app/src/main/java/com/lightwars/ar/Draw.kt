package com.lightwars.ar

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface

class Hit(val id: String, val x: Float, val y: Float, val w: Float, val h: Float)

/**
 * Toolkit gambar mode-langsung. Canvas sudah di-scale oleh density, jadi semua ukuran di sini dalam dp.
 * Tombol didaftarkan saat digambar, lalu dicocokkan dengan sentuhan pada frame berikutnya.
 */
class Ui {
    val hits = ArrayList<Hit>()
    var pressed: String? = null
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    companion object {
        const val PRIMARY = 0
        const val SECONDARY = 1
        const val GHOST = 2
        const val DANGER = 3
    }

    // ---------------------------------------------------------------- dasar

    fun fill(c: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int) {
        p.style = Paint.Style.FILL
        p.color = color
        p.pathEffect = null
        c.drawRect(x, y, x + w, y + h, p)
    }

    fun stroke(c: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int, sw: Float = 2f) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = sw
        p.color = color
        p.pathEffect = null
        c.drawRect(x + sw / 2, y + sw / 2, x + w - sw / 2, y + h - sw / 2, p)
    }

    fun dashed(c: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.5f
        p.color = color
        p.pathEffect = DashPathEffect(floatArrayOf(6f, 5f), 0f)
        c.drawRect(x, y, x + w, y + h, p)
        p.pathEffect = null
    }

    fun line(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int, sw: Float = 1.5f, round: Boolean = true) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = sw
        p.color = color
        p.pathEffect = null
        p.strokeCap = if (round) Paint.Cap.ROUND else Paint.Cap.BUTT
        c.drawLine(x1, y1, x2, y2, p)
        p.strokeCap = Paint.Cap.BUTT
    }

    fun circle(c: Canvas, cx: Float, cy: Float, r: Float, color: Int, filled: Boolean = true, sw: Float = 2f) {
        p.style = if (filled) Paint.Style.FILL else Paint.Style.STROKE
        p.strokeWidth = sw
        p.color = color
        p.pathEffect = null
        c.drawCircle(cx, cy, r, p)
    }

    fun poly(c: Canvas, pts: FloatArray, color: Int, filled: Boolean = true, sw: Float = 2f) {
        path.reset()
        path.moveTo(pts[0], pts[1])
        var i = 2
        while (i < pts.size) {
            path.lineTo(pts[i], pts[i + 1])
            i += 2
        }
        path.close()
        p.style = if (filled) Paint.Style.FILL else Paint.Style.STROKE
        p.strokeWidth = sw
        p.strokeJoin = Paint.Join.MITER
        p.color = color
        p.pathEffect = null
        c.drawPath(path, p)
    }

    // ---------------------------------------------------------------- teks

    fun text(
        c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int,
        face: Typeface = Theme.body, align: Paint.Align = Paint.Align.LEFT, spacing: Float = 0f
    ) {
        p.style = Paint.Style.FILL
        p.color = color
        p.textSize = size
        p.typeface = face
        p.textAlign = align
        p.letterSpacing = spacing
        p.pathEffect = null
        c.drawText(s, x, y, p)
        p.letterSpacing = 0f
        p.textAlign = Paint.Align.LEFT
    }

    fun measure(s: String, size: Float, face: Typeface = Theme.body): Float {
        p.textSize = size
        p.typeface = face
        p.letterSpacing = 0f
        return p.measureText(s)
    }

    /** Teks yang membungkus per kata. Mengembalikan tinggi total. */
    fun wrap(
        c: Canvas, s: String, x: Float, y: Float, maxW: Float, size: Float, color: Int,
        face: Typeface = Theme.body, lineH: Float = size * 1.35f
    ): Float {
        var line = ""
        var yy = y
        for (w in s.split(' ')) {
            val t = if (line.isEmpty()) w else "$line $w"
            if (measure(t, size, face) > maxW && line.isNotEmpty()) {
                text(c, line, x, yy, size, color, face)
                yy += lineH
                line = w
            } else {
                line = t
            }
        }
        if (line.isNotEmpty()) {
            text(c, line, x, yy, size, color, face)
            yy += lineH
        }
        return yy - y
    }

    // ---------------------------------------------------------------- komponen

    fun isPressed(id: String): Boolean = pressed == id

    /** Tombol dengan bayangan blok keras. Saat ditekan, tombol turun menutupi bayangannya. */
    fun button(
        c: Canvas, id: String, x: Float, y: Float, w: Float, h: Float, label: String,
        kind: Int = SECONDARY, enabled: Boolean = true, accent: Int = Theme.ink, size: Float = 15f
    ) {
        val down = enabled && isPressed(id)
        val off = if (down) 3f else 0f
        val depth = 3f
        if (kind != GHOST) {
            if (!down) fill(c, x + depth, y + depth, w, h, if (enabled) Theme.ink else Theme.inkFaint)
        }
        val bx = x + off
        val by = y + off
        var bg = Theme.white
        var fg = Theme.ink
        when (kind) {
            PRIMARY -> {
                bg = if (enabled) accent else Theme.paperDeep
                fg = if (enabled) Theme.white else Theme.inkFaint
            }
            SECONDARY -> {
                bg = if (enabled) Theme.white else Theme.paperDeep
                fg = if (enabled) Theme.ink else Theme.inkFaint
            }
            DANGER -> {
                bg = if (enabled) Theme.white else Theme.paperDeep
                fg = if (enabled) Theme.danger else Theme.inkFaint
            }
            GHOST -> {
                bg = if (down) Theme.paperDeep else 0
                fg = if (enabled) Theme.ink else Theme.inkFaint
            }
        }
        if (kind != GHOST || down) fill(c, bx, by, w, h, bg)
        if (kind != GHOST) stroke(c, bx, by, w, h, if (enabled) Theme.ink else Theme.inkFaint, 2f)
        text(c, label, bx + w / 2f, by + h / 2f + size * 0.35f, size, fg, Theme.bodyBold, Paint.Align.CENTER)
        if (kind == GHOST) {
            val tw = measure(label, size, Theme.bodyBold)
            fill(c, bx + w / 2f - tw / 2f, by + h / 2f + size * 0.62f, tw, 1.5f, fg)
        }
        if (enabled) hits.add(Hit(id, x, y, w + depth, h + depth))
    }

    /** Area sentuh tanpa gambar (dipakai untuk kartu yang digambar sendiri). */
    fun hitArea(id: String, x: Float, y: Float, w: Float, h: Float) {
        hits.add(Hit(id, x, y, w, h))
    }

    fun progress(c: Canvas, x: Float, y: Float, w: Float, h: Float, frac: Float, color: Int) {
        fill(c, x, y, w, h, Theme.paperDeep)
        fill(c, x, y, w * frac.coerceIn(0f, 1f), h, color)
        stroke(c, x, y, w, h, Theme.ink, 1.5f)
    }

    fun toggle(c: Canvas, id: String, x: Float, y: Float, on: Boolean, anim: Float) {
        val w = 46f
        val h = 24f
        fill(c, x + 2f, y + 2f, w, h, Theme.ink)
        fill(c, x, y, w, h, Theme.mix(Theme.paperDeep, Theme.spectrum[2], anim))
        stroke(c, x, y, w, h, Theme.ink, 2f)
        val kx = x + 3f + (w - 6f - 16f) * anim
        fill(c, kx, y + 4f, 16f, h - 8f, Theme.ink)
        hits.add(Hit(id, x - 6f, y - 6f, w + 12f, h + 12f))
    }

    // ---------------------------------------------------------------- ikon

    fun iconCheck(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        line(c, cx - s * 0.5f, cy, cx - s * 0.12f, cy + s * 0.4f, color, 3f)
        line(c, cx - s * 0.12f, cy + s * 0.4f, cx + s * 0.55f, cy - s * 0.4f, color, 3f)
    }

    fun iconCross(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        line(c, cx - s * 0.4f, cy - s * 0.4f, cx + s * 0.4f, cy + s * 0.4f, color, 3f)
        line(c, cx - s * 0.4f, cy + s * 0.4f, cx + s * 0.4f, cy - s * 0.4f, color, 3f)
    }

    fun iconCrown(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        poly(
            c, floatArrayOf(
                cx - s, cy + s * 0.6f, cx - s, cy - s * 0.4f, cx - s * 0.45f, cy + s * 0.05f, cx, cy - s * 0.7f,
                cx + s * 0.45f, cy + s * 0.05f, cx + s, cy - s * 0.4f, cx + s, cy + s * 0.6f
            ), color
        )
    }

    fun iconShield(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        poly(c, floatArrayOf(cx - s, cy - s * 0.8f, cx + s, cy - s * 0.8f, cx + s, cy + s * 0.1f, cx, cy + s, cx - s, cy + s * 0.1f), color, false, 2.5f)
    }

    fun iconBolt(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        poly(c, floatArrayOf(cx + s * 0.2f, cy - s, cx - s * 0.6f, cy + s * 0.15f, cx - s * 0.05f, cy + s * 0.15f, cx - s * 0.2f, cy + s, cx + s * 0.6f, cy - s * 0.2f, cx + s * 0.05f, cy - s * 0.2f), color)
    }

    fun iconTriple(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        line(c, cx - s * 0.8f, cy + s * 0.7f, cx, cy - s * 0.8f, color, 2.5f)
        line(c, cx, cy + s * 0.7f, cx, cy - s * 0.8f, color, 2.5f)
        line(c, cx + s * 0.8f, cy + s * 0.7f, cx, cy - s * 0.8f, color, 2.5f)
    }

    fun iconBack(c: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        line(c, cx + s * 0.3f, cy - s * 0.6f, cx - s * 0.4f, cy, color, 3f)
        line(c, cx - s * 0.4f, cy, cx + s * 0.3f, cy + s * 0.6f, color, 3f)
    }
}
