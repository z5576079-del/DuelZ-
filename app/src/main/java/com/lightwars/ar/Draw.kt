package com.lightwars.ar

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface

class Hit(val id: String, val x: Float, val y: Float, val w: Float, val h: Float)

/** Toolkit gambar (satuan dp). Tombol didaftarkan saat digambar lalu dicocokkan dengan sentuhan. */
class Ui {
    val hits = ArrayList<Hit>()
    var pressed: String? = null
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    fun fill(c: Canvas, x: Float, y: Float, w: Float, h: Float, color: Int) {
        p.style = Paint.Style.FILL
        p.color = color
        c.drawRect(x, y, x + w, y + h, p)
    }

    fun line(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int, sw: Float = 2f) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = sw
        p.color = color
        c.drawLine(x1, y1, x2, y2, p)
    }

    fun circle(c: Canvas, x: Float, y: Float, r: Float, color: Int, filled: Boolean = true, sw: Float = 2f) {
        p.style = if (filled) Paint.Style.FILL else Paint.Style.STROKE
        p.strokeWidth = sw
        p.color = color
        c.drawCircle(x, y, r, p)
    }

    fun arc(c: Canvas, x: Float, y: Float, r: Float, start: Float, sweep: Float, color: Int, sw: Float) {
        p.style = Paint.Style.STROKE
        p.strokeWidth = sw
        p.color = color
        c.drawArc(x - r, y - r, x + r, y + r, start, sweep, false, p)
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
        p.color = color
        c.drawPath(path, p)
    }

    /** Panel bersudut potong (kiri atas dan kanan bawah). */
    fun cut(c: Canvas, x: Float, y: Float, w: Float, h: Float, fill: Int, border: Int = 0, k: Float = 9f) {
        val pts = floatArrayOf(x + k, y, x + w, y, x + w, y + h - k, x + w - k, y + h, x, y + h, x, y + k)
        poly(c, pts, fill)
        if (border != 0) poly(c, pts, border, false, 1.5f)
    }

    fun text(
        c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int,
        face: Typeface = Theme.body, align: Paint.Align = Paint.Align.LEFT
    ) {
        p.style = Paint.Style.FILL
        p.color = color
        p.textSize = size
        p.typeface = face
        p.textAlign = align
        c.drawText(s, x, y, p)
        p.textAlign = Paint.Align.LEFT
    }

    fun center(c: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, face: Typeface = Theme.bold) =
        text(c, s, x, y, size, color, face, Paint.Align.CENTER)

    fun width(s: String, size: Float, face: Typeface = Theme.bold): Float {
        p.textSize = size
        p.typeface = face
        return p.measureText(s)
    }

    fun button(
        c: Canvas, id: String, x: Float, y: Float, w: Float, h: Float, label: String,
        accent: Int = Theme.panelHi, enabled: Boolean = true, size: Float = 15f
    ) {
        val down = enabled && pressed == id
        val o = if (down) 2f else 0f
        cut(c, x, y + 3f, w, h, Theme.black)
        val bg = if (!enabled) Theme.panel else if (down) Theme.mix(accent, Theme.text, 0.25f) else accent
        cut(c, x, y + o, w, h, bg, if (accent == Theme.panelHi || !enabled) Theme.edge else 0)
        val fg = if (!enabled) Theme.faint else if (accent == Theme.orange || accent == Theme.cyan || accent == Theme.green || accent == Theme.gold) Theme.black else Theme.text
        center(c, label, x + w / 2f, y + o + h / 2f + size * 0.35f, size, fg)
        if (enabled) hits.add(Hit(id, x, y, w, h + 3f))
    }

    fun bar(c: Canvas, x: Float, y: Float, w: Float, h: Float, frac: Float, color: Int) {
        fill(c, x, y, w, h, Theme.black)
        fill(c, x, y, w * frac.coerceIn(0f, 1f), h, color)
    }

    fun hitArea(id: String, x: Float, y: Float, w: Float, h: Float) {
        hits.add(Hit(id, x, y, w, h))
    }
}
