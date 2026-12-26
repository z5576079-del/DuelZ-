package com.lightwars.ar

import android.graphics.Canvas
import android.graphics.Color
import kotlin.math.sin

/** Gambar senjata vektor buatan sendiri: tampak samping (gudang) dan orang pertama (perang). */
object GunArt {
    private val dark = Color.parseColor("#1B222C")
    private val mid = Color.parseColor("#3A4656")
    private val light = Color.parseColor("#66768C")
    private val glove = Color.parseColor("#2A2F36")
    private val gloveHi = Color.parseColor("#414954")

    private val accents = intArrayOf(
        Color.parseColor("#FF8A1F"), Color.parseColor("#D9B45A"), Color.parseColor("#FFC940"),
        Color.parseColor("#7BD650"), Color.parseColor("#35D0E8"), Color.parseColor("#F0434F"),
        Color.parseColor("#C98B4E"), Color.parseColor("#B57BFF"), Color.parseColor("#E9EEF2"),
        Color.parseColor("#8FA05A")
    )

    private class Shape(
        val barrel: Float, val body: Float, val stock: Boolean, val mag: Int,
        val scope: Boolean, val thick: Float
    )

    // mag: 0 di pegangan, 1 lurus, 2 lengkung, 3 tabung di bawah laras, 4 drum, 5 roket
    private val shapes = arrayOf(
        Shape(6f, 36f, false, 0, false, 11f), Shape(14f, 40f, false, 0, false, 14f),
        Shape(12f, 40f, false, 1, false, 13f), Shape(16f, 46f, true, 1, false, 13f),
        Shape(28f, 46f, true, 2, false, 13f), Shape(34f, 50f, true, 2, true, 14f),
        Shape(36f, 40f, true, 3, false, 13f), Shape(26f, 46f, true, 4, false, 16f),
        Shape(48f, 42f, true, 1, true, 12f), Shape(20f, 66f, false, 5, false, 22f)
    )

    /** Tampak samping, pusat di (cx, cy), lebar kira-kira 130 * s. */
    fun side(ui: Ui, c: Canvas, i: Int, cx: Float, cy: Float, s: Float) {
        val g = shapes[i]
        val ac = accents[i]
        val total = g.barrel + g.body + (if (g.stock) 26f else 0f)
        c.save()
        c.translate(cx, cy)
        c.scale(s, s)
        var x = -total / 2f
        if (g.stock) {
            ui.poly(c, floatArrayOf(x, -2f, x + 26f, -5f, x + 26f, 5f, x + 10f, 8f, x, 14f), mid)
            x += 26f
        }
        val top = -g.thick / 2f
        ui.fill(c, x, top, g.body, g.thick, dark)
        ui.fill(c, x + 2f, top + 2f, g.body - 4f, 3f, light)
        ui.fill(c, x + g.body * 0.55f, top + g.thick * 0.55f, g.body * 0.35f, 3f, ac)
        // pegangan dan pelatuk
        val gx = x + 6f
        ui.poly(c, floatArrayOf(gx, -top - 1f, gx + 11f, -top - 1f, gx + 7f, -top + 18f, gx - 5f, -top + 17f), mid)
        ui.arc(c, gx + 15f, -top, 6f, 0f, 180f, light, 1.6f)
        val mx = x + g.body * 0.58f
        when (g.mag) {
            0 -> ui.fill(c, gx - 4f, -top + 16f, 11f, 3f, ac)
            1 -> ui.poly(c, floatArrayOf(mx, -top, mx + 9f, -top, mx + 9f, -top + 21f, mx, -top + 21f), mid)
            2 -> ui.poly(c, floatArrayOf(mx, -top, mx + 11f, -top, mx + 18f, -top + 18f, mx + 8f, -top + 22f), mid)
            3 -> ui.fill(c, x + g.body, 3f, g.barrel * 0.75f, 5f, mid)
            4 -> {
                ui.circle(c, mx + 5f, -top + 10f, 11f, mid)
                ui.circle(c, mx + 5f, -top + 10f, 4f, ac)
            }
        }
        if (g.mag == 5) {
            val end = x + g.body + g.barrel
            ui.fill(c, x + g.body, -9f, g.barrel, 18f, mid)
            ui.poly(c, floatArrayOf(end, -12f, end + 10f, -7f, end + 16f, 0f, end + 10f, 7f, end, 12f), ac)
        } else {
            ui.fill(c, x + g.body, -3.5f, g.barrel, 5.5f, light)
            ui.fill(c, x + g.body + g.barrel - 4f, -5f, 5f, 8.5f, dark)
        }
        if (g.scope) {
            val sx = x + g.body * 0.25f
            ui.fill(c, sx + 4f, top - 5f, 3f, 5f, mid)
            ui.fill(c, sx + 17f, top - 5f, 3f, 5f, mid)
            ui.fill(c, sx - 3f, top - 12f, 30f, 7f, dark)
            ui.fill(c, sx + 27f, top - 13f, 4f, 9f, ac)
        } else {
            ui.fill(c, x + 3f, top - 3f, 4f, 3f, light)
            ui.fill(c, x + g.body - 5f, top - 4f, 3f, 4f, ac)
        }
        c.restore()
    }

