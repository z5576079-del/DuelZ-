package com.lightwars.ar

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/** Menggambar senjata (hasil render model 3D), skin, dan efek tembakannya. */
object GunArt {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val atop = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bright = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private val bounds = RectF()
    private val matrix = Matrix()
    private val born = ArrayList<FloatArray>()
    private var seenShots = 0

    init {
        tint.xfermode = PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
        atop.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        val g = 2.4f
        bright.colorFilter = ColorMatrixColorFilter(ColorMatrix(floatArrayOf(
            0.3f * g, 0.59f * g, 0.11f * g, 0f, 60f,
            0.3f * g, 0.59f * g, 0.11f * g, 0f, 60f,
            0.3f * g, 0.59f * g, 0.11f * g, 0f, 60f,
            0f, 0f, 0f, 1f, 0f
        )))
    }

    private fun rnd(a: Int, b: Int): Float {
        val x = sin(a * 12.9898f + b * 78.233f) * 43758.547f
        return x - kotlin.math.floor(x)
    }

    /** Tempelkan warna skin di atas bentuk senjata. */
    private fun paintSkin(c: Canvas, mask: Bitmap, m: Matrix, maskPaint: Paint, skinId: Int, time: Float) {
        val skin = Skins.of(skinId)
        if (skin.colors.isEmpty()) return
        bounds.set(0f, 0f, mask.width.toFloat(), mask.height.toFloat())
        m.mapRect(bounds)
        val layer = c.saveLayer(bounds, null)
        c.drawBitmap(mask, m, maskPaint)
        val span = bounds.width() * 0.6f + 1f
        val move = if (skin.fx == FX_NONE) 0f else (time * span * 0.35f) % (span * 2f)
        tint.shader = LinearGradient(bounds.left + move, bounds.top, bounds.left + span + move, bounds.top + span * 0.55f,
            skin.colors, null, Shader.TileMode.MIRROR)
        c.drawRect(bounds, tint)
        val w = bounds.width()
        val h = bounds.height()
        when {
            // bercak loreng
            skin.fx == FX_NONE && skin.colors.size > 3 -> for (i in 0 until 26) {
                atop.color = Theme.alpha(skin.colors[i % 4], 0.55f)
                c.drawCircle(bounds.left + rnd(i, 1) * w, bounds.top + rnd(i, 2) * h, w * (0.03f + 0.05f * rnd(i, 3)), atop)
            }
            skin.fx == FX_GOLD -> {
                val x = bounds.left + ((time * 0.7f) % 1.6f) * w
                atop.color = Color.argb(120, 255, 255, 235)
                atop.strokeWidth = w * 0.07f
                c.drawLine(x, bounds.top, x - w * 0.25f, bounds.bottom, atop)
                for (i in 0 until 9) star(c, bounds.left + rnd(i, 4) * w, bounds.top + rnd(i, 5) * h,
                    w * 0.02f * (0.5f + 0.5f * sin(time * 6f + i)), Color.WHITE, atop)
            }
            skin.fx == FX_GALAXY -> for (i in 0 until 46) {
                atop.color = Color.argb((120 + 135 * sin(time * 4f + i)).toInt().coerceIn(0, 255), 255, 255, 255)
                c.drawCircle(bounds.left + rnd(i, 6) * w, bounds.top + rnd(i, 7) * h, 1f + rnd(i, 8) * 2f, atop)
            }
            skin.fx == FX_STORM -> {
                val beat = (time * 14f).toInt()
                atop.color = Color.WHITE
                atop.strokeWidth = 2.2f
                for (k in 0 until 3) {
                    var x = bounds.left
                    var y = bounds.top + rnd(beat, k) * h
                    for (i in 1..9) {
                        val nx = bounds.left + w * i / 9f
                        val ny = y + (rnd(beat + i, k + 3) - 0.5f) * h * 0.2f
                        c.drawLine(x, y, nx, ny, atop)
                        x = nx
                        y = ny
                    }
                }
            }
        }
        c.restoreToCount(layer)
    }

    /** Tampak samping berpusat di (cx, cy), lebar 140 * s. */
    fun side(ui: Ui, c: Canvas, i: Int, cx: Float, cy: Float, s: Float, skin: Int = 0, time: Float = 0f) {
        val b = Art.get(Art.side[i.coerceIn(0, 9)]) ?: return
        val w = 140f * s
        val h = w * b.height / b.width
        rect.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
        c.drawBitmap(b, null, rect, paint)
        if (skin == 0) return
        matrix.reset()
        matrix.postScale(w / b.width, h / b.height)
        matrix.postTranslate(rect.left, rect.top)
        paintSkin(c, b, matrix, bright, skin, time)
    }

