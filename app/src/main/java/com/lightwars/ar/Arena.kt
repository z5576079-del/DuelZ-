package com.lightwars.ar

import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Balok di arena. Tembok menyerap sinar, cermin memantulkannya. */
class Rect(val x: Float, val y: Float, val w: Float, val h: Float, val mirror: Boolean)

class MapDef(
    val name: String,
    val note: String,
    val w: Float,
    val h: Float,
    val rects: List<Rect>,
    val spawns: List<FloatArray>,
    val pickups: List<FloatArray>
)

object Maps {
    private fun wall(x: Float, y: Float, w: Float, h: Float) = Rect(x, y, w, h, false)
    private fun mir(x: Float, y: Float, w: Float, h: Float) = Rect(x, y, w, h, true)
    private val spawns = listOf(
        floatArrayOf(3f, 3f), floatArrayOf(29f, 15f), floatArrayOf(29f, 3f), floatArrayOf(3f, 15f),
        floatArrayOf(16f, 2.5f), floatArrayOf(16f, 15.5f)
    )

    val all: List<MapDef> = listOf(
        MapDef(
            "Prisma", "Cermin di tengah. Pantulkan sinar ke lawan di balik tembok.", 32f, 18f,
            listOf(
                mir(13.5f, 8.4f, 5f, 1.2f), mir(15.4f, 6.5f, 1.2f, 5f),
                wall(7f, 4f, 1.5f, 1.5f), wall(23.5f, 4f, 1.5f, 1.5f),
                wall(7f, 12.5f, 1.5f, 1.5f), wall(23.5f, 12.5f, 1.5f, 1.5f)
            ),
            spawns,
            listOf(floatArrayOf(16f, 4f), floatArrayOf(16f, 14f), floatArrayOf(8f, 9f), floatArrayOf(24f, 9f))
        ),
        MapDef(
            "Kisi", "Tiang tembok dan cermin selang-seling. Banyak sudut mati.", 32f, 18f,
            buildList {
                for (i in 0 until 5) for (j in 0 until 3) {
                    val x = 5f + i * 5.5f
                    val y = 3.5f + j * 5.5f
                    add(Rect(x, y, 1.4f, 1.4f, (i + j) % 2 == 0))
                }
            },
            spawns,
            listOf(floatArrayOf(10.4f, 9.2f), floatArrayOf(21.4f, 9.2f), floatArrayOf(16f, 1.8f), floatArrayOf(16f, 16.2f))
        ),
        MapDef(
            "Lorong", "Dua cermin panjang membelah arena. Satu celah di tengah.", 32f, 18f,
            listOf(
                mir(6f, 5.2f, 8.5f, 0.9f), mir(17.5f, 5.2f, 8.5f, 0.9f),
                mir(6f, 11.9f, 8.5f, 0.9f), mir(17.5f, 11.9f, 8.5f, 0.9f),
                wall(15.2f, 7.8f, 1.6f, 2.4f)
            ),
            spawns,
            listOf(floatArrayOf(16f, 3f), floatArrayOf(16f, 15f), floatArrayOf(4.5f, 9f), floatArrayOf(27.5f, 9f))
        )
    )
}

class Pickup(val x: Float, val y: Float) {
    var type = 0        // 0 perisai, 1 kecepatan, 2 sinar tiga
    var active = true
    var respawn = 0f
}

class Player(val id: Int) {
    var weapon = 0
    var lives = 0
    var name = "Pemain"
    var color = 0
    var slot = 0
    var ready = false
    var ping = 0
    var connected = true

    var x = 0f
    var y = 0f
    var angle = 0f
    var hp = 100
    var alive = false
    var shield = false
    var speedT = 0f
    var tripleT = 0f
    var spawnShield = 0f
    var respawnT = 0f
    var fireCd = 0f
    var score = 0
    var deaths = 0
    var streak = 0
    var bestStreak = 0

    // input dari pemain
    var mx = 0f
    var my = 0f
    var aim = 0f
    var firing = false

    // untuk tampilan klien (penghalusan)
    var tx = 0f
    var ty = 0f
    var tAngle = 0f
    var shownX = 0f
    var shownY = 0f
    var shownAngle = 0f
    var seen = false
}

class Weapon(
    val name: String, val desc: String, val dmg: Int, val cd: Float,
    val range: Float, val bounces: Int, val spread: FloatArray,
    // mode kamera: damage, toleransi bidik (bagian dari tinggi gambar), isi magasin
    val camDmg: Int, val camTol: Float, val mag: Int
)

