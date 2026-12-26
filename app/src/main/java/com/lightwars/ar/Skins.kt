package com.lightwars.ar

const val FX_NONE = 0
const val FX_NEON = 1
const val FX_EMBER = 2
const val FX_VENOM = 3
const val FX_GOLD = 4
const val FX_GALAXY = 5
const val FX_STORM = 6

/** colors = gradasi warna senjata; fx = paket efek tembakan. */
class Skin(val name: String, val price: Int, val colors: IntArray, val fx: Int, val about: String)

object Skins {
    private fun c(vararg v: Long) = IntArray(v.size) { v[it].toInt() }

    val all = listOf(
        Skin("Standar", 0, c(), FX_NONE, "Warna asli senjata."),
        Skin("Gurun", 100, c(0xFFD9B57A, 0xFFB8935C), FX_NONE, "Cat warna pasir. Tanpa efek tambahan."),
        Skin("Rimba", 150, c(0xFF5E7A3A, 0xFF2F4022, 0xFF8A7B4A, 0xFF3D5229), FX_NONE, "Loreng hutan. Tanpa efek tambahan."),
        Skin("Salju", 250, c(0xFFF2F6FA, 0xFFAFC2D6, 0xFFFFFFFF), FX_NONE, "Putih kutub. Tanpa efek tambahan."),
        Skin("Neon", 500, c(0xFF00F0FF, 0xFF1B5CFF, 0xFF00F0FF), FX_NEON, "Kilatan dan jejak peluru biru neon."),
        Skin("Magma", 900, c(0xFFFFD23A, 0xFFFF5A14, 0xFF7A0C00, 0xFFFF5A14), FX_EMBER, "Semburan api, bara beterbangan, selongsong membara."),
        Skin("Racun", 1200, c(0xFFC6FF3D, 0xFF1F9E4A, 0xFF0B3D2A, 0xFFC6FF3D), FX_VENOM, "Peluru plasma hijau dan gelembung racun."),
        Skin("Naga Emas", 2000, c(0xFFFFF3B0, 0xFFFFB81F, 0xFF9A5B00, 0xFFFFD75E, 0xFFFFFBE0), FX_GOLD, "Ledakan bintang emas, hujan percikan, cincin kejut, selongsong emas."),
        Skin("Galaksi", 2800, c(0xFF2A1466, 0xFF8B3DFF, 0xFFFF4FD8, 0xFF39C6FF, 0xFF2A1466), FX_GALAXY, "Jejak kembar, pusaran bintang, gelombang ruang ungu."),
        Skin("Petir", 3500, c(0xFFFFFFFF, 0xFF6FD8FF, 0xFF2350FF, 0xFFB7F0FF, 0xFFFFFFFF), FX_STORM, "Sambaran petir ke sasaran, layar berkilat, listrik menjalar di senjata.")
    )

    fun of(i: Int): Skin = all[i.coerceIn(0, all.size - 1)]
}
