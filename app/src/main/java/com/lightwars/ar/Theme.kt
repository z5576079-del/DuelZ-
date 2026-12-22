package com.lightwars.ar

import android.graphics.Color
import android.graphics.Typeface
import kotlin.math.pow
import kotlin.math.sin

/**
 * Sistem desain "diagram sinar": kertas biru-abu pucat, tinta pekat, sinar warna spektrum.
 * Tanpa gradasi dekoratif, tanpa sudut membulat, bayangan berupa blok keras.
 */
object Theme {
    val paper = Color.parseColor("#E9EEF2")
    val paperDeep = Color.parseColor("#D8E0E7")
    val grid = Color.parseColor("#C9D3DC")
    val ink = Color.parseColor("#11161D")
    val inkSoft = Color.parseColor("#4B5663")
    val inkFaint = Color.parseColor("#8995A2")
    val white = Color.parseColor("#FFFFFF")
    val danger = Color.parseColor("#C62828")

    /** Warna pemain, diambil dari spektrum prisma. */
    val spectrum = intArrayOf(
        Color.parseColor("#E5383B"), // merah
        Color.parseColor("#F29E1B"), // jingga
        Color.parseColor("#2BB673"), // hijau
        Color.parseColor("#0EA5C6"), // sirih biru
        Color.parseColor("#2F5BEA"), // biru
        Color.parseColor("#D6338A")  // magenta
    )
    val spectrumName = arrayOf("Merah", "Jingga", "Hijau", "Cyan", "Biru", "Magenta")

    val display: Typeface = Typeface.create("serif", Typeface.BOLD)
    val displayItalic: Typeface = Typeface.create("serif", Typeface.BOLD_ITALIC)
    val body: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val bodyBold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)

    fun alpha(c: Int, a: Float): Int {
        val v = (a.coerceIn(0f, 1f) * 255f).toInt()
        return (c and 0x00FFFFFF) or (v shl 24)
    }

    /** Campur dua warna, t = 0..1 */
    fun mix(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        val r = (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt()
        val g = (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt()
        val bl = (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt()
        return Color.rgb(r, g, bl)
    }
}

/** Fungsi easing untuk animasi. Semua menerima t 0..1. */
object Ease {
    fun outCubic(t: Float): Float = 1f - (1f - t.coerceIn(0f, 1f)).pow(3)
    fun inOutCubic(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return if (x < 0.5f) 4f * x * x * x else 1f - (-2f * x + 2f).pow(3) / 2f
    }

    fun outBack(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        val c1 = 1.70158f
        val c3 = c1 + 1f
        return 1f + c3 * (x - 1f).pow(3) + c1 * (x - 1f).pow(2)
    }

    fun outElastic(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        if (x == 0f || x == 1f) return x
        return 2f.pow(-10f * x) * sin((x * 10f - 0.75f) * (2f * Math.PI.toFloat() / 3f)) + 1f
    }
}

/** Nilai yang bergerak halus menuju target (untuk tombol, slot, dll). */
class Tween(var value: Float = 0f) {
    private var from = value
    private var to = value
    private var t = 1f
    private var dur = 0.25f
    private var ease: (Float) -> Float = Ease::outCubic

    fun go(target: Float, duration: Float = 0.25f, easing: (Float) -> Float = Ease::outCubic) {
        if (target == to && t >= 1f) return
        from = value
        to = target
        t = 0f
        dur = duration
        ease = easing
    }

    fun jump(v: Float) {
        value = v
        from = v
        to = v
        t = 1f
    }

    fun step(dt: Float) {
        if (t >= 1f) return
        t = (t + dt / dur).coerceAtMost(1f)
        value = from + (to - from) * ease(t)
    }

    val running: Boolean get() = t < 1f
    val target: Float get() = to
}
