package com.lightwars.ar

import java.util.Locale
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class Phase { MENU, CONNECTING, CALIBRATE, PLAYING, ROUND_END, OVER }
enum class Mode { BOT, HOST, CLIENT }

data class HudState(
    val phase: Phase,
    val myHp: Int,
    val oppHp: Int,
    val myScore: Int,
    val oppScore: Int,
    val msg: String,
    val calibrated: Boolean
)

interface GameUi {
    fun onHud(s: HudState)
    fun onSfx(kind: Int)
}

class Beam(val a: FloatArray, val b: FloatArray, val mine: Boolean) {
    var life = LIFE

    companion object {
        const val LIFE = 0.2f
    }
}

/**
 * Seluruh logika duel. Semua fungsi (kecuali yang ditandai) dipanggil dari thread GL.
 * Koordinat "shared" = koordinat bersama kedua pemain, berasal dari titik & arah kalibrasi.
 */
class Game(private val ui: GameUi) {
    companion object {
        const val PORT = 8765
        const val FACE_DIST = 4f
        const val MAX_HP = 100
        const val DAMAGE = 10
        const val WIN_SCORE = 3
        const val COOLDOWN = 0.28f
        const val HIT_RADIUS = 0.38f
        const val RANGE = 40f
        const val SFX_SHOOT = 0
        const val SFX_HIT_ME = 1
        const val SFX_HIT_OPP = 2
        private const val CAL_MSG =
            "Berdiri di titik yang SAMA dengan lawan, hadap arah yang SAMA, lalu ketuk KALIBRASI bersamaan."
    }

    val inbox = ConcurrentLinkedQueue<String>()

    @Volatile var firing = false
    @Volatile var sensorMode = false
    @Volatile var phase = Phase.MENU
        private set
    var calibrateRequested = false

    val beams = ArrayList<Beam>()
    val oppWorld = FloatArray(3)

    private var mode = Mode.BOT
    private var net: NetSession? = null
    private var myHp = MAX_HP
    private var oppHp = MAX_HP
    private var myScore = 0
    private var oppScore = 0
    private var msg = ""
    private var calibrated = false
    private var oppReady = false
    private var tracking = true
    private var oppSensor = false
    private val facing: Boolean get() = sensorMode || oppSensor

    private var ox = 0f
    private var oy = 0f
    private var oz = 0f
    private var cs = 1f
    private var sn = 0f

    private var oppSeen = false
    private var oppSnap = false
    private val oppShared = FloatArray(3)

    private var cooldown = 0f
    private var roundTimer = 0f
    private var posTimer = 0f
    private var botT = 0f
    private var botCd = 1.5f
    private var lastHudKey = ""

    // ---------- perintah dari UI (dijalankan di thread GL lewat queueEvent) ----------

    fun startBot() {
        resetAll()
        mode = Mode.BOT
        phase = Phase.CALIBRATE
        msg = "Mode latihan. Arahkan HP ke depan lalu ketuk KALIBRASI untuk memulai."
    }

    fun startHost() {
        resetAll()
        mode = Mode.HOST
        phase = Phase.CONNECTING
        msg = "Menunggu lawan bergabung.\nAlamat kamu: ${NetUtil.localIp()}:$PORT"
        val n = NetSession(inbox)
        net = n
        n.host(PORT)
    }

    fun startJoin(ip: String) {
        resetAll()
        mode = Mode.CLIENT
        phase = Phase.CONNECTING
        msg = "Menghubungkan ke ${ip.trim()} ..."
        val n = NetSession(inbox)
        net = n
        n.join(ip.trim(), PORT)
    }

    fun toMenu(reason: String = "") {
        resetAll()
        phase = Phase.MENU
        msg = reason
    }

    fun shutdown() {
        net?.close()
    }

