package com.example.game.gl

import android.opengl.GLES30
import android.util.Log

/** Níveis de qualidade usados pelo ajuste automático conforme o tempo de quadro do aparelho. */
enum class RenderTier(val scale: Float, val samples: Int, val shadowSize: Int) {
    HIGH(1.0f, 4, 2048),
    MEDIUM(0.82f, 4, 1536),
    LOW(0.62f, 2, 1024)
}

/**
 * Owns every off-screen surface: the multisampled scene buffer, its resolve texture,
 * the bloom pyramid and the shadow map. Falls back to 8-bit color and to fewer samples
 * when the GPU does not support floating point render targets.
 */
class RenderTargets {
    var hdr = false
        private set
    var width = 1
        private set
    var height = 1
        private set
    var sceneTexture = 0
        private set
    var shadowTexture = 0
        private set
    var shadowSize = 0
        private set

    private var msaaFbo = 0
    private var msaaColor = 0
    private var msaaDepth = 0
    private var resolveFbo = 0
    private var shadowFbo = 0

    val bloomTextures = IntArray(BLOOM_LEVELS)
    val bloomFbos = IntArray(BLOOM_LEVELS)
    val bloomW = IntArray(BLOOM_LEVELS)
    val bloomH = IntArray(BLOOM_LEVELS)

    private val id = IntArray(1)

    /** Must run before compiling shaders: they encode color differently on 8-bit targets. */
    fun detectHdrSupport() {
        drainErrors()
        val tex = colorTexture(16, 16, GLES30.GL_R11F_G11F_B10F, GLES30.GL_RGB, GLES30.GL_HALF_FLOAT)
        val fbo = framebufferFor(tex)
        hdr = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE &&
            GLES30.glGetError() == GLES30.GL_NO_ERROR
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        deleteFbo(fbo)
        deleteTexture(tex)
        drainErrors()
    }

