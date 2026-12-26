package com.lightwars.ar

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache

/** Gambar hasil render (lihat tools/build_assets.py), dimuat saat dibutuhkan. */
object Art {
    private lateinit var res: Resources
    private val cache = object : LruCache<Int, Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: Int, value: Bitmap) = value.byteCount
    }

    fun init(r: Resources) {
        res = r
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

    val side = intArrayOf(R.drawable.side_0, R.drawable.side_1, R.drawable.side_2, R.drawable.side_3, R.drawable.side_4,
        R.drawable.side_5, R.drawable.side_6, R.drawable.side_7, R.drawable.side_8, R.drawable.side_9)

    val fp = intArrayOf(R.drawable.fp_0, R.drawable.fp_1, R.drawable.fp_2, R.drawable.fp_3, R.drawable.fp_4,
        R.drawable.fp_5, R.drawable.fp_6, R.drawable.fp_7, R.drawable.fp_8, R.drawable.fp_9)

    val ads = intArrayOf(R.drawable.ads_0, R.drawable.ads_1, R.drawable.ads_2, R.drawable.ads_3, R.drawable.ads_4,
        R.drawable.ads_5, R.drawable.ads_6, R.drawable.ads_7, R.drawable.ads_8, R.drawable.ads_9)

    val operator = arrayOf(
        intArrayOf(R.drawable.op_0_0, R.drawable.op_0_1, R.drawable.op_0_2, R.drawable.op_0_3, R.drawable.op_0_4, R.drawable.op_0_5, R.drawable.op_0_6, R.drawable.op_0_7, R.drawable.op_0_8, R.drawable.op_0_9),
        intArrayOf(R.drawable.op_1_0, R.drawable.op_1_1, R.drawable.op_1_2, R.drawable.op_1_3, R.drawable.op_1_4, R.drawable.op_1_5, R.drawable.op_1_6, R.drawable.op_1_7, R.drawable.op_1_8, R.drawable.op_1_9),
        intArrayOf(R.drawable.op_2_0, R.drawable.op_2_1, R.drawable.op_2_2, R.drawable.op_2_3, R.drawable.op_2_4, R.drawable.op_2_5, R.drawable.op_2_6, R.drawable.op_2_7, R.drawable.op_2_8, R.drawable.op_2_9),
        intArrayOf(R.drawable.op_3_0, R.drawable.op_3_1, R.drawable.op_3_2, R.drawable.op_3_3, R.drawable.op_3_4, R.drawable.op_3_5, R.drawable.op_3_6, R.drawable.op_3_7, R.drawable.op_3_8, R.drawable.op_3_9),
        intArrayOf(R.drawable.op_4_0, R.drawable.op_4_1, R.drawable.op_4_2, R.drawable.op_4_3, R.drawable.op_4_4, R.drawable.op_4_5, R.drawable.op_4_6, R.drawable.op_4_7, R.drawable.op_4_8, R.drawable.op_4_9),
        intArrayOf(R.drawable.op_5_0, R.drawable.op_5_1, R.drawable.op_5_2, R.drawable.op_5_3, R.drawable.op_5_4, R.drawable.op_5_5, R.drawable.op_5_6, R.drawable.op_5_7, R.drawable.op_5_8, R.drawable.op_5_9)
    )

    /** Posisi gambar orang pertama pada kanvas 960x540: kiri, atas, moncong x, moncong y. */
    val fpMeta = arrayOf(
        intArrayOf(534, 336, 559, 351), intArrayOf(534, 346, 555, 360), intArrayOf(516, 344, 579, 364), intArrayOf(532, 333, 575, 355), intArrayOf(494, 324, 546, 343),
        intArrayOf(494, 330, 543, 348), intArrayOf(508, 350, 536, 357), intArrayOf(467, 347, 546, 356), intArrayOf(505, 334, 521, 340), intArrayOf(485, 321, 564, 351)
    )
    val adsMeta = arrayOf(
        intArrayOf(312, 271, 480, 290), intArrayOf(289, 271, 480, 287), intArrayOf(297, 271, 480, 302), intArrayOf(286, 272, 480, 306), intArrayOf(264, 271, 480, 306),
        intArrayOf(251, 270, 480, 293), intArrayOf(250, 272, 480, 283), intArrayOf(262, 270, 480, 285), intArrayOf(278, 271, 480, 297), intArrayOf(300, 271, 480, 315)
    )
}