object Weapons {
    val all = listOf(
        Weapon("Prisma", "Seimbang, pantul 3 kali.", 34, 0.55f, 45f, 3, floatArrayOf(0f), 25, 0.02f, 12),
        Weapon("Sebar", "Lima sinar, mematikan dari dekat.", 20, 0.9f, 9f, 1, floatArrayOf(-0.14f, -0.07f, 0f, 0.07f, 0.14f), 34, 0.09f, 5),
        Weapon("Tombak", "Sakit dan jauh, tapi lambat.", 70, 1.35f, 60f, 1, floatArrayOf(0f), 60, 0.004f, 4)
    )

    fun of(i: Int): Weapon = all[i.coerceIn(0, all.size - 1)]
}

class BeamFx(val owner: Int, val pts: FloatArray) {
    var life = LIFE

    companion object {
        const val LIFE = 0.22f
    }
}

object Rules {
    const val RADIUS = 0.6f
    const val SPEED = 6.2f
    const val BOOST = 1.45f
    const val MAX_HP = 100
    const val DAMAGE = 34
    const val FIRE_CD = 0.55f
    const val RESPAWN = 2.5f
    const val SPAWN_SHIELD = 1.6f
    const val BEAM_RANGE = 45f
    const val MAX_BOUNCE = 3
    const val PICKUP_RESPAWN = 14f
    const val BOOST_TIME = 8f
    const val TRIPLE_TIME = 9f
    const val MODE_FFA = 0
    const val MODE_TEAM = 1
    const val MODE_LAST = 2
}

fun f2(v: Float): String = String.format(Locale.US, "%.2f", v)

/**
 * Simulasi arena. Host menjalankan step(); klien hanya menerapkan snapshot dari host.
 * Peristiwa (sinar, kena, mati, ambil item) dikeluarkan sebagai teks di `events`.
 */
class Sim(val map: MapDef, val mode: Int, val limit: Int, val usePickups: Boolean) {
    val players = LinkedHashMap<Int, Player>()
    val pickups = ArrayList<Pickup>()
    val events = ArrayList<String>()
    var time = 0f
    var over = false
    var winnerLabel = ""
    var respawnTime = Rules.RESPAWN

    init {
        for (p in map.pickups) {
            val pk = Pickup(p[0], p[1])
            pk.type = Random.nextInt(3)
            pk.active = usePickups
            pickups.add(pk)
        }
    }

    fun team(p: Player): Int = if (mode == Rules.MODE_TEAM) p.slot % 2 else p.id

    fun teamScore(t: Int): Int {
        var s = 0
        for (p in players.values) if (team(p) == t) s += p.score
        return s
    }

    fun addPlayer(p: Player) {
        players[p.id] = p
        p.lives = if (mode == Rules.MODE_LAST) limit else 0
        spawn(p)
        p.hp = Rules.MAX_HP
    }

    // ---------------------------------------------------------------- spawn

    private fun spawn(p: Player) {
        var best = map.spawns[0]
        var bestD = -1f
        for (s in map.spawns) {
            var near = 1e9f
            for (o in players.values) {
                if (o === p || !o.alive) continue
                near = min(near, hypot(o.x - s[0], o.y - s[1]))
            }
            if (players.size <= 1) near = Random.nextFloat() * 10f
            if (near > bestD) {
                bestD = near
                best = s
            }
        }
        p.x = best[0]
        p.y = best[1]
        p.tx = p.x
        p.ty = p.y
        p.shownX = p.x
        p.shownY = p.y
        p.angle = atan2(map.h / 2f - p.y, map.w / 2f - p.x)
        p.aim = p.angle
        p.tAngle = p.angle
        p.shownAngle = p.angle
        p.hp = Rules.MAX_HP
        p.alive = true
        p.shield = false
        p.speedT = 0f
        p.tripleT = 0f
        p.spawnShield = Rules.SPAWN_SHIELD
        p.fireCd = 0.4f
    }

    // ---------------------------------------------------------------- langkah waktu (host)

