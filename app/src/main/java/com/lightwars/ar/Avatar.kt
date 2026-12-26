package com.lightwars.ar

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import kotlin.math.sin

/** Operator hasil render 3D, sewarna pemain, memegang senjatanya. */
object Avatar {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private var ghostFilter: PorterDuffColorFilter? = null

    /** (x, feetY) titik di antara kedua kaki; height tinggi badan dalam dp. */
    fun draw(ui: Ui, c: Canvas, x: Float, feetY: Float, height: Float, color: Int, gun: Int, time: Float, ghost: Boolean = false) {
        val index = Theme.players.indexOf(color).coerceAtLeast(0)
        val b = Art.get(Art.operator[index][gun.coerceIn(0, 9)]) ?: return
        // pada gambar 300x440: kaki di (150, 425), tinggi badan 396
        val s = height / 396f
        val breath = if (ghost) 0f else sin(time * 2.2f + x * 0.05f) * 1.2f
        ui.p.style = Paint.Style.FILL
        ui.p.color = Theme.alpha(Theme.black, 0.55f)
        c.drawOval(x - 70f * s, feetY - 9f * s, x + 70f * s, feetY + 9f * s, ui.p)
        rect.set(x - 150f * s, feetY - 425f * s + breath, x + 150f * s, feetY + 15f * s)
        if (ghost) {
            if (ghostFilter == null) ghostFilter = PorterDuffColorFilter(Theme.black, PorterDuff.Mode.SRC_ATOP)
            paint.colorFilter = ghostFilter
            paint.alpha = 120
        }
        c.drawBitmap(b, null, rect, paint)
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