    private fun resetAll() {
        net?.close()
        net = null
        inbox.clear()
        beams.clear()
        myHp = MAX_HP
        oppHp = MAX_HP
        myScore = 0
        oppScore = 0
        calibrated = false
        oppReady = false
        oppSensor = false
        oppSeen = false
        oppSnap = false
        calibrateRequested = false
        cooldown = 0f
        roundTimer = 0f
        posTimer = 0f
        botT = 0f
        botCd = 1.5f
        firing = false
        msg = ""
        lastHudKey = ""
    }

    fun showOpponent(): Boolean = oppSeen && (phase == Phase.PLAYING || phase == Phase.ROUND_END)

    fun oppHpFraction(): Float = oppHp.toFloat() / MAX_HP

    // ---------- koordinat ----------

    private fun toShared(p: FloatArray): FloatArray {
        val x = p[0] - ox
        val z = p[2] - oz
        return floatArrayOf(cs * x - sn * z, p[1] - oy, sn * x + cs * z)
    }

    private fun toWorld(q: FloatArray): FloatArray {
        return floatArrayOf(cs * q[0] + sn * q[2] + ox, q[1] + oy, -sn * q[0] + cs * q[2] + oz)
    }

    private fun f(v: Float): String = String.format(Locale.US, "%.3f", v)

    // ---------- loop utama ----------

    fun update(
        dt: Float,
        cp: FloatArray,
        fwd: FloatArray,
        right: FloatArray,
        up: FloatArray,
        isTracking: Boolean
    ) {
        tracking = isTracking
        while (true) {
            val line = inbox.poll() ?: break
            try {
                handle(line)
            } catch (e: Exception) {
                // pesan rusak diabaikan
            }
        }

        when (phase) {
            Phase.CALIBRATE -> if (calibrateRequested) {
                calibrateRequested = false
                doCalibrate(cp, fwd)
            }
            Phase.PLAYING -> playing(dt, cp, fwd, right, up)
            Phase.ROUND_END -> {
                updateOpp(dt)
                roundTimer -= dt
                if (roundTimer <= 0f) {
                    if (myScore >= WIN_SCORE || oppScore >= WIN_SCORE) {
                        phase = Phase.OVER
                        msg = if (myScore > oppScore) "KAMU MENANG!  $myScore : $oppScore" else "KAMU KALAH  $myScore : $oppScore"
                    } else {
                        myHp = MAX_HP
                        oppHp = MAX_HP
                        phase = Phase.PLAYING
                        msg = ""
                    }
                }
            }
            else -> {}
        }

        val it = beams.iterator()
        while (it.hasNext()) {
            val b = it.next()
            b.life -= dt
            if (b.life <= 0f) it.remove()
        }
        pushHud()
    }

    private fun doCalibrate(cp: FloatArray, fwd: FloatArray) {
        if (!tracking) {
            msg = "Kamera belum melacak. Gerakkan HP perlahan memindai ruangan dulu."
            return
        }
        val n = hypot(fwd[0], fwd[2])
        if (n < 0.3f) {
            msg = "Arahkan HP lurus ke depan (jangan ke atas/bawah), lalu coba lagi."
            return
        }
        ox = cp[0]
        oy = cp[1]
        oz = cp[2]
        sn = fwd[0] / n
        cs = fwd[2] / n
        calibrated = true
        net?.send("READY")
        if (mode == Mode.BOT || oppReady) {
            startPlay()
        } else {
            msg = "Menunggu lawan kalibrasi ..."
        }
    }

    private fun startPlay() {
        phase = Phase.PLAYING
        myHp = MAX_HP
        oppHp = MAX_HP
        oppSeen = false
        if (mode != Mode.BOT && facing) {
            oppShared[0] = 0f
            oppShared[1] = 0f
            oppShared[2] = FACE_DIST
            oppSeen = true
            oppSnap = true
        }
        msg = ""
    }

