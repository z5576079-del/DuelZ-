package com.lightwars.ar

import android.opengl.GLES20
import android.opengl.Matrix
import java.nio.FloatBuffer

/** Menggambar kubus unit (isi tembus pandang atau kerangka garis) dengan warna polos. */
class ShapeRenderer {
    private var program = 0
    private var aPos = 0
    private var uMvp = 0
    private var uColor = 0
    private val mvp = FloatArray(16)

    private val faces: FloatBuffer
    private val edges: FloatBuffer

    init {
        val c = arrayOf(
            floatArrayOf(-0.5f, -0.5f, -0.5f), floatArrayOf(0.5f, -0.5f, -0.5f),
            floatArrayOf(0.5f, 0.5f, -0.5f), floatArrayOf(-0.5f, 0.5f, -0.5f),
            floatArrayOf(-0.5f, -0.5f, 0.5f), floatArrayOf(0.5f, -0.5f, 0.5f),
            floatArrayOf(0.5f, 0.5f, 0.5f), floatArrayOf(-0.5f, 0.5f, 0.5f)
        )
        val tris = intArrayOf(
            4, 5, 6, 4, 6, 7,
            0, 1, 2, 0, 2, 3,
            0, 3, 7, 0, 7, 4,
            1, 2, 6, 1, 6, 5,
            3, 2, 6, 3, 6, 7,
            0, 1, 5, 0, 5, 4
        )
        val lines = intArrayOf(
            0, 1, 1, 2, 2, 3, 3, 0,
            4, 5, 5, 6, 6, 7, 7, 4,
            0, 4, 1, 5, 2, 6, 3, 7
        )
        val f = FloatArray(tris.size * 3)
        for (i in tris.indices) {
            f[i * 3] = c[tris[i]][0]; f[i * 3 + 1] = c[tris[i]][1]; f[i * 3 + 2] = c[tris[i]][2]
        }
        val e = FloatArray(lines.size * 3)
        for (i in lines.indices) {
            e[i * 3] = c[lines[i]][0]; e[i * 3 + 1] = c[lines[i]][1]; e[i * 3 + 2] = c[lines[i]][2]
        }
        faces = GlUtil.floatBuffer(f)
        edges = GlUtil.floatBuffer(e)
    }

    fun initGl() {
        program = GlUtil.program(VS, FS)
        aPos = GLES20.glGetAttribLocation(program, "aPos")
        uMvp = GLES20.glGetUniformLocation(program, "uMvp")
        uColor = GLES20.glGetUniformLocation(program, "uColor")
    }

    fun draw(vp: FloatArray, model: FloatArray, r: Float, g: Float, b: Float, a: Float, wire: Boolean) {
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0)
        GLES20.glUseProgram(program)
        GLES20.glUniformMatrix4fv(uMvp, 1, false, mvp, 0)
        GLES20.glUniform4f(uColor, r, g, b, a)
        val buf = if (wire) edges else faces
        buf.position(0)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 0, buf)
        GLES20.glDrawArrays(if (wire) GLES20.GL_LINES else GLES20.GL_TRIANGLES, 0, if (wire) 24 else 36)
        GLES20.glDisableVertexAttribArray(aPos)
    }

    companion object {
        private const val VS = """
            uniform mat4 uMvp;
            attribute vec4 aPos;
            void main() {
                gl_Position = uMvp * aPos;
            }
        """
        private const val FS = """
            precision mediump float;
            uniform vec4 uColor;
            void main() {
                gl_FragColor = uColor;
            }
        """
    }
}
