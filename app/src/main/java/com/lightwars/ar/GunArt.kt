package com.lightwars.ar

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.cos
import kotlin.math.sin

/** Menggambar senjata dari hasil render model 3D. */
object GunArt {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val matrix = Matrix()

    /** Tampak samping berpusat di (cx, cy), lebar 140 * s. */
    fun side(ui: Ui, c: Canvas, i: Int, cx: Float, cy: Float, s: Float) {
        val b = Art.get(Art.side[i.coerceIn(0, 9)]) ?: return
        val w = 140f * s
        val h = w * b.height / b.width
        rect.set(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
        c.drawBitmap(b, null, rect, paint)
    }

    /**
     * Senjata dan tangan orang pertama. kick = hentakan (0..1), lower = turun saat isi ulang atau ganti (0..1).
     * ads = membidik (senjata di tengah).
     */
    fun held(ui: Ui, c: Canvas, i: Int, w: Float, h: Float, time: Float, kick: Float, lower: Float, ads: Boolean, left: Boolean) {
        val n = i.coerceIn(0, 9)
        val b = Art.get(if (ads) Art.ads[n] else Art.fp[n]) ?: return
        val meta = if (ads) Art.adsMeta[n] else Art.fpMeta[n]
        val s = h / 540f * 1.07f
        val sway = if (ads) 0.3f else 1f

        c.save()
        if (left && !ads) c.scale(-1f, 1f, w / 2f, 0f)
        c.translate(
            sin(time * 1.5f) * 4f * sway + kick * 7f * sway,
            sin(time * 3f) * 2.5f * sway + kick * 9f + lower * h * 0.55f
        )
        c.rotate(lower * 22f - kick * 2.5f * sway, w * 0.66f, h * 0.8f)

        // titik (480,270) pada render berada di tengah layar, tepat di bidik
        val x = w / 2f + (meta[0] - 480) * s
        val y = h / 2f + (meta[1] - 270) * s
        matrix.reset()
        matrix.postScale(s, s)
        matrix.postTranslate(x, y)
        c.drawBitmap(b, matrix, paint)

        if (kick > 0.5f && lower == 0f) flash(ui, c, w / 2f + (meta[2] - 480) * s, h / 2f + (meta[3] - 270) * s, h * 0.17f, time, n)
        c.restore()
    }

    private fun flash(ui: Ui, c: Canvas, x: Float, y: Float, r: Float, time: Float, gun: Int) {
        val size = if (gun == 6 || gun == 7 || gun == 8) r * 1.45f else r
        glow.shader = RadialGradient(x, y, size * 1.6f, Color.argb(190, 255, 190, 80), 0, Shader.TileMode.CLAMP)
        c.drawCircle(x, y, size * 1.6f, glow)
        val pts = FloatArray(24)
        val turn = time * 97f
        for (k in 0 until 12) {
            val a = turn + k * Math.PI.toFloat() / 6f
            val rr = size * (if (k % 2 == 0) (if (k % 4 == 0) 1f else 0.62f) else 0.22f)
            pts[k * 2] = x + cos(a) * rr
            pts[k * 2 + 1] = y + sin(a) * rr
        }
        ui.poly(c, pts, Color.argb(240, 255, 205, 90))
        ui.circle(c, x, y, size * 0.24f, Color.WHITE)
    }
}