    private fun playing(dt: Float, cp: FloatArray, fwd: FloatArray, right: FloatArray, up: FloatArray) {
        cooldown -= dt
        if (mode != Mode.BOT) {
            posTimer -= dt
            if (posTimer <= 0f && tracking && !facing) {
                posTimer = 0.05f
                val s = toShared(cp)
                net?.send("POS ${f(s[0])} ${f(s[1])} ${f(s[2])}")
            }
        } else {
            botStep(dt, cp)
        }
        updateOpp(dt)
        if (firing && cooldown <= 0f && tracking) fire(cp, fwd, right, up)
    }

    private fun updateOpp(dt: Float) {
        if (!oppSeen) return
        val t = toWorld(oppShared)
        if (oppSnap) {
            for (i in 0..2) oppWorld[i] = t[i]
            oppSnap = false
        } else {
            val k = min(1f, dt * 12f)
            for (i in 0..2) oppWorld[i] += (t[i] - oppWorld[i]) * k
        }
    }

    private fun fire(cp: FloatArray, fwd: FloatArray, right: FloatArray, up: FloatArray) {
        cooldown = COOLDOWN
        val start = floatArrayOf(
            cp[0] + right[0] * 0.10f - up[0] * 0.12f + fwd[0] * 0.25f,
            cp[1] + right[1] * 0.10f - up[1] * 0.12f + fwd[1] * 0.25f,
            cp[2] + right[2] * 0.10f - up[2] * 0.12f + fwd[2] * 0.25f
        )
        var tEnd = 15f
        var hit = false
        if (oppSeen) {
            val cx = oppWorld[0] - cp[0]
            val cy = oppWorld[1] - 0.2f - cp[1]
            val cz = oppWorld[2] - cp[2]
            val tca = cx * fwd[0] + cy * fwd[1] + cz * fwd[2]
            if (tca > 0f && tca < RANGE) {
                val d2 = cx * cx + cy * cy + cz * cz - tca * tca
                val rad = if (facing) 0.55f else HIT_RADIUS
                if (d2 < rad * rad) {
                    hit = true
                    tEnd = tca
                }
            }
        }
        val end = floatArrayOf(cp[0] + fwd[0] * tEnd, cp[1] + fwd[1] * tEnd, cp[2] + fwd[2] * tEnd)
        beams.add(Beam(start, end, true))
        ui.onSfx(SFX_SHOOT)

        if (mode != Mode.BOT) {
            val a = toShared(start)
            val b = toShared(end)
            net?.send("SHOT ${f(a[0])} ${f(a[1])} ${f(a[2])} ${f(b[0])} ${f(b[1])} ${f(b[2])}")
        }
        if (hit) {
            oppHp = max(0, oppHp - DAMAGE)
            ui.onSfx(SFX_HIT_OPP)
            if (mode == Mode.BOT) {
                if (oppHp == 0) {
                    myScore++
                    endRound("Kena telak! Poin untukmu.")
                }
            } else {
                net?.send("HIT $DAMAGE")
            }
        }
    }

    private fun botStep(dt: Float, cp: FloatArray) {
        botT += dt
        val ang = botT * 0.45f
        val r = 3.0f + 0.8f * sin(botT * 0.7f)
        oppShared[0] = r * sin(ang)
        oppShared[2] = r * cos(ang)
        oppShared[1] = 0.1f + 0.4f * sin(botT * 1.1f)
        if (!oppSeen) {
            oppSeen = true
            oppSnap = true
        }
        botCd -= dt
        if (botCd <= 0f) {
            botCd = 1.1f + Random.nextFloat() * 1.2f
            val hit = Random.nextFloat() < 0.4f
            val a = oppWorld.copyOf()
            val b = floatArrayOf(cp[0], cp[1] - 0.2f, cp[2])
            if (!hit) {
                b[0] += (Random.nextFloat() - 0.5f) * 2.5f
                b[1] += (Random.nextFloat() - 0.5f) * 1.5f
                b[2] += (Random.nextFloat() - 0.5f) * 2.5f
            }
            beams.add(Beam(a, b, false))
            if (hit) {
                myHp = max(0, myHp - 8)
                ui.onSfx(SFX_HIT_ME)
                if (myHp == 0) {
                    oppScore++
                    endRound("Kamu kena! Bot dapat poin.")
                }
            }
        }
    }

