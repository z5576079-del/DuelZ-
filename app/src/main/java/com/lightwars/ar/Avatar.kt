package com.lightwars.ar

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import kotlin.math.sin

/** Operator hasil render 3D, memegang senjatanya, bisa dilihat dari 24 sudut. */
object Avatar {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private var ghostFilter: PorterDuffColorFilter? = null
    private val tints = HashMap<Int, PorterDuffColorFilter>()

    /** (x, feetY) titik di antara kedua kaki; height tinggi badan dalam dp; angle sudut putar dalam derajat. */
    fun draw(ui: Ui, c: Canvas, x: Float, feetY: Float, height: Float, color: Int, gun: Int, time: Float, ghost: Boolean = false, angle: Float = 0f) {
        val g = gun.coerceIn(0, 9)
        val k = Math.floorMod(Math.round(angle / (360f / Art.ANGLES)), Art.ANGLES)
        val b = Art.get(Art.operator(g, k)) ?: return
        // pada gambar 360x528: kaki di (180, 507), tinggi badan 475
        val s = height / 475f
        val breath = if (ghost) 0f else sin(time * 2.2f + x * 0.05f) * 1.2f
        ui.p.style = Paint.Style.FILL
        ui.p.color = Theme.alpha(Theme.black, 0.25f)
        c.drawOval(x - 100f * s, feetY - 14f * s, x + 100f * s, feetY + 16f * s, ui.p)
        ui.p.color = Theme.alpha(Theme.black, 0.45f)
        c.drawOval(x - 68f * s, feetY - 9f * s, x + 68f * s, feetY + 9f * s, ui.p)
        rect.set(x - 180f * s, feetY - 507f * s + breath, x + 180f * s, feetY + 21f * s)
        if (ghost) {
            if (ghostFilter == null) ghostFilter = PorterDuffColorFilter(Theme.black, PorterDuff.Mode.SRC_ATOP)
            paint.colorFilter = ghostFilter
            paint.alpha = 120
        }
        c.drawBitmap(b, null, rect, paint)
        if (!ghost) Art.get(Art.operatorColor(g, k))?.let {
            paint.colorFilter = tints.getOrPut(color) { PorterDuffColorFilter(color, PorterDuff.Mode.MULTIPLY) }
            c.drawBitmap(it, null, rect, paint)
        }
        paint.colorFilter = null
        paint.alpha = 255
    }

    /** Penanda pijakan sewarna pemain. */
    fun pad(ui: Ui, c: Canvas, x: Float, y: Float, w: Float, color: Int, lit: Boolean) {
        ui.p.style = Paint.Style.STROKE
        ui.p.strokeWidth = 2.5f
        ui.p.color = Theme.alpha(color, if (lit) 0.9f else 0.25f)
        c.drawOval(x - w * 0.42f, y - 9f, x + w * 0.42f, y + 9f, ui.p)
    }
}
