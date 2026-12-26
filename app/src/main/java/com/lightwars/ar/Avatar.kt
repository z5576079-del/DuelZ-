package com.lightwars.ar

import android.graphics.Canvas
import android.graphics.Color
import kotlin.math.sin

/** Sosok operator: helm, visor, rompi sewarna pemain, memegang senjata. */
object Avatar {
    private val suit = Color.parseColor("#2C3848")
    private val suitDark = Color.parseColor("#1D2633")
    private val boot = Color.parseColor("#10151D")
    private val skin = Color.parseColor("#C98F68")

    /** (x, feetY) titik di antara kedua kaki; height tinggi total dalam dp. */
    fun draw(ui: Ui, c: Canvas, x: Float, feetY: Float, height: Float, color: Int, gun: Int, time: Float, ghost: Boolean = false) {
        val k = height / 100f
        val breath = sin(time * 2.2f + x * 0.05f) * 0.9f
        fun col(v: Int) = if (ghost) Theme.alpha(Theme.edge, 0.28f) else v

        c.save()
        c.translate(x, feetY)
        c.scale(k, k)
        // bayangan di lantai
        ui.p.style = android.graphics.Paint.Style.FILL
        ui.p.color = Theme.alpha(Theme.black, 0.5f)
        c.drawOval(-24f, -4f, 24f, 4f, ui.p)

        // kaki dan sepatu
        ui.poly(c, floatArrayOf(-12f, -44f, -1f, -44f, -5f, -5f, -15f, -5f), col(suit))
        ui.poly(c, floatArrayOf(1f, -44f, 12f, -44f, 16f, -5f, 6f, -5f), col(suitDark))
        ui.poly(c, floatArrayOf(-16f, -7f, -4f, -7f, -4f, 0f, -20f, 0f), col(boot))
        ui.poly(c, floatArrayOf(5f, -7f, 17f, -7f, 21f, 0f, 5f, 0f), col(boot))
        if (!ghost) {
            ui.fill(c, -13f, -27f, 9f, 6f, Theme.mix(color, boot, 0.5f))
            ui.fill(c, 5f, -27f, 9f, 6f, Theme.mix(color, boot, 0.5f))
        }

        c.translate(0f, breath)
        // badan dan rompi
        ui.poly(c, floatArrayOf(-16f, -73f, 16f, -73f, 12f, -42f, -12f, -42f), col(suit))
        ui.poly(c, floatArrayOf(-12f, -70f, 12f, -70f, 11f, -49f, -11f, -49f), col(Theme.mix(color, suitDark, 0.2f)))
        ui.fill(c, -12f, -48f, 24f, 4f, col(boot))
        if (!ghost) {
            ui.fill(c, -9f, -58f, 7f, 8f, Theme.mix(color, boot, 0.55f))
            ui.fill(c, 2f, -58f, 7f, 8f, Theme.mix(color, boot, 0.55f))
        }
        // kepala, helm, visor
        ui.fill(c, -5f, -77f, 10f, 5f, col(skin))
        ui.circle(c, 0f, -84f, 9f, col(skin))
        ui.poly(c, floatArrayOf(-11f, -84f, -10f, -93f, -5f, -97f, 5f, -97f, 10f, -93f, 11f, -84f), col(suitDark))
        ui.fill(c, -11f, -85f, 22f, 3f, col(boot))
        if (!ghost) {
            ui.fill(c, -8f, -84f, 16f, 5f, color)
            ui.fill(c, -6f, -83f, 5f, 1.5f, Color.WHITE)
            ui.fill(c, -3f, -96f, 6f, 3f, color)
        }
        // lengan memegang senjata di depan dada
        ui.poly(c, floatArrayOf(-16f, -73f, -10f, -68f, -17f, -54f, -23f, -57f), col(suit))
        ui.poly(c, floatArrayOf(-23f, -57f, -17f, -54f, -4f, -56f, -6f, -50f), col(suitDark))
        ui.poly(c, floatArrayOf(16f, -73f, 10f, -68f, 17f, -54f, 23f, -57f), col(suit))
        ui.poly(c, floatArrayOf(23f, -57f, 17f, -54f, 9f, -52f, 10f, -46f), col(suitDark))
        if (!ghost) {
            GunArt.side(ui, c, gun.coerceIn(0, Guns.all.size - 1), 2f, -55f, 0.46f)
            ui.circle(c, -8f, -52f, 3.6f, boot)
            ui.circle(c, 10f, -49f, 3.6f, boot)
        }
        c.restore()
    }

    /** Lantai pijakan bercahaya. */
    fun pad(ui: Ui, c: Canvas, x: Float, y: Float, w: Float, color: Int, lit: Boolean) {
        ui.poly(c, floatArrayOf(x - w / 2f + 10f, y - 6f, x + w / 2f - 10f, y - 6f, x + w / 2f, y + 6f, x - w / 2f, y + 6f),
            Theme.alpha(color, if (lit) 0.45f else 0.14f))
        ui.line(c, x - w / 2f, y + 6f, x + w / 2f, y + 6f, Theme.alpha(color, if (lit) 1f else 0.3f), 3f)
    }
}
