package com.lightwars.ar

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache

/** Gambar hasil render (lihat tools/build_assets.py), dimuat saat dibutuhkan. */
object Art {
    private lateinit var res: Resources
    private val cache = object : LruCache<Int, Bitmap>(72 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap) = value.byteCount
    }

    private var pack = ""

    fun init(r: Resources, packageName: String) {
        res = r
        pack = r.getResourcePackageName(R.drawable.bg)
    }

    fun get(id: Int): Bitmap? {
        cache.get(id)?.let { return it }
        val opts = BitmapFactory.Options()
        opts.inScaled = false
        val b = BitmapFactory.decodeResource(res, id, opts) ?: return null
        cache.put(id, b)
        return b
    }

    val bg = R.drawable.bg
    val dummy = R.drawable.dummy

    val skinFp = intArrayOf(R.drawable.skin_fp_0, R.drawable.skin_fp_1, R.drawable.skin_fp_2, R.drawable.skin_fp_3, R.drawable.skin_fp_4, R.drawable.skin_fp_5, R.drawable.skin_fp_6, R.drawable.skin_fp_7, R.drawable.skin_fp_8, R.drawable.skin_fp_9)

    val skinAds = intArrayOf(R.drawable.skin_ads_0, R.drawable.skin_ads_1, R.drawable.skin_ads_2, R.drawable.skin_ads_3, R.drawable.skin_ads_4, R.drawable.skin_ads_5, R.drawable.skin_ads_6, R.drawable.skin_ads_7, R.drawable.skin_ads_8, R.drawable.skin_ads_9)

    val side = intArrayOf(R.drawable.side_0, R.drawable.side_1, R.drawable.side_2, R.drawable.side_3, R.drawable.side_4,
        R.drawable.side_5, R.drawable.side_6, R.drawable.side_7, R.drawable.side_8, R.drawable.side_9)

    val fp = intArrayOf(R.drawable.fp_0, R.drawable.fp_1, R.drawable.fp_2, R.drawable.fp_3, R.drawable.fp_4,
        R.drawable.fp_5, R.drawable.fp_6, R.drawable.fp_7, R.drawable.fp_8, R.drawable.fp_9)

    val ads = intArrayOf(R.drawable.ads_0, R.drawable.ads_1, R.drawable.ads_2, R.drawable.ads_3, R.drawable.ads_4,
        R.drawable.ads_5, R.drawable.ads_6, R.drawable.ads_7, R.drawable.ads_8, R.drawable.ads_9)

    const val ANGLES = 24
    private val ids = HashMap<String, Int>()

    private fun named(name: String): Int = ids.getOrPut(name) { res.getIdentifier(name, "drawable", pack) }

    /** Operator dilihat dari sudut ke-k (0 = depan), dan lapisan bagian yang diberi warna pemain. */
    fun operator(gun: Int, k: Int) = named("op_${gun}_$k")
    fun operatorColor(gun: Int, k: Int) = named("opc_${gun}_$k")

    /** Posisi gambar orang pertama pada kanvas 960x540: kiri, atas, moncong x, moncong y. */
    val fpMeta = arrayOf(
        intArrayOf(532, 317, 559, 351), intArrayOf(532, 334, 555, 360), intArrayOf(515, 307, 579, 364), intArrayOf(531, 294, 575, 355), intArrayOf(493, 307, 546, 343), intArrayOf(493, 330, 543, 348), intArrayOf(508, 350, 536, 357), intArrayOf(466, 347, 546, 356), intArrayOf(505, 334, 521, 340), intArrayOf(484, 275, 564, 351)
    )
    val adsMeta = arrayOf(
        intArrayOf(384, 226, 480, 346), intArrayOf(381, 226, 480, 340), intArrayOf(381, 163, 480, 372), intArrayOf(376, 163, 480, 374), intArrayOf(337, 203, 480, 355), intArrayOf(323, 203, 480, 339), intArrayOf(321, 206, 480, 325), intArrayOf(306, 206, 480, 331), intArrayOf(119, 0, 480, 455), intArrayOf(381, 147, 480, 388)
    )
}