    fun step(dt: Float) {
        if (over) return
        time += dt
        for (p in players.values) {
            if (!p.connected) continue
            if (!p.alive) {
                if (mode == Rules.MODE_LAST && p.lives <= 0) continue
                p.respawnT -= dt
                if (p.respawnT <= 0f) {
                    spawn(p)
                    events.add("R ${p.id} ${f2(p.x)} ${f2(p.y)}")
                }
                continue
            }
            p.speedT = max(0f, p.speedT - dt)
            p.tripleT = max(0f, p.tripleT - dt)
            p.spawnShield = max(0f, p.spawnShield - dt)
            p.fireCd -= dt

            val len = hypot(p.mx, p.my)
            val sp = Rules.SPEED * (if (p.speedT > 0f) Rules.BOOST else 1f)
            if (len > 0.05f) {
                val k = min(1f, len) / len
                p.x += p.mx * k * sp * dt
                p.y += p.my * k * sp * dt
            }
            collide(p)
            p.angle = p.aim

            if (p.firing && p.fireCd <= 0f) fire(p)

            for ((i, pk) in pickups.withIndex()) {
                if (pk.active && hypot(pk.x - p.x, pk.y - p.y) < 1.1f) {
                    pk.active = false
                    pk.respawn = Rules.PICKUP_RESPAWN
                    when (pk.type) {
                        0 -> p.shield = true
                        1 -> p.speedT = Rules.BOOST_TIME
                        else -> p.tripleT = Rules.TRIPLE_TIME
                    }
                    events.add("U $i ${p.id} ${pk.type}")
                }
            }
        }
        if (mode == Rules.MODE_LAST && !over) checkWin()
        if (usePickups) {
            for (pk in pickups) {
                if (!pk.active) {
                    pk.respawn -= dt
                    if (pk.respawn <= 0f) {
                        pk.active = true
                        pk.type = Random.nextInt(3)
                    }
                }
            }
        }
    }

    private fun collide(p: Player) {
        val r = Rules.RADIUS
        p.x = p.x.coerceIn(r, map.w - r)
        p.y = p.y.coerceIn(r, map.h - r)
        for (rc in map.rects) {
            val cx = p.x.coerceIn(rc.x, rc.x + rc.w)
            val cy = p.y.coerceIn(rc.y, rc.y + rc.h)
            var dx = p.x - cx
            var dy = p.y - cy
            val d = hypot(dx, dy)
            if (d < r) {
                if (d > 1e-4f) {
                    p.x = cx + dx / d * r
                    p.y = cy + dy / d * r
                } else {
                    // pusat ada di dalam balok: dorong keluar lewat sisi terdekat
                    val l = p.x - rc.x
                    val rr = rc.x + rc.w - p.x
                    val t = p.y - rc.y
                    val b = rc.y + rc.h - p.y
                    val m = min(min(l, rr), min(t, b))
                    dx = 0f
                    dy = 0f
                    if (m == l) p.x = rc.x - r else if (m == rr) p.x = rc.x + rc.w + r
                    else if (m == t) p.y = rc.y - r else p.y = rc.y + rc.h + r
                }
            }
        }
    }

    // ---------------------------------------------------------------- tembak

    /** Tembakan mode kamera. Penembak menentukan siapa yang kena; host yang menghitung. */
    fun cameraShot(p: Player, targetId: Int, part: Int) {
        if (over || !p.alive || p.fireCd > 0.2f) return
        val wp = Weapons.of(p.weapon)
        p.fireCd = wp.cd
        events.add("C ${p.id} $targetId $part")
        val v = players[targetId] ?: return
        if (part == 0 || !v.alive || !v.connected || team(v) == team(p)) return
        val dmg = when (part) {
            2 -> wp.camDmg * 8 / 5
            3 -> wp.camDmg / 3
            else -> wp.camDmg
        }
        damage(v, p, dmg)
    }

    fun raiseShield(p: Player) {
        if (p.alive) p.shield = true
    }

    private fun fire(p: Player) {
        val wp = Weapons.of(p.weapon)
        p.fireCd = wp.cd
        val ox = p.x + cos(p.angle) * (Rules.RADIUS + 0.1f)
        val oy = p.y + sin(p.angle) * (Rules.RADIUS + 0.1f)
        val fan = if (p.tripleT > 0f) floatArrayOf(-0.22f, 0f, 0.22f) else floatArrayOf(0f)
        for (f in fan) for (off in wp.spread) cast(p, ox, oy, p.angle + f + off, wp)
    }