    /**
     * Tampilan orang pertama. kick = hentakan (0..1), lower = senjata turun saat isi ulang atau ganti (0..1).
     */
    fun held(ui: Ui, c: Canvas, i: Int, w: Float, h: Float, time: Float, kick: Float, lower: Float, sleeve: Int, left: Boolean) {
        val g = shapes[i]
        val ac = accents[i]
        val cx = w / 2f
        c.save()
        if (left) c.scale(-1f, 1f, cx, 0f)
        c.translate(sin(time * 1.6f) * 2f + kick * 9f, sin(time * 3.2f) * 1.5f + kick * 12f + lower * 110f)

        val long = (g.barrel + g.body) / 100f
        // ujung laras mengarah ke bidik, pangkal di kanan bawah
        val bx = cx + 190f
        val by = h + 34f
        val mx = cx + 22f + (1f - long) * 62f
        val my = h * 0.5f + 34f + (1f - long) * 48f
        val wide = g.thick * 3.6f

        fun px(t: Float) = bx + (mx - bx) * t
        fun py(t: Float) = by + (my - by) * t
        fun hw(t: Float, k: Float) = wide * k * (1f - 0.68f * t)

        /** Balok berperspektif: sisi kiri (gelap) dan sisi atas (terang). */
        fun block(t0: Float, t1: Float, k: Float, lift: Float, topColor: Int, sideColor: Int) {
            val a = hw(t0, k)
            val b = hw(t1, k)
            val y0 = py(t0) - lift * (1f - 0.6f * t0)
            val y1 = py(t1) - lift * (1f - 0.6f * t1)
            val x0 = px(t0)
            val x1 = px(t1)
            ui.poly(c, floatArrayOf(x0 - a, y0, x1 - b, y1, x1 - b, y1 + b * 1.1f, x0 - a, y0 + a * 1.1f), sideColor)
            ui.poly(c, floatArrayOf(x0 - a, y0, x1 - b, y1, x1 + b * 0.7f, y1 - b * 0.35f, x0 + a * 0.7f, y0 - a * 0.35f), topColor)
        }

        fun hand(t: Float, dx: Float, dy: Float, fromX: Float, scale: Float) {
            val hx = px(t) + dx
            val hy = py(t) + dy
            val r = 25f * scale
            ui.poly(c, floatArrayOf(hx - r * 0.8f, hy + r * 0.4f, hx + r * 0.6f, hy + r * 0.2f, fromX + 46f, h + 60f, fromX - 38f, h + 60f), Theme.mix(sleeve, dark, 0.45f))
            ui.poly(c, floatArrayOf(hx - r, hy - r * 0.3f, hx + r * 0.7f, hy - r * 0.6f, hx + r, hy + r * 0.5f, hx - r * 0.6f, hy + r * 0.9f), glove)
            for (f in 0..3) ui.circle(c, hx - r * 0.7f + f * r * 0.45f, hy - r * 0.45f - f * 1.5f, r * 0.24f, gloveHi)
        }

        val barrelStart = g.body / (g.body + g.barrel)

        // magazen di belakang badan senjata
        if (g.mag == 1 || g.mag == 2 || g.mag == 4) {
            val t = barrelStart * 0.7f
            val s = hw(t, 1f)
            val bend = if (g.mag == 2) -s * 0.7f else 0f
            if (g.mag == 4) ui.circle(c, px(t) - s * 0.6f, py(t) + s * 1.7f, s * 0.95f, mid)
            else ui.poly(c, floatArrayOf(px(t) - s, py(t) + s * 0.6f, px(t) - s * 0.2f, py(t) + s * 0.4f,
                px(t) - s * 0.1f + bend, py(t) + s * 2.6f, px(t) - s * 0.9f + bend, py(t) + s * 2.8f), mid)
        }

        if (g.mag == 5) {
            block(barrelStart * 0.5f, 0.92f, 0.95f, 0f, light, mid)
            block(0.92f, 1.06f, 1.15f, 0f, ac, Theme.mix(ac, dark, 0.4f))
        } else {
            block(barrelStart, 1f, 0.3f, 0f, light, mid)
            block(0.96f, 1.03f, 0.45f, 2f, mid, dark)
            if (g.mag == 3) block(barrelStart, 0.9f, 0.32f, -14f, mid, dark)
            if (long > 0.55f) block(barrelStart, barrelStart + (1f - barrelStart) * 0.45f, 0.65f, -2f, mid, dark)
        }
        block(0f, barrelStart, 1f, 0f, mid, dark)
        block(0.08f, barrelStart * 0.92f, 0.45f, 9f, light, mid)
        block(barrelStart * 0.45f, barrelStart * 0.62f, 1.03f, 0f, ac, Theme.mix(ac, dark, 0.45f))

        if (g.scope) {
            block(barrelStart * 0.25f, barrelStart * 0.95f, 0.42f, 40f, mid, dark)
            val t = barrelStart * 0.95f
            ui.circle(c, px(t), py(t) - 40f * (1f - 0.6f * t), hw(t, 0.42f), dark)
            ui.circle(c, px(t), py(t) - 40f * (1f - 0.6f * t), hw(t, 0.26f), Theme.alpha(Theme.cyan, 0.7f))
        } else if (g.mag != 5) {
            block(0.93f, 0.97f, 0.12f, 14f, ac, ac)
        }

        // tangan kanan di pegangan, tangan kiri menopang depan (pistol: dua tangan bertumpu)
        if (long < 0.55f) {
            hand(0.22f, -38f, 30f, cx - 20f, 0.95f)
            hand(0.14f, 22f, 24f, cx + 250f, 1.1f)
        } else {
            hand(barrelStart, -26f, 20f, cx - 90f, 0.9f)
            hand(0.14f, 4f, 36f, cx + 260f, 1.15f)
        }

        if (kick > 0.55f) {
            val fx = px(1.08f)
            val fy = py(1.08f) - 4f
            val r = if (g.mag == 5) 52f else 30f
            ui.poly(c, floatArrayOf(fx - r, fy, fx - r * 0.25f, fy - r * 0.25f, fx - r * 0.2f, fy - r, fx + r * 0.15f, fy - r * 0.3f,
                fx + r * 0.8f, fy - r * 0.5f, fx + r * 0.3f, fy + r * 0.1f, fx + r * 0.4f, fy + r * 0.6f, fx - r * 0.1f, fy + r * 0.25f), Theme.gold)
            ui.circle(c, fx, fy, r * 0.28f, Color.WHITE)
        }
        c.restore()
    }
}
