package com.lightwars.ar

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Vibrator
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Efek suara disintesis di kode (tanpa berkas aset), lalu dimainkan lewat SoundPool. */
class Sfx(private val ctx: Context, private val store: Store) {
    enum class S { ZAP, HIT, KILL, PICK, TICK, GO, WIN, LOSE, TAP, BACK, READY, SHIELD, PISTOL, AUTO, BOOMSTICK, SNIPE, BOOM, RELOAD, EMPTY }

    private val pool: SoundPool
    private val ids = HashMap<S, Int>()
    private val loaded = HashSet<Int>()
    private val vib = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    private val rate = 22050

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        pool = SoundPool.Builder().setMaxStreams(8).setAudioAttributes(attrs).build()
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) loaded.add(id) }
        try {
            make(S.ZAP, sweep(1500f, 260f, 0.16f, 0.5f, 18f))
            make(S.HIT, mix(sweep(220f, 90f, 0.14f, 0.6f, 14f), noise(0.14f, 0.35f, 16f)))
            make(S.KILL, seq(sweep(700f, 500f, 0.1f, 0.5f, 8f), sweep(500f, 160f, 0.28f, 0.6f, 7f)))
            make(S.PICK, seq(sweep(600f, 600f, 0.06f, 0.4f, 6f), sweep(900f, 900f, 0.06f, 0.4f, 6f), sweep(1300f, 1300f, 0.1f, 0.4f, 8f)))
            make(S.TICK, sweep(880f, 880f, 0.05f, 0.4f, 30f))
            make(S.GO, sweep(1250f, 1250f, 0.3f, 0.45f, 6f))
            make(S.WIN, seq(sweep(523f, 523f, 0.12f, 0.45f, 6f), sweep(659f, 659f, 0.12f, 0.45f, 6f), sweep(784f, 784f, 0.12f, 0.45f, 6f), sweep(1047f, 1047f, 0.3f, 0.45f, 5f)))
            make(S.LOSE, seq(sweep(392f, 392f, 0.14f, 0.4f, 6f), sweep(330f, 330f, 0.14f, 0.4f, 6f), sweep(262f, 262f, 0.3f, 0.4f, 5f)))
            make(S.TAP, sweep(640f, 640f, 0.035f, 0.35f, 40f))
            make(S.BACK, sweep(420f, 420f, 0.04f, 0.35f, 40f))
            make(S.READY, seq(sweep(520f, 520f, 0.05f, 0.4f, 12f), sweep(780f, 780f, 0.08f, 0.4f, 10f)))
            make(S.SHIELD, mix(sweep(300f, 1200f, 0.18f, 0.4f, 8f), noise(0.18f, 0.2f, 10f)))
            make(S.PISTOL, mix(noise(0.12f, 0.6f, 22f), sweep(320f, 90f, 0.12f, 0.6f, 14f)))
            make(S.AUTO, mix(noise(0.08f, 0.55f, 20f), sweep(240f, 100f, 0.08f, 0.45f, 14f)))
            make(S.BOOMSTICK, mix(noise(0.3f, 0.8f, 12f), sweep(150f, 50f, 0.3f, 0.6f, 9f)))
            make(S.SNIPE, seq(mix(noise(0.1f, 0.8f, 14f), sweep(500f, 80f, 0.1f, 0.7f, 8f)), noise(0.35f, 0.2f, 7f)))
            make(S.BOOM, mix(noise(0.6f, 0.9f, 7f), sweep(100f, 35f, 0.6f, 0.8f, 5f)))
            make(S.RELOAD, seq(noise(0.04f, 0.5f, 30f), ShortArray(rate / 8), noise(0.05f, 0.6f, 25f)))
            make(S.EMPTY, sweep(1800f, 1800f, 0.025f, 0.3f, 30f))
        } catch (e: Exception) {
            // tanpa suara kalau gagal
        }
    }

    private fun make(s: S, pcm: ShortArray) {
        val f = File(ctx.cacheDir, "sfx_${s.name}.wav")
        val bb = ByteBuffer.allocate(44 + pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        bb.put("RIFF".toByteArray()).putInt(36 + pcm.size * 2).put("WAVE".toByteArray())
        bb.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(rate).putInt(rate * 2).putShort(2).putShort(16)
        bb.put("data".toByteArray()).putInt(pcm.size * 2)
        for (v in pcm) bb.putShort(v)
        FileOutputStream(f).use { it.write(bb.array()) }
        ids[s] = pool.load(f.absolutePath, 1)
    }

    private fun sweep(f0: Float, f1: Float, dur: Float, vol: Float, decay: Float): ShortArray {
        val n = (rate * dur).toInt()
        val out = ShortArray(n)
        var phase = 0.0
        for (i in 0 until n) {
            val t = i.toFloat() / n
            val f = f0 + (f1 - f0) * t
            phase += 2.0 * PI * f / rate
            val env = exp(-decay * t) * (if (i < 80) i / 80f else 1f)
            out[i] = (sin(phase) * env * vol * 32000).toInt().toShort()
        }
        return out
    }

    private fun noise(dur: Float, vol: Float, decay: Float): ShortArray {
        val n = (rate * dur).toInt()
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toFloat() / n
            out[i] = ((Random.nextFloat() * 2f - 1f) * exp(-decay * t) * vol * 32000).toInt().toShort()
        }
        return out
    }

    private fun mix(a: ShortArray, b: ShortArray): ShortArray {
        val n = maxOf(a.size, b.size)
        val out = ShortArray(n)
        for (i in 0 until n) {
            val v = (if (i < a.size) a[i].toInt() else 0) + (if (i < b.size) b[i].toInt() else 0)
            out[i] = v.coerceIn(-32000, 32000).toShort()
        }
        return out
    }

    private fun seq(vararg parts: ShortArray): ShortArray {
        var n = 0
        for (p in parts) n += p.size
        val out = ShortArray(n)
        var o = 0
        for (p in parts) {
            System.arraycopy(p, 0, out, o, p.size)
            o += p.size
        }
        return out
    }

    fun play(s: S, volume: Float = 1f) {
        if (!store.sound) return
        val id = ids[s] ?: return
        if (!loaded.contains(id)) return
        pool.play(id, volume, volume, 1, 0, 1f)
    }

    fun shot(cat: Int, volume: Float = 0.8f) {
        val s = when (cat) {
            SMG, RIFLE -> S.AUTO
            SHOTGUN -> S.BOOMSTICK
            SNIPER -> S.SNIPE
            HEAVY -> S.BOOM
            else -> S.PISTOL
        }
        play(s, volume)
    }

    @Suppress("DEPRECATION")
    fun buzz(ms: Long) {
        if (!store.vibrate) return
        try {
            vib?.vibrate(ms)
        } catch (e: Exception) {
            // abaikan
        }
    }

    fun release() {
        pool.release()
    }
}
