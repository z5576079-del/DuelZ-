package com.lightwars.ar

const val PISTOL = 0
const val SMG = 1
const val RIFLE = 2
const val SHOTGUN = 3
const val SNIPER = 4
const val HEAVY = 5

val CATEGORY = arrayOf("Pistol", "SMG", "Senapan", "Shotgun", "Penembak jitu", "Berat")

/** cone = lebar sasaran dalam derajat; makin besar makin mudah kena. */
class Gun(
    val name: String, val cat: Int, val dmg: Int, val cd: Float, val mag: Int,
    val reload: Float, val cone: Float, val auto: Boolean, val price: Int
) {
    val secondaryOk: Boolean get() = cat == PISTOL || cat == SMG
}

object Guns {
    val all = listOf(
        Gun("Cobra", PISTOL, 18, 0.30f, 12, 1.1f, 7f, false, 0),
        Gun("Kalajengking", PISTOL, 34, 0.55f, 7, 1.4f, 6f, false, 350),
        Gun("Tawon", SMG, 9, 0.09f, 30, 1.6f, 8f, true, 0),
        Gun("Belalang", SMG, 11, 0.10f, 36, 1.8f, 7.5f, true, 500),
        Gun("Komodo", RIFLE, 15, 0.13f, 30, 2.0f, 6f, true, 0),
        Gun("Garuda", RIFLE, 24, 0.20f, 22, 2.1f, 5f, true, 900),
        Gun("Banteng", SHOTGUN, 55, 0.85f, 6, 2.4f, 13f, false, 450),
        Gun("Badak", SHOTGUN, 40, 0.38f, 8, 2.8f, 12f, false, 1100),
        Gun("Rajawali", SNIPER, 85, 1.40f, 4, 2.6f, 2.5f, false, 800),
        Gun("Gajah", HEAVY, 70, 1.60f, 2, 3.2f, 16f, false, 1800)
    )

    fun of(i: Int): Gun = all[i.coerceIn(0, all.size - 1)]
}

object Rules {
    const val HP = 100
    const val ARMOR = 50
    const val RESPAWN = 4f
    const val NADE_DMG = 45
    const val NADE_CD = 14f
    const val NADE_FUSE = 1.6f
    const val NADE_CONE = 24f
    const val SHIELD_TIME = 1.8f
    const val SHIELD_CD = 9f
    const val FFA = 0
    const val TEAM = 1
    val DURATIONS = intArrayOf(120, 180, 300)
}

class Player(val id: Int) {
    var name = "Pemain"
    var color = 0
    var slot = 0
    var ready = false
    var marked = false
    var ping = 0
    var gun = 0
    var connected = true

    var hp = Rules.HP
    var armor = 0
    var alive = true
    var kills = 0
    var deaths = 0
    var respawnT = 0f
    var shieldT = 0f
    var nextShot = 0f
    var nextNade = 0f
    var nextShield = 0f
}
