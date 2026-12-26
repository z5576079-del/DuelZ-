package com.lightwars.ar

const val PISTOL = 0
const val SMG = 1
const val RIFLE = 2
const val SHOTGUN = 3
const val SNIPER = 4
const val HEAVY = 5

val CATEGORY = arrayOf("Pistol", "SMG", "Senapan serbu", "Shotgun", "Penembak jitu", "Senapan mesin")

/** cone = lebar sasaran dalam derajat; makin besar makin mudah kena. */
class Gun(
    val name: String, val cat: Int, val dmg: Int, val cd: Float, val mag: Int,
    val reload: Float, val cone: Float, val auto: Boolean, val price: Int
) {
    val secondaryOk: Boolean get() = cat == PISTOL || cat == SMG
}

object Guns {
    val all = listOf(
        Gun("M9", PISTOL, 18, 0.30f, 12, 1.1f, 7f, false, 0),
        Gun("Revolver .44", PISTOL, 34, 0.55f, 7, 1.4f, 6f, false, 350),
        Gun("MP5", SMG, 9, 0.09f, 30, 1.6f, 8f, true, 0),
        Gun("MP7", SMG, 11, 0.10f, 36, 1.8f, 7.5f, true, 500),
        Gun("M4A1", RIFLE, 15, 0.13f, 30, 2.0f, 6f, true, 0),
        Gun("AK-47", RIFLE, 24, 0.20f, 22, 2.1f, 5f, true, 900),
        Gun("M870", SHOTGUN, 55, 0.85f, 6, 2.4f, 13f, false, 450),
        Gun("M1014", SHOTGUN, 40, 0.38f, 8, 2.8f, 12f, false, 1100),
        Gun("L96", SNIPER, 85, 1.40f, 4, 2.6f, 2.5f, false, 800),
        Gun("Bullpup LMG", HEAVY, 17, 0.09f, 60, 3.6f, 7.5f, true, 1800)
    )

    fun of(i: Int): Gun = all[i.coerceIn(0, all.size - 1)]
}

object Rules {
    const val HP = 100
    const val ARMOR = 50
    const val VEST_PRICE = 20
    const val RESPAWN = 4f
    const val FFA = 0
    const val TEAM = 1
    const val DUEL = 2
    val SCORES = intArrayOf(5, 10, 15, 20, 25)
    val COLOR_NAMES = arrayOf("Jingga", "Biru", "Hijau", "Merah", "Ungu", "Kuning")
}

class Player(val id: Int) {
    var color = 0
    /** Pemain dikenali lewat warnanya. */
    val name: String get() = Rules.COLOR_NAMES[color.coerceIn(0, 5)]
    var slot = 0
    var ready = false
    var marked = false
    var ping = 0
    var gun = 0
    var vest = false

    var hp = Rules.HP
    var armor = 0
    var alive = true
    var kills = 0
    var deaths = 0
    var respawnT = 0f
    var nextShot = 0f
}
