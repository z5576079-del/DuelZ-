package com.lightwars.ar

import android.content.Context
import android.content.SharedPreferences

/** Penyimpanan lokal: profil, koin, senjata, statistik, pengaturan. */
class Store(ctx: Context) {
    private val p: SharedPreferences = ctx.getSharedPreferences("duelz", Context.MODE_PRIVATE)

    private fun int(k: String, d: Int = 0) = p.getInt(k, d)
    private fun put(k: String, v: Int) = p.edit().putInt(k, v).apply()
    private fun flag(k: String, d: Boolean) = p.getBoolean(k, d)
    private fun setFlag(k: String, v: Boolean) = p.edit().putBoolean(k, v).apply()

    /** Beli rompi 20 koin tiap perang. */
    var vest: Boolean
        get() = flag("vest", false)
        set(v) = setFlag("vest", v)
    var score: Int
        get() = int("score", 1)
        set(v) = put("score", v)

    fun skin(gun: Int): Int = int("skin$gun")
    fun setSkin(gun: Int, skin: Int) = put("skin$gun", skin)
    fun ownsSkin(i: Int): Boolean = Skins.of(i).price == 0 || (int("skins") and (1 shl i)) != 0

    fun buySkin(i: Int): Boolean {
        val price = Skins.of(i).price
        if (ownsSkin(i) || coins < price) return false
        coins -= price
        put("skins", int("skins") or (1 shl i))
        return true
    }
    var lastIp: String
        get() = p.getString("lastIp", "") ?: ""
        set(v) = p.edit().putString("lastIp", v).apply()
    var color: Int
        get() = int("color")
        set(v) = put("color", v)

    var sound: Boolean
        get() = flag("sound", true)
        set(v) = setFlag("sound", v)
    var vibrate: Boolean
        get() = flag("vibrate", true)
        set(v) = setFlag("vibrate", v)
    var leftHanded: Boolean
        get() = flag("left", false)
        set(v) = setFlag("left", v)

    var coins: Int
        get() = int("coins", 200)
        set(v) = put("coins", v)
    var primary: Int
        get() = int("primary", 4)
        set(v) = put("primary", v)
    var secondary: Int
        get() = int("secondary", 0)
        set(v) = put("secondary", v)

    fun owns(i: Int): Boolean = Guns.of(i).price == 0 || (int("owned") and (1 shl i)) != 0

    fun buy(i: Int): Boolean {
        val price = Guns.of(i).price
        if (owns(i) || coins < price) return false
        coins -= price
        put("owned", int("owned") or (1 shl i))
        return true
    }

    val matches get() = int("matches")
    val wins get() = int("wins")
    val kills get() = int("kills")
    val deaths get() = int("deaths")
    val xp get() = int("xp")
    val level get() = 1 + xp / 200
    val levelProgress get() = (xp % 200) / 200f

    /** Mengembalikan koin yang didapat. */
    fun record(won: Boolean, k: Int, d: Int): Int {
        val earned = 30 + k * 15 + (if (won) 60 else 0)
        coins += earned
        put("matches", matches + 1)
        if (won) put("wins", wins + 1)
        put("kills", kills + k)
        put("deaths", deaths + d)
        put("xp", xp + 20 + k * 10 + (if (won) 50 else 0))
        return earned
    }
}
