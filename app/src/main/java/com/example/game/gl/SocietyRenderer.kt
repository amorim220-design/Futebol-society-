package com.example.game.gl

import android.content.res.AssetManager
import android.opengl.GLES30
import android.opengl.Matrix
import com.example.game.engine.CameraMode
import com.example.game.engine.GraphicsQuality
import com.example.game.engine.HairStyle
import com.example.game.engine.HudUiState
import com.example.game.engine.MatchPhase
import com.example.game.engine.PitchSpec
import com.example.game.engine.PlayerRole
import com.example.game.engine.PlayerState
import com.example.game.engine.SocietyEngine
import com.example.game.engine.Team
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * High-performance OpenGL ES 3.0 renderer for Society 7v7.
 * Batches the entire smooth stadium environment and cheering crowd into a single GPU VAO
 * and pre-allocates all character matrices so frame rendering runs at smooth 60fps with zero stalls.
 */
class SocietyRenderer(
    private val engine: SocietyEngine,
    private val assets: AssetManager? = null,
    private val onHudSnapshot: (HudUiState) -> Unit
) {

    // Shader programs
    private var charProgram = 0
    private var staticArenaProgram = 0
    private var turfProgram = 0
    private var ballProgram = 0
    private var netProgram = 0
    private var haloProgram = 0
    private var texturedProgram = 0

    // Cached uniform locations
    private var cModel = 0; private var cViewProj = 0; private var cCamPos = 0
    private var cBaseCol = 0; private var cAccentCol = 0; private var cPattern = 0
    private var cShininess = 0; private var cRim = 0; private var cAlpha = 0

    private var saViewProj = 0; private var saCamPos = 0
    private var saTime = 0; private var saCheerAmp = 0; private var saCheerFreq = 0

    private var tViewProj = 0; private var tCamPos = 0; private var tTime = 0
    private var tShadows = 0; private var tShadowCount = 0; private var tP1Ring = 0

    private var bModel = 0; private var bViewProj = 0; private var bCamPos = 0

    private var nModel = 0; private var nViewProj = 0; private var nRipple = 0
    private var nColor = 0; private var nTiling = 0; private var nThick = 0; private var nBaseAlpha = 0

    private var hModel = 0; private var hViewProj = 0; private var hColA = 0; private var hColB = 0; private var hMode = 0

    private var txModel = 0; private var txViewProj = 0; private var txCamPos = 0; private var txTexture = 0

    // GPU Meshes
    private var sphereMesh: GlMesh? = null
    private var capsuleMesh: GlMesh? = null
    private var torsoMesh: GlMesh? = null
    private var hairMesh: GlMesh? = null
    private var cylinderMesh: GlMesh? = null
    private var coneMesh: GlMesh? = null
    private var turfPlaneMesh: GlMesh? = null
    private var quadMesh: GlMesh? = null
    private var goalNetMesh: GlMesh? = null
    private var stadiumBatchMesh: StaticColorMesh? = null
    // Modelo GLB do P1 (malha única texturizada, sem rig). Null = fallback procedural.
    private var p1GlbMesh: GlbMesh? = null

    // Pre-allocated scratch matrices & vectors (zero allocations per frame!)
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

    // Camera state
    private var camLookX = 0f
    private var camLookZ = -1.0f
    private var camPosX = 0f
    private var camPosY = 16.2f
    private var camPosZ = 25.0f
    private var screenAspect = 16f / 9f

    private var lastFrameNanos = 0L
    private var elapsedTime = 0f
    private var hudEmitAccum = 0f
    private var simulationAccumulator = 0f
    private var smoothedFrameMs = 16.7f
    private var projectedX = 0.5f
    private var projectedY = 0.5f
    private var projectedInView = true
    private var projectedHeadX = 0.5f
    private var projectedHeadY = 0.72f
    private var projectedFootY = 0.80f
    private var projectedVisible = true
    private var initialized = false

    private companion object {
        const val FIXED_STEP_SECONDS = 1f / 60f
        val FENCE_SIDES = floatArrayOf(-1f, 1f)
        val HALO_POSITIONS = arrayOf(
            floatArrayOf(-16.5f, 13.2f, -23.8f),
            floatArrayOf(16.5f, 13.2f, -23.8f),
            floatArrayOf(-28.6f, 13.2f, -15.6f),
            floatArrayOf(28.6f, 13.2f, -15.6f)
        )
        // Segmentos de display de 7 segmentos: a, b, c, d, e, f, g.
        const val P1_GLB_ASSET = "models/jogador_p1.glb"
        val DIGIT_SEGMENTS = arrayOf(
            booleanArrayOf(true, true, true, true, true, true, false),
            booleanArrayOf(false, true, true, false, false, false, false),
            booleanArrayOf(true, true, false, true, true, false, true),
            booleanArrayOf(true, true, true, true, false, false, true),
            booleanArrayOf(false, true, true, false, false, true, true),
            booleanArrayOf(true, false, true, true, false, true, true),
            booleanArrayOf(true, false, true, true, true, true, true),
            booleanArrayOf(true, true, true, false, false, false, false),
            booleanArrayOf(true, true, true, true, true, true, true),
            booleanArrayOf(true, true, true, true, false, true, true)
        )
    }

    fun onSurfaceCreated() {
        GLES30.glClearColor(0.05f, 0.08f, 0.14f, 1.0f)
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
        texturedProgram = Shaders.compileProgram(Shaders.STANDARD_VS, Shaders.TEXTURED_FS)

        cacheUniforms()

        // Orçamento de renderização por qualidade: menos triângulos no modo leve,
        // sem mudar regras nem silhueta dos jogadores.
        val quality = engine.graphicsQuality
        val sphereStacks = when (quality) { GraphicsQuality.LOW -> 8; GraphicsQuality.MEDIUM -> 10; GraphicsQuality.HIGH -> 12 }
        val sphereSlices = when (quality) { GraphicsQuality.LOW -> 12; GraphicsQuality.MEDIUM -> 16; GraphicsQuality.HIGH -> 18 }
        val torsoSlices = when (quality) { GraphicsQuality.LOW -> 12; GraphicsQuality.MEDIUM -> 14; GraphicsQuality.HIGH -> 16 }
        val rawSphere = MeshBuilder.createSphereRaw(stacks = sphereStacks, slices = sphereSlices)
        val rawTorso = MeshBuilder.createTorsoRaw(slices = torsoSlices)
        val rawCylinder = MeshBuilder.createCylinderRaw(slices = if (quality == GraphicsQuality.LOW) 8 else 12)
        val rawRoundedBox = MeshBuilder.createRoundedBoxRaw(1f, 1f, 1f)

        sphereMesh = GlMesh(rawSphere.vertices, rawSphere.indices)
        torsoMesh = GlMesh(rawTorso.vertices, rawTorso.indices)
        cylinderMesh = GlMesh(rawCylinder.vertices, rawCylinder.indices)
        capsuleMesh = MeshBuilder.createCapsule(
            radius = 0.5f,
            cylinderHeight = 1.0f,
            hemiStacks = if (quality == GraphicsQuality.LOW) 4 else 6,
            slices = if (quality == GraphicsQuality.LOW) 10 else 14
        )
        hairMesh = MeshBuilder.createHairCap(
            stacks = if (quality == GraphicsQuality.LOW) 7 else 10,
            slices = if (quality == GraphicsQuality.LOW) 12 else 16
        )
        coneMesh = MeshBuilder.createInvertedCone(slices = if (quality == GraphicsQuality.LOW) 10 else 14)
        turfPlaneMesh = MeshBuilder.createHorizontalPlane(width = 76f, depth = 52f, subX = 2, subZ = 2)
        quadMesh = MeshBuilder.createVerticalQuad(1f, 1f)
        goalNetMesh = MeshBuilder.createGoalNet(
            depth = PitchSpec.GOAL_DEPTH,
            halfW = PitchSpec.GOAL_HALF_WIDTH,
            height = PitchSpec.GOAL_HEIGHT
        )

        // Batch the ENTIRE smooth stadium + cheering crowd into ONE single GPU VAO!
        stadiumBatchMesh = buildBatchedStadium(rawSphere, rawTorso, rawCylinder, rawRoundedBox)

        // Modelo novo do P1: só UMA cópia em campo (os 13 de IA seguem procedurais
        // leves e trocam cor de time). Na qualidade Baixa ele não entra, para
        // segurar o FPS em aparelho fraco; se o GLB falhar, cai no procedural.
        p1GlbMesh?.release()
        p1GlbMesh = if (quality != GraphicsQuality.LOW) {
            assets?.let { GlbMesh.load(it, P1_GLB_ASSET) }
        } else {
            null
        }

        lastFrameNanos = System.nanoTime()
        initialized = true
    }

    private fun cacheUniforms() {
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

        txModel = GLES30.glGetUniformLocation(texturedProgram, "uModel")
        txViewProj = GLES30.glGetUniformLocation(texturedProgram, "uViewProj")
        txCamPos = GLES30.glGetUniformLocation(texturedProgram, "uCamPos")
        txTexture = GLES30.glGetUniformLocation(texturedProgram, "uTexture")
    }

    fun onSurfaceChanged(width: Int, height: Int) {
        GLES30.glViewport(0, 0, width.coerceAtLeast(1), height.coerceAtLeast(1))
        screenAspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
    }

    fun onDrawFrame() {
        if (!initialized) return

        val now = System.nanoTime()
        val rawDt = ((now - lastFrameNanos) / 1_000_000_000.0).toFloat()
        lastFrameNanos = now
        val frameDt = rawDt.coerceIn(0.001f, 0.10f)
        val frameMs = frameDt * 1000f
        smoothedFrameMs += (frameMs - smoothedFrameMs) * 0.08f
        elapsedTime += frameDt

        // Simulação em passos fixos de 60 Hz (máx. 3 por quadro): o jogo não acelera
        // nem desacelera conforme o FPS do aparelho, e quadros pesados não viram espiral.
        simulationAccumulator = (simulationAccumulator + frameDt).coerceAtMost(0.05f)
        var steps = 0
        while (simulationAccumulator >= FIXED_STEP_SECONDS && steps < 3) {
            engine.update(FIXED_STEP_SECONDS)
            simulationAccumulator -= FIXED_STEP_SECONDS
            steps++
        }
        if (steps == 3) simulationAccumulator = 0f
        updateCamera(frameDt)

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        drawNightSky()
        drawTurfPitch()
        drawBatchedStadium()

        for (player in engine.players) {
            val glb = p1GlbMesh
            if (player.isUserControlled && glb != null &&
                engine.graphicsQuality != GraphicsQuality.LOW
            ) {
                drawGlbPlayer(player, glb)
            } else {
                drawChibiPlayer(player)
            }
        }

        val p1 = engine.players[0]
        drawP1FloatingMarker(p1)
        drawSoccerBall()
        drawNetsAndFences()
        if (engine.graphicsQuality != GraphicsQuality.LOW) {
            drawFloodlightHalos()
        }

        hudEmitAccum += frameDt
        if (hudEmitAccum >= 0.05f) {
            hudEmitAccum = 0f
            projectToScreen(p1.x, p1.y + 2.55f, p1.z)
            projectedHeadX = projectedX
            projectedHeadY = projectedY
            projectedVisible = projectedInView
            projectToScreen(p1.x, 0.0f, p1.z + 1.05f)
            projectedFootY = projectedY
            val fps = (1000f / smoothedFrameMs.coerceAtLeast(1f)).toInt().coerceIn(1, 240)
            onHudSnapshot(
                engine.buildHudState(
                    projectedHeadX,
                    projectedHeadY,
                    projectedFootY,
                    projectedVisible,
                    fps = fps,
                    frameMs = smoothedFrameMs
                )
            )
        }
    }

    fun release() {
        initialized = false
        sphereMesh?.release(); sphereMesh = null
        capsuleMesh?.release(); capsuleMesh = null
        torsoMesh?.release(); torsoMesh = null
        hairMesh?.release(); hairMesh = null
        cylinderMesh?.release(); cylinderMesh = null
        coneMesh?.release(); coneMesh = null
        turfPlaneMesh?.release(); turfPlaneMesh = null
        quadMesh?.release(); quadMesh = null
        goalNetMesh?.release(); goalNetMesh = null
        stadiumBatchMesh?.release(); stadiumBatchMesh = null
        p1GlbMesh?.release(); p1GlbMesh = null
    }

    private fun updateCamera(dt: Float) {
        val ball = engine.ball
        val p1 = engine.players[0]
        val isBroadcast = engine.cameraMode == CameraMode.BROADCAST
        val isGoal = engine.phase == MatchPhase.GOAL_CELEBRATION

        val targetLookX = when {
            isGoal -> ball.x.coerceIn(-18f, 18f)
            isBroadcast -> (ball.x * 0.42f + p1.x * 0.14f).coerceIn(-10.5f, 10.5f)
            else -> (ball.x * 0.55f + p1.x * 0.35f).coerceIn(-15.5f, 15.5f)
        }
        val targetLookZ = when {
            isGoal -> ball.z.coerceIn(-8f, 8f)
            isBroadcast -> (ball.z * 0.16f - 1.2f).coerceIn(-3.5f, 2.2f)
            else -> (ball.z * 0.32f + p1.z * 0.18f - 0.8f).coerceIn(-6.0f, 5.0f)
        }

        val targetCamY = when {
            isGoal -> 11.2f
            isBroadcast -> 16.4f
            else -> 12.6f
        }
        val targetCamZ = when {
            isGoal -> targetLookZ + 17.5f
            isBroadcast -> targetLookZ + 25.2f
            else -> targetLookZ + 20.0f
        }
        val targetCamX = targetLookX * (if (isBroadcast) 0.72f else 0.88f)

        val smooth = 1f - exp(-dt * 4.2f)
        camLookX += (targetLookX - camLookX) * smooth
        camLookZ += (targetLookZ - camLookZ) * smooth
        camPosX += (targetCamX - camPosX) * smooth
        camPosY += (targetCamY - camPosY) * smooth
        camPosZ += (targetCamZ - camPosZ) * smooth

        val fov = when {
            isGoal -> 34f
            isBroadcast -> 37.5f
            else -> 40.5f
        }
        Matrix.perspectiveM(projMatrix, 0, fov, screenAspect, 1.0f, 160f)
        Matrix.setLookAtM(
            viewMatrix, 0,
            camPosX, camPosY, camPosZ,
            camLookX, 0.35f, camLookZ,
            0f, 1f, 0f
        )
        Matrix.multiplyMM(viewProjMatrix, 0, projMatrix, 0, viewMatrix, 0)
    }

    private fun projectToScreen(wx: Float, wy: Float, wz: Float) {
        projectIn[0] = wx; projectIn[1] = wy; projectIn[2] = wz; projectIn[3] = 1f
        Matrix.multiplyMV(projectOut, 0, viewProjMatrix, 0, projectIn, 0)
        if (projectOut[3] <= 0.1f) {
            projectedX = 0.5f
            projectedY = 0.5f
            projectedInView = false
            return
        }
        projectedX = (projectOut[0] / projectOut[3] + 1f) * 0.5f
        projectedY = (1f - projectOut[1] / projectOut[3]) * 0.5f
        projectedInView = projectedX in -0.05f..1.05f && projectedY in -0.05f..1.05f
    }

    private fun drawNightSky() {
        val quad = quadMesh ?: return
        GLES30.glUseProgram(haloProgram)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, camLookX, 16f, -44f)
        Matrix.scaleM(modelMatrix, 0, 145f, 48f, 1f)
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
        GLES30.glUniformMatrix4fv(tViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniform3f(tCamPos, camPosX, camPosY, camPosZ)
        GLES30.glUniform1f(tTime, elapsedTime)

        var idx = 0
        for (p in engine.players) {
            if (idx >= 14) break
            shadowUniformBuffer[idx * 4] = p.x + 0.12f
            shadowUniformBuffer[idx * 4 + 1] = p.z - 0.08f
            shadowUniformBuffer[idx * 4 + 2] = 0.72f + p.y * 0.18f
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
        GLES30.glUniform4f(tP1Ring, p1.x, p1.z, engine.p1CallPassPulse, if (b.ownerId == p1.id) 1f else 0f)
        turf.draw()
    }

    private fun drawBatchedStadium() {
        val batch = stadiumBatchMesh ?: return
        GLES30.glUseProgram(staticArenaProgram)
        GLES30.glUniformMatrix4fv(saViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniform3f(saCamPos, camPosX, camPosY, camPosZ)
        GLES30.glUniform1f(saTime, elapsedTime)
        val isGoal = engine.phase == MatchPhase.GOAL_CELEBRATION
        GLES30.glUniform1f(saCheerAmp, if (isGoal) 0.45f else 0.06f)
        GLES30.glUniform1f(saCheerFreq, if (isGoal) 11.0f else 2.2f)
        batch.draw()
    }

    private fun setupCharShader(
        r: Float, g: Float, b: Float,
        ar: Float = r, ag: Float = g, ab: Float = b,
        pattern: Int = 0, shininess: Float = 28f, rim: Float = 0.35f, alpha: Float = 1f
    ) {
        GLES30.glUniform3f(cBaseCol, r, g, b)
        GLES30.glUniform3f(cAccentCol, ar, ag, ab)
        GLES30.glUniform1i(cPattern, pattern)
        GLES30.glUniform1f(cShininess, shininess)
        GLES30.glUniform1f(cRim, rim)
        GLES30.glUniform1f(cAlpha, alpha)
    }

    private fun drawMesh(mesh: GlMesh, mat: FloatArray) {
        GLES30.glUniformMatrix4fv(cModel, 1, false, mat, 0)
        mesh.draw()
    }

    /**
     * P1 com o modelo GLB novo. É malha única sem rig: braços/pernas NÃO se
     * mexem separados; a animação é do corpo inteiro (quique e balanço ao
     * correr, inclinação na direção do movimento, squash leve, giro do
     * drible, impulso do chute e respiração parado). A sombra no gramado já
     * vem do shader do campo, igual aos outros jogadores.
     */
    private fun drawGlbPlayer(p: PlayerState, mesh: GlbMesh) {
        GLES30.glUseProgram(texturedProgram)
        GLES30.glUniformMatrix4fv(txViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniform3f(txCamPos, camPosX, camPosY, camPosZ)
        GLES30.glUniform1i(txTexture, 0)
        // Material do modelo é double-sided (cabelo/mangas finas).
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        val runAmp = p.speedNorm.coerceIn(0f, 1.25f)
        val stride = sin(p.animPhase)
        val bob = abs(stride) * 0.10f * runAmp
        val idleBreath = if (runAmp < 0.08f) sin(elapsedTime * 2.2f) * 0.012f else 0f
        val celebrateY = sin(p.celebrateAnim * PI.toFloat()) * 0.55f
        val kickPitch = sin(p.kickAnim * PI.toFloat()) * 14f
        val leanForward = runAmp * 9f + p.dribbleAnim * 7f + kickPitch
        val sideSway = stride * runAmp * 4.5f
        val squashY = 1f - abs(stride) * 0.035f * runAmp + idleBreath +
            sin(p.celebrateAnim * PI.toFloat()) * 0.05f
        val squashXZ = 1f + (1f - squashY) * 0.6f
        val yawDeg = Math.toDegrees(p.facing.toDouble()).toFloat() + p.dribbleAnim * 360f

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, p.x, p.y + bob + celebrateY, p.z)
        Matrix.rotateM(modelMatrix, 0, yawDeg, 0f, 1f, 0f)
        // Inclina/balança em torno do quadril, não dos pés.
        Matrix.translateM(modelMatrix, 0, 0f, 0.90f, 0f)
        Matrix.rotateM(modelMatrix, 0, leanForward, 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, sideSway, 0f, 0f, 1f)
        if (abs(p.diveAnim) > 0.01f) {
            Matrix.rotateM(modelMatrix, 0, p.diveAnim * p.diveDir * 55f, 0f, 0f, 1f)
        }
        Matrix.translateM(modelMatrix, 0, 0f, -0.90f, 0f)
        Matrix.scaleM(modelMatrix, 0, squashXZ, squashY, squashXZ)

        GLES30.glUniformMatrix4fv(txModel, 1, false, modelMatrix, 0)
        mesh.draw()
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun drawChibiPlayer(p: PlayerState) {
        val sphere = sphereMesh ?: return
        val capsule = capsuleMesh ?: return
        val torso = torsoMesh ?: return
        val hair = hairMesh ?: return
        val cylinder = cylinderMesh ?: return

        GLES30.glUseProgram(charProgram)
        GLES30.glUniformMatrix4fv(cViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniform3f(cCamPos, camPosX, camPosY, camPosZ)

        val isHome = p.team == Team.HOME
        val isGk = p.role == PlayerRole.GK

        var jerseyR: Float; var jerseyG: Float; var jerseyB: Float
        var accentR: Float; var accentG: Float; var accentB: Float
        var shortsR: Float; var shortsG: Float; var shortsB: Float
        var pattern: Int
        when {
            isHome && isGk -> {
                jerseyR = 0.24f; jerseyG = 0.84f; jerseyB = 0.26f
                accentR = 0.10f; accentG = 0.42f; accentB = 0.14f
                shortsR = 0.12f; shortsG = 0.14f; shortsB = 0.18f
                pattern = 1
            }
            !isHome && isGk -> {
                jerseyR = 0.96f; jerseyG = 0.50f; jerseyB = 0.10f
                accentR = 0.18f; accentG = 0.16f; accentB = 0.15f
                shortsR = 0.15f; shortsG = 0.16f; shortsB = 0.20f
                pattern = 1
            }
            isHome -> {
                jerseyR = 0.52f; jerseyG = 0.66f; jerseyB = 0.86f
                accentR = 0.11f; accentG = 0.13f; accentB = 0.17f
                shortsR = 0.11f; shortsG = 0.13f; shortsB = 0.17f
                pattern = 1
            }
            else -> {
                jerseyR = 0.80f; jerseyG = 0.14f; jerseyB = 0.19f
                accentR = 0.96f; accentG = 0.97f; accentB = 0.98f
                shortsR = 0.72f; shortsG = 0.13f; shortsB = 0.18f
                pattern = 2
            }
        }

        if (p.isUserControlled) {
            val custom = p.appearance
            jerseyR = custom.kitR; jerseyG = custom.kitG; jerseyB = custom.kitB
            accentR = custom.kitAccentR; accentG = custom.kitAccentG; accentB = custom.kitAccentB
            shortsR = custom.shortsR; shortsG = custom.shortsG; shortsB = custom.shortsB
            pattern = custom.kitPattern
        }

        val runAmp = p.speedNorm.coerceIn(0f, 1.25f)
        val stride = sin(p.animPhase) * runAmp
        val bob = abs(sin(p.animPhase)) * 0.09f * runAmp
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

        // Torso
        setupCharShader(jerseyR, jerseyG, jerseyB, accentR, accentG, accentB, pattern = pattern, shininess = 22f, rim = 0.42f)
        System.arraycopy(rootMatrix, 0, tempMatrix, 0, 16)
        Matrix.translateM(tempMatrix, 0, 0f, 0.94f, 0f)
        Matrix.rotateM(tempMatrix, 0, leanForward, 1f, 0f, 0f)
        Matrix.scaleM(tempMatrix, 0, 0.54f, 0.58f, 0.48f)
        drawMesh(torso, tempMatrix)
        if (p.isUserControlled) {
            drawShirtNumber(p, sphere)
        }

        // Shorts Pelvis
        setupCharShader(shortsR, shortsG, shortsB, shininess = 16f, rim = 0.28f)
        System.arraycopy(rootMatrix, 0, tempMatrix, 0, 16)
        Matrix.translateM(tempMatrix, 0, 0f, 0.65f, 0f)
        Matrix.scaleM(tempMatrix, 0, 0.25f, 0.18f, 0.20f)
        drawMesh(sphere, tempMatrix)

        val app = p.appearance
        val kickSwing = sin(p.kickAnim * PI.toFloat()) * 62f

        // Legs
        for (iSide in 0..1) {
            val side = if (iSide == 0) -1f else 1f
            val hipSwing = if (side > 0f && p.kickAnim > 0.01f) -kickSwing else side * stride * 42f
            val kneeBend = (if (hipSwing > 0f) hipSwing * 0.55f else 12f * runAmp).coerceIn(0f, 52f)

            System.arraycopy(rootMatrix, 0, limbMatrix, 0, 16)
            Matrix.translateM(limbMatrix, 0, side * 0.13f, 0.62f, 0f)
            Matrix.rotateM(limbMatrix, 0, hipSwing, 1f, 0f, 0f)

            setupCharShader(shortsR, shortsG, shortsB, shininess = 16f, rim = 0.25f)
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -0.10f, 0f)
            Matrix.scaleM(tempMatrix, 0, 0.21f, 0.16f, 0.21f)
            drawMesh(capsule, tempMatrix)

            Matrix.translateM(limbMatrix, 0, 0f, -0.24f, 0f)
            Matrix.rotateM(limbMatrix, 0, kneeBend, 1f, 0f, 0f)

            setupCharShader(app.skinR, app.skinG, app.skinB, shininess = 18f, rim = 0.22f)
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -0.05f, 0f)
            Matrix.scaleM(tempMatrix, 0, 0.15f, 0.13f, 0.15f)
            drawMesh(capsule, tempMatrix)

            if (p.isUserControlled) {
                setupCharShader(accentR, accentG, accentB, shininess = 18f, rim = 0.25f)
            } else {
                setupCharShader(0.94f, 0.96f, 0.98f, shininess = 18f, rim = 0.25f)
            }
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -0.20f, 0f)
            Matrix.scaleM(tempMatrix, 0, 0.145f, 0.16f, 0.145f)
            drawMesh(capsule, tempMatrix)

            val shoeR = if (p.isUserControlled) p.appearance.bootR else 0.13f
            val shoeG = if (p.isUserControlled) p.appearance.bootG else 0.15f
            val shoeB = if (p.isUserControlled) p.appearance.bootB else 0.18f
            setupCharShader(shoeR, shoeG, shoeB, shininess = 42f, rim = 0.38f)
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -0.32f, 0.07f)
            Matrix.scaleM(tempMatrix, 0, 0.105f, 0.075f, 0.175f)
            drawMesh(sphere, tempMatrix)
        }

        // Arms
        for (iSide in 0..1) {
            val side = if (iSide == 0) -1f else 1f
            val armSwing = -side * stride * 38f + (if (p.celebrateAnim > 0.01f) -130f else 0f)
            val armSpread = if (isGk && p.diveAnim > 0.05f) 55f else 18f

            System.arraycopy(rootMatrix, 0, limbMatrix, 0, 16)
            Matrix.translateM(limbMatrix, 0, side * 0.27f, 1.11f, 0f)
            Matrix.rotateM(limbMatrix, 0, leanForward * 0.6f + armSwing, 1f, 0f, 0f)
            Matrix.rotateM(limbMatrix, 0, side * armSpread, 0f, 0f, 1f)

            setupCharShader(jerseyR, jerseyG, jerseyB, shininess = 22f, rim = 0.35f)
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -0.09f, 0f)
            Matrix.scaleM(tempMatrix, 0, 0.155f, 0.14f, 0.155f)
            drawMesh(capsule, tempMatrix)

            if (isGk) setupCharShader(jerseyR, jerseyG, jerseyB, shininess = 22f, rim = 0.35f)
            else setupCharShader(app.skinR, app.skinG, app.skinB, shininess = 18f, rim = 0.25f)
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -0.25f, 0.04f)
            Matrix.rotateM(tempMatrix, 0, -24f, 1f, 0f, 0f)
            Matrix.scaleM(tempMatrix, 0, 0.125f, 0.15f, 0.125f)
            drawMesh(capsule, tempMatrix)

            if (isGk) setupCharShader(0.95f, 0.97f, 0.98f, shininess = 32f, rim = 0.4f)
            else setupCharShader(app.skinR, app.skinG, app.skinB, shininess = 18f, rim = 0.22f)
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -0.37f, 0.09f)
            val gs = if (isGk) 0.105f else 0.075f
            Matrix.scaleM(tempMatrix, 0, gs, gs, gs * 1.15f)
            drawMesh(sphere, tempMatrix)
        }

        // Chibi Head + Expressive Eyes + Sculpted Hair
        System.arraycopy(rootMatrix, 0, limbMatrix, 0, 16)
        Matrix.translateM(limbMatrix, 0, 0f, 1.54f, 0.03f)
        Matrix.rotateM(limbMatrix, 0, leanForward * 0.35f, 1f, 0f, 0f)

        setupCharShader(app.skinR, app.skinG, app.skinB, shininess = 20f, rim = 0.32f)
        System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
        Matrix.translateM(tempMatrix, 0, 0f, -0.29f, 0f)
        Matrix.scaleM(tempMatrix, 0, 0.12f, 0.14f, 0.12f)
        drawMesh(cylinder, tempMatrix)

        System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
        Matrix.scaleM(tempMatrix, 0, 0.35f, 0.37f, 0.34f)
        drawMesh(sphere, tempMatrix)

        for (iSide in 0..1) {
            val side = if (iSide == 0) -1f else 1f
            setupCharShader(0.97f, 0.98f, 1.0f, shininess = 48f, rim = 0.1f)
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, side * 0.12f, 0.02f, 0.295f)
            Matrix.scaleM(tempMatrix, 0, 0.068f, 0.078f, 0.045f)
            drawMesh(sphere, tempMatrix)

            setupCharShader(0.08f, 0.07f, 0.09f, shininess = 72f, rim = 0.15f)
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, side * 0.12f, 0.02f, 0.328f)
            Matrix.scaleM(tempMatrix, 0, 0.042f, 0.052f, 0.03f)
            drawMesh(sphere, tempMatrix)
        }

        drawHair(p, sphere, capsule, hair, coneMesh)
    }

    private fun drawShirtNumber(p: PlayerState, sphere: GlMesh) {
        val number = p.appearance.number.coerceIn(1, 99)
        val digits = if (number >= 10) intArrayOf(number / 10, number % 10) else intArrayOf(number)
        if (p.appearance.kitPattern == 3) {
            setupCharShader(
                p.appearance.kitAccentR, p.appearance.kitAccentG, p.appearance.kitAccentB,
                shininess = 20f, rim = 0.2f
            )
        } else {
            setupCharShader(0.97f, 0.98f, 1.0f, shininess = 20f, rim = 0.2f)
        }
        for (digitIndex in digits.indices) {
            val digit = digits[digitIndex]
            val centerX = if (digits.size == 1) 0f else if (digitIndex == 0) -0.085f else 0.085f
            val segments = DIGIT_SEGMENTS[digit]
            for (segment in segments.indices) {
                if (!segments[segment]) continue
                val horizontal = segment == 0 || segment == 3 || segment == 6
                val segX = when (segment) {
                    1, 2 -> 0.052f
                    4, 5 -> -0.052f
                    else -> 0f
                }
                val segY = when (segment) {
                    0 -> 0.105f
                    1, 5 -> 0.052f
                    6 -> 0f
                    2, 4 -> -0.052f
                    else -> -0.105f
                }
                System.arraycopy(rootMatrix, 0, tempMatrix, 0, 16)
                Matrix.translateM(tempMatrix, 0, centerX + segX, 1.02f + segY, -0.205f)
                if (horizontal) {
                    Matrix.scaleM(tempMatrix, 0, 0.052f, 0.015f, 0.012f)
                } else {
                    Matrix.scaleM(tempMatrix, 0, 0.015f, 0.050f, 0.012f)
                }
                drawMesh(sphere, tempMatrix)
            }
        }
    }

    private fun drawHair(
        p: PlayerState,
        sphere: GlMesh,
        capsule: GlMesh,
        hair: GlMesh,
        cone: GlMesh?
    ) {
        val app = p.appearance
        setupCharShader(app.hairR, app.hairG, app.hairB, shininess = 38f, rim = 0.42f)

        fun part(
            mesh: GlMesh,
            x: Float, y: Float, z: Float,
            sx: Float, sy: Float, sz: Float,
            rotateX: Float = 0f,
            rotateZ: Float = 0f
        ) {
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, x, y, z)
            if (rotateX != 0f) Matrix.rotateM(tempMatrix, 0, rotateX, 1f, 0f, 0f)
            if (rotateZ != 0f) Matrix.rotateM(tempMatrix, 0, rotateZ, 0f, 0f, 1f)
            Matrix.scaleM(tempMatrix, 0, sx, sy, sz)
            drawMesh(mesh, tempMatrix)
        }

        when (app.hairStyle) {
            HairStyle.CLASSIC -> {
                part(hair, 0f, 0.03f, -0.01f, 0.36f, 0.37f * app.hairVolume, 0.355f)
            }
            HairStyle.SPIKY -> {
                part(hair, 0f, 0.05f, -0.01f, 0.365f, 0.40f * app.hairVolume, 0.36f)
                if (cone != null) {
                    for (i in -2..2) {
                        part(
                            cone,
                            x = i * 0.13f,
                            y = 0.38f - abs(i) * 0.035f,
                            z = -0.02f,
                            sx = 0.17f, sy = 0.36f, sz = 0.17f,
                            rotateX = 180f,
                            rotateZ = -i * 10f
                        )
                    }
                }
            }
            HairStyle.CURLY -> {
                part(hair, 0f, 0.04f, -0.02f, 0.37f, 0.38f * app.hairVolume, 0.365f)
                for (i in 0..8) {
                    val angle = (i / 8f) * 3.14159f
                    val x = kotlin.math.cos(angle) * 0.30f
                    val y = 0.18f + sin(angle) * 0.20f
                    part(sphere, x, y, -0.03f, 0.115f, 0.115f, 0.115f)
                }
                part(sphere, -0.31f, 0.02f, -0.02f, 0.11f, 0.13f, 0.11f)
                part(sphere, 0.31f, 0.02f, -0.02f, 0.11f, 0.13f, 0.11f)
            }
            HairStyle.MOHAWK -> {
                part(hair, 0f, 0.10f, -0.01f, 0.15f, 0.50f * app.hairVolume, 0.37f)
                for (i in -2..2) {
                    part(sphere, 0f, 0.42f - abs(i) * 0.035f, i * 0.13f, 0.09f, 0.16f, 0.11f)
                }
            }
            HairStyle.LONG -> {
                part(hair, 0f, 0.04f, -0.02f, 0.375f, 0.39f * app.hairVolume, 0.37f)
                part(capsule, 0f, -0.30f, -0.27f, 0.30f, 0.42f, 0.13f)
                part(capsule, -0.32f, -0.24f, -0.04f, 0.11f, 0.36f, 0.13f)
                part(capsule, 0.32f, -0.24f, -0.04f, 0.11f, 0.36f, 0.13f)
            }
        }
    }

    private fun drawP1FloatingMarker(p1: PlayerState) {
        val cone = coneMesh ?: return
        GLES30.glUseProgram(charProgram)
        GLES30.glUniformMatrix4fv(cViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniform3f(cCamPos, camPosX, camPosY, camPosZ)

        val bob = sin(elapsedTime * 5.0f) * 0.09f
        setupCharShader(0.24f, 0.94f, 0.32f, 0.72f, 1.0f, 0.58f, pattern = 4, rim = 0.2f)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, p1.x, p1.y + 2.34f + bob, p1.z)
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
        GLES30.glUniform1f(nThick, 0.085f)
        GLES30.glUniform1f(nBaseAlpha, 0.08f)
        net.draw()

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, PitchSpec.HALF_LENGTH, 0f, 0f)
        Matrix.scaleM(modelMatrix, 0, -1f, 1f, 1f)
        GLES30.glUniformMatrix4fv(nModel, 1, false, modelMatrix, 0)
        GLES30.glUniform1f(nRipple, engine.rightNetRipple)
        net.draw()

        if (engine.graphicsQuality == GraphicsQuality.LOW) {
            GLES30.glDepthMask(true)
            GLES30.glEnable(GLES30.GL_CULL_FACE)
            return
        }

        GLES30.glUniform1f(nRipple, 0f)
        GLES30.glUniform3f(nColor, 0.72f, 0.78f, 0.85f)
        GLES30.glUniform1f(nThick, 0.065f)
        GLES30.glUniform1f(nBaseAlpha, 0.04f)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, 0f, 3.25f, -17.55f)
        Matrix.scaleM(modelMatrix, 0, 53.2f, 4.6f, 1f)
        GLES30.glUniformMatrix4fv(nModel, 1, false, modelMatrix, 0)
        GLES30.glUniform2f(nTiling, 72f, 6.2f)
        quad.draw()

        for (side in FENCE_SIDES) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, side * 26.55f, 3.25f, 0f)
            Matrix.rotateM(modelMatrix, 0, 90f, 0f, 1f, 0f)
            Matrix.scaleM(modelMatrix, 0, 35.2f, 4.6f, 1f)
            GLES30.glUniformMatrix4fv(nModel, 1, false, modelMatrix, 0)
            GLES30.glUniform2f(nTiling, 48f, 6.2f)
            quad.draw()
        }

        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun drawFloodlightHalos() {
        val quad = quadMesh ?: return
        GLES30.glUseProgram(haloProgram)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)

        val halos = HALO_POSITIONS
        GLES30.glUniformMatrix4fv(hViewProj, 1, false, viewProjMatrix, 0)
        GLES30.glUniform3f(hColA, 1.0f, 0.99f, 0.94f)
        GLES30.glUniform3f(hColB, 0.55f, 0.78f, 1.0f)
        GLES30.glUniform1i(hMode, 1)

        for (h in halos) {
            Matrix.setIdentityM(modelMatrix, 0)
            Matrix.translateM(modelMatrix, 0, h[0], h[1], h[2])
            Matrix.scaleM(modelMatrix, 0, 9.2f, 6.8f, 1f)
            GLES30.glUniformMatrix4fv(hModel, 1, false, modelMatrix, 0)
            quad.draw()
        }

        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
    }

    /**
     * Combines all static smooth stadium structures & animated cheering spectators
     * into one single GPU buffer so the entire arena draws in 1 call!
     */
    private fun buildBatchedStadium(
        sphere: MeshBuilder.RawMesh,
        torso: MeshBuilder.RawMesh,
        cylinder: MeshBuilder.RawMesh,
        box: MeshBuilder.RawMesh
    ): StaticColorMesh {
        val batch = MeshBuilder.StaticBatchBuilder()
        val m = FloatArray(16)

        // 1. Night city buildings & warm glowing windows
        val buildings = arrayOf(
            floatArrayOf(-26f, 8.5f, -31f, 7.5f, 17f, 4.5f),
            floatArrayOf(-17f, 6.0f, -33f, 8.0f, 12f, 4.5f),
            floatArrayOf(0f, 7.5f, -30f, 11.5f, 15f, 5.0f),
            floatArrayOf(15f, 6.5f, -32f, 7.5f, 13f, 4.5f),
            floatArrayOf(25f, 9.5f, -31f, 8.5f, 19f, 5.0f)
        )
        for (b in buildings) {
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, b[0], b[1], b[2]); Matrix.scaleM(m, 0, b[3], b[4], b[5])
            batch.add(box, m, 0.11f, 0.15f, 0.22f)
        }
        val windows = arrayOf(
            floatArrayOf(-24.8f, 11.5f, -28.6f), floatArrayOf(-27.2f, 9.8f, -28.6f),
            floatArrayOf(23.5f, 13.8f, -28.4f), floatArrayOf(26.1f, 11.2f, -28.4f), floatArrayOf(24.0f, 9.0f, -28.4f)
        )
        for (w in windows) {
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, w[0], w[1], w[2]); Matrix.scaleM(m, 0, 0.9f, 0.55f, 0.1f)
            batch.add(box, m, 0.95f, 0.80f, 0.45f, 0f, -1f)
        }
        for (tx in floatArrayOf(-12.5f, -9.5f, 10.5f, 13.2f, -21f, 20f)) {
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, tx, 7.2f, -26.8f); Matrix.scaleM(m, 0, 2.7f, 3.1f, 2.3f)
            batch.add(sphere, m, 0.08f, 0.20f, 0.13f)
        }

        // 2. Bleacher risers (far & left/right)
        for (tier in 0..2) {
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, 0f, 0.65f + tier * 0.95f, -20.0f - tier * 1.35f)
            Matrix.scaleM(m, 0, 50f, 0.9f, 1.35f)
            batch.add(box, m, 0.24f, 0.28f, 0.34f)
        }
        for (side in floatArrayOf(-1f, 1f)) {
            for (tier in 0..2) {
                Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, side * (28.5f + tier * 1.25f), 0.65f + tier * 0.95f, 0f)
                Matrix.scaleM(m, 0, 1.3f, 0.9f, 34f)
                batch.add(box, m, 0.24f, 0.28f, 0.34f)
            }
        }

        // 3. Cheering rounded chibi spectators (animated in vertex shader via cheerWeight = 1f!)
        val shirts = arrayOf(
            floatArrayOf(0.48f, 0.66f, 0.88f), floatArrayOf(0.80f, 0.18f, 0.22f),
            floatArrayOf(0.92f, 0.94f, 0.96f), floatArrayOf(0.92f, 0.74f, 0.16f),
            floatArrayOf(0.24f, 0.45f, 0.72f), floatArrayOf(0.22f, 0.26f, 0.34f)
        )
        val skins = arrayOf(
            floatArrayOf(0.92f, 0.74f, 0.60f), floatArrayOf(0.76f, 0.54f, 0.38f), floatArrayOf(0.48f, 0.31f, 0.20f)
        )
        var seed = 13
        fun nextInt(bound: Int): Int {
            seed = (seed * 1103515245 + 12345) and 0x7fffffff
            return seed % bound
        }
        fun addFan(fx: Float, fy: Float, fz: Float) {
            val sh = shirts[nextInt(shirts.size)]
            val sk = skins[nextInt(skins.size)]
            val ph = nextInt(628) / 100f
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, fx, fy + 0.55f, fz); Matrix.scaleM(m, 0, 0.55f, 0.68f, 0.42f)
            batch.add(torso, m, sh[0], sh[1], sh[2], 1f, ph)
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, fx, fy + 1.15f, fz); Matrix.scaleM(m, 0, 0.26f, 0.28f, 0.26f)
            batch.add(sphere, m, sk[0], sk[1], sk[2], 1f, ph)
        }
        for (tier in 0..2) {
            var x = -22.5f
            while (x <= 22.5f) {
                if (nextInt(10) > 2) addFan(x + (nextInt(10) - 5) * 0.08f, 0.95f + tier * 0.95f, -19.8f - tier * 1.35f)
                x += 1.95f
            }
        }
        for (side in floatArrayOf(-1f, 1f)) {
            for (tier in 0..1) {
                var z = -12.0f
                while (z <= 12.0f) {
                    if (nextInt(10) > 3) addFan(side * (28.4f + tier * 1.25f), 0.95f + tier * 0.95f, z)
                    z += 2.5f
                }
            }
        }

        // 4. Perimeter advertising boards
        val boardCols = arrayOf(
            floatArrayOf(0.92f, 0.94f, 0.96f), floatArrayOf(0.95f, 0.78f, 0.14f),
            floatArrayOf(0.14f, 0.38f, 0.68f), floatArrayOf(0.78f, 0.16f, 0.20f), floatArrayOf(0.16f, 0.18f, 0.22f)
        )
        for (i in 0 until 10) {
            val c = boardCols[i % boardCols.size]
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, -22.05f + i * 4.9f, 0.56f, -17.35f)
            Matrix.scaleM(m, 0, 4.76f, 1.05f, 0.26f)
            batch.add(box, m, c[0], c[1], c[2])
        }
        for (side in floatArrayOf(-1f, 1f)) {
            val zPos = floatArrayOf(-13.4f, -8.3f, 8.3f, 13.4f)
            for ((idx, bz) in zPos.withIndex()) {
                val c = boardCols[(idx + 1) % boardCols.size]
                Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, side * 26.35f, 0.56f, bz)
                Matrix.scaleM(m, 0, 0.26f, 1.05f, 4.7f)
                batch.add(box, m, c[0], c[1], c[2])
            }
        }

        // 5. Dugouts & center table
        for (dx in floatArrayOf(-8.2f, 8.2f)) {
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, dx, 0.62f, -18.25f); Matrix.scaleM(m, 0, 5.4f, 0.16f, 0.68f)
            batch.add(box, m, 0.56f, 0.37f, 0.20f)
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, dx, 1.08f, -18.55f); Matrix.scaleM(m, 0, 5.4f, 0.42f, 0.12f)
            batch.add(box, m, 0.56f, 0.37f, 0.20f)
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, dx, 2.38f, -18.3f); Matrix.scaleM(m, 0, 5.8f, 0.14f, 1.5f)
            batch.add(box, m, 0.62f, 0.68f, 0.74f)
            for (px in floatArrayOf(dx - 2.75f, dx + 2.75f)) {
                Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, px, 1.2f, -18.8f); Matrix.scaleM(m, 0, 0.08f, 2.4f, 0.08f)
                batch.add(cylinder, m, 0.62f, 0.68f, 0.74f)
            }
        }
        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, 0f, 0.55f, -18.1f); Matrix.scaleM(m, 0, 2.2f, 1.05f, 0.9f)
        batch.add(box, m, 0.14f, 0.42f, 0.78f)

        // 6. Fence poles & rails
        for (i in -6..6) {
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, i * 4.4f, 2.8f, -17.55f); Matrix.scaleM(m, 0, 0.09f, 5.6f, 0.09f)
            batch.add(cylinder, m, 0.55f, 0.60f, 0.66f)
        }
        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, 0f, 5.55f, -17.55f); Matrix.rotateM(m, 0, 90f, 0f, 0f, 1f)
        Matrix.scaleM(m, 0, 0.08f, 53.5f, 0.08f)
        batch.add(cylinder, m, 0.55f, 0.60f, 0.66f)
        for (side in floatArrayOf(-1f, 1f)) {
            for (iz in -4..4) {
                Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, side * 26.55f, 2.8f, iz * 4.3f); Matrix.scaleM(m, 0, 0.09f, 5.6f, 0.09f)
                batch.add(cylinder, m, 0.55f, 0.60f, 0.66f)
            }
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, side * 26.55f, 5.55f, 0f); Matrix.rotateM(m, 0, 90f, 1f, 0f, 0f)
            Matrix.scaleM(m, 0, 0.08f, 35.4f, 0.08f)
            batch.add(cylinder, m, 0.55f, 0.60f, 0.66f)
        }

        // 7. Floodlight towers + emissive bulbs
        val towers = arrayOf(
            floatArrayOf(-16.5f, -24.5f), floatArrayOf(16.5f, -24.5f),
            floatArrayOf(-29.0f, -16.0f), floatArrayOf(29.0f, -16.0f)
        )
        for (t in towers) {
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, t[0], 6.5f, t[1]); Matrix.scaleM(m, 0, 0.22f, 13.0f, 0.22f)
            batch.add(cylinder, m, 0.32f, 0.37f, 0.44f)
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, t[0], 13.2f, t[1] + 0.2f); Matrix.scaleM(m, 0, 3.0f, 1.3f, 0.45f)
            batch.add(box, m, 0.30f, 0.35f, 0.42f)
            for (r in 0..1) {
                for (c in 0..3) {
                    Matrix.setIdentityM(m, 0)
                    Matrix.translateM(m, 0, t[0] - 1.05f + c * 0.70f, 12.9f + r * 0.55f, t[1] + 0.45f)
                    Matrix.scaleM(m, 0, 0.22f, 0.18f, 0.12f)
                    batch.add(sphere, m, 1.0f, 0.99f, 0.93f, 0f, -1f)
                }
            }
        }

        // 8. Left & Right rounded cylindrical 3D goals
        val hw = PitchSpec.GOAL_HALF_WIDTH; val gh = PitchSpec.GOAL_HEIGHT; val gd = PitchSpec.GOAL_DEPTH; val pr = 0.085f
        for (goalPair in arrayOf(Pair(-PitchSpec.HALF_LENGTH, 1f), Pair(PitchSpec.HALF_LENGTH, -1f))) {
            val gx = goalPair.first; val sign = goalPair.second
            for (zs in floatArrayOf(-1f, 1f)) {
                Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, gx, gh * 0.5f, zs * hw); Matrix.scaleM(m, 0, pr, gh, pr)
                batch.add(cylinder, m, 0.96f, 0.97f, 0.98f)
                Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, gx, gh, zs * hw); Matrix.scaleM(m, 0, pr * 1.15f, pr * 1.15f, pr * 1.15f)
                batch.add(sphere, m, 0.96f, 0.97f, 0.98f)
                Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, gx - sign * gd * 0.5f, 0.06f, zs * hw)
                Matrix.rotateM(m, 0, 90f, 0f, 0f, 1f); Matrix.scaleM(m, 0, pr * 0.7f, gd, pr * 0.7f)
                batch.add(cylinder, m, 0.92f, 0.94f, 0.96f)
                Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, gx - sign * gd * 0.36f, gh, zs * hw)
                Matrix.rotateM(m, 0, 90f, 0f, 0f, 1f); Matrix.scaleM(m, 0, pr * 0.7f, gd * 0.72f, pr * 0.7f)
                batch.add(cylinder, m, 0.92f, 0.94f, 0.96f)
                Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, gx - sign * gd * 0.86f, gh * 0.5f, zs * hw)
                Matrix.rotateM(m, 0, sign * 14f, 0f, 0f, 1f); Matrix.scaleM(m, 0, pr * 0.65f, gh * 1.04f, pr * 0.65f)
                batch.add(cylinder, m, 0.92f, 0.94f, 0.96f)
            }
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, gx, gh, 0f)
            Matrix.rotateM(m, 0, 90f, 1f, 0f, 0f); Matrix.scaleM(m, 0, pr, hw * 2f, pr)
            batch.add(cylinder, m, 0.96f, 0.97f, 0.98f)
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, gx - sign * gd, 0.06f, 0f)
            Matrix.rotateM(m, 0, 90f, 1f, 0f, 0f); Matrix.scaleM(m, 0, pr * 0.68f, hw * 2f, pr * 0.68f)
            batch.add(cylinder, m, 0.92f, 0.94f, 0.96f)
        }

        // 9. Corner flags
        for (c in arrayOf(
            floatArrayOf(-PitchSpec.HALF_LENGTH, -PitchSpec.HALF_WIDTH),
            floatArrayOf(PitchSpec.HALF_LENGTH, -PitchSpec.HALF_WIDTH),
            floatArrayOf(-PitchSpec.HALF_LENGTH, PitchSpec.HALF_WIDTH),
            floatArrayOf(PitchSpec.HALF_LENGTH, PitchSpec.HALF_WIDTH)
        )) {
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, c[0], 0.72f, c[1]); Matrix.scaleM(m, 0, 0.04f, 1.44f, 0.04f)
            batch.add(cylinder, m, 0.95f, 0.96f, 0.97f)
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, c[0] + 0.22f, 1.28f, c[1]); Matrix.scaleM(m, 0, 0.44f, 0.28f, 0.04f)
            batch.add(box, m, 0.98f, 0.80f, 0.14f)
        }

        return batch.build()
    }
}
