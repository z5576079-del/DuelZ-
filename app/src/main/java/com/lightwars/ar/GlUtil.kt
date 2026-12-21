package com.lightwars.ar

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.sqrt

object GlUtil {
    fun floatBuffer(data: FloatArray): FloatBuffer {
        val bb = ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder())
        val fb = bb.asFloatBuffer()
        fb.put(data)
        fb.position(0)
        return fb
    }

    private fun compile(type: Int, src: String): Int {
        val s = GLES20.glCreateShader(type)
        GLES20.glShaderSource(s, src)
        GLES20.glCompileShader(s)
        val st = IntArray(1)
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, st, 0)
        if (st[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(s)
            GLES20.glDeleteShader(s)
            throw RuntimeException("Shader error: $log")
        }
        return s
    }

    fun program(vs: String, fs: String): Int {
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, compile(GLES20.GL_VERTEX_SHADER, vs))
        GLES20.glAttachShader(p, compile(GLES20.GL_FRAGMENT_SHADER, fs))
        GLES20.glLinkProgram(p)
        val st = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, st, 0)
        if (st[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(p)
            GLES20.glDeleteProgram(p)
            throw RuntimeException("Link error: $log")
        }
        return p
    }
}

/** Helper vektor kecil (FloatArray berisi 3 angka). */
object V {
    fun len(x: Float, y: Float, z: Float): Float = sqrt(x * x + y * y + z * z)

    fun norm(v: FloatArray): FloatArray {
        val l = len(v[0], v[1], v[2])
        return if (l < 1e-6f) floatArrayOf(0f, 0f, 0f) else floatArrayOf(v[0] / l, v[1] / l, v[2] / l)
    }

    fun cross(a: FloatArray, b: FloatArray): FloatArray = floatArrayOf(
        a[1] * b[2] - a[2] * b[1],
        a[2] * b[0] - a[0] * b[2],
        a[0] * b[1] - a[1] * b[0]
    )

    /** Matriks kolom-mayor dari basis (x,y,z) dan pusat c. */
    fun basis(m: FloatArray, c: FloatArray, x: FloatArray, y: FloatArray, z: FloatArray) {
        m[0] = x[0]; m[1] = x[1]; m[2] = x[2]; m[3] = 0f
        m[4] = y[0]; m[5] = y[1]; m[6] = y[2]; m[7] = 0f
        m[8] = z[0]; m[9] = z[1]; m[10] = z[2]; m[11] = 0f
        m[12] = c[0]; m[13] = c[1]; m[14] = c[2]; m[15] = 1f
    }

    /** Sumbu Z lokal diarahkan ke d (d harus unit). */
    fun basisFromDir(m: FloatArray, c: FloatArray, d: FloatArray) {
        val h = if (abs(d[1]) > 0.99f) floatArrayOf(1f, 0f, 0f) else floatArrayOf(0f, 1f, 0f)
        val r = norm(cross(h, d))
        val u = cross(d, r)
        basis(m, c, r, u, d)
    }
}
