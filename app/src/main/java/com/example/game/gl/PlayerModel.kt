package com.example.game.gl

import android.content.res.AssetManager
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLUtils
import android.opengl.Matrix
import android.util.Log
import com.example.game.engine.AppearancePresets
import com.example.game.engine.PlayerRole
import com.example.game.engine.PlayerState
import com.example.game.engine.Team
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The rigged 3D player. One mesh serves all 14 players: bones animate it on the GPU and a
 * region mask recolors shirt, shorts, socks, boots, skin and hair for each of them.
 *
 * Files come from `tools/preparar_jogador.py`; joint positions below must match that script.
 */
class PlayerModel private constructor(
    private val vao: Int,
    private val buffers: IntArray,
    private val textures: IntArray,
    private val indexCount: Int
) {
    private val program = Shaders.compileProgram(Shaders.PLAYER_VS, Shaders.PLAYER_FS)
    private val shadowProgram = Shaders.compileProgram(Shaders.PLAYER_SHADOW_VS, Shaders.SHADOW_FS)

    private fun u(name: String) = GLES30.glGetUniformLocation(program, name)
    private fun su(name: String) = GLES30.glGetUniformLocation(shadowProgram, name)
    private val uBones = u("uBones")
    private val uModel = u("uModel")
    private val uViewProj = u("uViewProj")
    private val uHairVolume = u("uHairVolume")
    private val uCamPos = u("uCamPos")
    private val uColors = u("uColors")
    private val uNumber = u("uNumber")
    private val uCrest = u("uCrest")
    private val uGloves = u("uGloves")
    private val uRim = u("uRim")
    private val uShadowVP = u("uShadowVP")
    private val uShadowTexel = u("uShadowTexel")
    private val sBones = su("uBones")
    private val sModel = su("uModel")
    private val sViewProj = su("uViewProj")
    private val sHairVolume = su("uHairVolume")

    private val bones = FloatArray(BONES * 16)
    private val root = FloatArray(16)
    private val colors = FloatArray(8 * 3)
    private var hairVolume = 0f

    init {
        GLES30.glUseProgram(program)
        GLES30.glUniform1i(u("uSkinTex"), 0)
        GLES30.glUniform1i(u("uShadowMap"), 2)
        GLES30.glUniform1i(u("uMask"), 3)
    }

    /** Copies the parent bone and applies a rotation around a joint. Angles are in degrees. */
    private fun bone(index: Int, parent: Int, x: Float, y: Float, z: Float, rx: Float, ry: Float, rz: Float) {
        val o = index * 16
        if (parent < 0) Matrix.setIdentityM(bones, o) else System.arraycopy(bones, parent * 16, bones, o, 16)
        Matrix.translateM(bones, o, x, y, z)
        if (rz != 0f) Matrix.rotateM(bones, o, rz, 0f, 0f, 1f)
        if (ry != 0f) Matrix.rotateM(bones, o, ry, 0f, 1f, 0f)
        if (rx != 0f) Matrix.rotateM(bones, o, rx, 1f, 0f, 0f)
        Matrix.translateM(bones, o, -x, -y, -z)
    }

    fun pose(p: PlayerState, time: Float, showcase: Boolean) {
        val run = p.speedNorm.coerceIn(0f, 1.25f)
        val idle = (1f - run * 4f).coerceIn(0f, 1f)
        val breath = sin(time * 2.2f + p.id * 1.7f) * idle
        val kick = sin(p.kickAnim * PI.toFloat())
        val cheer = if (p.celebrateAnim > 0.01f) 1f else 0f
        val dive = p.diveAnim.coerceIn(0f, 1f)
        val lean = run * 12f + p.dribbleAnim * 10f - kick * 7f
        val phase = p.animPhase
        val hop = sin(p.celebrateAnim * PI.toFloat()) * 0.55f
        val bob = abs(cos(phase)) * 0.075f * run

        Matrix.setIdentityM(root, 0)
        Matrix.translateM(root, 0, p.x, p.y + bob + hop, p.z)
        Matrix.rotateM(root, 0, Math.toDegrees(p.facing.toDouble()).toFloat() + p.dribbleAnim * 360f, 0f, 1f, 0f)
        if (dive > 0.001f) {
            // diveDir is a world direction along Z; the roll depends on which way the body faces.
            val roll = dive * p.diveDir * (if (sin(p.facing) >= 0f) 1f else -1f) * 74f
            Matrix.translateM(root, 0, 0f, 0.55f + dive * 0.25f, 0f)
            Matrix.rotateM(root, 0, roll, 0f, 0f, 1f)
            Matrix.translateM(root, 0, 0f, -0.55f, 0f)
        }
        // Slide: the body drops back onto one hip. Fall: tumble forward and get up again.
        val slide = smooth01(p.slideAnim * 3.2f) * smooth01((1.12f - p.slideAnim) * 6f)
        val fall = smooth01(p.fallAnim * 2.6f) * smooth01((1.08f - p.fallAnim) * 7f)
        if (slide > 0.001f) {
            Matrix.translateM(root, 0, 0f, 0.30f * slide, 0f)
            Matrix.rotateM(root, 0, -62f * slide, 1f, 0f, 0f)
            Matrix.rotateM(root, 0, 14f * slide, 0f, 0f, 1f)
            Matrix.translateM(root, 0, 0f, -0.62f * slide, 0f)
        }
        if (fall > 0.001f) {
            Matrix.translateM(root, 0, 0f, 0.34f * fall, 0f)
            Matrix.rotateM(root, 0, 82f * fall, 1f, 0f, 0f)
            Matrix.translateM(root, 0, 0f, -0.50f * fall, 0f)
        }
        Matrix.scaleM(root, 0, SCALE, SCALE, SCALE)
        Matrix.translateM(root, 0, 0f, FOOT, 0f)

        val twist = sin(phase) * 9f * run
        bone(0, -1, 0f, HIP_Y, 0f, lean, twist, breath * 0.5f)
        val nod = if (showcase) sin(time * 1.3f) * 3f else 0f
        bone(1, 0, 0f, NECK_Y, 0f, -lean * 0.6f + breath * 1.2f, -twist * 0.8f, nod)

        for (i in 0..1) {
            val side = if (i == 0) 1f else -1f
            val ph = phase + if (i == 0) 0f else PI.toFloat()

            // Arms swing against the legs, with the elbows bent while running.
            val swing = -sin(ph) * 46f * run - cheer * 158f
            val spread = side * (breath * 1.5f + cheer * 14f + kick * 26f + slide * 48f + fall * 40f)
            // A diving keeper stretches both arms above the head.
            bone(2 + i, 0, side * SHOULDER_X, SHOULDER_Y, -0.005f, swing - dive * 165f, 0f, spread)
            val elbow = -(12f * idle + 68f * run.coerceAtMost(1f)) * (1f - cheer * 0.8f) * (1f - dive)
            bone(4 + i, 2 + i, side * ELBOW_X, ELBOW_Y, 0f, elbow, 0f, 0f)

            // Positive hip angle moves the leg back; the knee folds while the leg comes forward.
            var hip = sin(ph) * 44f * run
            var knee = (14f + 74f * (-cos(ph)).coerceAtLeast(0f)) * run.coerceAtMost(1f)
            if (i == 0 && p.kickAnim > 0.01f) {
                val windUp = ((p.kickAnim - 0.6f) / 0.4f).coerceIn(0f, 1f)
                hip = -kick * 72f + windUp * 34f
                knee = windUp * 70f + 8f
            }
            if (slide > 0f) {
                hip = hip * (1f - slide) + slide * (if (i == 0) -34f else 4f)
                knee = knee * (1f - slide) + slide * (if (i == 0) 6f else 74f)
            }
            if (fall > 0f) knee += fall * (if (i == 0) 34f else 12f)
            bone(6 + i, -1, side * HIP_X, HIP_Y, 0f, hip, 0f, 0f)
            bone(8 + i, 6 + i, side * HIP_X, KNEE_Y, 0f, knee, 0f, 0f)
        }
        hairVolume = (p.appearance.hairVolume - 1.02f) * 0.16f
    }

    fun drawShadow(viewProj: FloatArray) {
        GLES30.glUseProgram(shadowProgram)
        GLES30.glUniformMatrix4fv(sViewProj, 1, false, viewProj, 0)
        GLES30.glUniformMatrix4fv(sBones, BONES, false, bones, 0)
        GLES30.glUniformMatrix4fv(sModel, 1, false, root, 0)
        GLES30.glUniform1f(sHairVolume, hairVolume)
        drawElements()
    }

    fun draw(
        p: PlayerState,
        kit: AppearancePresets.KitPalette,
        originalCrest: Boolean,
        viewProj: FloatArray,
        camX: Float, camY: Float, camZ: Float,
        shadowViewProj: FloatArray,
        shadowTexel: Float
    ) {
        val look = p.appearance
        val keeper = p.role == PlayerRole.GK
        if (keeper) {
            if (p.team == Team.HOME) {
                keeper(0.36f, 0.86f, 0.22f)
            } else {
                keeper(0.96f, 0.46f, 0.08f)
            }
        } else {
            color(0, kit.primaryR, kit.primaryG, kit.primaryB)
            color(1, kit.accentR, kit.accentG, kit.accentB)
            color(2, kit.shortsR, kit.shortsG, kit.shortsB)
            color(3, kit.shortsTrimR, kit.shortsTrimG, kit.shortsTrimB)
            color(4, kit.socksR, kit.socksG, kit.socksB)
        }
        color(5, look.bootR, look.bootG, look.bootB)
        color(6, look.skinR, look.skinG, look.skinB)
        color(7, look.hairR, look.hairG, look.hairB)

        GLES30.glUseProgram(program)
        GLES30.glUniformMatrix4fv(uViewProj, 1, false, viewProj, 0)
        GLES30.glUniformMatrix4fv(uShadowVP, 1, false, shadowViewProj, 0)
        GLES30.glUniform1f(uShadowTexel, shadowTexel)
        GLES30.glUniform3f(uCamPos, camX, camY, camZ)
        GLES30.glUniformMatrix4fv(uBones, BONES, false, bones, 0)
        GLES30.glUniformMatrix4fv(uModel, 1, false, root, 0)
        GLES30.glUniform1f(uHairVolume, hairVolume)
        GLES30.glUniform3fv(uColors, 8, colors, 0)
        GLES30.glUniform1i(uNumber, look.number.coerceIn(0, 99))
        GLES30.glUniform1f(uCrest, if (originalCrest) 1f else 0f)
        GLES30.glUniform1f(uGloves, if (keeper) 1f else 0f)
        GLES30.glUniform1f(uRim, 0.22f)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures[1])
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures[0])
        drawElements()
    }

    /** Keepers wear a single color from collar to socks. */
    private fun keeper(r: Float, g: Float, b: Float) {
        for (i in 0..4) color(i, r * (if (i == 0) 1f else 0.92f), g * (if (i == 0) 1f else 0.92f), b)
    }

    private fun smooth01(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

    private fun color(i: Int, r: Float, g: Float, b: Float) {
        colors[i * 3] = r; colors[i * 3 + 1] = g; colors[i * 3 + 2] = b
    }

    private fun drawElements() {
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_SHORT, 0)
        GLES30.glBindVertexArray(0)
    }

    fun release() {
        GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        GLES30.glDeleteBuffers(2, buffers, 0)
        GLES30.glDeleteTextures(2, textures, 0)
        GLES30.glDeleteProgram(program)
        GLES30.glDeleteProgram(shadowProgram)
    }

    companion object {
        private const val TAG = "PlayerModel"
        private const val BONES = 10
        private const val MAGIC = 0x3144474A // "JGD1"
        private const val FLOATS = 17

        /** World height of about two units, the same as the pitch, goals and camera expect. */
        private const val SCALE = 2.95f
        private const val FOOT = 0.4965f
        private const val HIP_X = 0.060f
        private const val HIP_Y = -0.190f
        private const val KNEE_Y = -0.300f
        private const val NECK_Y = 0.175f
        private const val SHOULDER_X = 0.105f
        private const val SHOULDER_Y = 0.115f
        private const val ELBOW_X = 0.150f
        private const val ELBOW_Y = -0.045f

        /** Must run on the GL thread. Returns null when the files are missing or damaged. */
        fun load(assets: AssetManager): PlayerModel? = try {
            val bytes = assets.open("models/jogador.bin").use { it.readBytes() }
            val head = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val vertexCount = head.getInt(4)
            val indexCount = head.getInt(8)
            require(head.getInt(0) == MAGIC && head.getInt(12) == FLOATS) { "formato desconhecido" }
            val vertexBytes = vertexCount * FLOATS * 4
            require(bytes.size == 16 + vertexBytes + indexCount * 2) { "arquivo truncado" }

            val color = loadTexture(assets, "models/jogador_cor.jpg")
            val mask = loadTexture(assets, "models/jogador_mask.png")

            val vao = IntArray(1)
            val buffers = IntArray(2)
            GLES30.glGenVertexArrays(1, vao, 0)
            GLES30.glGenBuffers(2, buffers, 0)
            GLES30.glBindVertexArray(vao[0])
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buffers[0])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertexBytes, direct(bytes, 16, vertexBytes), GLES30.GL_STATIC_DRAW)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, buffers[1])
            GLES30.glBufferData(
                GLES30.GL_ELEMENT_ARRAY_BUFFER, indexCount * 2,
                direct(bytes, 16 + vertexBytes, indexCount * 2), GLES30.GL_STATIC_DRAW
            )
            var offset = 0
            for ((location, size) in intArrayOf(3, 3, 2, 4, 4, 1).withIndex()) {
                GLES30.glEnableVertexAttribArray(location)
                GLES30.glVertexAttribPointer(location, size, GLES30.GL_FLOAT, false, FLOATS * 4, offset)
                offset += size * 4
            }
            GLES30.glBindVertexArray(0)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, 0)
            GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
            PlayerModel(vao[0], buffers, intArrayOf(color, mask), indexCount)
        } catch (t: Throwable) {
            Log.e(TAG, "Modelo do jogador indisponível; usando o jogador esculpido em código", t)
            null
        }

        private fun direct(bytes: ByteArray, start: Int, length: Int): ByteBuffer {
            val out = ByteBuffer.allocateDirect(length).order(ByteOrder.nativeOrder())
            out.put(bytes, start, length)
            out.position(0)
            return out
        }

        private fun loadTexture(assets: AssetManager, path: String): Int {
            val bitmap = assets.open(path).use { BitmapFactory.decodeStream(it) } ?: error("imagem inválida: $path")
            val id = IntArray(1)
            GLES30.glGenTextures(1, id, 0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0])
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
            bitmap.recycle()
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
            return id[0]
        }
    }
}