    private fun cast(owner: Player, sx: Float, sy: Float, ang: Float, wp: Weapon) {
        var ox = sx
        var oy = sy
        var dx = cos(ang)
        var dy = sin(ang)
        var remaining = wp.range
        val pts = ArrayList<Float>()
        pts.add(ox)
        pts.add(oy)
        var bounces = 0
        while (remaining > 0.01f) {
            var bestT = remaining
            var nx = 0f
            var ny = 0f
            var kind = 0 // 0 habis jarak, 1 tembok, 2 cermin, 3 pemain
            var victim: Player? = null

            // batas arena (menyerap)
            val tx = if (dx > 1e-6f) (map.w - ox) / dx else if (dx < -1e-6f) (0f - ox) / dx else 1e9f
            val ty = if (dy > 1e-6f) (map.h - oy) / dy else if (dy < -1e-6f) (0f - oy) / dy else 1e9f
            val tb = min(tx, ty)
            if (tb < bestT) {
                bestT = tb
                kind = 1
            }
            for (rc in map.rects) {
                val h = rayRect(ox, oy, dx, dy, rc) ?: continue
                if (h[0] < bestT) {
                    bestT = h[0]
                    nx = h[1]
                    ny = h[2]
                    kind = if (rc.mirror) 2 else 1
                }
            }
            for (o in players.values) {
                if (o === owner || !o.alive || team(o) == team(owner)) continue
                val t = rayCircle(ox, oy, dx, dy, o.x, o.y, Rules.RADIUS)
                if (t >= 0f && t < bestT) {
                    bestT = t
                    kind = 3
                    victim = o
                }
            }
            val hx = ox + dx * bestT
            val hy = oy + dy * bestT
            pts.add(hx)
            pts.add(hy)
            remaining -= bestT
            if (kind == 3 && victim != null) {
                damage(victim, owner, wp.dmg)
                break
            }
            if (kind == 2 && bounces < wp.bounces) {
                val dot = dx * nx + dy * ny
                dx -= 2f * dot * nx
                dy -= 2f * dot * ny
                ox = hx + nx * 0.02f
                oy = hy + ny * 0.02f
                bounces++
            } else {
                break
            }
        }
        val sb = StringBuilder("B ${owner.id}")
        for (v in pts) sb.append(' ').append(f2(v))
        events.add(sb.toString())
    }

    private fun rayRect(ox: Float, oy: Float, dx: Float, dy: Float, r: Rect): FloatArray? {
        var tmin = -1e9f
        var tmax = 1e9f
        var nx = 0f
        var ny = 0f
        if (abs(dx) < 1e-7f) {
            if (ox < r.x || ox > r.x + r.w) return null
        } else {
            val t1 = (r.x - ox) / dx
            val t2 = (r.x + r.w - ox) / dx
            val a = min(t1, t2)
            val b = max(t1, t2)
            if (a > tmin) {
                tmin = a
                nx = if (dx > 0f) -1f else 1f
                ny = 0f
            }
            tmax = min(tmax, b)
        }
        if (abs(dy) < 1e-7f) {
            if (oy < r.y || oy > r.y + r.h) return null
        } else {
            val t1 = (r.y - oy) / dy
            val t2 = (r.y + r.h - oy) / dy
            val a = min(t1, t2)
            val b = max(t1, t2)
            if (a > tmin) {
                tmin = a
                nx = 0f
                ny = if (dy > 0f) -1f else 1f
            }
            tmax = min(tmax, b)
        }
        if (tmax < tmin || tmin < 1e-4f) return null
        return floatArrayOf(tmin, nx, ny)
    }

    private fun rayCircle(ox: Float, oy: Float, dx: Float, dy: Float, cx: Float, cy: Float, r: Float): Float {
        val px = ox - cx
        val py = oy - cy
        val b = px * dx + py * dy
        val c = px * px + py * py - r * r
        val disc = b * b - c
        if (disc < 0f) return -1f
        val t = -b - sqrt(disc)
        return if (t > 1e-4f) t else -1f
    }

    // ---------------------------------------------------------------- damage dan skor

    private fun damage(v: Player, by: Player, dmg: Int) {
        if (v.spawnShield > 0f) return
        if (v.shield) {
            v.shield = false
            events.add("S ${v.id}")
            return
        }
        v.hp -= dmg
        events.add("H ${v.id} ${by.id} $dmg")
        if (v.hp <= 0) {
            v.hp = 0
            v.alive = false
            v.respawnT = respawnTime
            v.deaths++
            if (mode == Rules.MODE_LAST) v.lives--
            v.streak = 0
            by.score++
            by.streak++
            by.bestStreak = max(by.bestStreak, by.streak)
            events.add("K ${by.id} ${v.id} ${by.streak}")
            checkWin()
        }
    }

