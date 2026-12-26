package com.lightwars.ar

import android.content.res.AssetManager
import android.graphics.Color
import android.graphics.Typeface
import kotlin.math.pow

/** Tema taktis gelap: baja biru tua, aksen jingga senjata, sirih untuk informasi. */
object Theme {
    val bg = Color.parseColor("#0D141F")
    val bgLine = Color.parseColor("#172233")
    val panel = Color.parseColor("#182436")
    val panelHi = Color.parseColor("#22324A")
    val edge = Color.parseColor("#3A4E6C")
    val text = Color.parseColor("#F2F6FA")
    val dim = Color.parseColor("#93A4BA")
    val faint = Color.parseColor("#566880")
    val orange = Color.parseColor("#FF8A1F")
    val cyan = Color.parseColor("#35D0E8")
    val red = Color.parseColor("#F0434F")
    val green = Color.parseColor("#42D67A")
    val gold = Color.parseColor("#FFC940")
    val black = Color.parseColor("#05080D")

    val players = intArrayOf(
        Color.parseColor("#FF8A1F"), Color.parseColor("#35D0E8"), Color.parseColor("#42D67A"),
        Color.parseColor("#F0434F"), Color.parseColor("#B57BFF"), Color.parseColor("#FFC940")
    )

    var title: Typeface = Typeface.DEFAULT_BOLD
    var bold: Typeface = Typeface.DEFAULT_BOLD
    var body: Typeface = Typeface.DEFAULT

    fun load(assets: AssetManager) {
        title = Typeface.createFromAsset(assets, "title.ttf")
        bold = Typeface.createFromAsset(assets, "bold.ttf")
        body = Typeface.createFromAsset(assets, "body.ttf")
    }

    fun player(i: Int) = players[i.coerceIn(0, players.size - 1)]

    fun alpha(c: Int, a: Float): Int = (c and 0x00FFFFFF) or ((a.coerceIn(0f, 1f) * 255f).toInt() shl 24)

    fun mix(a: Int, b: Int, t: Float): Int {
        val k = t.coerceIn(0f, 1f)
        return Color.rgb(
            (Color.red(a) + (Color.red(b) - Color.red(a)) * k).toInt(),
            (Color.green(a) + (Color.green(b) - Color.green(a)) * k).toInt(),
            (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * k).toInt()
        )
    }
}

object Ease {
    fun out(t: Float): Float = 1f - (1f - t.coerceIn(0f, 1f)).pow(3)
    fun back(t: Float): Float {
        val x = t.coerceIn(0f, 1f) - 1f
        return 1f + 2.70158f * x * x * x + 1.70158f * x * x
    }
}
