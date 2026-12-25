package com.example.game.gl

import android.content.res.AssetManager
import android.opengl.GLES30
import android.opengl.Matrix
import com.example.game.engine.AppearancePresets
import com.example.game.engine.CameraMode
import com.example.game.engine.GameMode
import com.example.game.engine.HudUiState
import com.example.game.engine.MatchPhase
import com.example.game.engine.PitchSpec
import com.example.game.engine.PlayerAppearance
import com.example.game.engine.PlayerRole
import com.example.game.engine.PlayerState
import com.example.game.engine.SocietyEngine
import com.example.game.engine.Team
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * High-performance OpenGL ES 3.0 renderer for Society 7v7.
 * Supports:
 * - Cinematic gliding stadium menu preview camera
 * - Close-up 3D hero turntable camera in Player Customizer
 * - TV Broadcast & Dynamic Pro gameplay cameras
 * - Real-time shadow map, multisampled HDR scene, bloom and filmic tone mapping
 * - Automatic quality tier that steps down when the device cannot hold the frame rate
 * - Custom home & rival club kits, custom P1 cleats/skin/hair, and reactive shouting crowd animation
 */
class SocietyRenderer(
    private val engine: SocietyEngine,
    private val assets: AssetManager,
    private val onHudSnapshot: (HudUiState) -> Unit,
    private val onPortrait: (IntArray, Int) -> Unit = { _, _ -> }
) {

    private var charProgram = 0
    private var staticArenaProgram = 0
    private var turfProgram = 0
    private var ballProgram = 0
    private var netProgram = 0
    private var haloProgram = 0
    private var fxProgram = 0
    private var shadowProgram = 0
    private var boardProgram = 0
    private var bloomDownProgram = 0
    private var bloomUpProgram = 0
    private var compositeProgram = 0

    private val targets = RenderTargets()
    /** Rigged player; when the asset is missing the sculpted fallback character is used. */
    private var playerModel: PlayerModel? = null
    private var grassTexture = 0
    private var boardTexture = 0
    private var emptyVao = 0
    private val shadowVP = FloatArray(16)
    private val shadowView = FloatArray(16)
    private val identity = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private var shadowPass = false
    private var sModel = 0
    private var cNumber = 0

    private var portraitLook: PlayerAppearance? = null
    private var portraitKit: AppearancePresets.KitPalette? = null
    private var surfaceW = 1
    private var surfaceH = 1

    /** Current quality. Lowered automatically unless [adaptiveQuality] is off. */
    var tier: RenderTier = RenderTier.HIGH
        private set
    var adaptiveQuality: Boolean = true
    private var tierSampleTime = 0f
    private var tierSampleFrames = -90
    private var slowWindows = 0

    private var cModel = 0; private var cViewProj = 0; private var cCamPos = 0
    private var cBaseCol = 0; private var cAccentCol = 0; private var cPattern = 0
    private var cShininess = 0; private var cRim = 0; private var cAlpha = 0

    private var saViewProj = 0; private var saCamPos = 0
    private var saTime = 0; private var saCheerAmp = 0; private var saCheerFreq = 0

    private var tViewProj = 0; private var tCamPos = 0; private var tTime = 0
    private var tShadows = 0; private var tShadowCount = 0; private var tP1Ring = 0
    private var tShotAim = 0; private var tDrillTarget = 0

    private var bModel = 0; private var bViewProj = 0; private var bCamPos = 0

    private var nModel = 0; private var nViewProj = 0; private var nRipple = 0
    private var nColor = 0; private var nTiling = 0; private var nThick = 0; private var nBaseAlpha = 0

    private var hModel = 0; private var hViewProj = 0; private var hColA = 0; private var hColB = 0; private var hMode = 0

    private var fxModel = 0; private var fxViewProj = 0; private var fxColA = 0; private var fxColB = 0
    private var fxAlpha = 0; private var fxMode = 0

    private var sphereMesh: GlMesh? = null
    private var coneMesh: GlMesh? = null
    private var turfPlaneMesh: GlMesh? = null
    private var quadMesh: GlMesh? = null
    private var goalNetMesh: GlMesh? = null
    private var stadiumBatchMesh: StaticColorMesh? = null
    private var goalFrameMesh: StaticColorMesh? = null
    private var boardMesh: GlMesh? = null
    private var bladeMesh: GlMesh? = null
    private var proMeshes: CharacterMeshFactory.ProCharacterMeshes? = null

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val viewProjMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val rootMatrix = FloatArray(16)
    private val limbMatrix = FloatArray(16)
    private val tempMatrix = FloatArray(16)
    private val shadowUniformBuffer = FloatArray(15 * 4)
    private val projectIn = FloatArray(4)
    private val projectOut = FloatArray(4)

    private var camLookX = 0f
    private var camLookY = 0.25f
    private var camLookZ = -1.6f
    private var camPosX = 0f
    private var camPosY = 25.8f
    private var camPosZ = 39.8f
    private var screenAspect = 16f / 9f

    private var lastFrameNanos = 0L
    private var elapsedTime = 0f
    private var hudEmitAccum = 0f
    private var initialized = false

    fun onSurfaceCreated() {
        targets.detectHdrSupport()
        Shaders.hdrTargets = targets.hdr
        GLES30.glClearColor(0.02f, 0.03f, 0.06f, 1.0f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)

        charProgram = Shaders.compileProgram(Shaders.STANDARD_VS, Shaders.CHARACTER_FS)
        staticArenaProgram = Shaders.compileProgram(Shaders.STATIC_ARENA_VS, Shaders.STATIC_ARENA_FS)
        turfProgram = Shaders.compileProgram(Shaders.TURF_VS, Shaders.TURF_FS)
        ballProgram = Shaders.compileProgram(Shaders.STANDARD_VS, Shaders.BALL_FS)
        netProgram = Shaders.compileProgram(Shaders.NET_VS, Shaders.NET_FS)
        haloProgram = Shaders.compileProgram(Shaders.HALO_VS, Shaders.HALO_FS)
        fxProgram = Shaders.compileProgram(Shaders.HALO_VS, Shaders.FX_FS)
        shadowProgram = Shaders.compileProgram(Shaders.SHADOW_VS, Shaders.SHADOW_FS)
        boardProgram = Shaders.compileProgram(Shaders.BOARD_VS, Shaders.BOARD_FS)
        bloomDownProgram = Shaders.compileProgram(Shaders.POST_VS, Shaders.BLOOM_DOWN_FS)
        bloomUpProgram = Shaders.compileProgram(Shaders.POST_VS, Shaders.BLOOM_UP_FS)
        compositeProgram = Shaders.compileProgram(Shaders.POST_VS, Shaders.COMPOSITE_FS)

        cacheUniforms()

        val rawSphere = MeshBuilder.createSphereRaw(stacks = 24, slices = 36)

        sphereMesh = GlMesh(rawSphere.vertices, rawSphere.indices)
        coneMesh = MeshBuilder.createInvertedCone(slices = 14)
        turfPlaneMesh = MeshBuilder.createHorizontalPlane(width = 170f, depth = 150f, subX = 2, subZ = 2)
        quadMesh = MeshBuilder.createVerticalQuad(1f, 1f)
        goalNetMesh = MeshBuilder.createGoalNet(
            depth = PitchSpec.GOAL_DEPTH,
            halfW = PitchSpec.GOAL_HALF_WIDTH,
            height = PitchSpec.GOAL_HEIGHT
        )
        stadiumBatchMesh = StadiumBuilder.buildArena(crowdDensity = 0.86f)
        goalFrameMesh = StadiumBuilder.buildGoals()
        boardMesh = StadiumBuilder.buildBoards()
        bladeMesh = StadiumBuilder.buildGrassBlades()
        grassTexture = SurfaceTextures.createGrass()
        boardTexture = SurfaceTextures.load(assets, "arena/placas.png")
        val vao = IntArray(1)
        GLES30.glGenVertexArrays(1, vao, 0)
        emptyVao = vao[0]
        bindSamplerUnits()
        playerModel = PlayerModel.load(assets)
        if (playerModel == null) proMeshes = CharacterMeshFactory.buildAll()

        lastFrameNanos = System.nanoTime()
        initialized = true
    }

    /** Units: 0 = grass / LED text / post source, 1 = bloom, 2 = shadow map. */
    private fun bindSamplerUnits() {
        fun unit(program: Int, name: String, index: Int) {
            GLES30.glUseProgram(program)
            GLES30.glUniform1i(GLES30.glGetUniformLocation(program, name), index)
        }
        for (program in intArrayOf(charProgram, staticArenaProgram, turfProgram, ballProgram)) unit(program, "uShadowMap", 2)
        unit(turfProgram, "uGrass", 0)
        unit(staticArenaProgram, "uGrass", 0)
        unit(boardProgram, "uText", 0)
        unit(bloomDownProgram, "uTex", 0)
        unit(bloomUpProgram, "uTex", 0)
        unit(compositeProgram, "uScene", 0)
        unit(compositeProgram, "uBloom", 1)
    }

    private fun cacheUniforms() {
        cNumber = GLES30.glGetUniformLocation(charProgram, "uNumber")
        sModel = GLES30.glGetUniformLocation(shadowProgram, "uModel")
        cModel = GLES30.glGetUniformLocation(charProgram, "uModel")
        cViewProj = GLES30.glGetUniformLocation(charProgram, "uViewProj")
        cCamPos = GLES30.glGetUniformLocation(charProgram, "uCamPos")
        cBaseCol = GLES30.glGetUniformLocation(charProgram, "uBaseColor")
        cAccentCol = GLES30.glGetUniformLocation(charProgram, "uAccentColor")
        cPattern = GLES30.glGetUniformLocation(charProgram, "uPattern")
        cShininess = GLES30.glGetUniformLocation(charProgram, "uShininess")
        cRim = GLES30.glGetUniformLocation(charProgram, "uRimStrength")
        cAlpha = GLES30.glGetUniformLocation(charProgram, "uAlpha")

        saViewProj = GLES30.glGetUniformLocation(staticArenaProgram, "uViewProj")
        saCamPos = GLES30.glGetUniformLocation(staticArenaProgram, "uCamPos")
        saTime = GLES30.glGetUniformLocation(staticArenaProgram, "uTime")
        saCheerAmp = GLES30.glGetUniformLocation(staticArenaProgram, "uCheerAmp")
        saCheerFreq = GLES30.glGetUniformLocation(staticArenaProgram, "uCheerFreq")

        tViewProj = GLES30.glGetUniformLocation(turfProgram, "uViewProj")
        tCamPos = GLES30.glGetUniformLocation(turfProgram, "uCamPos")
        tTime = GLES30.glGetUniformLocation(turfProgram, "uTime")
        tShadows = GLES30.glGetUniformLocation(turfProgram, "uShadows")
        tShadowCount = GLES30.glGetUniformLocation(turfProgram, "uShadowCount")
        tP1Ring = GLES30.glGetUniformLocation(turfProgram, "uP1Ring")
        tShotAim = GLES30.glGetUniformLocation(turfProgram, "uShotAim")
        tDrillTarget = GLES30.glGetUniformLocation(turfProgram, "uDrillTarget")

        bModel = GLES30.glGetUniformLocation(ballProgram, "uModel")
        bViewProj = GLES30.glGetUniformLocation(ballProgram, "uViewProj")
        bCamPos = GLES30.glGetUniformLocation(ballProgram, "uCamPos")

        nModel = GLES30.glGetUniformLocation(netProgram, "uModel")
        nViewProj = GLES30.glGetUniformLocation(netProgram, "uViewProj")
        nRipple = GLES30.glGetUniformLocation(netProgram, "uRipple")
        nColor = GLES30.glGetUniformLocation(netProgram, "uNetColor")
        nTiling = GLES30.glGetUniformLocation(netProgram, "uTiling")
        nThick = GLES30.glGetUniformLocation(netProgram, "uThickness")
        nBaseAlpha = GLES30.glGetUniformLocation(netProgram, "uBaseAlpha")

        hModel = GLES30.glGetUniformLocation(haloProgram, "uModel")
        hViewProj = GLES30.glGetUniformLocation(haloProgram, "uViewProj")
        hColA = GLES30.glGetUniformLocation(haloProgram, "uColorA")
        hColB = GLES30.glGetUniformLocation(haloProgram, "uColorB")
        hMode = GLES30.glGetUniformLocation(haloProgram, "uMode")

        fxModel = GLES30.glGetUniformLocation(fxProgram, "uModel")
        fxViewProj = GLES30.glGetUniformLocation(fxProgram, "uViewProj")
        fxColA = GLES30.glGetUniformLocation(fxProgram, "uColorA")
        fxColB = GLES30.glGetUniformLocation(fxProgram, "uColorB")
        fxAlpha = GLES30.glGetUniformLocation(fxProgram, "uAlpha")
        fxMode = GLES30.glGetUniformLocation(fxProgram, "uFxMode")
    }

    fun onSurfaceChanged(width: Int, height: Int) {
        surfaceW = width.coerceAtLeast(1)
        surfaceH = height.coerceAtLeast(1)
        allocateTargets()
        screenAspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
    }

    fun forceTier(value: RenderTier) {
        adaptiveQuality = false
        tier = value
        allocateTargets()
    }

    private fun allocateTargets() {
        // Above 1080 lines the extra pixels cost far more than they show on a phone.
        val cap = (1080f / surfaceH).coerceAtMost(1f)
        val scale = cap * tier.scale
        targets.allocateScene((surfaceW * scale).toInt(), (surfaceH * scale).toInt(), tier.samples)
        targets.allocateShadow(tier.shadowSize)
    }

    /** Drops one tier after about four seconds below roughly 45 frames per second. */
    private fun adaptQuality(rawDt: Float) {
        if (!adaptiveQuality || tier == RenderTier.LOW) return
        tierSampleFrames++
        if (tierSampleFrames <= 0) return
        tierSampleTime += rawDt.coerceAtMost(0.05f)
        if (tierSampleFrames < 90) return
        val average = tierSampleTime / tierSampleFrames
        tierSampleFrames = 0
        tierSampleTime = 0f
        slowWindows = if (average > 0.022f) slowWindows + 1 else 0
        if (slowWindows >= 2) {
            slowWindows = 0
            tierSampleFrames = -30
            tier = if (tier == RenderTier.HIGH) RenderTier.MEDIUM else RenderTier.LOW
            allocateTargets()
        }
    }

    fun onDrawFrame() {
        if (!initialized) return

        val now = System.nanoTime()
        val rawDt = ((now - lastFrameNanos) / 1_000_000_000.0).toFloat()
        lastFrameNanos = now
        val dt = rawDt.coerceIn(0.001f, 0.033f)
        elapsedTime += dt
        adaptQuality(rawDt)

        engine.update(dt)
        updatePortrait()
        updateCamera(dt)

        drawShadowMap()
        targets.beginScene()
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, targets.shadowTexture)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        for (program in intArrayOf(charProgram, staticArenaProgram, turfProgram, ballProgram)) {
            GLES30.glUseProgram(program)
            GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(program, "uShadowVP"), 1, false, shadowVP, 0)
            GLES30.glUniform1f(GLES30.glGetUniformLocation(program, "uShadowTexel"), 1f / targets.shadowSize)
        }

        drawNightSky()
        drawTurfPitch()
        drawBatchedStadium()
        drawBoards()

        for (player in engine.players) {
            if (!player.active) continue
            drawPlayer(player)
        }

        val p1 = engine.players[0]
        if (engine.gameMode == GameMode.PENALTIES && !isPresentation()) {
            if (engine.shootout.showAim) drawPenaltyAim()
        } else if (!isPresentation()) {
            drawP1FloatingMarker(p1)
        }
        drawBallTrail()
        drawSoccerBall()
        drawNetsAndFences()
        drawFxParticles()
        drawFloodlightHalos()
        targets.resolveScene()
        drawPostProcessing()

        hudEmitAccum += dt
        if (hudEmitAccum >= 0.016f) {
            hudEmitAccum = 0f
            val (headX, headY, visible) = projectToScreen(p1.x, p1.y + 3.55f, p1.z)
            val (_, footY, _) = projectToScreen(p1.x, 0.0f, p1.z + 1.05f)
            onHudSnapshot(engine.buildHudState(headX, headY, footY, visible))
        }
    }

    private fun isPresentation(): Boolean =
        engine.phase == MatchPhase.CUSTOMIZE_SHOWCASE || engine.phase == MatchPhase.MENU_PREVIEW

    /** Orthographic shadow camera fitted to the pitch, or to the player in the close-up screen. */
    private fun updateShadowCamera() {
        val p1 = engine.players[0]
        val close = isPresentation()
        val cx = if (close) p1.x else 0f
        val cz = if (close) p1.z else 0f
        val ex = if (close) 2.4f else PitchSpec.HALF_LENGTH + 2.2f
        val ez = if (close) 2.4f else PitchSpec.HALF_WIDTH + 0.8f
        val ey = if (close) 3.2f else 3.3f
        Matrix.setLookAtM(shadowView, 0, cx - 0.4459f * 60f, 0.7927f * 60f, cz + 0.4162f * 60f, cx, 0f, cz, 0f, 1f, 0f)
        var minX = 1e9f; var maxX = -1e9f; var minY = 1e9f; var maxY = -1e9f; var minZ = 1e9f; var maxZ = -1e9f
        for (i in 0 until 8) {
            projectIn[0] = cx + if (i and 1 == 0) -ex else ex
            projectIn[1] = if (i and 2 == 0) 0f else ey
            projectIn[2] = cz + if (i and 4 == 0) -ez else ez
            projectIn[3] = 1f
            Matrix.multiplyMV(projectOut, 0, shadowView, 0, projectIn, 0)
            minX = minOf(minX, projectOut[0]); maxX = maxOf(maxX, projectOut[0])
            minY = minOf(minY, projectOut[1]); maxY = maxOf(maxY, projectOut[1])
            minZ = minOf(minZ, -projectOut[2]); maxZ = maxOf(maxZ, -projectOut[2])
        }
        Matrix.orthoM(tempMatrix, 0, minX, maxX, minY, maxY, minZ - 2f, maxZ + 2f)
        Matrix.multiplyMM(shadowVP, 0, tempMatrix, 0, shadowView, 0)
    }

    private fun drawShadowMap() {
        updateShadowCamera()
        targets.beginShadow()
        GLES30.glUseProgram(shadowProgram)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(shadowProgram, "uViewProj"), 1, false, shadowVP, 0)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glPolygonOffset(1.5f, 3f)

        shadowPass = true
        for (player in engine.players) if (player.active) drawPlayer(player)
        shadowPass = false

        val b = engine.ball
        val r = PitchSpec.BALL_RADIUS
        GLES30.glUseProgram(shadowProgram)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, b.x, b.y, b.z)
        Matrix.scaleM(modelMatrix, 0, r, r, r)
        GLES30.glUniformMatrix4fv(sModel, 1, false, modelMatrix, 0)
        sphereMesh?.draw()
        GLES30.glUniformMatrix4fv(sModel, 1, false, identity, 0)
        goalFrameMesh?.draw()

        GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun drawBoards() {
        val mesh = boardMesh ?: return
        GLES30.glUseProgram(boardProgram)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, boardTexture)
        GLES30.glUniformMatrix4fv(GLES30.glGetUniformLocation(boardProgram, "uViewProj"), 1, false, viewProjMatrix, 0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(boardProgram, "uTime"), elapsedTime)
        GLES30.glUniform1f(
            GLES30.glGetUniformLocation(boardProgram, "uGoal"),
            if (engine.phase == MatchPhase.GOAL_CELEBRATION) 1f else 0f
        )
        mesh.draw()
    }

    private fun fullScreenPass() {
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
    }

    private fun drawPostProcessing() {
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindVertexArray(emptyVao)

        val levels = RenderTargets.BLOOM_LEVELS
        GLES30.glUseProgram(bloomDownProgram)
        val downTexel = GLES30.glGetUniformLocation(bloomDownProgram, "uTexel")
        val threshold = GLES30.glGetUniformLocation(bloomDownProgram, "uThreshold")
        for (i in 0 until levels) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, targets.bloomFbos[i])
            GLES30.glViewport(0, 0, targets.bloomW[i], targets.bloomH[i])
            val srcW = if (i == 0) targets.width else targets.bloomW[i - 1]
            val srcH = if (i == 0) targets.height else targets.bloomH[i - 1]
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, if (i == 0) targets.sceneTexture else targets.bloomTextures[i - 1])
            GLES30.glUniform2f(downTexel, 1f / srcW, 1f / srcH)
            GLES30.glUniform1f(threshold, if (i == 0) 1.15f else 0f)
            fullScreenPass()
        }

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glUseProgram(bloomUpProgram)
        val upTexel = GLES30.glGetUniformLocation(bloomUpProgram, "uTexel")
        for (i in levels - 1 downTo 1) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, targets.bloomFbos[i - 1])
            GLES30.glViewport(0, 0, targets.bloomW[i - 1], targets.bloomH[i - 1])
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, targets.bloomTextures[i])
            GLES30.glUniform2f(upTexel, 1f / targets.bloomW[i], 1f / targets.bloomH[i])
            fullScreenPass()
        }
        GLES30.glDisable(GLES30.GL_BLEND)

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, surfaceW, surfaceH)
        GLES30.glUseProgram(compositeProgram)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, targets.sceneTexture)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, targets.bloomTextures[0])
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(compositeProgram, "uExposure"), EXPOSURE)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(compositeProgram, "uBloomAmount"), 0.20f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(compositeProgram, "uSeed"), (elapsedTime * 60f) % 61f)
        fullScreenPass()

        GLES30.glBindVertexArray(0)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    fun release() {
        initialized = false
        portraitLook = null
        targets.release()
        GLES30.glDeleteTextures(2, intArrayOf(grassTexture, boardTexture), 0)
        GLES30.glDeleteVertexArrays(1, intArrayOf(emptyVao), 0)
        grassTexture = 0; boardTexture = 0; emptyVao = 0
        goalFrameMesh?.release(); goalFrameMesh = null
        boardMesh?.release(); boardMesh = null
        bladeMesh?.release(); bladeMesh = null
        sphereMesh?.release(); sphereMesh = null
        coneMesh?.release(); coneMesh = null
        turfPlaneMesh?.release(); turfPlaneMesh = null
        quadMesh?.release(); quadMesh = null
        goalNetMesh?.release(); goalNetMesh = null
        stadiumBatchMesh?.release(); stadiumBatchMesh = null
        proMeshes?.release(); proMeshes = null
        playerModel?.release(); playerModel = null
    }

    private fun updateCamera(dt: Float) {
        val ball = engine.ball
        val p1 = engine.players[0]
        val phase = engine.phase
        val isFixedWide = engine.cameraMode == CameraMode.BROADCAST

        // Compensate distance slightly on narrower/tablet aspect ratios so both goals stay 100% visible
        val aspectScale = (1.76f / screenAspect.coerceIn(1.15f, 2.2f)).coerceIn(0.95f, 1.48f)

        val targetLookX: Float
        val targetLookY: Float
        val targetLookZ: Float
        val targetCamX: Float
        val targetCamY: Float
        val targetCamZ: Float
        val fov: Float

        when (phase) {
            MatchPhase.CUSTOMIZE_SHOWCASE -> {
                // Portrait framing with the player on the left half of the screen
                targetLookX = p1.x + 1.60f
                targetLookY = 1.50f
                targetLookZ = p1.z
                targetCamX = p1.x + 1.54f
                targetCamY = 1.85f
                targetCamZ = p1.z + 5.85f
                fov = 33f
            }
            MatchPhase.MENU_PREVIEW -> {
                // The player waits at midfield, on the right side of the menu, with a slow drift
                val sweep = sin(elapsedTime * 0.22f)
                targetLookX = p1.x - 1.75f
                targetLookY = 1.70f
                targetLookZ = p1.z
                targetCamX = p1.x - 1.95f + sweep * 0.55f
                targetCamY = 1.75f
                targetCamZ = p1.z + 6.6f
                fov = 33f
            }
            else -> if (engine.gameMode == GameMode.PENALTIES) {
                targetLookX = PitchSpec.HALF_LENGTH
                targetLookY = 1.25f
                targetLookZ = 0.35f
                targetCamX = PitchSpec.HALF_LENGTH - 16.8f
                targetCamY = 4.9f
                targetCamZ = 3.4f
                fov = 34f
            } else if (isFixedWide) {
                // Television framing: almost the whole pitch, sliding gently with the play
                val follow = (ball.x * 0.7f + p1.x * 0.3f).coerceIn(-15f, 15f)
                targetLookX = follow * 0.24f
                targetLookY = 0.2f
                targetLookZ = 0.1f
                targetCamX = follow * 0.18f
                targetCamY = 20.6f * aspectScale
                targetCamZ = 34.2f * aspectScale
                fov = 36.5f
            } else {
                // Close follow camera
                targetLookX = (ball.x * 0.55f + p1.x * 0.45f).coerceIn(-16f, 16f)
                targetLookY = 0.5f
                targetLookZ = (ball.z * 0.35f + p1.z * 0.35f - 0.6f).coerceIn(-6f, 6f)
                targetCamX = targetLookX * 0.88f
                targetCamY = 13.2f * aspectScale
                targetCamZ = targetLookZ + 20.5f * aspectScale
                fov = 36f
            }
        }

        val smoothRate = when {
            phase == MatchPhase.CUSTOMIZE_SHOWCASE -> 7.5f
            isFixedWide && phase != MatchPhase.MENU_PREVIEW -> 3.2f
            else -> 4.5f
        }
        val smooth = (dt * smoothRate).coerceAtMost(1f)
        camLookX += (targetLookX - camLookX) * smooth
        camLookY += (targetLookY - camLookY) * smooth
        camLookZ += (targetLookZ - camLookZ) * smooth
        camPosX += (targetCamX - camPosX) * smooth
        camPosY += (targetCamY - camPosY) * smooth
        camPosZ += (targetCamZ - camPosZ) * smooth

        // Keep fixed wide camera completely steady (no shake or FOV jump)
        val allowJuice = !isFixedWide && phase != MatchPhase.CUSTOMIZE_SHOWCASE && phase != MatchPhase.MENU_PREVIEW
        val shake = if (allowJuice) engine.cameraShake * 0.6f else 0f
        val shakeX = if (shake > 0.002f) sin(elapsedTime * 57f) * shake else 0f
        val shakeY = if (shake > 0.002f) cos(elapsedTime * 63f) * shake * 0.7f else 0f
        val punchedFov = (fov + if (allowJuice) engine.cameraFovPunch * 0.55f else 0f).coerceIn(28f, 52f)

        Matrix.perspectiveM(projMatrix, 0, punchedFov, screenAspect, 0.5f, 200f)
        Matrix.setLookAtM(
            viewMatrix, 0,
            camPosX + shakeX, camPosY + shakeY, camPosZ,
            camLookX + shakeX * 0.65f, camLookY + shakeY * 0.45f, camLookZ,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)
    }

    private fun projectToScreen(wx: Float, wy: Float, wz: Float): Triple<Float, Float, Boolean> {
        projectIn[0] = wx; projectIn[1] = wy; projectIn[2] = wz; projectIn[3] = 1f
        Matrix.multiplyMV(projectOut, 0, viewProjMatrix, 0, projectIn, 0)
        if (projectOut[3] <= 0.1f) return Triple(0.5f, 0.5f, false)
        val sx = (projectOut[0] / projectOut[3] + 1f) * 0.5f
        val sy = (1f - projectOut[1] / projectOut[3]) * 0.5f
        return Triple(sx, sy, sx in -0.05f..1.05f && sy in -0.05f..1.05f)
    }

    private fun drawNightSky() {
        val quad = quadMesh ?: return
        GLES30.glUseProgram(haloProgram)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, camLookX, 34f, -92f)
        Matrix.scaleM(modelMatrix, 0, 420f, 92f, 1f)
        GLES30.glUniformMatrix4fv(hModel, 1, false, modelMatrix, 0)
        GLES30.glUniformMatrix4fv(hViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniform3f(hColA, 0.04f, 0.07f, 0.13f)
        GLES30.glUniform3f(hColB, 0.13f, 0.21f, 0.31f)
        GLES30.glUniform1i(hMode, 0)
        quad.draw()

        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
    }

    private fun drawTurfPitch() {
        val turf = turfPlaneMesh ?: return
        GLES30.glUseProgram(turfProgram)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, grassTexture)
        GLES30.glUniformMatrix4fv(tViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniform3f(tCamPos, camPosX, camPosY, camPosZ)
        GLES30.glUniform1f(tTime, elapsedTime)

        var idx = 0
        for (p in engine.players) {
            if (!p.active || idx >= 14) continue
            shadowUniformBuffer[idx * 4] = p.x
            shadowUniformBuffer[idx * 4 + 1] = p.z
            shadowUniformBuffer[idx * 4 + 2] = 0.92f + p.y * 0.18f
            shadowUniformBuffer[idx * 4 + 3] = (0.85f - p.y * 0.22f).coerceIn(0.25f, 0.90f)
            idx++
        }
        val b = engine.ball
        val ballHeight = (b.y - PitchSpec.BALL_RADIUS).coerceAtLeast(0f)
        shadowUniformBuffer[idx * 4] = b.x + ballHeight * 0.15f
        shadowUniformBuffer[idx * 4 + 1] = b.z - ballHeight * 0.08f
        shadowUniformBuffer[idx * 4 + 2] = 0.42f + ballHeight * 0.18f
        shadowUniformBuffer[idx * 4 + 3] = (0.95f - ballHeight * 0.18f).coerceIn(0.18f, 0.95f)
        idx++

        GLES30.glUniform4fv(tShadows, idx, shadowUniformBuffer, 0)
        GLES30.glUniform1i(tShadowCount, idx)

        val p1 = engine.players[0]
        // The ring is a gameplay aid, so it stays out of the menu and close-up shots.
        GLES30.glUniform4f(tP1Ring, if (isPresentation() || engine.gameMode == GameMode.PENALTIES) 999f else p1.x, p1.z, engine.p1CallPassPulse, if (b.ownerId == p1.id) 1f else 0f)
        GLES30.glUniform4f(
            tShotAim,
            engine.shotAimX,
            engine.shotAimZ,
            engine.shotCharge,
            if (engine.shotSweetSpot) 1f else 0f
        )
        GLES30.glUniform4f(
            tDrillTarget,
            engine.drillTargetX,
            engine.drillTargetZ,
            engine.drillTargetRadius,
            engine.drillTargetMode.toFloat()
        )
        turf.draw()
        if (isPresentation() && tier != RenderTier.LOW) {
            GLES30.glDisable(GLES30.GL_CULL_FACE)
            bladeMesh?.draw()
            GLES30.glEnable(GLES30.GL_CULL_FACE)
        }
    }

    private fun drawBatchedStadium() {
        val batch = stadiumBatchMesh ?: return
        GLES30.glUseProgram(staticArenaProgram)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, grassTexture)
        GLES30.glUniformMatrix4fv(saViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniform3f(saCamPos, camPosX, camPosY, camPosZ)
        GLES30.glUniform1f(saTime, elapsedTime)
        val excitement = engine.crowdExcitement.coerceIn(0f, 1f)
        val isGoal = engine.phase == MatchPhase.GOAL_CELEBRATION
        val amp = if (isGoal) 0.42f else (0.01f + excitement * excitement * 0.16f)
        val freq = if (isGoal) 11.5f else (2.4f + excitement * 5.8f)
        GLES30.glUniform1f(saCheerAmp, amp)
        GLES30.glUniform1f(saCheerFreq, freq)
        val kit = engine.currentHomeKit()
        val away = engine.awayClub
        GLES30.glUniform3f(GLES30.glGetUniformLocation(staticArenaProgram, "uHomeColor"), kit.primaryR, kit.primaryG, kit.primaryB)
        GLES30.glUniform3f(GLES30.glGetUniformLocation(staticArenaProgram, "uAwayColor"), away.jerseyR, away.jerseyG, away.jerseyB)
        batch.draw(essentialOnly = tier == RenderTier.LOW)
        goalFrameMesh?.draw()
    }

    private fun setupCharShader(
        r: Float, g: Float, b: Float,
        ar: Float = r, ag: Float = g, ab: Float = b,
        pattern: Int = 0, shininess: Float = 28f, rim: Float = 0.35f, alpha: Float = 1f
    ) {
        if (shadowPass) return
        GLES30.glUniform3f(cBaseCol, r, g, b)
        GLES30.glUniform3f(cAccentCol, ar, ag, ab)
        GLES30.glUniform1i(cPattern, pattern)
        GLES30.glUniform1f(cShininess, shininess)
        GLES30.glUniform1f(cRim, rim)
        GLES30.glUniform1f(cAlpha, alpha)
    }

    private fun drawMesh(mesh: GlMesh, mat: FloatArray) {
        GLES30.glUniformMatrix4fv(if (shadowPass) sModel else cModel, 1, false, mat, 0)
        mesh.draw()
    }

    private fun drawPlayer(p: PlayerState) {
        val model = playerModel
        if (model == null) {
            drawProCharacter(p)
            return
        }
        model.pose(p, elapsedTime, engine.phase == MatchPhase.CUSTOMIZE_SHOWCASE)
        if (shadowPass) {
            model.drawShadow(shadowVP)
        } else {
            val home = p.team == Team.HOME
            val kit = if (home) engine.currentHomeKit() else engine.awayClub.toKitPalette()
            val originalCrest = home && engine.profile.currentClubId < 0 && p.role != PlayerRole.GK
            model.draw(
                p, kit, originalCrest, viewProjMatrix, camPosX, camPosY, camPosZ,
                shadowVP, 1f / targets.shadowSize
            )
        }
    }

    /**
     * Fallback used when the player model asset is missing. Renders a sculpted Pixar-style professional 3D character modeled after the reference portrait:
     * sculpted head with rosy cheeks & button nose, curved ears, multi-layer glossy brown eyes
     * with dual studio catchlights, arched eyelashes & eyebrows, warm smile, layered swept hair,
     * flared raglan V-neck jersey with left-chest striped shield crest + gold star, tailored shorts
     * with red hem trim & mini thigh crest, 5-fingered sculpted hands, ribbed high football socks,
     * and pro striped sneakers with 3D criss-cross white laces.
     */
    private fun drawProCharacter(p: PlayerState) {
        val pm = proMeshes ?: return

        if (!shadowPass) {
            GLES30.glUseProgram(charProgram)
            GLES30.glUniformMatrix4fv(cViewProj, 1, false, viewProjMatrix, 0)
            GLES30.glUniform3f(cCamPos, camPosX, camPosY, camPosZ)
            GLES30.glUniform1i(cNumber, p.appearance.number.coerceIn(0, 99))
        }

        val isHome = p.team == Team.HOME
        val isGk = p.role == PlayerRole.GK
        val homeKit = engine.currentHomeKit()
        val awayClub = engine.awayClub

        val jerseyR: Float; val jerseyG: Float; val jerseyB: Float
        val accentR: Float; val accentG: Float; val accentB: Float
        val shortsR: Float; val shortsG: Float; val shortsB: Float
        val trimR: Float; val trimG: Float; val trimB: Float
        val socksR: Float; val socksG: Float; val socksB: Float

        when {
            isHome && isGk -> {
                jerseyR = 0.24f; jerseyG = 0.84f; jerseyB = 0.28f
                accentR = 0.08f; accentG = 0.34f; accentB = 0.12f
                shortsR = 0.10f; shortsG = 0.12f; shortsB = 0.15f
                trimR = 0.24f; trimG = 0.84f; trimB = 0.28f
                socksR = 0.10f; socksG = 0.12f; socksB = 0.15f
            }
            !isHome && isGk -> {
                jerseyR = 0.96f; jerseyG = 0.50f; jerseyB = 0.10f
                accentR = 0.16f; accentG = 0.14f; accentB = 0.13f
                shortsR = 0.12f; shortsG = 0.13f; shortsB = 0.16f
                trimR = 0.96f; trimG = 0.50f; trimB = 0.10f
                socksR = 0.12f; socksG = 0.13f; socksB = 0.16f
            }
            isHome -> {
                jerseyR = homeKit.primaryR; jerseyG = homeKit.primaryG; jerseyB = homeKit.primaryB
                accentR = homeKit.accentR; accentG = homeKit.accentG; accentB = homeKit.accentB
                shortsR = homeKit.shortsR; shortsG = homeKit.shortsG; shortsB = homeKit.shortsB
                trimR = homeKit.shortsTrimR; trimG = homeKit.shortsTrimG; trimB = homeKit.shortsTrimB
                socksR = homeKit.socksR; socksG = homeKit.socksG; socksB = homeKit.socksB
            }
            else -> {
                jerseyR = awayClub.jerseyR; jerseyG = awayClub.jerseyG; jerseyB = awayClub.jerseyB
                accentR = awayClub.accentR; accentG = awayClub.accentG; accentB = awayClub.accentB
                shortsR = awayClub.shortsR; shortsG = awayClub.shortsG; shortsB = awayClub.shortsB
                trimR = awayClub.accentR; trimG = awayClub.accentG; trimB = awayClub.accentB
                socksR = awayClub.shortsR; socksG = awayClub.shortsG; socksB = awayClub.shortsB
            }
        }

        val runAmp = p.speedNorm.coerceIn(0f, 1.25f)
        val isShowcase = engine.phase == MatchPhase.CUSTOMIZE_SHOWCASE
        val idleBreath = if (runAmp < 0.08f) sin(elapsedTime * 2.4f + p.id) * 0.012f else 0f
        val stride = sin(p.animPhase) * runAmp
        val bob = abs(sin(p.animPhase)) * 0.085f * runAmp + idleBreath
        val leanForward = runAmp * 13f + p.dribbleAnim * 10f
        val spinExtra = p.dribbleAnim * 360f
        val diveRoll = p.diveAnim * p.diveDir * 68f
        val jumpY = p.y + bob + sin(p.celebrateAnim * PI.toFloat()) * 0.55f
        val yawDeg = Math.toDegrees(p.facing.toDouble()).toFloat() + spinExtra

        Matrix.setIdentityM(rootMatrix, 0)
        Matrix.translateM(rootMatrix, 0, p.x, jumpY, p.z)
        Matrix.rotateM(rootMatrix, 0, yawDeg, 0f, 1f, 0f)
        if (abs(diveRoll) > 0.1f) {
            Matrix.translateM(rootMatrix, 0, 0f, 0.45f, 0f)
            Matrix.rotateM(rootMatrix, 0, diveRoll, 0f, 0f, 1f)
            Matrix.translateM(rootMatrix, 0, 0f, -0.45f, 0f)
        }

        // 1. Tailored Flared Raglan V-Neck Jersey + Left-Chest Crest & Gold Star
        setupCharShader(jerseyR, jerseyG, jerseyB, accentR, accentG, accentB, pattern = 12, shininess = 18f, rim = 0.36f)
        System.arraycopy(rootMatrix, 0, tempMatrix, 0, 16)
        Matrix.translateM(tempMatrix, 0, 0f, 0.96f, 0f)
        Matrix.rotateM(tempMatrix, 0, leanForward, 1f, 0f, 0f)
        Matrix.scaleM(tempMatrix, 0, 0.58f, 0.68f, 0.54f)
        drawMesh(pm.jerseyTorso, tempMatrix)

        // 2. Tailored Shorts Pelvis
        setupCharShader(shortsR, shortsG, shortsB, trimR, trimG, trimB, pattern = 0, shininess = 14f, rim = 0.26f)
        System.arraycopy(rootMatrix, 0, tempMatrix, 0, 16)
        Matrix.translateM(tempMatrix, 0, 0f, 0.60f, 0f)
        Matrix.scaleM(tempMatrix, 0, 0.56f, 0.26f, 0.50f)
        drawMesh(pm.shortsPelvis, tempMatrix)

        val app = p.appearance
        val kickSwing = sin(p.kickAnim * PI.toFloat()) * 62f

        // 3. Sculpted Legs: Hemmed Shorts Leg + SSS Knee + Ribbed High Sock + Pro Striped Sneaker + 3D Laces
        for (iSide in 0..1) {
            val side = if (iSide == 0) -1f else 1f
            val hipSwing = if (side > 0f && p.kickAnim > 0.01f) -kickSwing else side * stride * 42f
            val kneeBend = (if (hipSwing > 0f) hipSwing * 0.52f else 10f * runAmp).coerceIn(0f, 50f)

            System.arraycopy(rootMatrix, 0, limbMatrix, 0, 16)
            Matrix.translateM(limbMatrix, 0, side * 0.145f, 0.60f, 0f)
            Matrix.rotateM(limbMatrix, 0, hipSwing, 1f, 0f, 0f)

            // Shorts leg with crimson hem trim (+ left thigh mini crest on +X leg!)
            val shortsPat = if (side > 0f) 17 else 13
            setupCharShader(shortsR, shortsG, shortsB, trimR, trimG, trimB, pattern = shortsPat, shininess = 14f, rim = 0.25f)
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -0.11f, 0f)
            Matrix.scaleM(tempMatrix, 0, 0.24f, 0.23f, 0.24f)
            drawMesh(pm.shortsLeg, tempMatrix)

            // Knee pivot
            Matrix.translateM(limbMatrix, 0, 0f, -0.22f, 0f)
            Matrix.rotateM(limbMatrix, 0, kneeBend, 1f, 0f, 0f)

            // Organic knee/upper shin (SSS Skin)
            setupCharShader(app.skinR, app.skinG, app.skinB, pattern = 15, shininess = 20f, rim = 0.22f)
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -0.055f, 0f)
            Matrix.scaleM(tempMatrix, 0, 0.165f, 0.16f, 0.165f)
            drawMesh(pm.legSkin, tempMatrix)

            // Ribbed High Football Sock
            setupCharShader(socksR, socksG, socksB, pattern = 0, shininess = 16f, rim = 0.26f)
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -0.195f, 0f)
            Matrix.scaleM(tempMatrix, 0, 0.175f, 0.24f, 0.175f)
            drawMesh(pm.ribbedSock, tempMatrix)

            // Pro Striped Sneaker (white midsole, white toe cap, twin diagonal white stripes, red ankle collar!)
            setupCharShader(app.bootR, app.bootG, app.bootB, pattern = 14, shininess = 42f, rim = 0.36f)
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -0.305f, 0.075f)
            Matrix.rotateM(tempMatrix, 0, side * 6f, 0f, 1f, 0f) // subtle natural outward foot stance
            Matrix.scaleM(tempMatrix, 0, 0.205f, 0.195f, 0.215f)
            drawMesh(pm.proSneaker, tempMatrix)

            // Crisp white 3D criss-cross shoelaces + bow
            setupCharShader(0.95f, 0.95f, 0.93f, pattern = 0, shininess = 20f, rim = 0.20f)
            if (!shadowPass) drawMesh(pm.sneakerLaces, tempMatrix)
        }

        // 4. Sculpted Arms: Raglan Short Sleeve + Tapered Arm + 5-Fingered Expressive Hand (or GK Glove)
        for (iSide in 0..1) {
            val side = if (iSide == 0) -1f else 1f
            val armSwing = -side * stride * 38f + (if (p.celebrateAnim > 0.01f) -132f else 0f)
            val armSpread = when {
                isGk && p.diveAnim > 0.05f -> 58f
                isShowcase -> 24f + sin(elapsedTime * 1.8f) * 2.0f
                else -> 21f
            }

            System.arraycopy(rootMatrix, 0, limbMatrix, 0, 16)
            Matrix.translateM(limbMatrix, 0, side * 0.275f, 1.19f, 0f)
            Matrix.rotateM(limbMatrix, 0, leanForward * 0.6f + armSwing, 1f, 0f, 0f)
            Matrix.rotateM(limbMatrix, 0, side * armSpread, 0f, 0f, 1f)

            // Flared Raglan Sleeve (matches reference black raglan sleeves on home kit!)
            if (isGk) {
                setupCharShader(jerseyR, jerseyG, jerseyB, pattern = 0, shininess = 18f, rim = 0.32f)
            } else {
                setupCharShader(accentR, accentG, accentB, pattern = 0, shininess = 18f, rim = 0.32f)
            }
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -0.10f, 0f)
            Matrix.scaleM(tempMatrix, 0, 0.20f, 0.24f, 0.20f)
            drawMesh(pm.raglanSleeve, tempMatrix)

            // Tapered Organic Forearm (SSS skin or full GK jersey sleeve)
            if (isGk) setupCharShader(jerseyR, jerseyG, jerseyB, pattern = 0, shininess = 18f, rim = 0.30f)
            else setupCharShader(app.skinR, app.skinG, app.skinB, pattern = 15, shininess = 20f, rim = 0.25f)
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -0.285f, 0.025f)
            Matrix.rotateM(tempMatrix, 0, -14f, 1f, 0f, 0f)
            Matrix.scaleM(tempMatrix, 0, 0.155f, 0.33f, 0.155f)
            drawMesh(pm.armLimb, tempMatrix)

            // Expressive 5-Fingered Hand (or padded white GK glove)
            if (isGk) setupCharShader(0.95f, 0.97f, 0.98f, pattern = 0, shininess = 30f, rim = 0.38f)
            else setupCharShader(app.skinR, app.skinG, app.skinB, pattern = 15, shininess = 20f, rim = 0.24f)
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -0.445f, 0.062f)
            Matrix.rotateM(tempMatrix, 0, -10f, 1f, 0f, 0f)
            val hs = if (isGk) 0.165f else 0.138f
            Matrix.scaleM(tempMatrix, 0, hs, hs * 1.12f, hs)
            drawMesh(if (isGk) pm.goalieGlove else if (side > 0f) pm.handLeft else pm.handRight, tempMatrix)
        }

        // 5. Sculpted Pixar Head + Ears + Multi-Layer Glossy Eyes + Lashes + Brows + Smile + Layered Hair
        System.arraycopy(rootMatrix, 0, limbMatrix, 0, 16)
        Matrix.translateM(limbMatrix, 0, 0f, 1.66f, 0.02f)
        val headTilt = if (isShowcase) sin(elapsedTime * 1.3f) * 3.5f else 0f
        Matrix.rotateM(limbMatrix, 0, leanForward * 0.35f, 1f, 0f, 0f)
        if (abs(headTilt) > 0.05f) {
            Matrix.rotateM(limbMatrix, 0, headTilt, 0f, 0f, 1f)
        }

        // Tapered Neck (SSS skin)
        setupCharShader(app.skinR, app.skinG, app.skinB, pattern = 15, shininess = 20f, rim = 0.24f)
        System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
        Matrix.translateM(tempMatrix, 0, 0f, -0.34f, -0.01f)
        Matrix.scaleM(tempMatrix, 0, 0.96f, 0.23f, 0.96f)
        drawMesh(pm.neck, tempMatrix)

        // Head transform shared across head, ears, eyes, lashes, eyebrows, and mouth
        val headScale = 0.395f
        System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
        Matrix.scaleM(tempMatrix, 0, headScale, headScale, headScale)

        // Sculpted Head (SSS Face skin with rosy warm cheeks & button nose!)
        setupCharShader(app.skinR, app.skinG, app.skinB, pattern = 16, shininess = 22f, rim = 0.32f)
        drawMesh(pm.head, tempMatrix)

        // Sculpted Curved Ears
        setupCharShader(app.skinR, app.skinG, app.skinB, pattern = 15, shininess = 20f, rim = 0.34f)
        drawMesh(pm.ears, tempMatrix)

        if (!shadowPass) {
            // Expressive Big Pixar Eyes (porcelain sclera + radial brown iris + dual studio catchlights!)
            setupCharShader(0.97f, 0.97f, 0.98f, pattern = 10, shininess = 90f, rim = 0.12f)
            drawMesh(pm.eyes, tempMatrix)

            // Curved Dark Eyelash / Upper Eyelid Arcs
            setupCharShader(0.08f, 0.05f, 0.04f, pattern = 0, shininess = 28f, rim = 0.10f)
            drawMesh(pm.eyeLashes, tempMatrix)

            // Sculpted Arched Eyebrows (tinted in player hair color)
            setupCharShader(app.hairR, app.hairG, app.hairB, pattern = 11, shininess = 32f, rim = 0.16f)
            drawMesh(pm.eyebrows, tempMatrix)

            // Warm Natural Smiling Lips
            setupCharShader(
                (app.skinR * 0.78f).coerceIn(0.32f, 0.85f),
                (app.skinG * 0.56f).coerceIn(0.18f, 0.55f),
                (app.skinB * 0.54f).coerceIn(0.16f, 0.52f),
                pattern = 15, shininess = 28f, rim = 0.18f
            )
            drawMesh(pm.mouth, tempMatrix)
        }

        // Layered Sweeping Silky Hair (anisotropic highlight + custom hair volume!)
        setupCharShader(app.hairR, app.hairG, app.hairB, pattern = 11, shininess = 42f, rim = 0.42f)
        System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
        Matrix.scaleM(tempMatrix, 0, headScale * 1.01f, headScale * app.hairVolume, headScale * 1.01f)
        drawMesh(pm.hairLayered, tempMatrix)
    }

    /** Ring on the goal plane showing where the penalty will go. */
    private fun drawPenaltyAim() {
        val quad = quadMesh ?: return
        GLES30.glUseProgram(fxProgram)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glUniformMatrix4fv(fxViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniform1i(fxMode, 1)
        GLES30.glUniform1f(fxAlpha, 1f)
        val hot = engine.shotSweetSpot
        GLES30.glUniform3f(fxColA, if (hot) 1f else 0.45f, if (hot) 0.85f else 1f, if (hot) 0.2f else 0.5f)
        GLES30.glUniform3f(fxColB, if (hot) 1f else 0.2f, if (hot) 0.4f else 0.9f, 0.1f)
        for (scale in floatArrayOf(1.5f - engine.shotCharge * 0.5f, 0.42f)) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, PitchSpec.HALF_LENGTH, engine.shootout.aimY, engine.shootout.aimZ)
            Matrix.rotateM(modelMatrix, 0, 90f, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, scale, scale, 1f)
            GLES30.glUniformMatrix4fv(fxModel, 1, false, modelMatrix, 0)
            quad.draw()
        }
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
    }

    /** Renders Player 1's face with the current look, for the HUD card and the menus. */
    private fun updatePortrait() {
        val model = playerModel ?: return
        val look = engine.players[0].appearance
        val kit = engine.currentHomeKit()
        if (look == portraitLook && kit == portraitKit) return
        portraitLook = look
        portraitKit = kit
        val size = PORTRAIT_SIZE
        val studio = RenderTargets()
        studio.detectHdrSupport()
        studio.allocateScene(size, size, 4)

        val sitter = PlayerState(0, Team.HOME, PlayerRole.ATK, true, 0f, 0f, look)
        sitter.facing = -0.16f
        Matrix.perspectiveM(projMatrix, 0, 17.5f, 1f, 0.1f, 50f)
        Matrix.setLookAtM(viewMatrix, 0, 0f, 2.42f, 4.35f, 0f, 2.27f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(tempMatrix, 0, projMatrix, 0, viewMatrix, 0)
        // A matrix that throws every point outside the shadow map leaves the face fully lit.
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.scaleM(modelMatrix, 0, 1000f, 1000f, 1000f)

        GLES30.glClearColor(0.020f, 0.110f, 0.300f, 1f)
        studio.beginScene()
        GLES30.glClearColor(0.02f, 0.03f, 0.06f, 1.0f)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE2)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, targets.shadowTexture)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        model.pose(sitter, 0f, true)
        model.draw(sitter, kit, engine.profile.currentClubId < 0, tempMatrix, 0f, 2.42f, 4.35f, modelMatrix, 1f)
        studio.resolveScene()

        val ids = IntArray(2)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glGenFramebuffers(1, ids, 1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, size, size, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, ids[1])
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, ids[0], 0)
        GLES30.glViewport(0, 0, size, size)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glBindVertexArray(emptyVao)
        GLES30.glUseProgram(compositeProgram)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, studio.sceneTexture)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, studio.bloomTextures[RenderTargets.BLOOM_LEVELS - 1])
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(compositeProgram, "uBloomAmount"), 0f)
        GLES30.glUniform1f(GLES30.glGetUniformLocation(compositeProgram, "uExposure"), EXPOSURE)
        fullScreenPass()

        val raw = ByteBuffer.allocateDirect(size * size * 4).order(ByteOrder.nativeOrder())
        GLES30.glReadPixels(0, 0, size, size, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, raw)
        val argb = IntArray(size * size)
        for (y in 0 until size) for (x in 0 until size) {
            val o = ((size - 1 - y) * size + x) * 4
            argb[y * size + x] = (0xFF shl 24) or ((raw.get(o).toInt() and 255) shl 16) or
                ((raw.get(o + 1).toInt() and 255) shl 8) or (raw.get(o + 2).toInt() and 255)
        }
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glDeleteFramebuffers(1, ids, 1)
        GLES30.glDeleteTextures(1, ids, 0)
        studio.release()
        GLES30.glBindVertexArray(0)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        onPortrait(argb, size)
    }

    private fun drawP1FloatingMarker(p1: PlayerState) {
        val cone = coneMesh ?: return
        GLES30.glUseProgram(charProgram)
        GLES30.glUniformMatrix4fv(cViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniform3f(cCamPos, camPosX, camPosY, camPosZ)

        val bob = sin(elapsedTime * 5.0f) * 0.09f
        setupCharShader(0.24f, 0.94f, 0.32f, 0.72f, 1.0f, 0.58f, pattern = 4, rim = 0.2f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, p1.x, p1.y + 3.42f + bob, p1.z)
        Matrix.rotateM(modelMatrix, 0, elapsedTime * 85f, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, 0.38f, 0.34f, 0.38f)
        drawMesh(cone, modelMatrix)
    }

    private fun drawSoccerBall() {
        val sphere = sphereMesh ?: return
        val b = engine.ball
        GLES30.glUseProgram(ballProgram)
        GLES30.glUniformMatrix4fv(bViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniform3f(bCamPos, camPosX, camPosY, camPosZ)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, b.x, b.y, b.z)
        Matrix.rotateM(modelMatrix, 0, b.rollYaw, 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, b.rollPitch, 1f, 0f, 0f)
        Matrix.scaleM(modelMatrix, 0, PitchSpec.BALL_RADIUS, PitchSpec.BALL_RADIUS, PitchSpec.BALL_RADIUS)
        GLES30.glUniformMatrix4fv(bModel, 1, false, modelMatrix, 0)
        sphere.draw()
    }

    private fun drawNetsAndFences() {
        val net = goalNetMesh ?: return
        val quad = quadMesh ?: return
        GLES30.glUseProgram(netProgram)
        GLES30.glUniformMatrix4fv(nViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(false)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, -PitchSpec.HALF_LENGTH, 0f, 0f)
        GLES30.glUniformMatrix4fv(nModel, 1, false, modelMatrix, 0)
        GLES30.glUniform1f(nRipple, engine.leftNetRipple)
        GLES30.glUniform3f(nColor, 0.95f, 0.97f, 0.99f)
        GLES30.glUniform2f(nTiling, 1.0f, 1.0f)
        GLES30.glUniform1f(nThick, 0.075f)
        GLES30.glUniform1f(nBaseAlpha, 0.03f)
        net.draw()

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, PitchSpec.HALF_LENGTH, 0f, 0f)
        Matrix.scaleM(modelMatrix, 0, -1f, 1f, 1f)
        GLES30.glUniformMatrix4fv(nModel, 1, false, modelMatrix, 0)
        GLES30.glUniform1f(nRipple, engine.rightNetRipple)
        net.draw()

        GLES30.glUniform1f(nRipple, 0f)
        GLES30.glUniform3f(nColor, 0.46f, 0.52f, 0.60f)
        GLES30.glUniform1f(nThick, 0.050f)
        GLES30.glUniform1f(nBaseAlpha, 0f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, 3.72f, -18.3f)
        Matrix.scaleM(modelMatrix, 0, 55.6f, 4.96f, 1f)
        GLES30.glUniformMatrix4fv(nModel, 1, false, modelMatrix, 0)
        GLES30.glUniform2f(nTiling, 110f, 10f)
        quad.draw()

        for (side in floatArrayOf(-1f, 1f)) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, side * 27.8f, 3.72f, 0.6f)
            Matrix.rotateM(modelMatrix, 0, 90f, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 37.4f, 4.96f, 1f)
            GLES30.glUniformMatrix4fv(nModel, 1, false, modelMatrix, 0)
            GLES30.glUniform2f(nTiling, 74f, 10f)
            quad.draw()
        }

        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun drawBallTrail() {
        val quad = quadMesh ?: return
        val glow = engine.ball.powerGlow
        if (glow < 0.03f) return

        GLES30.glUseProgram(fxProgram)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glUniformMatrix4fv(fxViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniform1i(fxMode, 0)

        val cap = engine.trailCapacity
        val head = engine.trailHead
        for (i in 0 until cap) {
            val idx = (head - 1 - i + cap) % cap
            val ta = engine.trailAlpha[idx]
            if (ta <= 0.02f) continue
            val ageNorm = i.toFloat() / cap.toFloat()
            val alpha = ta * glow * (1f - ageNorm * 0.78f) * 0.75f
            if (alpha <= 0.02f) continue

            val tx = engine.trailX[idx]
            val ty = engine.trailY[idx]
            val tz = engine.trailZ[idx]
            val size = PitchSpec.BALL_RADIUS * (2.6f - ageNorm * 1.45f) * (0.85f + glow * 0.35f)

            val yawDeg = Math.toDegrees(kotlin.math.atan2((camPosX - tx).toDouble(), (camPosZ - tz).toDouble())).toFloat()
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, tx, ty, tz)
            Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, size, size, 1f)
            GLES30.glUniformMatrix4fv(fxModel, 1, false, modelMatrix, 0)

            if (glow > 0.50f) {
                GLES30.glUniform3f(fxColA, 1.0f, 0.96f, 0.65f)
                GLES30.glUniform3f(fxColB, 1.0f, 0.32f, 0.04f)
            } else {
                GLES30.glUniform3f(fxColA, 0.92f, 0.98f, 1.0f)
                GLES30.glUniform3f(fxColB, 0.25f, 0.78f, 1.0f)
            }
            GLES30.glUniform1f(fxAlpha, alpha)
            quad.draw()
        }

        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
    }

    private fun drawFxParticles() {
        val quad = quadMesh ?: return
        var anyActive = false
        for (p in engine.particles) {
            if (p.active) { anyActive = true; break }
        }
        if (!anyActive) return

        GLES30.glUseProgram(fxProgram)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glUniformMatrix4fv(fxViewProj, 1, false, viewProjMatrix, 0)

        for (p in engine.particles) {
            if (!p.active) continue
            val t = (p.life / p.maxLife).coerceIn(0f, 1f)
            val invT = 1f - t
            Matrix.setIdentityM(modelMatrix, 0)
            if (p.isRing) {
                val scale = p.size * (0.45f + invT * 2.15f)
                Matrix.translateM(modelMatrix, 0, p.x, 0.08f, p.z)
                Matrix.rotateM(modelMatrix, 0, -90f, 1f, 0f, 0f)
                Matrix.scaleM(modelMatrix, 0, scale, scale, 1f)
                GLES30.glUniform1i(fxMode, 1)
                GLES30.glUniform1f(fxAlpha, t * t * 0.85f)
            } else {
                val yawDeg = Math.toDegrees(kotlin.math.atan2((camPosX - p.x).toDouble(), (camPosZ - p.z).toDouble())).toFloat()
                val scale = p.size * (0.7f + t * 0.65f)
                Matrix.translateM(modelMatrix, 0, p.x, p.y, p.z)
                Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
                Matrix.scaleM(modelMatrix, 0, scale, scale, 1f)
                GLES30.glUniform1i(fxMode, 0)
                GLES30.glUniform1f(fxAlpha, t * 0.92f)
            }
            GLES30.glUniformMatrix4fv(fxModel, 1, false, modelMatrix, 0)
            GLES30.glUniform3f(fxColA, p.r, p.g, p.b)
            GLES30.glUniform3f(fxColB, p.r2, p.g2, p.b2)
            quad.draw()
        }

        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
    }

    private fun drawFloodlightHalos() {
        val quad = quadMesh ?: return
        GLES30.glUseProgram(haloProgram)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)

        GLES30.glUniformMatrix4fv(hViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniform3f(hColA, 1.0f, 0.95f, 0.84f)
        GLES30.glUniform3f(hColB, 0.50f, 0.68f, 1.0f)

        for (t in StadiumBuilder.towers) {
            val yaw = Math.toDegrees(kotlin.math.atan2((camPosX - t[0]).toDouble(), (camPosZ - t[2]).toDouble())).toFloat()
            // Shaft aimed from the lamp towards the pitch.
            GLES30.glUniform1i(hMode, 2)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, t[0], t[1], t[2])
            Matrix.rotateM(modelMatrix, 0, yaw * 0.5f, 0f, 1f, 0f)
            Matrix.rotateM(modelMatrix, 0, if (t[0] < 0f) 52f else -52f, 0f, 0f, 1f)
            Matrix.translateM(modelMatrix, 0, 0f, -9.5f, 0f)
            Matrix.scaleM(modelMatrix, 0, 15f, 19f, 1f)
            GLES30.glUniformMatrix4fv(hModel, 1, false, modelMatrix, 0)
            quad.draw()

            GLES30.glUniform1i(hMode, 1)
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, t[0], t[1], t[2] + 0.4f)
            Matrix.rotateM(modelMatrix, 0, yaw, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 9f, 7.5f, 1f)
            GLES30.glUniformMatrix4fv(hModel, 1, false, modelMatrix, 0)
            quad.draw()
        }

        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
    }

    private companion object {
        const val EXPOSURE = 1.42f
        const val PORTRAIT_SIZE = 288
    }
}