    private fun checkWin() {
        if (over) return
        if (mode == Rules.MODE_LAST) {
            val left = players.values.filter { it.connected && it.lives > 0 }
            if (left.size <= 1) {
                over = true
                winnerLabel = left.firstOrNull()?.name ?: ""
            }
        } else if (mode == Rules.MODE_TEAM) {
            for (t in 0..1) {
                if (teamScore(t) >= limit) {
                    over = true
                    winnerLabel = if (t == 0) "Tim A" else "Tim B"
                }
            }
        } else {
            for (p in players.values) {
                if (p.score >= limit) {
                    over = true
                    winnerLabel = p.name
                }
            }
        }
        if (over) events.add("W $winnerLabel")
    }

    // ---------------------------------------------------------------- snapshot jaringan

    fun snapshot(): String {
        val sb = StringBuilder("SNAP ")
        sb.append(f2(time)).append('|')
        var first = true
        for (p in players.values) {
            if (!first) sb.append(';')
            first = false
            sb.append(p.id).append(',').append(f2(p.x)).append(',').append(f2(p.y)).append(',')
                .append(f2(p.angle)).append(',').append(p.hp).append(',').append(if (p.alive) 1 else 0)
                .append(',').append(if (p.shield) 1 else 0).append(',').append(f2(p.speedT))
                .append(',').append(f2(p.tripleT)).append(',').append(p.score).append(',').append(p.deaths)
                .append(',').append(f2(p.respawnT)).append(',').append(f2(p.spawnShield))
                .append(',').append(p.bestStreak).append(',').append(p.lives)
        }
        sb.append('|')
        for (pk in pickups) sb.append(if (pk.active) (pk.type + 1) else 0)
        return sb.toString()
    }

    fun applySnapshot(line: String) {
        val parts = line.removePrefix("SNAP ").split('|')
        if (parts.size < 3) return
        time = parts[0].toFloat()
        for (rec in parts[1].split(';')) {
            if (rec.isEmpty()) continue
            val f = rec.split(',')
            if (f.size < 15) continue
            val p = players[f[0].toInt()] ?: continue
            val first = !p.seen
            p.seen = true
            p.tx = f[1].toFloat()
            p.ty = f[2].toFloat()
            p.tAngle = f[3].toFloat()
            p.hp = f[4].toInt()
            p.alive = f[5] == "1"
            p.shield = f[6] == "1"
            p.speedT = f[7].toFloat()
            p.tripleT = f[8].toFloat()
            p.score = f[9].toInt()
            p.deaths = f[10].toInt()
            p.respawnT = f[11].toFloat()
            p.spawnShield = f[12].toFloat()
            p.bestStreak = f[13].toInt()
            p.lives = f[14].toInt()
            if (first) {
                p.shownX = p.tx
                p.shownY = p.ty
                p.shownAngle = p.tAngle
            }
        }
        val pk = parts[2]
        for (i in pickups.indices) {
            if (i < pk.length) {
                val c = pk[i] - '0'
                pickups[i].active = c > 0
                if (c > 0) pickups[i].type = c - 1
            }
        }
    }

    /** Penghalusan gerak untuk tampilan (klien dan host sama-sama memanggil). */
    fun smooth(dt: Float, selfId: Int, authoritative: Boolean) {
        val k = min(1f, dt * 14f)
        for (p in players.values) {
            if (authoritative) {
                p.shownX = p.x
                p.shownY = p.y
                p.shownAngle = p.angle
            } else if (p.id == selfId) {
                p.shownX += (p.tx - p.shownX) * k
                p.shownY += (p.ty - p.shownY) * k
                p.shownAngle = p.aim
            } else {
                p.shownX += (p.tx - p.shownX) * k
                p.shownY += (p.ty - p.shownY) * k
                var d = p.tAngle - p.shownAngle
                while (d > Math.PI) d -= (2 * Math.PI).toFloat()
                while (d < -Math.PI) d += (2 * Math.PI).toFloat()
                p.shownAngle += d * k
            }
        }
    }
}