    fun allocateScene(w: Int, h: Int, requestedSamples: Int) {
        releaseScene()
        width = w.coerceAtLeast(16)
        height = h.coerceAtLeast(16)

        sceneTexture = sceneColorTexture(width, height)
        resolveFbo = framebufferFor(sceneTexture)

        GLES30.glGetIntegerv(GLES30.GL_MAX_SAMPLES, id, 0)
        var samples = requestedSamples.coerceAtMost(id[0])
        while (true) {
            if (createMultisampled(samples)) break
            deleteMultisampled()
            drainErrors()
            if (samples == 0) {
                Log.e(TAG, "Off-screen scene buffer unavailable")
                break
            }
            samples = if (samples > 2) 2 else 0
        }

        var bw = width
        var bh = height
        for (i in 0 until BLOOM_LEVELS) {
            bw = (bw / 2).coerceAtLeast(2)
            bh = (bh / 2).coerceAtLeast(2)
            bloomW[i] = bw
            bloomH[i] = bh
            bloomTextures[i] = sceneColorTexture(bw, bh)
            bloomFbos[i] = framebufferFor(bloomTextures[i])
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    fun allocateShadow(size: Int) {
        if (size == shadowSize && shadowTexture != 0) return
        releaseShadow()
        shadowSize = size
        GLES30.glGenTextures(1, id, 0)
        shadowTexture = id[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowTexture)
        GLES30.glTexImage2D(
            GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT24, size, size, 0,
            GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_INT, null
        )
        setSampling(GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_MODE, GLES30.GL_COMPARE_REF_TO_TEXTURE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_COMPARE_FUNC, GLES30.GL_LEQUAL)
        GLES30.glGenFramebuffers(1, id, 0)
        shadowFbo = id[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_TEXTURE_2D, shadowTexture, 0
        )
        GLES30.glDrawBuffers(1, intArrayOf(GLES30.GL_NONE), 0)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    fun beginShadow() {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, shadowFbo)
        GLES30.glViewport(0, 0, shadowSize, shadowSize)
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
    }

    fun beginScene() {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, msaaFbo)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
    }

    fun resolveScene() {
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, msaaFbo)
        GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, resolveFbo)
        GLES30.glBlitFramebuffer(
            0, 0, width, height, 0, 0, width, height,
            GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_NEAREST
        )
        // Tile-based mobile GPUs skip writing these buffers back to memory.
        GLES30.glInvalidateFramebuffer(
            GLES30.GL_READ_FRAMEBUFFER, 2,
            intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_DEPTH_ATTACHMENT), 0
        )
    }

    fun release() {
        releaseScene()
        releaseShadow()
    }

    private fun createMultisampled(samples: Int): Boolean {
        val format = if (hdr) GLES30.GL_R11F_G11F_B10F else GLES30.GL_RGBA8
        msaaColor = renderbuffer(samples, format)
        msaaDepth = renderbuffer(samples, GLES30.GL_DEPTH_COMPONENT24)
        GLES30.glGenFramebuffers(1, id, 0)
        msaaFbo = id[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, msaaFbo)
        GLES30.glFramebufferRenderbuffer(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, msaaColor
        )
        GLES30.glFramebufferRenderbuffer(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, msaaDepth
        )
        return GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE &&
            GLES30.glGetError() == GLES30.GL_NO_ERROR
    }

    private fun renderbuffer(samples: Int, format: Int): Int {
        GLES30.glGenRenderbuffers(1, id, 0)
        val rb = id[0]
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, rb)
        if (samples > 0) {
            GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, samples, format, width, height)
        } else {
            GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, format, width, height)
        }
        return rb
    }

    private fun sceneColorTexture(w: Int, h: Int): Int =
        if (hdr) colorTexture(w, h, GLES30.GL_R11F_G11F_B10F, GLES30.GL_RGB, GLES30.GL_HALF_FLOAT)
        else colorTexture(w, h, GLES30.GL_RGBA8, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE)

    private fun colorTexture(w: Int, h: Int, internal: Int, format: Int, type: Int): Int {
        GLES30.glGenTextures(1, id, 0)
        val tex = id[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, internal, w, h, 0, format, type, null)
        setSampling(GLES30.GL_LINEAR)
        return tex
    }

    private fun setSampling(filter: Int) {
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, filter)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, filter)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    }

    private fun framebufferFor(texture: Int): Int {
        GLES30.glGenFramebuffers(1, id, 0)
        val fbo = id[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo)
        GLES30.glFramebufferTexture2D(
            GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, texture, 0
        )
        return fbo
    }

    private fun drainErrors() {
        var guard = 0
        while (GLES30.glGetError() != GLES30.GL_NO_ERROR && guard < 16) guard++
    }

    private fun deleteTexture(tex: Int) {
        if (tex != 0) GLES30.glDeleteTextures(1, intArrayOf(tex), 0)
    }

    private fun deleteFbo(fbo: Int) {
        if (fbo != 0) GLES30.glDeleteFramebuffers(1, intArrayOf(fbo), 0)
    }

    private fun deleteMultisampled() {
        deleteFbo(msaaFbo)
        if (msaaColor != 0) GLES30.glDeleteRenderbuffers(1, intArrayOf(msaaColor), 0)
        if (msaaDepth != 0) GLES30.glDeleteRenderbuffers(1, intArrayOf(msaaDepth), 0)
        msaaFbo = 0; msaaColor = 0; msaaDepth = 0
    }

    private fun releaseScene() {
        deleteMultisampled()
        deleteFbo(resolveFbo); resolveFbo = 0
        deleteTexture(sceneTexture); sceneTexture = 0
        for (i in 0 until BLOOM_LEVELS) {
            deleteFbo(bloomFbos[i]); bloomFbos[i] = 0
            deleteTexture(bloomTextures[i]); bloomTextures[i] = 0
        }
    }

    private fun releaseShadow() {
        deleteFbo(shadowFbo); shadowFbo = 0
        deleteTexture(shadowTexture); shadowTexture = 0
        shadowSize = 0
    }

    companion object {
        const val BLOOM_LEVELS = 5
        private const val TAG = "RenderTargets"
    }
}
