package com.lightwars.ar

import android.os.SystemClock
import android.util.Log
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.PoseDetector
import com.google.mlkit.vision.pose.PoseLandmark
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions

/** Mengenali orang di gambar kamera (ML Kit, diproses di HP, tidak ada gambar yang disimpan atau dikirim). */
class Detector {
    private val types = intArrayOf(
        PoseLandmark.NOSE, PoseLandmark.LEFT_SHOULDER, PoseLandmark.RIGHT_SHOULDER,
        PoseLandmark.LEFT_ELBOW, PoseLandmark.RIGHT_ELBOW, PoseLandmark.LEFT_WRIST, PoseLandmark.RIGHT_WRIST,
        PoseLandmark.LEFT_HIP, PoseLandmark.RIGHT_HIP, PoseLandmark.LEFT_KNEE, PoseLandmark.RIGHT_KNEE,
        PoseLandmark.LEFT_ANKLE, PoseLandmark.RIGHT_ANKLE
    )
    private var client: PoseDetector? = null
    private var body: Body? = null
    private var seenAt = 0L
    private var frames = 0

    @Volatile
    var busy = false
        private set

    /** Orang yang baru saja terlihat, atau null. */
    fun current(): Body? = if (SystemClock.elapsedRealtime() - seenAt < 600L) body else null

    fun process(nv21: ByteArray, w: Int, h: Int, rotation: Int, done: () -> Unit) {
        busy = true
        try {
            val c = client ?: PoseDetection.getClient(
                PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build()
            ).also { client = it }
            val image = InputImage.fromByteArray(nv21, w, h, rotation, InputImage.IMAGE_FORMAT_NV21)
            val iw = if (rotation % 180 == 0) w else h
            val ih = if (rotation % 180 == 0) h else w
            c.process(image)
                .addOnSuccessListener {
                    if (++frames == 1 || frames == 5 || frames % 20 == 0) Log.i("DuelZ", "deteksi jalan, bingkai $frames ukuran ${iw}x$ih")
                    read(it, iw, ih)
                }
                .addOnFailureListener { Log.w("DuelZ", "deteksi gagal", it) }
                .addOnCompleteListener {
                    busy = false
                    done()
                }
        } catch (e: Exception) {
            Log.w("DuelZ", "deteksi gagal", e)
            busy = false
            done()
        }
    }

    private fun read(pose: Pose, w: Int, h: Int) {
        val joints = Array(types.size) { i ->
            val l = pose.getPoseLandmark(types[i])
            if (l == null) Joint(0f, 0f, false) else Joint(l.position.x, l.position.y, l.inFrameLikelihood > 0.6f)
        }
        // butuh setidaknya satu bahu agar dianggap orang
        if (joints[1].ok || joints[2].ok) {
            body = Body(joints, w, h)
            seenAt = SystemClock.elapsedRealtime()
        }
    }

    /** Gambar dari ARCore; ditutup setelah selesai dibaca. */
    fun process(image: android.media.Image, rotation: Int) {
        busy = true
        try {
            val c = client ?: PoseDetection.getClient(
                PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build()
            ).also { client = it }
            val iw = if (rotation % 180 == 0) image.width else image.height
            val ih = if (rotation % 180 == 0) image.height else image.width
            c.process(InputImage.fromMediaImage(image, rotation))
                .addOnSuccessListener {
                    if (++frames == 1 || frames % 20 == 0) Log.i("DuelZ", "deteksi ARCore jalan, bingkai $frames ukuran ${iw}x$ih")
                    read(it, iw, ih)
                }
                .addOnFailureListener { Log.w("DuelZ", "deteksi gagal", it) }
                .addOnCompleteListener {
                    image.close()
                    busy = false
                }
        } catch (e: Exception) {
            Log.w("DuelZ", "deteksi gagal", e)
            image.close()
            busy = false
        }
    }

    fun close() {
        client?.close()
        client = null
        body = null
    }
}
