package com.example.game.gl

import android.opengl.GLES30
import android.opengl.Matrix
import com.example.game.engine.CameraMode
import com.example.game.engine.HudUiState
import com.example.game.engine.MatchPhase
import com.example.game.engine.PitchSpec
import com.example.game.engine.PlayerRole
import com.example.game.engine.PlayerState
import com.example.game.engine.SocietyEngine
import com.example.game.engine.Team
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
 * - Custom home & rival club kits, custom P1 cleats/skin/hair, and reactive shouting crowd animation
 */
class SocietyRenderer(
    private val engine: SocietyEngine,
    private val onHudSnapshot: (HudUiState) -> Unit
) {

    private var charProgram = 0
    private var staticArenaProgram = 0
    private var turfProgram = 0
    private var ballProgram = 0
    private var netProgram = 0
    private var haloProgram = 0

    private var cModel = 0; private var cViewProj = 0; private var cCamPos = 0
    private var cBaseCol = 0; private var cAccentCol = 0; private var cPattern = 0
    private var cNumber = 0
    private var cShininess = 0; private var cRim = 0; private var cAlpha = 0

    private var saViewProj = 0; private var saCamPos = 0
    private var saTime = 0; private var saCheerAmp = 0; private var saCheerFreq = 0

    private var tViewProj = 0; private var tCamPos = 0; private var tTime = 0
    private var tShadows = 0; private var tShadowCount = 0; private var tP1Ring = 0

    private var bModel = 0; private var bViewProj = 0; private var bCamPos = 0

    private var nModel = 0; private var nViewProj = 0; private var nRipple = 0
    private var nColor = 0; private var nTiling = 0; private var nThick = 0; private var nBaseAlpha = 0

    private var hModel = 0; private var hViewProj = 0; private var hColA = 0; private var hColB = 0; private var hMode = 0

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
    private var camLookY = 0.35f
    private var camLookZ = -1.0f
    private var camPosX = 0f
    private var camPosY = 16.2f
    private var camPosZ = 25.0f
    private var screenAspect = 16f / 9f

    private var lastFrameNanos = 0L
    private var elapsedTime = 0f
    private var hudEmitAccum = 0f
    private var initialized = false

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

        cacheUniforms()

        val rawSphere = MeshBuilder.createSphereRaw(stacks = 12, slices = 18)
        val rawTorso = MeshBuilder.createTorsoRaw(slices = 16)
        val rawCylinder = MeshBuilder.createCylinderRaw(slices = 12)
        val rawRoundedBox = MeshBuilder.createRoundedBoxRaw(1f, 1f, 1f)

        sphereMesh = GlMesh(rawSphere.vertices, rawSphere.indices)
        torsoMesh = GlMesh(rawTorso.vertices, rawTorso.indices)
        cylinderMesh = GlMesh(rawCylinder.vertices, rawCylinder.indices)
        capsuleMesh = MeshBuilder.createCapsule(radius = 0.5f, cylinderHeight = 1.0f, hemiStacks = 6, slices = 14)
        hairMesh = MeshBuilder.createHairCap(stacks = 10, slices = 16)
        coneMesh = MeshBuilder.createInvertedCone(slices = 14)
        turfPlaneMesh = MeshBuilder.createHorizontalPlane(width = 76f, depth = 52f, subX = 2, subZ = 2)
        quadMesh = MeshBuilder.createVerticalQuad(1f, 1f)
        goalNetMesh = MeshBuilder.createGoalNet(
            depth = PitchSpec.GOAL_DEPTH,
            halfW = PitchSpec.GOAL_HALF_WIDTH,
            height = PitchSpec.GOAL_HEIGHT
        )
        stadiumBatchMesh = buildBatchedStadium(rawSphere, rawTorso, rawCylinder, rawRoundedBox)

        lastFrameNanos = System.nanoTime()
        initialized = true
    }

    private fun cacheUniforms() {
        cModel = GLES30.glGetUniformLocation(charProgram, "uModel")
        cViewProj = GLES30.glGetUniformLocation(charProgram, "uViewProj")
        cCamPos = GLES30.glGetUniformLocation(charProgram, "uCamPos")
        cBaseCol = GLES30.glGetUniformLocation(charProgram, "uBaseColor")
        cAccentCol = GLES30.glGetUniformLocation(charProgram, "uAccentColor")
        cNumber = GLES30.glGetUniformLocation(charProgram, "uNumber")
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
        val dt = rawDt.coerceIn(0.001f, 0.05f)
        elapsedTime += dt

        engine.update(dt)
        updateCamera(dt)

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        drawNightSky()
        drawTurfPitch()
        drawBatchedStadium()

        for (player in engine.players) {
            if (!player.active) continue
            drawChibiPlayer(player)
        }

        val p1 = engine.players[0]
        if (engine.phase != MatchPhase.CUSTOMIZE_SHOWCASE && engine.phase != MatchPhase.MENU_PREVIEW) {
            drawP1FloatingMarker(p1)
        }
        drawSoccerBall()
        drawNetsAndFences()
        drawFloodlightHalos()

        hudEmitAccum += dt
        if (hudEmitAccum >= 0.04f) {
            hudEmitAccum = 0f
            val (headX, headY, visible) = projectToScreen(p1.x, p1.y + 2.55f, p1.z)
            val (_, footY, _) = projectToScreen(p1.x, 0.0f, p1.z + 1.05f)
            onHudSnapshot(engine.buildHudState(headX, headY, footY, visible))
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
    }

    private fun updateCamera(dt: Float) {
        val ball = engine.ball
        val p1 = engine.players[0]
        val phase = engine.phase
        val isBroadcast = engine.cameraMode == CameraMode.BROADCAST

        val targetLookX: Float
        val targetLookY: Float
        val targetLookZ: Float
        val targetCamX: Float
        val targetCamY: Float
        val targetCamZ: Float
        val fov: Float

        when (phase) {
            MatchPhase.CUSTOMIZE_SHOWCASE -> {
                // Close-up 3D hero turntable framing P1 cleanly on the left half of screen!
                targetLookX = p1.x + 0.68f * screenAspect
                targetLookY = 1.05f
                targetLookZ = p1.z
                targetCamX = targetLookX
                targetCamY = 1.75f
                targetCamZ = p1.z + 4.35f
                fov = 34f
            }
            MatchPhase.MENU_PREVIEW -> {
                // Gentle cinematic broadcast sweep across the lit nighttime 7v7 stadium
                val sweep = sin(elapsedTime * 0.28f)
                targetLookX = sweep * 7.5f
                targetLookY = 0.6f
                targetLookZ = -2.2f
                targetCamX = sweep * 11.0f
                targetCamY = 14.8f + cos(elapsedTime * 0.22f) * 1.1f
                targetCamZ = 22.8f
                fov = 38f
            }
            MatchPhase.GOAL_CELEBRATION -> {
                targetLookX = ball.x.coerceIn(-18f, 18f)
                targetLookY = 0.65f
                targetLookZ = ball.z.coerceIn(-8f, 8f)
                targetCamX = targetLookX * 0.85f
                targetCamY = 10.8f
                targetCamZ = targetLookZ + 17.2f
                fov = 34f
            }
            else -> {
                val stretch = (abs(ball.x - p1.x) / 38f).coerceIn(0f, 1f)
                val lookAhead = (ball.vx * 0.075f).coerceIn(-1.65f, 1.65f)
                targetLookX = if (isBroadcast) {
                    (ball.x * 0.46f + p1.x * 0.32f + lookAhead).coerceIn(-10.5f, 10.5f)
                } else {
                    (ball.x * 0.48f + p1.x * 0.44f + lookAhead).coerceIn(-15.5f, 15.5f)
                }
                targetLookY = 0.35f
                targetLookZ = if (isBroadcast) {
                    (ball.z * 0.28f + p1.z * 0.21f + 0.8f).coerceIn(-5.5f, 7.5f)
                } else {
                    (ball.z * 0.34f + p1.z * 0.40f + 0.7f).coerceIn(-9.0f, 10.5f)
                }
                targetCamX = targetLookX * (if (isBroadcast) 0.72f else 0.88f)
                val pullback = 1f + stretch * 0.26f + (1.75f - screenAspect).coerceIn(0f,0.45f)*0.40f
                targetCamY = (if (isBroadcast) 19.6f else 13.4f) * pullback
                targetCamZ = targetLookZ + (if (isBroadcast) 26.2f else 20.4f) * pullback
                fov = if (isBroadcast) 37.5f else 40.5f
            }
        }

        val smooth = (dt * (if (phase == MatchPhase.CUSTOMIZE_SHOWCASE) 6.5f else 4.2f)).coerceAtMost(1f)
        camLookX += (targetLookX - camLookX) * smooth
        camLookY += (targetLookY - camLookY) * smooth
        camLookZ += (targetLookZ - camLookZ) * smooth
        camPosX += (targetCamX - camPosX) * smooth
        camPosY += (targetCamY - camPosY) * smooth
        camPosZ += (targetCamZ - camPosZ) * smooth

        Matrix.perspectiveM(projMatrix, 0, fov, screenAspect, 0.5f, 160f)
        Matrix.setLookAtM(
            viewMatrix, 0,
            camPosX, camPosY, camPosZ,
            camLookX, camLookY, camLookZ,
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
            if (!p.active || idx >= 14) continue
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
        val excitement = engine.crowdExcitement.coerceIn(0f, 1f)
        val isGoal = engine.phase == MatchPhase.GOAL_CELEBRATION
        val amp = if (isGoal) 0.48f else (0.06f + excitement * 0.26f)
        val freq = if (isGoal) 11.5f else (2.4f + excitement * 5.8f)
        GLES30.glUniform1f(saCheerAmp, amp)
        GLES30.glUniform1f(saCheerFreq, freq)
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
        val homeKit = engine.currentHomeKit()
        val awayClub = engine.awayClub

        val jerseyR: Float; val jerseyG: Float; val jerseyB: Float
        val accentR: Float; val accentG: Float; val accentB: Float
        val shortsR: Float; val shortsG: Float; val shortsB: Float
        val pattern: Int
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
                jerseyR = homeKit.primaryR; jerseyG = homeKit.primaryG; jerseyB = homeKit.primaryB
                accentR = homeKit.accentR; accentG = homeKit.accentG; accentB = homeKit.accentB
                shortsR = homeKit.shortsR; shortsG = homeKit.shortsG; shortsB = homeKit.shortsB
                pattern = 1
            }
            else -> {
                jerseyR = awayClub.jerseyR; jerseyG = awayClub.jerseyG; jerseyB = awayClub.jerseyB
                accentR = awayClub.accentR; accentG = awayClub.accentG; accentB = awayClub.accentB
                shortsR = awayClub.shortsR; shortsG = awayClub.shortsG; shortsB = awayClub.shortsB
                pattern = 2
            }
        }

        val runAmp = p.speedNorm.coerceIn(0f, 1.25f)
        val stride = sin(p.animPhase) * runAmp
        val bob = abs(sin(p.animPhase)) * 0.074f * runAmp +
            0.012f * (1f - runAmp.coerceAtMost(1f)) * sin(elapsedTime * 2.9f + p.id)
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
        GLES30.glUniform1i(cNumber, p.appearance.number)
        setupCharShader(jerseyR, jerseyG, jerseyB, accentR, accentG, accentB, pattern = pattern, shininess = 22f, rim = 0.42f)
        System.arraycopy(rootMatrix, 0, tempMatrix, 0, 16)
        Matrix.translateM(tempMatrix, 0, 0f, 0.94f, 0f)
        Matrix.rotateM(tempMatrix, 0, leanForward, 1f, 0f, 0f)
        Matrix.scaleM(tempMatrix, 0, 0.54f, 0.58f, 0.48f)
        drawMesh(torso, tempMatrix)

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

            setupCharShader(0.94f, 0.96f, 0.98f, shininess = 18f, rim = 0.25f)
            System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
            Matrix.translateM(tempMatrix, 0, 0f, -0.20f, 0f)
            Matrix.scaleM(tempMatrix, 0, 0.145f, 0.16f, 0.145f)
            drawMesh(capsule, tempMatrix)

            // Custom cleats color!
            setupCharShader(app.bootR, app.bootG, app.bootB, shininess = 46f, rim = 0.40f)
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

        // Spend extra draw calls only on the close-up and on the controlled player.
        if (p.isUserControlled) {
            fun detail(x: Float, y: Float, z: Float, w: Float, h: Float, d: Float, tilt: Float = 0f) {
                System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
                Matrix.translateM(tempMatrix, 0, x, y, z)
                if (tilt != 0f) Matrix.rotateM(tempMatrix, 0, tilt, 0f, 0f, 1f)
                Matrix.scaleM(tempMatrix, 0, w, h, d)
                drawMesh(sphere, tempMatrix)
            }
            setupCharShader(app.skinR, app.skinG * 0.90f, app.skinB * 0.91f, shininess = 36f, rim = 0.08f)
            detail(0f, -0.060f, 0.332f, 0.039f, 0.038f, 0.036f)
            for (side in -1..1 step 2) detail(side * 0.342f, -0.04f, 0f, 0.05f, 0.077f, 0.051f)
            setupCharShader(0.19f, 0.062f, 0.045f, shininess = 48f, rim = 0.04f)
            detail(0f, -0.155f, 0.309f, 0.064f, 0.011f, 0.012f)
            for (side in -1..1 step 2) {
                detail(side * 0.066f, -0.147f, 0.303f, 0.031f, 0.010f, 0.012f, side * 22f)
                detail(side * 0.122f, 0.121f, 0.301f, 0.068f, 0.015f, 0.021f, side * 9f)
            }
            setupCharShader(1f, 1f, 1f, shininess = 42f)
            for (side in -1..1 step 2) detail(side * 0.12f - 0.009f, 0.042f, 0.354f, 0.011f, 0.013f, 0.009f)
            setupCharShader(app.hairR, app.hairG, app.hairB, shininess = 48f, rim = 0.21f)
            if (app.hairVolume > 1.08f) {
                for (i in -1..1) detail(0.116f * i, 0.269f * app.hairVolume + i * 0.024f,
                    0.152f, 0.17f, 0.11f * app.hairVolume, 0.16f, 24f)
            }
        }
        setupCharShader(app.hairR, app.hairG, app.hairB, shininess = 48f, rim = 0.28f)
        System.arraycopy(limbMatrix, 0, tempMatrix, 0, 16)
        Matrix.translateM(tempMatrix, 0, 0f, 0.03f, -0.01f)
        Matrix.scaleM(tempMatrix, 0, 0.36f, 0.37f * app.hairVolume, 0.355f)
        drawMesh(hair, tempMatrix)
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

        for (side in floatArrayOf(-1f, 1f)) {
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

        val halos = arrayOf(
            floatArrayOf(-16.5f, 13.2f, -23.8f),
            floatArrayOf(16.5f, 13.2f, -23.8f),
            floatArrayOf(-28.6f, 13.2f, -15.6f),
            floatArrayOf(28.6f, 13.2f, -15.6f)
        )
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

    private fun buildBatchedStadium(
        sphere: MeshBuilder.RawMesh,
        torso: MeshBuilder.RawMesh,
        cylinder: MeshBuilder.RawMesh,
        box: MeshBuilder.RawMesh
    ): StaticColorMesh {
        val batch = MeshBuilder.StaticBatchBuilder()
        val m = FloatArray(16)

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