    /**
     * Senjata dan tangan orang pertama. kick = hentakan (0..1), lower = turun saat isi ulang atau ganti (0..1).
     * ads = membidik lewat scope di tengah layar. shots = jumlah tembakan sejauh ini.
     */
    fun held(ui: Ui, c: Canvas, i: Int, w: Float, h: Float, time: Float, kick: Float, lower: Float, ads: Boolean, left: Boolean,
             skin: Int, shots: Int) {
        val n = i.coerceIn(0, 9)
        val b = Art.get(if (ads) Art.ads[n] else Art.fp[n]) ?: return
        val meta = if (ads) Art.adsMeta[n] else Art.fpMeta[n]
        val s = h / 540f * 1.07f
        val sway = if (ads) 0.3f else 1f
        val fx = Skins.of(skin).fx
        val mirror = left && !ads
        val mx = (meta[2] - 480) * s * (if (mirror) -1f else 1f) + w / 2f
        val my = h / 2f + (meta[3] - 270) * s

        if (shots != seenShots) {
            seenShots = shots
            born.add(floatArrayOf(time, shots.toFloat()))
        }
        born.removeAll { time - it[0] > 0.7f }
        tracer(ui, c, mx, my, w / 2f, h / 2f, kick, fx, time, h)

        c.save()
        if (mirror) c.scale(-1f, 1f, w / 2f, 0f)
        c.translate(
            sin(time * 1.5f) * 4f * sway + kick * 7f * sway,
            sin(time * 3f) * 2.5f * sway + kick * (if (ads) 4f else 9f) + lower * h * 0.55f
        )
        c.rotate(lower * 22f - kick * 2.5f * sway, w * 0.66f, h * 0.8f)

        // titik (480,270) pada render berada di tengah layar, tepat di bidik
        val x = w / 2f + (meta[0] - 480) * s
        val y = h / 2f + (meta[1] - 270) * s
        matrix.reset()
        matrix.postScale(s, s)
        matrix.postTranslate(x, y)
        c.drawBitmap(b, matrix, paint)
        if (skin != 0) Art.get(if (ads) Art.skinAds[n] else Art.skinFp[n])?.let { paintSkin(c, it, matrix, paint, skin, time) }

        if (kick > 0.5f && lower == 0f) {
            val size = if (ads) h * 0.09f else h * 0.17f
            flash(ui, c, w / 2f + (meta[2] - 480) * s, h / 2f + (meta[3] - 270) * s, size, time, n, fx)
        }
        c.restore()
        particles(ui, c, mx, my, w, h, time, fx, if (mirror) -1f else 1f)
    }

    private fun main(fx: Int) = when (fx) {
        FX_NEON -> Color.rgb(0, 224, 255)
        FX_EMBER -> Color.rgb(255, 110, 30)
        FX_VENOM -> Color.rgb(130, 255, 60)
        FX_GOLD -> Color.rgb(255, 200, 50)
        FX_GALAXY -> Color.rgb(170, 80, 255)
        FX_STORM -> Color.rgb(120, 200, 255)
        else -> Color.rgb(255, 205, 90)
    }

    private fun star(c: Canvas, x: Float, y: Float, r: Float, color: Int, p: Paint) {
        p.color = color
        p.strokeWidth = maxOf(1f, r * 0.35f)
        c.drawLine(x - r, y, x + r, y, p)
        c.drawLine(x, y - r, x, y + r, p)
    }

    private fun bolt(ui: Ui, c: Canvas, x0: Float, y0: Float, x1: Float, y1: Float, seed: Int, amp: Float, color: Int, sw: Float) {
        var x = x0
        var y = y0
        for (i in 1..10) {
            val t = i / 10f
            val off = if (i == 10) 0f else (rnd(seed, i) - 0.5f) * amp
            val nx = x0 + (x1 - x0) * t + off
            val ny = y0 + (y1 - y0) * t - off
            ui.line(c, x, y, nx, ny, color, sw)
            x = nx
            y = ny
        }
    }

    /** Jejak peluru dari moncong ke titik bidik. */
    private fun tracer(ui: Ui, c: Canvas, x: Float, y: Float, tx: Float, ty: Float, kick: Float, fx: Int, time: Float, h: Float) {
        if (kick <= 0.3f) return
        val a = ((kick - 0.3f) / 0.7f).coerceIn(0f, 1f)
        val col = main(fx)
        val near = 1f - kick
        val x0 = x + (tx - x) * near * 0.6f
        val y0 = y + (ty - y) * near * 0.6f
        if (fx == FX_NONE) {
            ui.line(c, x0, y0, x0 + (tx - x0) * 0.45f, y0 + (ty - y0) * 0.45f, Theme.alpha(col, a * 0.8f), 2f)
            return
        }
        ui.line(c, x0, y0, tx, ty, Theme.alpha(col, a * 0.35f), 11f)
        ui.line(c, x0, y0, tx, ty, Theme.alpha(col, a * 0.85f), 5f)
        ui.line(c, x0, y0, tx, ty, Theme.alpha(Color.WHITE, a), 2f)
        if (fx == FX_GALAXY) for (d in intArrayOf(-1, 1)) {
            ui.line(c, x0 + d * 16f, y0, tx, ty, Theme.alpha(Color.rgb(255, 80, 210), a * 0.8f), 3f)
        }
        if (fx == FX_STORM) {
            val seed = (time * 60f).toInt()
            for (k in 0 until 3) bolt(ui, c, x0, y0, tx, ty, seed + k * 17, h * 0.14f, Theme.alpha(if (k == 0) Color.WHITE else col, a), if (k == 0) 3f else 2f)
        }
    }

