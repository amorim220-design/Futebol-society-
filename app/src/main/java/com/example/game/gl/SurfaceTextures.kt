package com.example.game.gl

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Textures generated in code at startup, so the APK carries no extra image files. */
object SurfaceTextures {
    const val LED_WIDTH = 1024
    const val LED_LOOP_TEXELS = 77 * 6
    const val LED_GOAL_TEXELS = 11 * 6
    const val LED_ROWS = 2

    /**
     * Tileable grass: R = blade brightness, G = soft clumps, B = blade normal X, A = blade normal Z.
     * Mipmapped, so the pitch stays free of shimmer at broadcast distance.
     */
    fun createGrass(size: Int = 512): Int {
        val lum = FloatArray(size * size) { 0.30f }
        val nx = FloatArray(size * size)
        val nz = FloatArray(size * size)
        val rnd = Random(7)
        val mask = size - 1
        repeat(size * size / 9) {
            val x0 = rnd.nextFloat() * size
            val y0 = rnd.nextFloat() * size
            val ang = (-PI / 2 + (rnd.nextFloat() - 0.5f) * 2.0).toFloat()
            val len = 9 + rnd.nextInt(13)
            val shade = 0.36f + rnd.nextFloat() * 0.52f
            val dx = cos(ang)
            val dy = sin(ang)
            val bend = (rnd.nextFloat() - 0.5f) * 0.05f
            for (s in 0 until len) {
                val t = s / len.toFloat()
                val px = x0 + dx * s + bend * s * s
                val py = y0 + dy * s
                val half = if (t < 0.6f) 1 else 0
                for (w in -half..half) {
                    val i = ((py.toInt() and mask) * size) + ((px + w).toInt() and mask)
                    lum[i] = shade * (0.45f + 0.75f * t) * (if (w == 0) 1f else 0.82f)
                    nx[i] = dx * 0.4f + w * 0.55f
                    nz[i] = dy * 0.35f
                }
            }
        }
        val clump = tileableNoise(size, 8, 21)
        val clumpFine = tileableNoise(size, 32, 22)
        val buf = ByteBuffer.allocateDirect(size * size * 4).order(ByteOrder.nativeOrder())
        for (i in lum.indices) {
            buf.put(toByte(lum[i]))
            buf.put(toByte(clump[i] * 0.65f + clumpFine[i] * 0.35f))
            buf.put(toByte(nx[i] * 0.5f + 0.5f))
            buf.put(toByte(nz[i] * 0.5f + 0.5f))
        }
        buf.position(0)

        val id = IntArray(1)
        GLES30.glGenTextures(1, id, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0])
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, size, size, 0,
            GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf
        )
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        return id[0]
    }

    /** Dot-matrix text for the LED boards. Row 0 is the regular loop, row 1 the goal message. */
    fun createLedText(): Int {
        val rowH = 8
        val h = rowH * LED_ROWS
        val data = ByteArray(LED_WIDTH * h)
        fun write(row: Int, text: String) {
            var x = 0
            var c = 0
            while (x + 6 <= LED_WIDTH) {
                val glyph = GLYPHS[text[c % text.length]] ?: GLYPHS.getValue(' ')
                for (gy in 0 until 7) {
                    for (gx in 0 until 5) {
                        if ((glyph[gy] shr (4 - gx)) and 1 == 1) {
                            data[(row * rowH + gy) * LED_WIDTH + x + gx] = 255.toByte()
                        }
                    }
                }
                x += 6
                c++
            }
        }
        // The shader wraps each row at its own used length, so the scroll has no visible seam.
        write(0, "SOCIETY 7V7 * VAI PRA CIMA! * CRAQUE DA ARENA * JOGO LIMPO * NOITE DE GALA * ")
        write(1, "GOOOOOL! * ")

        val buf = ByteBuffer.allocateDirect(data.size).order(ByteOrder.nativeOrder())
        buf.put(data)
        buf.position(0)
        val id = IntArray(1)
        GLES30.glGenTextures(1, id, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0])
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_R8, LED_WIDTH, h, 0,
            GLES30.GL_RED, GLES30.GL_UNSIGNED_BYTE, buf
        )
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        return id[0]
    }

    private fun toByte(v: Float): Byte = (v.coerceIn(0f, 1f) * 255f).toInt().toByte()

    private fun tileableNoise(size: Int, cells: Int, seed: Int): FloatArray {
        val rnd = Random(seed)
        val grid = FloatArray(cells * cells) { rnd.nextFloat() }
        val out = FloatArray(size * size)
        for (y in 0 until size) {
            val fy = y * cells / size.toFloat()
            val y0 = fy.toInt()
            val ty = (fy - y0).let { it * it * (3f - 2f * it) }
            for (x in 0 until size) {
                val fx = x * cells / size.toFloat()
                val x0 = fx.toInt()
                val tx = (fx - x0).let { it * it * (3f - 2f * it) }
                val x1 = (x0 + 1) % cells
                val y1 = (y0 + 1) % cells
                val a = grid[y0 * cells + x0] * (1 - tx) + grid[y0 * cells + x1] * tx
                val b = grid[y1 * cells + x0] * (1 - tx) + grid[y1 * cells + x1] * tx
                out[y * size + x] = a * (1 - ty) + b * ty
            }
        }
        return out
    }

    /** 5x7 glyphs, one Int per row, most significant of the 5 bits on the left. */
    private val GLYPHS: Map<Char, IntArray> = mapOf(
        ' ' to intArrayOf(0, 0, 0, 0, 0, 0, 0),
        '*' to intArrayOf(0, 4, 14, 31, 14, 4, 0),
        '!' to intArrayOf(4, 4, 4, 4, 4, 0, 4),
        '7' to intArrayOf(31, 1, 2, 4, 8, 8, 8),
        'A' to intArrayOf(14, 17, 17, 31, 17, 17, 17),
        'B' to intArrayOf(30, 17, 17, 30, 17, 17, 30),
        'C' to intArrayOf(14, 17, 16, 16, 16, 17, 14),
        'D' to intArrayOf(30, 17, 17, 17, 17, 17, 30),
        'E' to intArrayOf(31, 16, 16, 30, 16, 16, 31),
        'G' to intArrayOf(14, 17, 16, 23, 17, 17, 14),
        'I' to intArrayOf(14, 4, 4, 4, 4, 4, 14),
        'J' to intArrayOf(7, 2, 2, 2, 2, 18, 12),
        'L' to intArrayOf(16, 16, 16, 16, 16, 16, 31),
        'M' to intArrayOf(17, 27, 21, 21, 17, 17, 17),
        'N' to intArrayOf(17, 25, 21, 19, 17, 17, 17),
        'O' to intArrayOf(14, 17, 17, 17, 17, 17, 14),
        'P' to intArrayOf(30, 17, 17, 30, 16, 16, 16),
        'Q' to intArrayOf(14, 17, 17, 17, 21, 18, 13),
        'R' to intArrayOf(30, 17, 17, 30, 20, 18, 17),
        'S' to intArrayOf(15, 16, 16, 14, 1, 1, 30),
        'T' to intArrayOf(31, 4, 4, 4, 4, 4, 4),
        'U' to intArrayOf(17, 17, 17, 17, 17, 17, 14),
        'V' to intArrayOf(17, 17, 17, 17, 17, 10, 4),
        'Y' to intArrayOf(17, 17, 10, 4, 4, 4, 4)
    )
}
