package com.lightwars.ar

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.os.Vibrator
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Tembakan dan isi ulang memakai rekaman asli (res/raw); bunyi menu disintesis. */
class Sfx(private val ctx: Context, private val store: Store) {
    enum class S { ZAP, HIT, KILL, PICK, TICK, GO, WIN, LOSE, TAP, BACK, READY, SHIELD, BOOM, EMPTY }
    enum class F { MAG_OUT, MAG_IN, BOLT, SHELL, RACK, SLIDE }

    private val pool: SoundPool
    private val ids = HashMap<S, Int>()
    private val loaded = HashSet<Int>()
    private val vib = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    private val rate = 22050
    private val handler = Handler(Looper.getMainLooper())
    private var shotIds = IntArray(0)
    private var foleyIds = IntArray(0)
    private var boomId = 0
    private var clickId = 0
    private var music: MediaPlayer? = null

    init {
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        pool = SoundPool.Builder().setMaxStreams(14).setAudioAttributes(attrs).build()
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
            make(S.TAP, mix(noise(0.018f, 0.8f, 7f), sweep(1700f, 900f, 0.07f, 0.75f, 9f)))
            make(S.BACK, mix(noise(0.018f, 0.7f, 7f), sweep(800f, 420f, 0.08f, 0.75f, 9f)))
            make(S.READY, seq(sweep(520f, 520f, 0.05f, 0.4f, 12f), sweep(780f, 780f, 0.08f, 0.4f, 10f)))
            make(S.SHIELD, mix(sweep(300f, 1200f, 0.18f, 0.4f, 8f), noise(0.18f, 0.2f, 10f)))
        } catch (e: Exception) {
            // tanpa suara kalau gagal
        }
        loadSamples()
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
        if (s == S.BOOM) return sample(boomId, volume)
        if (s == S.EMPTY) return sample(clickId, volume)
        if (!store.sound) return
        val id = ids[s] ?: return
        if (!loaded.contains(id)) return
        pool.play(id, volume, volume, 1, 0, 1f)
    }

    /** Rekaman tembakan asli per senjata. */
    fun shot(gun: Int) = sample(shotIds.getOrElse(gun) { 0 }, 0.95f)

    fun foley(f: F, delayMs: Long = 0L) {
        val id = foleyIds.getOrElse(f.ordinal) { 0 }
        if (delayMs == 0L) sample(id, 0.8f) else handler.postDelayed({ sample(id, 0.8f) }, delayMs)
    }

    private fun sample(id: Int, volume: Float) {
        if (!store.sound || id == 0) return
        pool.play(id, volume, volume, 1, 0, 1f)
    }

    private fun loadSamples() {
        val p = pool
        fun load(res: Int) = p.load(ctx, res, 1)
        shotIds = intArrayOf(R.raw.shot_0, R.raw.shot_1, R.raw.shot_2, R.raw.shot_3, R.raw.shot_4,
            R.raw.shot_5, R.raw.shot_6, R.raw.shot_7, R.raw.shot_8, R.raw.shot_9).map { load(it) }.toIntArray()
        foleyIds = intArrayOf(R.raw.foley_mag_out, R.raw.foley_mag_in, R.raw.foley_bolt, R.raw.foley_shell,
            R.raw.foley_rack, R.raw.foley_slide).map { load(it) }.toIntArray()
        boomId = load(R.raw.boom)
        clickId = load(R.raw.foley_click)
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

    /** Musik layar loading. */
    fun startMusic() {
        if (!store.sound || music != null) return
        music = try {
            MediaPlayer.create(ctx, R.raw.loading_music)?.apply {
                isLooping = true
                setVolume(0.8f, 0.8f)
                start()
            }
        } catch (e: Exception) {
            null
        }
    }

    fun pauseMusic() {
        music?.pause()
    }

    fun resumeMusic() {
        music?.start()
    }

    fun stopMusic() {
        music?.release()
        music = null
    }

    fun release() {
        stopMusic()
        handler.removeCallbacksAndMessages(null)
        pool.release()
    }
}