    private fun calMsg(): String =
        if (facing) "Berdiri BERHADAPAN dengan lawan (sekitar 4 meter), hadap lawan, lalu ketuk KALIBRASI bersamaan."
        else CAL_MSG

    /** Ubah koordinat bersama milik lawan ke kerangka kita saat kedua pemain berhadapan. */
    private fun mirror(v: FloatArray): FloatArray = floatArrayOf(-v[0], v[1], FACE_DIST - v[2])

    private fun endRound(text: String) {
        phase = Phase.ROUND_END
        roundTimer = 3f
        msg = text
    }

    // ---------- pesan jaringan ----------

    private fun handle(line: String) {
        val p = line.split(' ')
        when (p[0]) {
            "#CONNECTED" -> if (phase == Phase.CONNECTING) {
                phase = Phase.CALIBRATE
                msg = calMsg()
                net?.send(if (sensorMode) "HELLO S" else "HELLO A")
            }
            "HELLO" -> {
                oppSensor = p.size >= 2 && p[1] == "S"
                if (phase == Phase.CALIBRATE && !calibrated) msg = calMsg()
            }
            "#DISCONNECTED" -> if (phase != Phase.MENU && phase != Phase.OVER) {
                toMenu("Koneksi dengan lawan terputus.")
            }
            "#ERROR" -> if (phase != Phase.MENU) {
                toMenu(line.removePrefix("#ERROR").trim())
            }
            "READY" -> {
                oppReady = true
                if (calibrated && phase == Phase.CALIBRATE) startPlay()
            }
            "POS" -> if (p.size >= 4 && calibrated && !facing) {
                oppShared[0] = p[1].toFloat()
                oppShared[1] = p[2].toFloat()
                oppShared[2] = p[3].toFloat()
                if (!oppSeen) {
                    oppSeen = true
                    oppSnap = true
                }
            }
            "SHOT" -> if (p.size >= 7 && calibrated && (phase == Phase.PLAYING || phase == Phase.ROUND_END)) {
                var qa = floatArrayOf(p[1].toFloat(), p[2].toFloat(), p[3].toFloat())
                var qb = floatArrayOf(p[4].toFloat(), p[5].toFloat(), p[6].toFloat())
                if (facing) {
                    qa = mirror(qa)
                    qb = mirror(qb)
                }
                val a = toWorld(qa)
                val b = toWorld(qb)
                beams.add(Beam(a, b, false))
            }
            "HIT" -> if (p.size >= 2 && phase == Phase.PLAYING) {
                val d = p[1].toInt().coerceIn(0, 50)
                myHp = max(0, myHp - d)
                ui.onSfx(SFX_HIT_ME)
                net?.send("HP $myHp")
                if (myHp == 0) {
                    net?.send("DEAD")
                    oppScore++
                    endRound("Kamu kena! Lawan dapat poin.")
                }
            }
            "HP" -> if (p.size >= 2 && phase == Phase.PLAYING) {
                oppHp = p[1].toInt().coerceIn(0, MAX_HP)
            }
            "DEAD" -> if (phase != Phase.OVER) {
                myScore++
                oppHp = 0
                if (phase == Phase.PLAYING) endRound("Kena telak! Poin untukmu.")
            }
            else -> {}
        }
    }

    private fun pushHud() {
        val shown = if (!tracking && (phase == Phase.PLAYING || phase == Phase.CALIBRATE)) {
            "Gerakkan HP perlahan untuk memindai ruangan ..."
        } else msg
        val key = "$phase|$myHp|$oppHp|$myScore|$oppScore|$calibrated|$shown"
        if (key != lastHudKey) {
            lastHudKey = key
            ui.onHud(HudState(phase, myHp, oppHp, myScore, oppScore, shown, calibrated))
        }
    }
}
