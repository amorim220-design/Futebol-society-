package com.example.game.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Core 7v7 Society Soccer physics & AI engine supporting:
 * - MENU_PREVIEW & CUSTOMIZE_SHOWCASE live 3D modes
 * - TRAINING mode (free practice with live XP accumulation)
 * - QUICK_MATCH (7v7 against chosen rival club & difficulty)
 * - CHAMPIONSHIP (knockout cup matches with Golden Goal sudden death on draws)
 * - Full RPG attribute scaling from PlayerProfile + dynamic reactive shouting crowd events
 */
class SocietyEngine(
    private val sound: SoundEngine,
    private val onMatchCompleted: (GameMode, Int, Int, Int, Int, Int) -> Unit
) {
    val input = PlayerInputState()
    val players: List<PlayerState> = createSquads()
    val ball = BallState()

    @Volatile var profile: PlayerProfile = PlayerProfile()
        private set
    @Volatile var gameMode: GameMode = GameMode.QUICK_MATCH
        private set
    @Volatile var awayClub: ClubInfo = ClubCatalog.rivals[0]
        private set
    @Volatile var difficulty: Difficulty = Difficulty.PRO
    @Volatile var cameraMode: CameraMode = CameraMode.BROADCAST
    @Volatile var showRuleHint: Boolean = true

    var phase: MatchPhase = MatchPhase.MENU_PREVIEW
        private set
    private var prePausePhase: MatchPhase = MatchPhase.PLAYING

    var homeScore: Int = 0
        private set
    var awayScore: Int = 0
        private set
    var lastScoringTeam: Team? = null
        private set
    var lastScorerWasP1: Boolean = false
        private set

    private var matchTimeRemaining: Float = PitchSpec.MATCH_DURATION_SECONDS.toFloat()
    private var phaseTimer: Float = 1.2f
    private var inGoldenGoal: Boolean = false

    private var exhausted = false
    private var pendingPass = false
    private var keeperDelay = 0f
    private var shotCharge: Float = 0f
    var p1CallPassPulse: Float = 0f
        private set
    private var p1CallPassRequestTimer: Float = 0f

    var leftNetRipple: Float = 0f
        private set
    var rightNetRipple: Float = 0f
        private set

    // Reactive crowd shouting / chanting energy
    var crowdExcitement: Float = 0.25f
        private set
    private var crowdChantCooldown: Float = 6.0f
    private var crowdChantBannerTimer: Float = 0f

    // Match statistics
    private var homeShots: Int = 0
    private var awayShots: Int = 0
    private var p1Goals: Int = 0
    private var p1Passes: Int = 0
    private var p1Dribbles: Int = 0
    private var homePossessionTime: Float = 1f
    private var awayPossessionTime: Float = 1f
    private var matchReported: Boolean = false

    init {
        applyProfile(profile)
        enterMenuPreview()
    }

    fun currentHomeKit(): AppearancePresets.KitPalette =
        AppearancePresets.homeKits[profile.homeKitIdx.coerceIn(0, AppearancePresets.homeKits.lastIndex)]

    fun applyProfile(newProfile: PlayerProfile) {
        profile = newProfile
        val p1 = players[0]
        p1.appearance = newProfile.toPlayerAppearance()
        p1.homeX = newProfile.position.homeX
        p1.homeZ = newProfile.position.homeZ
    }

    fun enterMenuPreview() {
        phase = MatchPhase.MENU_PREVIEW
        sound.setCrowdAmbiencePlaying(false)
        for (p in players) {
            p.active = true
            p.x = p.homeX
            p.y = 0f
            p.z = p.homeZ
            p.vx = 0f; p.vz = 0f
            p.speedNorm = 0f
            p.celebrateAnim = 0f
            p.diveAnim = 0f
            p.facing = if (p.team == Team.HOME) (PI * 0.5).toFloat() else (-PI * 0.5).toFloat()
        }
        ball.x = 0f; ball.y = PitchSpec.BALL_RADIUS; ball.z = 0f
        ball.vx = 0f; ball.vy = 0f; ball.vz = 0f
        ball.ownerId = -1
        crowdExcitement = 0.2f
    }

    @Volatile private var previewYaw: Float? = null

    fun rotatePreview(radians: Float) {
        previewYaw = (previewYaw ?: players[0].facing) + radians
    }

    fun enterCustomizeShowcase() {
        previewYaw = null
        phase = MatchPhase.CUSTOMIZE_SHOWCASE
        sound.setCrowdAmbiencePlaying(false)
        for (p in players) {
            p.active = p.isUserControlled
        }
        val p1 = players[0]
        p1.x = 0f; p1.y = 0f; p1.z = 0f
        p1.vx = 0f; p1.vz = 0f
        p1.speedNorm = 0f
        p1.facing = 0.18f // Facing front-slightly-right toward the hero turntable camera!
        p1.kickAnim = 0f; p1.dribbleAnim = 0f; p1.celebrateAnim = 0f

        ball.x = -0.68f; ball.y = PitchSpec.BALL_RADIUS; ball.z = 0.42f
        ball.vx = 0f; ball.vy = 0f; ball.vz = 0f
        ball.ownerId = -1
    }

    fun startSession(mode: GameMode, rival: ClubInfo, diff: Difficulty) {
        gameMode = mode
        awayClub = rival
        difficulty = diff
        homeScore = 0
        awayScore = 0
        homeShots = 0
        awayShots = 0
        p1Goals = 0
        p1Passes = 0
        p1Dribbles = 0
        homePossessionTime = 1f
        awayPossessionTime = 1f
        lastScoringTeam = null
        lastScorerWasP1 = false
        inGoldenGoal = false
        matchReported = false
        matchTimeRemaining = PitchSpec.MATCH_DURATION_SECONDS.toFloat()
        shotCharge = 0f
        p1CallPassPulse = 0f
        p1CallPassRequestTimer = 0f
        crowdExcitement = 0.45f
        crowdChantCooldown = 4.5f
        crowdChantBannerTimer = 0f

        configureActivePlayersForMode(mode)
        resetKickoff(Team.HOME)
        sound.setCrowdAmbiencePlaying(true)
        sound.playWhistle()
        if (mode != GameMode.TRAINING) {
            sound.playCrowdChant()
            crowdChantBannerTimer = 2.4f
        }
    }

    private fun configureActivePlayersForMode(mode: GameMode) {
        if (mode == GameMode.TRAINING) {
            // Practice drill: P1 + 2 attacking teammates + Away GK + 2 light defenders
            val activeIds = setOf(0, 5, 6, 7, 8, 9)
            for (p in players) {
                p.active = p.id in activeIds
            }
        } else {
            for (p in players) {
                p.active = true
            }
        }
    }

    fun finishTrainingEarly() {
        if (gameMode != GameMode.TRAINING || phase == MatchPhase.FULL_TIME) return
        phase = MatchPhase.FULL_TIME
        sound.setCrowdAmbiencePlaying(false)
        sound.playWhistle()
        reportCompletionOnce()
    }

    private fun clearControls() {
        input.moveX = 0f
        input.moveZ = 0f
        input.isSprinting = false
        input.isChargingShot = false
        input.passPressed = false
        input.shootReleased = false
        input.shootPowerQueued = 0f
        input.dribblePressed = false
        shotCharge = 0f
    }

    fun togglePause() {
        if (phase == MatchPhase.FULL_TIME || phase == MatchPhase.MENU_PREVIEW || phase == MatchPhase.CUSTOMIZE_SHOWCASE) return
        if (phase == MatchPhase.PAUSED) {
            phase = prePausePhase
            sound.setCrowdAmbiencePlaying(true)
        } else {
            prePausePhase = phase
            clearControls()
            phase = MatchPhase.PAUSED
            sound.setCrowdAmbiencePlaying(false)
        }
    }

    fun setPaused(paused: Boolean) {
        if (phase == MatchPhase.FULL_TIME || phase == MatchPhase.MENU_PREVIEW || phase == MatchPhase.CUSTOMIZE_SHOWCASE) return
        if (paused && phase != MatchPhase.PAUSED) {
            prePausePhase = phase
            clearControls()
            phase = MatchPhase.PAUSED
            sound.setCrowdAmbiencePlaying(false)
        } else if (!paused && phase == MatchPhase.PAUSED) {
            phase = prePausePhase
            sound.setCrowdAmbiencePlaying(true)
        }
    }

    fun restartMatch() {
        startSession(gameMode, awayClub, difficulty)
    }

    fun setSoundEnabled(enabled: Boolean) {
        sound.enabled = enabled
        if (enabled && (phase == MatchPhase.PLAYING || phase == MatchPhase.KICKOFF || phase == MatchPhase.GOAL_CELEBRATION)) {
            sound.setCrowdAmbiencePlaying(true)
        }
    }

    fun isSoundEnabled(): Boolean = sound.enabled

    private fun resetKickoff(startingTeam: Team) {
        clearControls()
        phase = MatchPhase.KICKOFF
        exhausted = false
        pendingPass = false
        keeperDelay = 0f
        ball.pickupCooldown = 0f
        phaseTimer = if (gameMode == GameMode.TRAINING) 0.55f else 1.15f
        leftNetRipple = 0f
        rightNetRipple = 0f
        shotCharge = 0f
        p1CallPassRequestTimer = 0f

        for (p in players) {
            p.x = p.homeX
            p.y = 0f
            p.z = p.homeZ
            p.vx = 0f; p.vz = 0f
            p.speedNorm = 0f
            p.kickAnim = 0f; p.dribbleAnim = 0f; p.diveAnim = 0f; p.celebrateAnim = 0f
            p.stunTimer = 0f; p.tackleCooldown = 0f
            p.stamina = 1f
            p.facing = if (p.team == Team.HOME) (PI * 0.5).toFloat() else (-PI * 0.5).toFloat()
        }

        if (gameMode == GameMode.TRAINING) {
            // Position P1 in prime attacking zone facing goal with teammates supporting on flanks
            val p1 = players[0]
            p1.x = 3.5f; p1.z = 0.0f
            players[5].x = 5.5f; players[5].z = -7.2f
            players[6].x = 5.5f; players[6].z = 7.2f
            players[8].x = 13.8f; players[8].z = -4.2f
            players[9].x = 13.8f; players[9].z = 4.2f
            ball.x = p1.x + 0.85f; ball.y = PitchSpec.BALL_RADIUS; ball.z = p1.z
            ball.vx = 0f; ball.vy = 0f; ball.vz = 0f
            ball.ownerId = p1.id
            ball.lastTouchTeam = Team.HOME
            ball.lastTouchPlayerId = p1.id
            return
        }

        ball.x = 0f; ball.y = PitchSpec.BALL_RADIUS; ball.z = 0f
        ball.vx = 0f; ball.vy = 0f; ball.vz = 0f
        ball.pickupCooldown = 0f

        if (startingTeam == Team.HOME) {
            val p1 = players[0]
            p1.x = -1.1f; p1.z = 0.2f
            ball.ownerId = p1.id
            ball.lastTouchTeam = Team.HOME
            ball.lastTouchPlayerId = p1.id
        } else {
            val awayAtk = players[13]
            awayAtk.x = 1.1f; awayAtk.z = -0.2f
            ball.ownerId = awayAtk.id
            ball.lastTouchTeam = Team.AWAY
            ball.lastTouchPlayerId = awayAtk.id
        }
    }

    fun update(dt: Float) {
        if (dt <= 0f || !dt.isFinite()) return
        // Keep the ball from skipping a post or a defender on slower screens.
        val elapsed = dt.coerceAtMost(0.1f)
        val steps = kotlin.math.ceil(elapsed * 90f).toInt().coerceAtLeast(1)
        repeat(steps) { step(elapsed / steps) }
    }

    private fun step(dt: Float) {
        if (phase == MatchPhase.PAUSED || phase == MatchPhase.FULL_TIME) return
        keeperDelay = (keeperDelay - dt).coerceAtLeast(0f)
        leftNetRipple = (leftNetRipple - dt * 0.9f).coerceAtLeast(0f)
        rightNetRipple = (rightNetRipple - dt * 0.9f).coerceAtLeast(0f)
        p1CallPassPulse = (p1CallPassPulse - dt * 1.35f).coerceAtLeast(0f)
        p1CallPassRequestTimer = (p1CallPassRequestTimer - dt).coerceAtLeast(0f)
        crowdChantBannerTimer = (crowdChantBannerTimer - dt).coerceAtLeast(0f)
        crowdChantCooldown = (crowdChantCooldown - dt).coerceAtLeast(0f)
        crowdExcitement = (crowdExcitement - dt * 0.14f).coerceAtLeast(0.22f)

        when (phase) {
            MatchPhase.MENU_PREVIEW -> {
                for (p in players) {
                    p.animPhase += dt * 2.2f
                }
                return
            }
            MatchPhase.CUSTOMIZE_SHOWCASE -> {
                val p1 = players[0]
                p1.animPhase += dt * 1.6f
                p1.facing = previewYaw ?: (sin(p1.animPhase * 0.45f) * 0.55f)
                return
            }
            MatchPhase.PAUSED, MatchPhase.FULL_TIME -> return
            MatchPhase.KICKOFF -> {
                phaseTimer -= dt
                updateKickoffIdle(dt)
                if (phaseTimer <= 0f) {
                    phase = MatchPhase.PLAYING
                    if (gameMode != GameMode.TRAINING) sound.playWhistle()
                }
                return
            }
            MatchPhase.GOAL_CELEBRATION -> {
                phaseTimer -= dt
                updateGoalCelebration(dt)
                updateBallPhysics(dt, checkGoals = false)
                if (phaseTimer <= 0f) {
                    if (inGoldenGoal) {
                        phase = MatchPhase.FULL_TIME
                        sound.setCrowdAmbiencePlaying(false)
                        sound.playWhistle()
                        reportCompletionOnce()
                    } else if (gameMode == GameMode.TRAINING) {
                        resetKickoff(Team.HOME)
                    } else {
                        val concededTeam = if (lastScoringTeam == Team.HOME) Team.AWAY else Team.HOME
                        resetKickoff(concededTeam)
                    }
                }
                return
            }
            MatchPhase.PLAYING -> Unit
        }

        // Countdown match clock (Training has no expiration!)
        if (gameMode != GameMode.TRAINING) {
            if (!inGoldenGoal) {
                matchTimeRemaining = (matchTimeRemaining - dt).coerceAtLeast(0f)
                if (matchTimeRemaining <= 0f) {
                    if (gameMode == GameMode.CHAMPIONSHIP && homeScore == awayScore) {
                        // Exciting Golden Goal overtime in knockout Cup draws!
                        inGoldenGoal = true
                        triggerCrowdChant()
                    } else {
                        phase = MatchPhase.FULL_TIME
                        sound.setCrowdAmbiencePlaying(false)
                        sound.playWhistle()
                        reportCompletionOnce()
                        return
                    }
                }
            }
        }

        if (ball.ownerId >= 0) {
            if (players[ball.ownerId].team == Team.HOME) homePossessionTime += dt
            else awayPossessionTime += dt
        }

        // Periodic organic stadium crowd chant when attacking or match heats up
        if (crowdChantCooldown <= 0f && (abs(ball.x) > 10f || crowdExcitement > 0.55f)) {
            triggerCrowdChant()
        }

        updateP1(dt)
        updateAiPlayers(dt)
        resolvePlayerSeparation()
        updateBallPhysics(dt, checkGoals = true)
    }

    private fun triggerCrowdChant() {
        crowdChantCooldown = 13.5f
        crowdExcitement = 0.85f
        crowdChantBannerTimer = 2.6f
        sound.playCrowdChant()
    }

    private fun reportCompletionOnce() {
        if (matchReported) return
        matchReported = true
        onMatchCompleted(gameMode, homeScore, awayScore, p1Goals, p1Passes, p1Dribbles)
    }

    private fun updateKickoffIdle(dt: Float) {
        for (p in players) {
            if (p.active) p.animPhase += dt * 1.4f
        }
        if (ball.ownerId >= 0) {
            val owner = players[ball.ownerId]
            ball.x = owner.x + sin(owner.facing) * 0.85f
            ball.z = owner.z + cos(owner.facing) * 0.85f
            ball.y = PitchSpec.BALL_RADIUS
        }
    }

    private fun updateGoalCelebration(dt: Float) {
        for (p in players) {
            if (!p.active) continue
            p.kickAnim = (p.kickAnim - dt * 3f).coerceAtLeast(0f)
            if (p.team == lastScoringTeam) {
                p.celebrateAnim = (p.celebrateAnim + dt * 2.1f) % 1f
                p.animPhase += dt * 9f
                p.speedNorm = 0.6f
            } else {
                p.speedNorm *= 0.9f
            }
        }
    }

    private fun updateP1(dt: Float) {
        val p1 = players[0]
        val prof = profile
        p1.kickAnim = (p1.kickAnim - dt * 3.4f).coerceAtLeast(0f)
        p1.dribbleAnim = (p1.dribbleAnim - dt * 2.2f).coerceAtLeast(0f)
        p1.tackleCooldown = (p1.tackleCooldown - dt).coerceAtLeast(0f)
        p1.stunTimer = (p1.stunTimer - dt).coerceAtLeast(0f)

        val hasBall = (ball.ownerId == p1.id)
        val ix = input.moveX
        val iz = input.moveZ
        val mag = hypot(ix, iz).coerceAtMost(1f)

        exhausted = !sprintReady(exhausted, p1.stamina)
        val wantsSprint = input.isSprinting && mag > 0.15f && !exhausted
        if (wantsSprint) {
            p1.stamina = (p1.stamina - dt * 0.26f * prof.staminaDrainMultiplier).coerceAtLeast(0f)
        } else {
            val regenBoost = 1f + (prof.staminaLevel - 1) * 0.04f
            val regen = (if (mag < 0.15f) 0.25f else 0.14f) * regenBoost
            p1.stamina = (p1.stamina + dt * regen).coerceAtMost(1f)
        }

        if (input.dribblePressed) {
            input.dribblePressed = false
            if (p1.dribbleAnim <= 0.05f && p1.stamina >= 0.10f) {
                p1.dribbleAnim = 1.0f
                p1.stamina = (p1.stamina - 0.14f * prof.staminaDrainMultiplier).coerceAtLeast(0f)
                if (hasBall) {
                    p1Dribbles++
                    crowdExcitement = (crowdExcitement + 0.18f).coerceAtMost(1f)
                    if (p1Dribbles % 3 == 0 && crowdChantCooldown <= 4f) {
                        triggerCrowdChant()
                    }
                }
                val dirX = if (mag > 0.15f) ix / mag else sin(p1.facing)
                val dirZ = if (mag > 0.15f) iz / mag else cos(p1.facing)
                val burst = 11.4f * prof.dribblingMultiplier
                p1.vx = dirX * burst
                p1.vz = dirZ * burst
            }
        }

        val baseSpeed = (if (hasBall) 7.4f else 8.1f) * prof.paceMultiplier
        val sprintMul = if (wantsSprint) 1.38f else 1.0f
        val dribbleBoost = if (p1.dribbleAnim > 0.2f) 1.24f else 1.0f
        val targetSpeed = baseSpeed * sprintMul * dribbleBoost * (if (p1.stunTimer > 0f) 0.45f else 1f)

        val desiredVx = if (mag > 0.08f) (ix / max(mag, 0.01f)) * targetSpeed * mag else 0f
        val desiredVz = if (mag > 0.08f) (iz / max(mag, 0.01f)) * targetSpeed * mag else 0f

        val turning = desiredVx * p1.vx + desiredVz * p1.vz < 0f
        val response = when {
            p1.dribbleAnim > 0.68f -> 5f
            mag < 0.08f || turning -> 21f
            else -> 14f
        }
        val accel = (dt * response * prof.dribblingMultiplier.coerceAtMost(1.35f)).coerceAtMost(1f)
        p1.vx += (desiredVx - p1.vx) * accel
        p1.vz += (desiredVz - p1.vz) * accel

        p1.x = (p1.x + p1.vx * dt).coerceIn(-PitchSpec.HALF_LENGTH + 0.6f, PitchSpec.HALF_LENGTH - 0.6f)
        p1.z = (p1.z + p1.vz * dt).coerceIn(-PitchSpec.HALF_WIDTH + 0.6f, PitchSpec.HALF_WIDTH - 0.6f)

        val speed = hypot(p1.vx, p1.vz)
        p1.speedNorm = (speed / 8.5f).coerceIn(0f, 1.35f)
        if (speed > 0.35f) {
            val targetFacing = atan2(p1.vx, p1.vz)
            p1.facing = lerpAngle(p1.facing, targetFacing, (dt * 14f).coerceAtMost(1f))
            p1.animPhase += dt * (4.5f + speed * 1.15f)
        } else {
            val toBallAngle = atan2(ball.x - p1.x, ball.z - p1.z)
            p1.facing = lerpAngle(p1.facing, toBallAngle, (dt * 7f).coerceAtMost(1f))
        }

        if (hasBall && input.isChargingShot) {
            shotCharge = (shotCharge + dt * 1.25f).coerceAtMost(1f)
        } else if (!input.isChargingShot && !input.shootReleased) {
            shotCharge = (shotCharge - dt * 5f).coerceAtLeast(0f)
        }

        if (input.passPressed) {
            input.passPressed = false
            if (hasBall) {
                performP1Pass(p1, ix, iz, mag)
            } else {
                p1CallPassPulse = 1.0f
                p1CallPassRequestTimer = 1.6f
                if (ball.ownerId > 0 && players[ball.ownerId].team == Team.HOME) {
                    val holder = players[ball.ownerId]
                    passBallToTarget(holder, p1.x + p1.vx * 0.32f, p1.z + p1.vz * 0.32f, speed = 17.8f)
                    p1CallPassRequestTimer = 0f
                }
            }
        }

        if (input.shootReleased) {
            input.shootReleased = false
            val power = max(shotCharge, input.shootPowerQueued).coerceIn(0.32f, 1f)
            shotCharge = 0f
            input.shootPowerQueued = 0f
            if (ball.ownerId == p1.id) {
                performP1Shot(p1, power, iz)
            } else if (!hasBall && p1.tackleCooldown <= 0f && (ball.ownerId < 0 || players[ball.ownerId].team == Team.AWAY)) {
                performP1Tackle(p1)
            }
        }
    }

    private fun performP1Pass(p1: PlayerState, aimX: Float, aimZ: Float, aimMag: Float) {
        val dirX = if (aimMag > 0.2f) aimX / aimMag else sin(p1.facing)
        val dirZ = if (aimMag > 0.2f) aimZ / aimMag else cos(p1.facing)

        var bestMate: PlayerState? = null
        var bestScore = -999f
        for (mate in players) {
            if (!mate.active || mate.team != Team.HOME || mate.id == p1.id) continue
            val dx = mate.x - p1.x
            val dz = mate.z - p1.z
            val dist = hypot(dx, dz)
            if (dist < 1.8f || dist > 26f) continue
            val dot = (dx / dist) * dirX + (dz / dist) * dirZ
            val roleBonus = if (mate.role == PlayerRole.GK) -0.45f else 0.15f
            val score = dot * 2.7f - dist * 0.038f + roleBonus -
                laneRisk(players, p1, mate) * 1.15f + nearestOpponentDistance(mate).coerceAtMost(4f) * 0.09f
            if (score > bestScore && dot > 0.10f) {
                bestScore = score
                bestMate = mate
            }
        }

        val passMul = profile.passingMultiplier
        if (bestMate != null) {
            val dist = hypot(bestMate.x - ball.x, bestMate.z - ball.z)
            val passSpeed = ((12.8f + dist * 0.42f) * passMul).coerceIn(13.8f, 23.5f)
            val lead = passLead(dist, passSpeed)
            val leadX = (bestMate.x + bestMate.vx * lead).coerceIn(-23f, 23f)
            val leadZ = (bestMate.z + bestMate.vz * lead).coerceIn(-14f, 14f)
            passBallToTarget(p1, leadX, leadZ, passSpeed)
        } else {
            passBallToTarget(p1, p1.x + dirX * 14f, p1.z + dirZ * 14f, 16.5f * passMul)
        }
    }

    private fun performP1Shot(p1: PlayerState, power: Float, aimZ: Float) {
        homeShots++
        val goalX = PitchSpec.HALF_LENGTH
        val awayGk = players[7]
        val defaultCornerZ = if (awayGk.z >= 0f) -2.05f else 2.05f
        val targetZ = if (abs(aimZ) > 0.2f) (aimZ * 2.50f).coerceIn(-2.58f, 2.58f) else defaultCornerZ

        val dx = goalX + 0.18f - ball.x
        val dz = targetZ - ball.z
        val dist = hypot(dx, dz).coerceAtLeast(0.5f)
        val shotSpeed = (19.5f + power * 14.5f) * profile.shootingMultiplier
        val loftVy = (1.8f + power * 4.4f).coerceAtMost(2.4f + dist * 0.36f)
        keeperDelay = 0.28f - difficulty.aiReaction * 0.15f
        pendingPass = false

        p1.facing = atan2(dx, dz)
        p1.kickAnim = 1.0f
        ball.ownerId = -1
        ball.pickupCooldown = 0.24f
        ball.lastTouchTeam = Team.HOME
        ball.lastTouchPlayerId = p1.id
        ball.vx = (dx / dist) * shotSpeed
        ball.vz = (dz / dist) * shotSpeed
        ball.vy = loftVy
        sound.playShot()
        crowdExcitement = (crowdExcitement + 0.35f).coerceAtMost(1f)
        if (power > 0.45f) {
            sound.playCrowdOoh()
        }
    }

    private fun performP1Tackle(p1: PlayerState) {
        p1.tackleCooldown = 0.70f
        p1.kickAnim = 0.85f
        val toBallX = ball.x - p1.x
        val toBallZ = ball.z - p1.z
        val dist = hypot(toBallX, toBallZ).coerceAtLeast(0.01f)
        p1.vx = (toBallX / dist) * 11.4f * profile.paceMultiplier
        p1.vz = (toBallZ / dist) * 11.4f * profile.paceMultiplier
        p1.facing = atan2(toBallX, toBallZ)

        if (dist < 1.90f && ball.y < 1.35f) {
            if (ball.ownerId >= 0 && players[ball.ownerId].team == Team.AWAY) {
                players[ball.ownerId].stunTimer = 0.65f
            }
            pendingPass = false
            ball.ownerId = p1.id
            ball.lastTouchTeam = Team.HOME
            ball.lastTouchPlayerId = p1.id
            ball.pickupCooldown = 0.20f
            sound.playPass()
        }
    }

    private fun passBallToTarget(passer: PlayerState, tx: Float, tz: Float, speed: Float) {
        pendingPass = passer.isUserControlled
        val dx = tx - ball.x
        val dz = tz - ball.z
        val dist = hypot(dx, dz).coerceAtLeast(0.1f)
        passer.facing = atan2(dx, dz)
        passer.kickAnim = 1.0f
        ball.ownerId = -1
        ball.pickupCooldown = (dist / speed * 0.33f).coerceIn(0.055f, 0.15f)
        ball.lastTouchTeam = passer.team
        ball.lastTouchPlayerId = passer.id
        ball.vx = (dx / dist) * speed
        ball.vz = (dz / dist) * speed
        ball.vy = (dist * 0.085f).coerceIn(0.6f, 2.8f)
        sound.playPass()
    }

    private fun updateAiPlayers(dt: Float) {
        val homePresserId = findClosestOutfieldAi(Team.HOME)
        val awayPresserId = findClosestOutfieldAi(Team.AWAY)
        val clubBoost = 0.92f + ((awayClub.rating - 75).coerceAtLeast(0) * 0.01f)
        val diffMul = (if (gameMode == GameMode.TRAINING) 0.72f else difficulty.aiSpeedMul * clubBoost)

        for (p in players) {
            if (!p.active || p.isUserControlled) continue
            p.kickAnim = (p.kickAnim - dt * 3.4f).coerceAtLeast(0f)
            p.dribbleAnim = (p.dribbleAnim - dt * 2.2f).coerceAtLeast(0f)
            p.diveAnim = (p.diveAnim - dt * 1.5f).coerceAtLeast(0f)
            p.tackleCooldown = (p.tackleCooldown - dt).coerceAtLeast(0f)
            p.stunTimer = (p.stunTimer - dt).coerceAtLeast(0f)
            p.aiDecisionTimer = (p.aiDecisionTimer - dt).coerceAtLeast(0f)

            if (p.role == PlayerRole.GK) {
                updateGoalkeeperAi(p, dt)
                continue
            }

            val hasBall = (ball.ownerId == p.id)
            val teamHasBall = ball.ownerId >= 0 && players[ball.ownerId].team == p.team
            val attackDir = if (p.team == Team.HOME) 1f else -1f
            val enemyGoalX = attackDir * PitchSpec.HALF_LENGTH

            if (hasBall) {
                if (gameMode == GameMode.TRAINING && p.team == Team.AWAY) {
                    // In Training, defenders quickly pass back toward P1 so practice never stalls!
                    val p1 = players[0]
                    passBallToTarget(p, p1.x - 1.5f, p1.z, 13.5f)
                } else {
                    handleAiWithBall(p, dt, attackDir, enemyGoalX, diffMul)
                }
            } else {
                val isPresser = (p.id == homePresserId || p.id == awayPresserId) && !teamHasBall
                val distP1 = hypot(players[0].x - ball.x, players[0].z - ball.z)
                val distSelf = hypot(p.x - ball.x, p.z - ball.z)
                val shouldChaseLoose = (ball.ownerId < 0) &&
                    ((p.team == Team.AWAY && p.id == awayPresserId) ||
                     (p.team == Team.HOME && p.id == homePresserId && distSelf < distP1 - 1.5f))

                if (isPresser || shouldChaseLoose) {
                    val chaseSpeed = (if (p.team == Team.AWAY) 6.9f * diffMul else 7.1f) *
                        (if (p.stunTimer > 0f) 0.45f else 1f)
                    movePlayerToward(p, ball.x, ball.z, chaseSpeed, dt)

                    if (ball.ownerId >= 0 && players[ball.ownerId].team != p.team && p.tackleCooldown <= 0f) {
                        val carrier = players[ball.ownerId]
                        val dCarrier = hypot(carrier.x - p.x, carrier.z - p.z)
                        val evasionThreshold = if (carrier.isUserControlled) 0.25f else 0.35f
                        if (dCarrier < 1.38f && carrier.dribbleAnim < evasionThreshold) {
                            p.tackleCooldown = (if (gameMode == GameMode.TRAINING) 2.2f else 1.15f / difficulty.aiReaction)
                            val dribbleResist = if (carrier.isUserControlled) (1f - (profile.dribblingLevel - 1) * 0.02f).coerceAtLeast(0.65f) else 1f
                            val stealChance = (if (carrier.isUserControlled) 0.48f * difficulty.aiReaction * dribbleResist else 0.72f)
                            if (kotlin.random.Random.nextFloat() < stealChance) {
                                carrier.stunTimer = 0.45f
                                ball.ownerId = p.id
                                ball.lastTouchTeam = p.team
                                ball.lastTouchPlayerId = p.id
                                ball.pickupCooldown = 0.25f
                                p.kickAnim = 0.7f
                                sound.playPass()
                            }
                        }
                    }
                } else {
                    val shiftX = ball.x * 0.44f + (if (teamHasBall) attackDir * 3.8f else -attackDir * 2.4f)
                    val shiftZ = ball.z * 0.34f
                    val tx = (p.homeX + shiftX).coerceIn(-PitchSpec.HALF_LENGTH + 3.5f, PitchSpec.HALF_LENGTH - 3.5f)
                    val tz = (p.homeZ + shiftZ).coerceIn(-PitchSpec.HALF_WIDTH + 1.8f, PitchSpec.HALF_WIDTH - 1.8f)
                    movePlayerToward(p, tx, tz, if (p.team == Team.AWAY) 6.2f * diffMul else 6.4f, dt)
                }
            }
        }
    }

    private fun handleAiWithBall(
        p: PlayerState,
        dt: Float,
        attackDir: Float,
        enemyGoalX: Float,
        diffMul: Float
    ) {
        if (p.team == Team.HOME && (p1CallPassRequestTimer > 0f || gameMode == GameMode.TRAINING) && p.aiDecisionTimer <= 0.1f) {
            val p1 = players[0]
            val distToP1 = hypot(p1.x - p.x, p1.z - p.z)
            if (distToP1 in 2.2f..28f) {
                passBallToTarget(p, p1.x + p1.vx * 0.28f, p1.z + p1.vz * 0.28f, (13.5f + distToP1 * 0.4f).coerceIn(14f, 21f))
                p1CallPassRequestTimer = 0f
                return
            }
        }

        val distToGoal = hypot(enemyGoalX - p.x, -p.z)
        val nearestEnemyDist = nearestOpponentDistance(p)

        if (p.aiDecisionTimer <= 0f) {
            p.aiDecisionTimer = 0.35f
            if (distToGoal < 14.5f && (enemyGoalX - p.x) * attackDir > 2.5f) {
                val enemyGk = if (p.team == Team.HOME) players[7] else players[1]
                val cornerZ = if (enemyGk.z >= 0f) -1.9f else 1.9f
                keeperDelay = 0.14f
                val dx = enemyGoalX - ball.x
                val dz = cornerZ - ball.z
                val d = hypot(dx, dz).coerceAtLeast(0.5f)
                val shotPower = (21f + 7f * difficulty.aiReaction)
                p.facing = atan2(dx, dz)
                p.kickAnim = 1.0f
                ball.ownerId = -1
                ball.pickupCooldown = 0.25f
                ball.lastTouchTeam = p.team
                ball.lastTouchPlayerId = p.id
                ball.vx = (dx / d) * shotPower
                ball.vz = (dz / d) * shotPower
                ball.vy = 3.2f
                if (p.team == Team.HOME) homeShots++ else awayShots++
                sound.playShot()
                sound.playCrowdOoh()
                return
            }

            if (nearestEnemyDist < 3.4f || (p.team == Team.HOME && isP1OpenForPass(p))) {
                val targetMate = findBestAiPassTarget(p, attackDir)
                if (targetMate != null) {
                    val dist = hypot(targetMate.x - p.x, targetMate.z - p.z)
                    passBallToTarget(
                        p,
                        targetMate.x + targetMate.vx * 0.25f,
                        targetMate.z + targetMate.vz * 0.25f,
                        (13f + dist * 0.38f).coerceIn(13.5f, 20.5f)
                    )
                    return
                }
            }
        }

        var steerZ = (-p.z * 0.15f)
        for (opp in players) {
            if (!opp.active || opp.team == p.team) continue
            val dx = opp.x - p.x
            val dz = opp.z - p.z
            val d = hypot(dx, dz)
            if (d < 4.5f && dx * attackDir > -0.5f) {
                steerZ += if (dz >= 0f) -2.8f else 2.8f
            }
        }
        movePlayerToward(p, enemyGoalX, (p.z + steerZ).coerceIn(-12.5f, 12.5f), if (p.team == Team.AWAY) 6.3f * diffMul else 6.6f, dt)
    }

    private fun updateGoalkeeperAi(gk: PlayerState, dt: Float) {
        val isHome = gk.team == Team.HOME
        val goalLineX = if (isHome) -PitchSpec.HALF_LENGTH + 1.25f else PitchSpec.HALF_LENGTH - 1.25f
        val attackDir = if (isHome) 1f else -1f

        if (ball.ownerId == gk.id) {
            if (gk.aiDecisionTimer <= 0f) {
                val target = if (gameMode == GameMode.TRAINING) {
                    players[0]
                } else if (isHome && p1CallPassRequestTimer > 0f) {
                    p1CallPassRequestTimer = 0f
                    players[0]
                } else {
                    findBestAiPassTarget(gk, attackDir) ?: players[if (isHome) 5 else 11]
                }
                val dist = hypot(target.x - gk.x, target.z - gk.z)
                passBallToTarget(gk, target.x, target.z, (14.5f + dist * 0.35f).coerceIn(15f, 22f))
            }
            return
        }

        val ballHeadingTowardGoal = (isHome && ball.vx < -6f && ball.x < -6f) || (!isHome && ball.vx > 6f && ball.x > 6f)
        if (ballHeadingTowardGoal && ball.ownerId < 0) {
            val timeToLine = abs((goalLineX - ball.x) / (if (abs(ball.vx) < 0.1f) 0.1f else ball.vx))
            val predictedZ = (if (keeperDelay > 0f) gk.z else ball.z + ball.vz * timeToLine).coerceIn(-PitchSpec.GOAL_HALF_WIDTH, PitchSpec.GOAL_HALF_WIDTH)
            val reactSpeed = (6.4f + 2.8f * difficulty.aiReaction) * (if (gameMode == GameMode.TRAINING) 0.85f else 1f)
            movePlayerToward(gk, goalLineX, predictedZ, reactSpeed, dt)

            val distToBall = hypot(ball.x - gk.x, ball.z - gk.z)
            if (distToBall < 3.6f && gk.diveAnim <= 0.05f && abs(ball.z - gk.z) > 0.7f) {
                gk.diveAnim = 1.0f
                gk.diveDir = if (ball.z > gk.z) 1f else -1f
            }
            val saveReach = 1.12f + (if (gk.diveAnim > 0.2f) 0.62f else 0f)
            if (distToBall < saveReach && ball.y < PitchSpec.GOAL_HEIGHT) {
                pendingPass = false
                ball.ownerId = gk.id
                ball.vx = 0f; ball.vy = 0f; ball.vz = 0f
                ball.lastTouchTeam = gk.team
                ball.lastTouchPlayerId = gk.id
                gk.aiDecisionTimer = 0.65f
                sound.playPass()
            }
        } else {
            val desiredZ = (ball.z * 0.38f).coerceIn(-PitchSpec.GOAL_HALF_WIDTH + 0.55f, PitchSpec.GOAL_HALF_WIDTH - 0.55f)
            val stepOutX = if (abs(ball.x - goalLineX) < 10f) goalLineX + attackDir * 1.1f else goalLineX
            movePlayerToward(gk, stepOutX, desiredZ, 5.4f, dt)
        }
        gk.facing = atan2(ball.x - gk.x, ball.z - gk.z)
    }

    private fun isP1OpenForPass(holder: PlayerState): Boolean {
        val p1 = players[0]
        if (p1.x < holder.x - 1f) return false
        val dist = hypot(p1.x - holder.x, p1.z - holder.z)
        if (dist !in 4.5f..18f) return false
        return nearestOpponentDistance(p1) > 2.6f
    }

    private fun findBestAiPassTarget(passer: PlayerState, attackDir: Float): PlayerState? {
        var best: PlayerState? = null
        var bestScore = -999f
        for (mate in players) {
            if (!mate.active || mate.team != passer.team || mate.id == passer.id || mate.role == PlayerRole.GK) continue
            val dx = mate.x - passer.x
            val dz = mate.z - passer.z
            val dist = hypot(dx, dz)
            if (dist < 3.5f || dist > 23f) continue
            val forwardGain = dx * attackDir
            val openness = nearestOpponentDistance(mate).coerceAtMost(6f)
            val p1Bonus = if (mate.isUserControlled) 3.4f else 0f
            val score = forwardGain * 0.45f + openness * 0.85f + p1Bonus - dist * 0.08f -
                laneRisk(players, passer, mate) * 5f
            if (score > bestScore) {
                bestScore = score
                best = mate
            }
        }
        return best
    }

    private fun findClosestOutfieldAi(team: Team): Int {
        var bestId = -1
        var bestDist = Float.MAX_VALUE
        for (p in players) {
            if (!p.active || p.team != team || p.isUserControlled || p.role == PlayerRole.GK) continue
            val d = hypot(p.x - ball.x, p.z - ball.z)
            if (d < bestDist) {
                bestDist = d
                bestId = p.id
            }
        }
        return bestId
    }

    private fun nearestOpponentDistance(player: PlayerState): Float {
        var minDist = 99f
        for (other in players) {
            if (!other.active || other.team == player.team) continue
            val d = hypot(other.x - player.x, other.z - player.z)
            if (d < minDist) minDist = d
        }
        return minDist
    }

    private fun movePlayerToward(p: PlayerState, tx: Float, tz: Float, maxSpeed: Float, dt: Float) {
        val dx = tx - p.x
        val dz = tz - p.z
        val dist = hypot(dx, dz)
        val desiredVx: Float
        val desiredVz: Float
        if (dist > 0.28f) {
            val scale = min(maxSpeed, dist * 3.8f)
            desiredVx = (dx / dist) * scale
            desiredVz = (dz / dist) * scale
        } else {
            desiredVx = 0f; desiredVz = 0f
        }
        val blend = (dt * 8.5f).coerceAtMost(1f)
        p.vx += (desiredVx - p.vx) * blend
        p.vz += (desiredVz - p.vz) * blend
        p.x = (p.x + p.vx * dt).coerceIn(-PitchSpec.HALF_LENGTH + 0.6f, PitchSpec.HALF_LENGTH - 0.6f)
        p.z = (p.z + p.vz * dt).coerceIn(-PitchSpec.HALF_WIDTH + 0.6f, PitchSpec.HALF_WIDTH - 0.6f)

        val spd = hypot(p.vx, p.vz)
        p.speedNorm = (spd / 7.8f).coerceIn(0f, 1.15f)
        if (spd > 0.35f) {
            p.facing = lerpAngle(p.facing, atan2(p.vx, p.vz), (dt * 10f).coerceAtMost(1f))
            p.animPhase += dt * (4.2f + spd * 1.1f)
        } else {
            p.facing = lerpAngle(p.facing, atan2(ball.x - p.x, ball.z - p.z), (dt * 6f).coerceAtMost(1f))
        }
    }

    private fun resolvePlayerSeparation() {
        val minDist = PitchSpec.PLAYER_RADIUS * 1.85f
        for (i in players.indices) {
            val a = players[i]
            if (!a.active) continue
            for (j in i + 1 until players.size) {
                val b = players[j]
                if (!b.active) continue
                val dx = b.x - a.x
                val dz = b.z - a.z
                val d = hypot(dx, dz)
                if (d > 0.001f && d < minDist) {
                    val push = (minDist - d) * 0.5f
                    val nx = dx / d; val nz = dz / d
                    a.x -= nx * push; a.z -= nz * push
                    b.x += nx * push; b.z += nz * push
                }
            }
        }
    }

    private fun updateBallPhysics(dt: Float, checkGoals: Boolean) {
        ball.pickupCooldown = (ball.pickupCooldown - dt).coerceAtLeast(0f)

        if (ball.ownerId >= 0) {
            val owner = players[ball.ownerId]
            val leadDist = 0.79f + owner.speedNorm * 0.18f
            val sideLimit = PitchSpec.HALF_WIDTH - PitchSpec.BALL_RADIUS
            val targetZ = (owner.z + cos(owner.facing) * leadDist).coerceIn(-sideLimit, sideLimit)
            val openGoal = checkGoals && abs(targetZ) < PitchSpec.GOAL_HALF_WIDTH - PitchSpec.BALL_RADIUS
            val limit = PitchSpec.HALF_LENGTH - PitchSpec.BALL_RADIUS
            val targetX = (owner.x + sin(owner.facing) * leadDist).coerceIn(
                if (openGoal && gameMode != GameMode.TRAINING) -PitchSpec.HALF_LENGTH - 1f else -limit,
                if (openGoal) PitchSpec.HALF_LENGTH + 1f else limit
            )
            val prevX = ball.x; val prevZ = ball.z
            ball.x += (targetX - ball.x) * (dt * 22f).coerceAtMost(1f)
            ball.z += (targetZ - ball.z) * (dt * 22f).coerceAtMost(1f)
            ball.y = PitchSpec.BALL_RADIUS
            ball.vx = (ball.x - prevX) / dt
            ball.vz = (ball.z - prevZ) / dt
            ball.vy = 0f
            updateBallRoll(ball.vx, ball.vz, dt)
            if (openGoal && abs(ball.x) > PitchSpec.HALF_LENGTH + 0.15f) {
                onGoalScored(if (ball.x > 0f) Team.HOME else Team.AWAY)
            }
            return
        }

        ball.vy -= 19.5f * dt
        ball.x += ball.vx * dt
        ball.y += ball.vy * dt
        ball.z += ball.vz * dt

        if (ball.y <= PitchSpec.BALL_RADIUS) {
            ball.y = PitchSpec.BALL_RADIUS
            ball.vy = if (ball.vy < -1.2f) -ball.vy * 0.56f else 0f
            val friction = (1f - 1.55f * dt).coerceAtLeast(0.85f)
            ball.vx *= friction; ball.vz *= friction
        } else {
            val airDrag = (1f - 0.24f * dt).coerceAtLeast(0.95f)
            ball.vx *= airDrag; ball.vz *= airDrag
        }

        updateBallRoll(ball.vx, ball.vz, dt)

        val inGoalMouthZ = abs(ball.z) < (PitchSpec.GOAL_HALF_WIDTH - PitchSpec.BALL_RADIUS * 0.5f)
        val underCrossbar = ball.y < (PitchSpec.GOAL_HEIGHT - PitchSpec.BALL_RADIUS * 0.4f)

        if (checkGoals && inGoalMouthZ && underCrossbar) {
            if (ball.x > PitchSpec.HALF_LENGTH + 0.15f) {
                onGoalScored(Team.HOME)
                return
            } else if (ball.x < -PitchSpec.HALF_LENGTH - 0.15f && gameMode != GameMode.TRAINING) {
                onGoalScored(Team.AWAY)
                return
            }
        }

        if (ball.x * ball.vx > 0f && abs(ball.x) > PitchSpec.HALF_LENGTH - 0.35f && abs(ball.x) < PitchSpec.HALF_LENGTH + 0.35f) {
            val nearPostZ = abs(abs(ball.z) - PitchSpec.GOAL_HALF_WIDTH) < 0.35f
            val nearBarY = abs(ball.y - PitchSpec.GOAL_HEIGHT) < 0.32f && abs(ball.z) <= PitchSpec.GOAL_HALF_WIDTH + 0.2f
            if ((nearPostZ && ball.y <= PitchSpec.GOAL_HEIGHT + 0.2f) || nearBarY) {
                ball.vx = -ball.vx * 0.72f
                ball.vz += (if (ball.z > 0f) 1.5f else -1.5f)
                sound.playPostClang()
                sound.playCrowdOoh()
            }
        }

        if (abs(ball.z) > PitchSpec.HALF_WIDTH - PitchSpec.BALL_RADIUS) {
            ball.z = if (ball.z > 0f) PitchSpec.HALF_WIDTH - PitchSpec.BALL_RADIUS else -PitchSpec.HALF_WIDTH + PitchSpec.BALL_RADIUS
            ball.vz = -ball.vz * 0.76f
        }
        val maxWallX = if (checkGoals) PitchSpec.HALF_LENGTH - PitchSpec.BALL_RADIUS else PitchSpec.HALF_LENGTH + PitchSpec.GOAL_DEPTH - 0.25f
        if (!inGoalMouthZ || !underCrossbar || !checkGoals || (gameMode == GameMode.TRAINING && ball.x < 0f)) {
            if (abs(ball.x) > maxWallX) {
                ball.x = if (ball.x > 0f) maxWallX else -maxWallX
                ball.vx = -ball.vx * 0.74f
            }
        }

        if (checkGoals && ball.pickupCooldown <= 0f && ball.y < 1.35f) {
            var picker: PlayerState? = null
            var bestDist = Float.POSITIVE_INFINITY
            for (p in players) {
                if (!p.active || p.stunTimer > 0f) continue
                val d = hypot(p.x - ball.x, p.z - ball.z)
                val reach = if (p.isUserControlled) 1.18f else if (p.role == PlayerRole.GK) 1.22f else 1.02f
                if (d < reach && d < bestDist) {
                    bestDist = d
                    picker = p
                }
            }
            if (picker != null) {
                if (pendingPass && picker.team == Team.HOME && !picker.isUserControlled) p1Passes++
                pendingPass = false
                ball.ownerId = picker.id
                ball.lastTouchTeam = picker.team
                ball.lastTouchPlayerId = picker.id
                if (picker.role == PlayerRole.GK) {
                    picker.aiDecisionTimer = 0.6f
                }
            }
        }
    }

    private fun updateBallRoll(vx: Float, vz: Float, dt: Float) {
        val speed = hypot(vx, vz)
        if (speed > 0.08f) {
            ball.rollYaw = Math.toDegrees(atan2(vx.toDouble(), vz.toDouble())).toFloat()
            val angularDeg = Math.toDegrees((speed * dt / PitchSpec.BALL_RADIUS).toDouble()).toFloat()
            ball.rollPitch = (ball.rollPitch + angularDeg) % 360f
        }
    }

    private fun onGoalScored(scoringTeam: Team) {
        if (scoringTeam == Team.HOME) {
            homeScore++
            rightNetRipple = 1.0f
            lastScorerWasP1 = (ball.lastTouchPlayerId == 0)
            if (lastScorerWasP1) p1Goals++
        } else {
            awayScore++
            leftNetRipple = 1.0f
            lastScorerWasP1 = false
        }
        lastScoringTeam = scoringTeam
        crowdExcitement = 1.0f
        phase = MatchPhase.GOAL_CELEBRATION
        phaseTimer = if (gameMode == GameMode.TRAINING) 1.6f else 2.5f
        ball.ownerId = -1
        ball.vx *= 0.25f; ball.vz *= 0.25f
        sound.playWhistle()
        sound.playGoalRoar()
    }

    fun buildHudState(p1ScreenX: Float, p1ScreenY: Float, p1FootScreenY: Float, p1Visible: Boolean): HudUiState {
        val p1 = players[0]
        val totalPoss = (homePossessionTime + awayPossessionTime).coerceAtLeast(0.01f)
        val homePossPct = ((homePossessionTime / totalPoss) * 100f).toInt().coerceIn(5, 95)

        val dots = players.filter { it.active }.map { p ->
            MinimapDot(
                normX = ((p.x + PitchSpec.HALF_LENGTH) / (PitchSpec.HALF_LENGTH * 2f)).coerceIn(0.02f, 0.98f),
                normZ = ((p.z + PitchSpec.HALF_WIDTH) / (PitchSpec.HALF_WIDTH * 2f)).coerceIn(0.04f, 0.96f),
                team = p.team,
                isGk = p.role == PlayerRole.GK,
                isP1 = p.isUserControlled
            )
        }

        val liveTrainingXp = p1Goals * 35 + p1Passes * 6 + p1Dribbles * 10

        return HudUiState(
            gameMode = gameMode,
            awayClub = awayClub,
            homeScore = homeScore,
            awayScore = awayScore,
            remainingSeconds = matchTimeRemaining.toInt(),
            phase = phase,
            lastScoringTeam = lastScoringTeam,
            lastScorerWasP1 = lastScorerWasP1,
            p1Stamina = p1.stamina,
            p1HasBall = (ball.ownerId == p1.id),
            homeHasBall = (ball.ownerId >= 0 && players[ball.ownerId].team == Team.HOME),
            shotCharge = shotCharge,
            p1CallPassActive = p1CallPassPulse > 0.05f,
            crowdChantActive = crowdChantBannerTimer > 0.05f,
            p1ScreenX = p1ScreenX,
            p1ScreenY = p1ScreenY,
            p1FootScreenY = p1FootScreenY,
            p1Visible = p1Visible,
            minimapPlayers = dots,
            ballNormX = ((ball.x + PitchSpec.HALF_LENGTH) / (PitchSpec.HALF_LENGTH * 2f)).coerceIn(0.02f, 0.98f),
            ballNormZ = ((ball.z + PitchSpec.HALF_WIDTH) / (PitchSpec.HALF_WIDTH * 2f)).coerceIn(0.04f, 0.96f),
            difficulty = difficulty,
            cameraMode = cameraMode,
            soundEnabled = sound.enabled,
            showRuleHint = showRuleHint,
            homeShots = homeShots,
            awayShots = awayShots,
            p1Goals = p1Goals,
            p1Passes = p1Passes,
            p1Dribbles = p1Dribbles,
            trainingXpEarned = liveTrainingXp,
            homePossessionPct = homePossPct
        )
    }

    private fun lerpAngle(from: Float, to: Float, t: Float): Float {
        var diff = (to - from) % (2.0 * PI).toFloat()
        if (diff > PI) diff -= (2.0 * PI).toFloat()
        if (diff < -PI) diff += (2.0 * PI).toFloat()
        return from + diff * t
    }

    private fun createSquads(): List<PlayerState> {
        val list = ArrayList<PlayerState>(14)
        val homeApps = listOf(
            PlayerAppearance(0.92f, 0.74f, 0.59f, 0.10f, 0.09f, 0.10f, 1.08f, 10, 0.16f, 0.88f, 0.30f),
            PlayerAppearance(0.93f, 0.76f, 0.62f, 0.45f, 0.30f, 0.16f, 1.05f, 1),
            PlayerAppearance(0.45f, 0.28f, 0.19f, 0.08f, 0.08f, 0.09f, 0.96f, 3),
            PlayerAppearance(0.90f, 0.72f, 0.56f, 0.48f, 0.32f, 0.18f, 1.04f, 4),
            PlayerAppearance(0.84f, 0.64f, 0.48f, 0.24f, 0.16f, 0.11f, 1.02f, 7),
            PlayerAppearance(0.91f, 0.73f, 0.58f, 0.16f, 0.13f, 0.11f, 1.06f, 8),
            PlayerAppearance(0.76f, 0.54f, 0.38f, 0.12f, 0.10f, 0.09f, 1.04f, 11)
        )
        val awayApps = listOf(
            PlayerAppearance(0.92f, 0.75f, 0.60f, 0.44f, 0.29f, 0.16f, 1.05f, 1),
            PlayerAppearance(0.46f, 0.29f, 0.20f, 0.09f, 0.08f, 0.09f, 0.95f, 2),
            PlayerAppearance(0.42f, 0.26f, 0.18f, 0.08f, 0.08f, 0.08f, 0.96f, 5),
            PlayerAppearance(0.92f, 0.75f, 0.60f, 0.50f, 0.34f, 0.19f, 1.06f, 6),
            PlayerAppearance(0.89f, 0.70f, 0.55f, 0.30f, 0.19f, 0.12f, 1.05f, 8),
            PlayerAppearance(0.85f, 0.66f, 0.50f, 0.36f, 0.22f, 0.13f, 1.04f, 7),
            PlayerAppearance(0.88f, 0.70f, 0.54f, 0.26f, 0.17f, 0.11f, 1.07f, 9)
        )

        list.add(PlayerState(0, Team.HOME, PlayerRole.ATK, true, -2.6f, 5.2f, homeApps[0]))
        list.add(PlayerState(1, Team.HOME, PlayerRole.GK, false, -22.6f, 0.0f, homeApps[1]))
        list.add(PlayerState(2, Team.HOME, PlayerRole.DEF_L, false, -13.5f, -5.4f, homeApps[2]))
        list.add(PlayerState(3, Team.HOME, PlayerRole.DEF_R, false, -13.5f, 5.6f, homeApps[3]))
        list.add(PlayerState(4, Team.HOME, PlayerRole.MID_L, false, -7.2f, -9.2f, homeApps[4]))
        list.add(PlayerState(5, Team.HOME, PlayerRole.MID_C, false, -5.8f, -0.4f, homeApps[5]))
        list.add(PlayerState(6, Team.HOME, PlayerRole.MID_R, false, 1.8f, -4.6f, homeApps[6]))

        list.add(PlayerState(7, Team.AWAY, PlayerRole.GK, false, 22.6f, 0.0f, awayApps[0]))
        list.add(PlayerState(8, Team.AWAY, PlayerRole.DEF_L, false, 13.5f, -5.4f, awayApps[1]))
        list.add(PlayerState(9, Team.AWAY, PlayerRole.DEF_R, false, 13.5f, 5.6f, awayApps[2]))
        list.add(PlayerState(10, Team.AWAY, PlayerRole.MID_L, false, 6.2f, -8.5f, awayApps[3]))
        list.add(PlayerState(11, Team.AWAY, PlayerRole.MID_C, false, 4.8f, 1.4f, awayApps[4]))
        list.add(PlayerState(12, Team.AWAY, PlayerRole.MID_R, false, 8.8f, 6.8f, awayApps[5]))
        list.add(PlayerState(13, Team.AWAY, PlayerRole.ATK, false, 1.6f, 4.4f, awayApps[6]))
        return list
    }
}