    private fun flash(ui: Ui, c: Canvas, x: Float, y: Float, r: Float, time: Float, gun: Int, fx: Int) {
        var size = if (gun == 6 || gun == 7 || gun == 8) r * 1.45f else r
        if (fx >= FX_GOLD) size *= 1.35f
        val col = main(fx)
        glow.shader = RadialGradient(x, y, size * 1.8f, Theme.alpha(col, 0.8f), 0, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, size * 1.8f, glow)
        val spikes = if (fx >= FX_GOLD) 16 else 12
        val pts = FloatArray(spikes * 2)
        val turn = time * 97f
        for (k in 0 until spikes) {
            val a = turn + k * 2f * Math.PI.toFloat() / spikes
            val rr = size * (if (k % 2 == 0) (if (k % 4 == 0) 1.1f else 0.65f) else 0.22f)
            pts[k * 2] = x + cos(a) * rr
            pts[k * 2 + 1] = y + sin(a) * rr
        }
        ui.poly(c, pts, Theme.alpha(col, 0.95f))
        ui.circle(c, x, y, size * 0.26f, Color.WHITE)
    }

    /** Selongsong dan partikel tiap tembakan. */
    private fun particles(ui: Ui, c: Canvas, mx: Float, my: Float, w: Float, h: Float, time: Float, fx: Int, dir: Float) {
        val col = main(fx)
        for (shot in born) {
            val t = time - shot[0]
            val seed = shot[1].toInt()
            // selongsong keluar
            val x = w * (0.5f + dir * (0.13f + t * 0.55f))
            val y = h * 0.74f - t * h * 0.9f + t * t * h * 2.4f
            if (t < 0.5f) {
                c.save()
                c.rotate(t * 900f, x, y)
                ui.fill(c, x - 7f, y - 3f, 14f, 6f, if (fx == FX_NONE) Theme.gold else col)
                ui.fill(c, x + 3f, y - 3f, 4f, 6f, if (fx >= FX_GOLD) Color.WHITE else Color.parseColor("#9C7420"))
                c.restore()
                if (fx == FX_EMBER || fx == FX_GOLD) ui.circle(c, x, y, 10f, Theme.alpha(col, 0.3f * (1f - t * 2f)))
            }
            if (fx == FX_NONE) continue
            val a = (1f - t / 0.7f).coerceIn(0f, 1f)
            val count = if (fx >= FX_GOLD) 22 else 10
            for (i in 0 until count) {
                val ang = rnd(seed, i) * 6.283f
                val sp = h * (0.15f + rnd(seed, i + 40) * 0.55f)
                var px = mx + cos(ang) * sp * t
                var py = my + sin(ang) * sp * t
                when (fx) {
                    FX_EMBER -> {
                        py += t * t * h * 0.9f
                        ui.circle(c, px, py, 3.5f * a + 0.5f, Theme.alpha(if (i % 2 == 0) col else Color.rgb(255, 214, 80), a))
                    }
                    FX_VENOM -> {
                        py -= t * h * 0.12f
                        ui.circle(c, px, py, 3f + 7f * rnd(seed, i + 9) * t, Theme.alpha(col, a), false, 2f)
                    }
                    FX_NEON -> ui.line(c, px, py, px + cos(ang) * 12f, py + sin(ang) * 12f, Theme.alpha(col, a), 2.5f)
                    FX_GOLD -> {
                        py += t * t * h * 0.6f
                        star(c, px, py, 8f * a + 1f, Theme.alpha(if (i % 3 == 0) Color.WHITE else col, a), glow.also { it.shader = null })
                    }
                    FX_GALAXY -> {
                        val spin = ang + t * 6f
                        px = mx + cos(spin) * sp * t
                        py = my + sin(spin) * sp * t * 0.7f
                        star(c, px, py, 6f * a + 1f, Theme.alpha(if (i % 2 == 0) col else Color.rgb(90, 200, 255), a), glow.also { it.shader = null })
                    }
                    FX_STORM -> if (i % 3 == 0 && t < 0.2f) bolt(ui, c, mx, my, px + cos(ang) * 40f, py + sin(ang) * 40f, seed + i, 26f, Theme.alpha(col, a), 2f)
                    else ui.circle(c, px, py, 2.5f * a, Theme.alpha(Color.WHITE, a))
                }
            }
            // cincin kejut di titik bidik untuk skin mahal
            if (fx >= FX_GOLD && t < 0.25f) ui.circle(c, w / 2f, h / 2f, 10f + t * 260f, Theme.alpha(col, 0.7f * (1f - t * 4f)), false, 3f)
            if (fx == FX_STORM && t < 0.06f) ui.fill(c, 0f, 0f, w, h, Theme.alpha(col, 0.16f))
        }
    }
}
