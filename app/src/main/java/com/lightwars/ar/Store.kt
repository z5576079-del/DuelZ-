package com.lightwars.ar

import android.content.Context
import android.content.SharedPreferences

class Achievement(val key: Int, val title: String, val desc: String)

/** Penyimpanan lokal: profil, pengaturan, statistik, XP, pencapaian. */
class Store(ctx: Context) {
    private val p: SharedPreferences = ctx.getSharedPreferences("duelz", Context.MODE_PRIVATE)

    var name: String
        get() = p.getString("name", "") ?: ""
        set(v) = p.edit().putString("name", v.trim().take(12)).apply()

    var color: Int
        get() = p.getInt("color", 3)
        set(v) = p.edit().putInt("color", v).apply()

    var weapon: Int
        get() = p.getInt("weapon", 0)
        set(v) = p.edit().putInt("weapon", v).apply()

    var sens: Int
        get() = p.getInt("sens", 1)
        set(v) = p.edit().putInt("sens", v).apply()

    var sound: Boolean
        get() = p.getBoolean("sound", true)
        set(v) = p.edit().putBoolean("sound", v).apply()

    var vibrate: Boolean
        get() = p.getBoolean("vibrate", true)
        set(v) = p.edit().putBoolean("vibrate", v).apply()

    var leftHanded: Boolean
        get() = p.getBoolean("left", false)
        set(v) = p.edit().putBoolean("left", v).apply()

    var lastIp: String
        get() = p.getString("lastIp", "") ?: ""
        set(v) = p.edit().putString("lastIp", v).apply()

    var matches: Int
        get() = p.getInt("matches", 0)
        private set(v) = p.edit().putInt("matches", v).apply()
    var wins: Int
        get() = p.getInt("wins", 0)
        private set(v) = p.edit().putInt("wins", v).apply()
    var kills: Int
        get() = p.getInt("kills", 0)
        private set(v) = p.edit().putInt("kills", v).apply()
    var deaths: Int
        get() = p.getInt("deaths", 0)
        private set(v) = p.edit().putInt("deaths", v).apply()
    var bestStreak: Int
        get() = p.getInt("bestStreak", 0)
        private set(v) = p.edit().putInt("bestStreak", v).apply()
    var xp: Int
        get() = p.getInt("xp", 0)
        private set(v) = p.edit().putInt("xp", v).apply()
    private var unlocked: Int
        get() = p.getInt("unlocked", 0)
        set(v) = p.edit().putInt("unlocked", v).apply()

    fun isUnlocked(a: Achievement): Boolean = (unlocked and (1 shl a.key)) != 0

    /** Catat hasil match. Mengembalikan daftar pencapaian yang baru terbuka. */
    fun recordMatch(won: Boolean, k: Int, d: Int, streak: Int): List<Achievement> {
        matches += 1
        if (won) wins += 1
        kills += k
        deaths += d
        if (streak > bestStreak) bestStreak = streak
        xp += 10 + k * 10 + (if (won) 40 else 0)

        val fresh = ArrayList<Achievement>()
        fun check(a: Achievement, cond: Boolean) {
            if (cond && !isUnlocked(a)) {
                unlocked = unlocked or (1 shl a.key)
                fresh.add(a)
            }
        }
        check(ACH[0], kills >= 1)
        check(ACH[1], streak >= 3)
        check(ACH[2], won)
        check(ACH[3], matches >= 10)
        check(ACH[4], k >= 10)
        check(ACH[5], won && d == 0)
        return fresh
    }

    companion object {
        val ACH = listOf(
            Achievement(0, "Sinar pertama", "Kalahkan satu lawan."),
            Achievement(1, "Tiga tanpa putus", "Kalahkan 3 lawan tanpa mati."),
            Achievement(2, "Pemenang", "Menangkan satu match."),
            Achievement(3, "Langganan arena", "Mainkan 10 match."),
            Achievement(4, "Sepuluh dalam satu", "Raih 10 kill dalam satu match."),
            Achievement(5, "Tak tersentuh", "Menang tanpa mati sekali pun.")
        )
        val RANKS = listOf(
            "Redup" to 0, "Pijar" to 100, "Bias" to 300,
            "Sinar" to 700, "Prisma" to 1400, "Spektrum" to 2600
        )

        fun rankIndex(xp: Int): Int {
            var idx = 0
            for ((i, r) in RANKS.withIndex()) if (xp >= r.second) idx = i
            return idx
        }

        /** Kemajuan 0..1 menuju pangkat berikutnya. */
        fun rankProgress(xp: Int): Float {
            val i = rankIndex(xp)
            if (i >= RANKS.size - 1) return 1f
            val a = RANKS[i].second
            val b = RANKS[i + 1].second
            return (xp - a).toFloat() / (b - a)
        }
    }
}
