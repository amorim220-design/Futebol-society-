package com.example.game.gl

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.TextureView
import kotlin.math.roundToInt

/**
 * TextureView-backed OpenGL ES 3.0 rendering surface using EGL14.
 * Renders directly within Jetpack Compose's view hierarchy without creating a separate
 * SurfaceView punch-hole window, completely eliminating Android 14+ SurfaceSyncGroup
 * 1000ms transaction stalls during launch, rotation, and system bar updates.
 */
class SocietyGlView(
    context: Context,
    private val renderer: SocietyRenderer,
    private val qualityScale: Float = 0.85f
) : TextureView(context), TextureView.SurfaceTextureListener {

    private var renderThread: GlRenderThread? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var viewWidth = 1
    private var viewHeight = 1
    @Volatile private var currentScale = qualityScale.coerceIn(0.55f, 1f)

    init {
        isOpaque = true
        surfaceTextureListener = this
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        stopThread()
        viewWidth = width.coerceAtLeast(1)
        viewHeight = height.coerceAtLeast(1)
        currentScale = qualityScale.coerceIn(0.55f, 1f)
        val bufferWidth = (viewWidth * currentScale).roundToInt().coerceAtLeast(1)
        val bufferHeight = (viewHeight * currentScale).roundToInt().coerceAtLeast(1)
        surface.setDefaultBufferSize(bufferWidth, bufferHeight)
        renderThread = GlRenderThread(
            surfaceTexture = surface,
            initialWidth = bufferWidth,
            initialHeight = bufferHeight,
            renderer = renderer,
            onFrameTime = ::onFrameTime
        ).also { it.start() }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        viewWidth = width.coerceAtLeast(1)
        viewHeight = height.coerceAtLeast(1)
        applyBufferSize()
    }

    private fun applyBufferSize() {
        val bufferWidth = (viewWidth * currentScale).roundToInt().coerceAtLeast(1)
        val bufferHeight = (viewHeight * currentScale).roundToInt().coerceAtLeast(1)
        surfaceTexture?.setDefaultBufferSize(bufferWidth, bufferHeight)
        renderThread?.requestResize(bufferWidth, bufferHeight)
    }

    /**
     * Resolução adaptativa: se o quadro ficar pesado, reduz a resolução interna;
     * quando aliviar, volta até o teto da qualidade escolhida. Sem prometer FPS:
     * quem confirma é o medidor na tela, no aparelho do jogador.
     */
    private fun onFrameTime(frameMs: Float) {
        val nextScale = when {
            frameMs > 24f && currentScale > 0.55f -> (currentScale - 0.10f).coerceAtLeast(0.55f)
            frameMs < 13.5f && currentScale < qualityScale -> (currentScale + 0.05f).coerceAtMost(qualityScale)
            else -> return
        }
        if (nextScale == currentScale) return
        currentScale = nextScale
        mainHandler.post { applyBufferSize() }
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        stopThread()
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    fun onResume() {
        renderThread?.setPaused(false)
    }

    fun onPause() {
        renderThread?.setPaused(true)
    }

    private fun stopThread() {
        renderThread?.requestExitAndWait()
        renderThread = null
    }

    private class GlRenderThread(
        private val surfaceTexture: SurfaceTexture,
        initialWidth: Int,
        initialHeight: Int,
        private val renderer: SocietyRenderer,
        private val onFrameTime: (Float) -> Unit = {}
    ) : Thread("SocietyGlRenderThread") {

        private var frameTimeEmaMs = 16.7f
        private var framesSinceAdaptCheck = 0

        private val lock = Object()
        @Volatile private var shouldExit = false
        @Volatile private var paused = false
        @Volatile private var pendingResize = true
        @Volatile private var width = initialWidth
        @Volatile private var height = initialHeight

        private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

        fun requestResize(w: Int, h: Int) {
            synchronized(lock) {
                width = w
                height = h
                pendingResize = true
                lock.notifyAll()
            }
        }

        fun setPaused(pause: Boolean) {
            synchronized(lock) {
                paused = pause
                lock.notifyAll()
            }
        }

        fun requestExitAndWait() {
            synchronized(lock) {
                shouldExit = true
                lock.notifyAll()
            }
            try {
                join(1500)
            } catch (_: InterruptedException) {
                interrupt()
            }
        }

        override fun run() {
            if (!initEgl()) {
                Log.e(TAG, "Failed to initialize EGL14 OpenGL ES 3.0")
                return
            }
            try {
                renderer.onSurfaceCreated()
                while (!shouldExit) {
                    var doResize = false
                    var w = 0
                    var h = 0
                    synchronized(lock) {
                        while (paused && !shouldExit) {
                            try {
                                lock.wait()
                            } catch (_: InterruptedException) {
                                return
                            }
                        }
                        if (shouldExit) break
                        if (pendingResize) {
                            doResize = true
                            w = width
                            h = height
                            pendingResize = false
                        }
                    }

                    if (doResize) {
                        renderer.onSurfaceChanged(w, h)
                    }

                    val frameStart = System.nanoTime()
                    renderer.onDrawFrame()
                    EGL14.eglSwapBuffers(eglDisplay, eglSurface)

                    val elapsedMs = (System.nanoTime() - frameStart) / 1_000_000L
                    frameTimeEmaMs += (elapsedMs.toFloat() - frameTimeEmaMs) * 0.05f
                    framesSinceAdaptCheck++
                    if (framesSinceAdaptCheck >= 90) {
                        framesSinceAdaptCheck = 0
                        onFrameTime(frameTimeEmaMs)
                    }

                    // Smooth ~60fps pacing so CPU/emulator stays responsive
                    val sleepMs = 15L - elapsedMs
                    if (sleepMs > 0L) {
                        try {
                            sleep(sleepMs)
                        } catch (_: InterruptedException) {
                            break
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "GL render loop error", t)
            } finally {
                try {
                    renderer.release()
                } catch (_: Throwable) {
                }
                releaseEgl()
            }
        }

        private fun initEgl(): Boolean {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) return false

            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return false

            val es3ConfigAttribs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_DEPTH_SIZE, 16,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(eglDisplay, es3ConfigAttribs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] <= 0) {
                return false
            }
            val config = configs[0] ?: return false

            val contextAttribs = intArrayOf(
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 3,
                EGL14.EGL_NONE
            )
            eglContext = EGL14.eglCreateContext(eglDisplay, config, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            if (eglContext == EGL14.EGL_NO_CONTEXT) return false

            val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
            eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, config, surfaceTexture, surfaceAttribs, 0)
            if (eglSurface == EGL14.EGL_NO_SURFACE) return false

            if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) return false
            EGL14.eglSwapInterval(eglDisplay, 1)
            return true
        }

        private fun releaseEgl() {
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (eglSurface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, eglSurface)
                }
                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(eglDisplay, eglContext)
                }
                EGL14.eglTerminate(eglDisplay)
            }
            eglSurface = EGL14.EGL_NO_SURFACE
            eglContext = EGL14.EGL_NO_CONTEXT
            eglDisplay = EGL14.EGL_NO_DISPLAY
        }
    }

    companion object {
        private const val TAG = "SocietyGlView"
    }
}
