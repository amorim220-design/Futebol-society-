package com.example.game.gl

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Generated and loaded surface textures. */
object SurfaceTextures {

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

    /** Loads an image from the assets with mipmaps. A missing file gives a neutral gray texture. */
    fun load(assets: AssetManager, path: String): Int {
        val id = IntArray(1)
        GLES30.glGenTextures(1, id, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0])
        val bitmap = try {
            assets.open(path).use { BitmapFactory.decodeStream(it) }
        } catch (_: IOException) {
            null
        }
        if (bitmap != null) {
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
            bitmap.recycle()
        } else {
            val gray = ByteBuffer.allocateDirect(4).put(byteArrayOf(110, 116, 124, -1))
            gray.position(0)
            GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, 1, 1, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, gray)
        }
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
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
}
