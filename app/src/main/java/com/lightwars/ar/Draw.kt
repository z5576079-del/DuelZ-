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
        accent: Int = Theme.panelHi, enabled: Boolean = true, size: Float = 15f, icon: String = ""
    ) {
        val down = enabled && pressed == id
        val o = if (down) 2f else 0f
        cut(c, x, y + 3f, w, h, Theme.black)
        val bg = if (!enabled) Theme.panel else if (down) Theme.mix(accent, Theme.text, 0.25f) else accent
        cut(c, x, y + o, w, h, bg, if (accent == Theme.panelHi || !enabled) Theme.edge else 0)
        val fg = if (!enabled) Theme.faint else if (accent == Theme.orange || accent == Theme.cyan || accent == Theme.green || accent == Theme.gold) Theme.black else Theme.text
        // kilap tipis di tepi atas
        if (enabled) fill(c, x + 10f, y + o + 2f, w - 14f, 2f, Theme.alpha(Theme.text, 0.22f))
        val shift = if (icon.isEmpty()) 0f else size * 0.9f
        if (icon.isNotEmpty()) {
            val half = if (label.isEmpty()) 0f else width(label, size) / 2f + size * 0.2f
            icon(c, icon, x + w / 2f - half, y + o + h / 2f, if (label.isEmpty()) h * 0.26f else size * 0.6f, fg)
        }
        center(c, label, x + w / 2f + shift, y + o + h / 2f + size * 0.35f, size, fg)
        if (enabled) hits.add(Hit(id, x, y, w, h + 3f))
    }

    fun icon(c: Canvas, name: String, x: Float, y: Float, r: Float, color: Int) {
        val sw = maxOf(1.8f, r * 0.24f)
        when (name) {
            "plus" -> {
                line(c, x - r, y, x + r, y, color, sw * 1.4f)
                line(c, x, y - r, x, y + r, color, sw * 1.4f)
            }
            "join" -> {
                line(c, x - r, y, x + r * 0.4f, y, color, sw)
                poly(c, floatArrayOf(x, y - r * 0.6f, x + r * 0.7f, y, x, y + r * 0.6f), color)
                line(c, x + r, y - r, x + r, y + r, color, sw)
            }
            "gun" -> {
                poly(c, floatArrayOf(x - r, y - r * 0.6f, x + r, y - r * 0.6f, x + r, y - r * 0.1f, x - r, y - r * 0.1f), color)
                poly(c, floatArrayOf(x - r * 0.8f, y - r * 0.1f, x - r * 0.2f, y - r * 0.1f, x - r * 0.5f, y + r * 0.8f, x - r, y + r * 0.8f), color)
            }
            "help" -> center(c, "?", x, y + r * 0.8f, r * 2.4f, color)
            "gear" -> {
                circle(c, x, y, r * 0.62f, color, false, sw * 1.2f)
                for (i in 0 until 8) {
                    val a = Math.PI / 4 * i
                    val dx = kotlin.math.cos(a).toFloat()
                    val dy = kotlin.math.sin(a).toFloat()
                    line(c, x + dx * r * 0.7f, y + dy * r * 0.7f, x + dx * r * 1.15f, y + dy * r * 1.15f, color, sw * 1.3f)
                }
            }
            "aim" -> {
                circle(c, x, y, r * 0.7f, color, false, sw)
                line(c, x - r * 1.2f, y, x - r * 0.3f, y, color, sw)
                line(c, x + r * 0.3f, y, x + r * 1.2f, y, color, sw)
                line(c, x, y - r * 1.2f, x, y - r * 0.3f, color, sw)
                line(c, x, y + r * 0.3f, x, y + r * 1.2f, color, sw)
            }
            "bullet" -> for (i in -1..1) {
                val bx = x + i * r * 0.65f
                fill(c, bx - r * 0.22f, y - r * 0.4f, r * 0.44f, r * 1.3f, color)
                circle(c, bx, y - r * 0.45f, r * 0.22f, color)
            }
            "nade" -> {
                circle(c, x, y + r * 0.2f, r * 0.75f, color)
                fill(c, x - r * 0.25f, y - r * 0.95f, r * 0.5f, r * 0.45f, color)
                line(c, x + r * 0.2f, y - r * 0.85f, x + r * 0.8f, y - r * 0.4f, color, sw)
            }
            "shield" -> poly(c, floatArrayOf(x - r * 0.85f, y - r, x + r * 0.85f, y - r, x + r * 0.85f, y + r * 0.15f, x, y + r * 1.1f, x - r * 0.85f, y + r * 0.15f), color)
            "swap" -> {
                arc(c, x, y, r * 0.8f, 200f, 140f, color, sw)
                arc(c, x, y, r * 0.8f, 20f, 140f, color, sw)
                poly(c, floatArrayOf(x + r * 0.45f, y - r * 0.35f, x + r * 1.15f, y - r * 0.35f, x + r * 0.8f, y + r * 0.15f), color)
                poly(c, floatArrayOf(x - r * 0.45f, y + r * 0.35f, x - r * 1.15f, y + r * 0.35f, x - r * 0.8f, y - r * 0.15f), color)
            }
        }
    }

    fun bar(c: Canvas, x: Float, y: Float, w: Float, h: Float, frac: Float, color: Int) {
        fill(c, x, y, w, h, Theme.black)
        fill(c, x, y, w * frac.coerceIn(0f, 1f), h, color)
    }

    fun hitArea(id: String, x: Float, y: Float, w: Float, h: Float) {
        hits.add(Hit(id, x, y, w, h))
    }
}
