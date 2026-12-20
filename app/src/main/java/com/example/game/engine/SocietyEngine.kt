package com.example.game.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Core 7v7 Society Soccer physics & AI engine.
 * Enforces "Be A Pro" single-player control (P1 = Home #10 ATK) while all other
 * 13 players (6 Home teammates + 7 Away opponents) are driven by smart role-based AI.
 */
class SocietyEngine(
    private val sound: SoundEngine
) {
    val input = PlayerInputState()
    val players: List<PlayerState> = createSquads()
    val ball = BallState()

    @Volatile var difficulty: Difficulty = Difficulty.PRO
    @Volatile var cameraMode: CameraMode = CameraMode.BROADCAST
    @Volatile var showRuleHint: Boolean = true
    @Volatile var graphicsQuality: GraphicsQuality = GraphicsQuality.MEDIUM
    @Volatile var showFps: Boolean = true

    /** Atributos da carreira do P1; afetam velocidade, chute, passe, drible e fôlego. */
    @Volatile var playerAttributes: PlayerAttributes = CareerRules.attributesForLevel(1)

    var phase: MatchPhase = MatchPhase.KICKOFF
        private set
    private var prePausePhase: MatchPhase = MatchPhase.PLAYING

    var homeScore: Int = 0
        private set
    var awayScore: Int = 0
        private set
    var lastScoringTeam: Team? = null
        private set

    private var matchTimeRemaining: Float = PitchSpec.MATCH_DURATION_SECONDS.toFloat()
    private var phaseTimer: Float = 1.25f

    // Shot charge & Call-for-pass state
    private var shotCharge: Float = 0f
    var p1CallPassPulse: Float = 0f
        private set
    private var p1CallPassRequestTimer: Float = 0f

    // Net ripple effects for renderer
    var leftNetRipple: Float = 0f
        private set
    var rightNetRipple: Float = 0f
        private set

    // Match statistics
    private var homeShots: Int = 0
    private var awayShots: Int = 0
    private var p1Passes: Int = 0
    private var p1Dribbles: Int = 0
    private var p1Goals: Int = 0
    private var p1Assists: Int = 0
    private var assistCandidateId: Int = -1
    private var assistWindowTimer: Float = 0f
    private var feedbackText: String = ""
    private var feedbackTimer: Float = 0f
    private var homePossessionTime: Float = 1f
    private var awayPossessionTime: Float = 1f

    init {
        resetKickoff(startingTeam = Team.HOME)
    }

    fun applyPlayerProfile(appearance: PlayerAppearance, attributes: PlayerAttributes) {
        players[0].appearance = appearance
        playerAttributes = attributes
    }

    private fun showFeedback(text: String, seconds: Float = 1.15f) {
        feedbackText = text
        feedbackTimer = seconds
    }

    fun togglePause() {
        if (phase == MatchPhase.FULL_TIME) return
        if (phase == MatchPhase.PAUSED) {
            phase = prePausePhase
        } else {
            prePausePhase = phase
            phase = MatchPhase.PAUSED
        }
    }

    fun setPaused(paused: Boolean) {
        if (phase == MatchPhase.FULL_TIME) return
        if (paused && phase != MatchPhase.PAUSED) {
            prePausePhase = phase
            phase = MatchPhase.PAUSED
        } else if (!paused && phase == MatchPhase.PAUSED) {
            phase = prePausePhase
        }
    }

    fun restartMatch() {
        homeScore = 0
        awayScore = 0
        homeShots = 0
        awayShots = 0
        p1Passes = 0
        p1Dribbles = 0
        p1Goals = 0
        p1Assists = 0
        assistCandidateId = -1
        assistWindowTimer = 0f
        feedbackText = ""
        feedbackTimer = 0f
        homePossessionTime = 1f
        awayPossessionTime = 1f
        lastScoringTeam = null
        matchTimeRemaining = PitchSpec.MATCH_DURATION_SECONDS.toFloat()
        shotCharge = 0f
        p1CallPassPulse = 0f
        p1CallPassRequestTimer = 0f
        resetKickoff(Team.HOME)
        sound.playWhistle()
    }

    fun setSoundEnabled(enabled: Boolean) {
        sound.enabled = enabled
    }

    fun isSoundEnabled(): Boolean = sound.enabled

    private fun resetKickoff(startingTeam: Team) {
        phase = MatchPhase.KICKOFF
        phaseTimer = 1.15f
        leftNetRipple = 0f
        rightNetRipple = 0f
        shotCharge = 0f
        p1CallPassRequestTimer = 0f

        for (p in players) {
            p.x = p.homeX
            p.y = 0f
            p.z = p.homeZ
            p.vx = 0f
            p.vz = 0f
            p.speedNorm = 0f
            p.kickAnim = 0f
            p.dribbleAnim = 0f
            p.diveAnim = 0f
            p.celebrateAnim = 0f
            p.stunTimer = 0f
            p.tackleCooldown = 0f
            p.stamina = 1f
            p.facing = if (p.team == Team.HOME) (PI * 0.5).toFloat() else (-PI * 0.5).toFloat()
        }

        ball.x = 0f
        ball.y = PitchSpec.BALL_RADIUS
        ball.z = 0f
        ball.vx = 0f
        ball.vy = 0f
        ball.vz = 0f
        ball.pickupCooldown = 0f

        // Place kickoff taker right next to center spot
        if (startingTeam == Team.HOME) {
            val p1 = players[0]
            p1.x = -1.1f
            p1.z = 0.2f
            ball.ownerId = p1.id
            ball.lastTouchTeam = Team.HOME
            ball.lastTouchPlayerId = p1.id
        } else {
            val awayAtk = players[13]
            awayAtk.x = 1.1f
            awayAtk.z = -0.2f
            ball.ownerId = awayAtk.id
            ball.lastTouchTeam = Team.AWAY
            ball.lastTouchPlayerId = awayAtk.id
        }
    }

    fun update(dt: Float) {
        // Decay visual effects even during celebrations
        leftNetRipple = (leftNetRipple - dt * 0.9f).coerceAtLeast(0f)
        rightNetRipple = (rightNetRipple - dt * 0.9f).coerceAtLeast(0f)
        p1CallPassPulse = (p1CallPassPulse - dt * 1.35f).coerceAtLeast(0f)
        p1CallPassRequestTimer = (p1CallPassRequestTimer - dt).coerceAtLeast(0f)
        assistWindowTimer = (assistWindowTimer - dt).coerceAtLeast(0f)
        if (assistWindowTimer <= 0f) assistCandidateId = -1
        feedbackTimer = (feedbackTimer - dt).coerceAtLeast(0f)
        if (feedbackTimer <= 0f) feedbackText = ""

        when (phase) {
            MatchPhase.PAUSED, MatchPhase.FULL_TIME -> return
            MatchPhase.KICKOFF -> {
                phaseTimer -= dt
                updateKickoffIdle(dt)
                if (phaseTimer <= 0f) {
                    phase = MatchPhase.PLAYING
                    sound.playWhistle()
                }
                return
            }
            MatchPhase.GOAL_CELEBRATION -> {
                phaseTimer -= dt
                updateGoalCelebration(dt)
                updateBallPhysics(dt, checkGoals = false)
                if (phaseTimer <= 0f) {
                    val concededTeam = if (lastScoringTeam == Team.HOME) Team.AWAY else Team.HOME
                    resetKickoff(concededTeam)
                }
                return
            }
            MatchPhase.PLAYING -> {
                // Continue full simulation below
            }
        }

        // Countdown match clock
        matchTimeRemaining = (matchTimeRemaining - dt).coerceAtLeast(0f)
        if (matchTimeRemaining <= 0f) {
            phase = MatchPhase.FULL_TIME
            sound.playWhistle()
            return
        }

        // Track possession stats
        if (ball.ownerId >= 0) {
            if (players[ball.ownerId].team == Team.HOME) homePossessionTime += dt
            else awayPossessionTime += dt
        }

        // 1. Update User-Controlled P1
        updateP1(dt)

        // 2. Update all 13 AI Players (6 Home teammates + 7 Away opponents)
        updateAiPlayers(dt)

        // 3. Resolve player-player soft collisions so athletes never stack on top of each other
        resolvePlayerSeparation()

        // 4. Update 3D ball physics, dribbling magnet, tackles, goalposts, and goal detection
        updateBallPhysics(dt, checkGoals = true)
    }

    private fun updateKickoffIdle(dt: Float) {
        for (p in players) {
            p.animPhase += dt * 1.4f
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
        p1.kickAnim = (p1.kickAnim - dt * 3.4f).coerceAtLeast(0f)
        p1.dribbleAnim = (p1.dribbleAnim - dt * 2.2f).coerceAtLeast(0f)
        p1.tackleCooldown = (p1.tackleCooldown - dt).coerceAtLeast(0f)
        p1.stunTimer = (p1.stunTimer - dt).coerceAtLeast(0f)

        val hasBall = (ball.ownerId == p1.id)
        val ix = input.moveX
        val iz = input.moveZ
        val mag = hypot(ix, iz).coerceAtMost(1f)

        val staminaMul = playerAttributes.multiplier(playerAttributes.stamina)
        val wantsSprint = input.isSprinting && mag > 0.15f && p1.stamina > 0.05f
        if (wantsSprint) {
            p1.stamina = (p1.stamina - dt * 0.26f / staminaMul).coerceAtLeast(0f)
        } else {
            val regen = (if (mag < 0.15f) 0.25f else 0.14f) * staminaMul
            p1.stamina = (p1.stamina + dt * regen).coerceAtMost(1f)
        }

        // Skill Dribble burst
        if (input.dribblePressed) {
            input.dribblePressed = false
            val dribbleMul = playerAttributes.multiplier(playerAttributes.dribbling)
            val dribbleCost = 0.15f / dribbleMul
            if (p1.dribbleAnim <= 0.05f && p1.stamina >= dribbleCost * 0.8f) {
                p1.dribbleAnim = 1.0f
                p1.stamina = (p1.stamina - dribbleCost).coerceAtLeast(0f)
                if (hasBall) {
                    p1Dribbles++
                    showFeedback("DRIBLE!")
                }
                val dirX = if (mag > 0.15f) ix / mag else sin(p1.facing)
                val dirZ = if (mag > 0.15f) iz / mag else cos(p1.facing)
                val burst = 11.8f * dribbleMul
                p1.vx = dirX * burst
                p1.vz = dirZ * burst
            }
        }

        val paceMul = playerAttributes.multiplier(playerAttributes.pace)
        val baseSpeed = (if (hasBall) 7.4f else 8.1f) * paceMul
        val sprintMul = if (wantsSprint) 1.38f else 1.0f
        val dribbleBoost = if (p1.dribbleAnim > 0.2f) 1.24f else 1.0f
        val targetSpeed = baseSpeed * sprintMul * dribbleBoost * (if (p1.stunTimer > 0f) 0.45f else 1f)

        val desiredVx = if (mag > 0.08f) (ix / max(mag, 0.01f)) * targetSpeed * mag else 0f
        val desiredVz = if (mag > 0.08f) (iz / max(mag, 0.01f)) * targetSpeed * mag else 0f

        val accel = (dt * 11.5f * paceMul).coerceAtMost(1f)
        p1.vx += (desiredVx - p1.vx) * accel
        p1.vz += (desiredVz - p1.vz) * accel

        p1.x = (p1.x + p1.vx * dt).coerceIn(-PitchSpec.HALF_LENGTH + 0.6f, PitchSpec.HALF_LENGTH - 0.6f)
        p1.z = (p1.z + p1.vz * dt).coerceIn(-PitchSpec.HALF_WIDTH + 0.6f, PitchSpec.HALF_WIDTH - 0.6f)

        val speed = hypot(p1.vx, p1.vz)
        p1.speedNorm = (speed / 8.5f).coerceIn(0f, 1.3f)
        if (speed > 0.35f) {
            val targetFacing = atan2(p1.vx, p1.vz)
            p1.facing = lerpAngle(p1.facing, targetFacing, (dt * 14f).coerceAtMost(1f))
            p1.animPhase += dt * (4.5f + speed * 1.15f)
        } else {
            // Face the ball smoothly when standing still
            val toBallAngle = atan2(ball.x - p1.x, ball.z - p1.z)
            p1.facing = lerpAngle(p1.facing, toBallAngle, (dt * 7f).coerceAtMost(1f))
        }

        // Shot power charge while holding CHUTE with the ball
        if (hasBall && input.isChargingShot) {
            shotCharge = (shotCharge + dt * 1.25f).coerceAtMost(1f)
        } else if (!input.isChargingShot && !input.shootReleased) {
            shotCharge = (shotCharge - dt * 5f).coerceAtLeast(0f)
        }

        // Handle PASSE / PEDIR PASSE button
        if (input.passPressed) {
            input.passPressed = false
            if (hasBall) {
                performP1Pass(p1, ix, iz, mag)
            } else {
                // Ask AI teammate for a pass!
                p1CallPassPulse = 1.0f
                p1CallPassRequestTimer = 1.6f
                // If a Home teammate currently holds the ball, prompt immediate pass
                if (ball.ownerId > 0 && players[ball.ownerId].team == Team.HOME) {
                    val holder = players[ball.ownerId]
                    passBallToTarget(holder, p1.x + p1.vx * 0.32f, p1.z + p1.vz * 0.32f, speed = 17.5f)
                    p1CallPassRequestTimer = 0f
                }
            }
        }

        // Handle CHUTE / DESARME release
        if (input.shootReleased) {
            input.shootReleased = false
            val power = max(shotCharge, input.shootPowerQueued).coerceIn(0.32f, 1f)
            shotCharge = 0f
            input.shootPowerQueued = 0f
            if (hasBall) {
                performP1Shot(p1, power, iz)
            } else if (p1.tackleCooldown <= 0f) {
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
            if (mate.team != Team.HOME || mate.id == p1.id) continue
            val dx = mate.x - p1.x
            val dz = mate.z - p1.z
            val dist = hypot(dx, dz)
            if (dist < 1.8f || dist > 26f) continue
            val dot = (dx / dist) * dirX + (dz / dist) * dirZ
            // Favor teammates aligned with joystick + slightly favor attacking options over GK
            val roleBonus = if (mate.role == PlayerRole.GK) -0.45f else 0.15f
            val score = dot * 2.2f - dist * 0.045f + roleBonus
            if (score > bestScore && dot > 0.12f) {
                bestScore = score
                bestMate = mate
            }
        }

        p1Passes++
        showFeedback("PASSE!")
        val passMul = playerAttributes.multiplier(playerAttributes.passing)
        if (bestMate != null) {
            // Passe melhor antecipa mais o companheiro e chega mais rápido.
            val leadSeconds = 0.20f + (playerAttributes.passing - 50) * 0.003f
            val leadX = bestMate.x + bestMate.vx * leadSeconds.coerceIn(0.18f, 0.42f)
            val leadZ = bestMate.z + bestMate.vz * leadSeconds.coerceIn(0.18f, 0.42f)
            val dist = hypot(leadX - p1.x, leadZ - p1.z)
            val passSpeed = ((12.5f + dist * 0.42f) * passMul).coerceIn(13.5f, 23.5f)
            assistCandidateId = bestMate.id
            assistWindowTimer = 9f
            passBallToTarget(p1, leadX, leadZ, passSpeed)
        } else {
            assistCandidateId = -1
            assistWindowTimer = 0f
            // Crisp directional through-ball if no teammate directly aligned
            passBallToTarget(p1, p1.x + dirX * 14f, p1.z + dirZ * 14f, 16.5f * passMul)
        }
    }

    private fun performP1Shot(p1: PlayerState, power: Float, aimZ: Float) {
        homeShots++
        val goalX = PitchSpec.HALF_LENGTH
        // Aim toward top or bottom corner using joystick Z, otherwise pick open side away from Away GK
        val awayGk = players[7]
        val defaultCornerZ = if (awayGk.z >= 0f) -1.95f else 1.95f
        val targetZ = if (abs(aimZ) > 0.2f) (aimZ * 2.45f).coerceIn(-2.55f, 2.55f) else defaultCornerZ

        val dx = goalX - p1.x
        val dz = targetZ - p1.z
        val dist = hypot(dx, dz).coerceAtLeast(0.5f)
        val shotMul = playerAttributes.multiplier(playerAttributes.shooting)
        val shotSpeed = (19.5f + power * 14.5f) * shotMul
        val loftVy = (2.4f + power * 4.9f) * (0.96f + (shotMul - 0.97f) * 0.35f)
        showFeedback(if (power > 0.78f) "CHUTE FORTE!" else "CHUTE!")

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
    }

    private fun performP1Tackle(p1: PlayerState) {
        p1.tackleCooldown = 0.72f
        p1.kickAnim = 0.85f
        val toBallX = ball.x - p1.x
        val toBallZ = ball.z - p1.z
        val dist = hypot(toBallX, toBallZ).coerceAtLeast(0.01f)
        p1.vx = (toBallX / dist) * 11.2f
        p1.vz = (toBallZ / dist) * 11.2f
        p1.facing = atan2(toBallX, toBallZ)

        if (dist < 1.85f && ball.y < 1.3f) {
            if (ball.ownerId >= 0 && players[ball.ownerId].team == Team.AWAY) {
                val victim = players[ball.ownerId]
                victim.stunTimer = 0.65f
            }
            ball.ownerId = p1.id
            ball.lastTouchTeam = Team.HOME
            ball.lastTouchPlayerId = p1.id
            ball.pickupCooldown = 0.20f
            showFeedback("DESARME!")
            sound.playPass()
        }
    }

    private fun passBallToTarget(passer: PlayerState, tx: Float, tz: Float, speed: Float) {
        val dx = tx - passer.x
        val dz = tz - passer.z
        val dist = hypot(dx, dz).coerceAtLeast(0.1f)
        passer.facing = atan2(dx, dz)
        passer.kickAnim = 1.0f
        ball.ownerId = -1
        ball.pickupCooldown = 0.22f
        ball.lastTouchTeam = passer.team
        ball.lastTouchPlayerId = passer.id
        ball.vx = (dx / dist) * speed
        ball.vz = (dz / dist) * speed
        ball.vy = (dist * 0.085f).coerceIn(0.6f, 2.8f)
        sound.playPass()
    }

    private fun updateAiPlayers(dt: Float) {
        // Identify the 1 closest outfield presser per team so players don't clump
        val homePresserId = findClosestOutfieldAi(Team.HOME)
        val awayPresserId = findClosestOutfieldAi(Team.AWAY)

        val diffMul = difficulty.aiSpeedMul

        for (p in players) {
            if (p.isUserControlled) continue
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
                handleAiWithBall(p, dt, attackDir, enemyGoalX, diffMul)
            } else {
                val isPresser = (p.id == homePresserId || p.id == awayPresserId) && !teamHasBall
                // Also let closest home teammate chase a loose ball if P1 is farther
                val distP1 = hypot(players[0].x - ball.x, players[0].z - ball.z)
                val distSelf = hypot(p.x - ball.x, p.z - ball.z)
                val shouldChaseLoose = (ball.ownerId < 0) &&
                    ((p.team == Team.AWAY && p.id == awayPresserId) ||
                     (p.team == Team.HOME && p.id == homePresserId && distSelf < distP1 - 1.5f))

                if (isPresser || shouldChaseLoose) {
                    val chaseSpeed = (if (p.team == Team.AWAY) 6.9f * diffMul else 7.1f) *
                        (if (p.stunTimer > 0f) 0.45f else 1f)
                    movePlayerToward(p, ball.x, ball.z, chaseSpeed, dt)

                    // Attempt tackle if pressing opponent ball carrier
                    if (ball.ownerId >= 0 && players[ball.ownerId].team != p.team && p.tackleCooldown <= 0f) {
                        val carrier = players[ball.ownerId]
                        val dCarrier = hypot(carrier.x - p.x, carrier.z - p.z)
                        if (dCarrier < 1.38f && carrier.dribbleAnim < 0.35f) {
                            p.tackleCooldown = 1.15f / difficulty.aiReaction
                            val stealChance = if (carrier.isUserControlled) 0.52f * difficulty.aiReaction else 0.72f
                            if ((System.nanoTime() % 100) / 100f < stealChance) {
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
                    // Dynamic tactical formation positioning
                    val shiftX = ball.x * 0.44f + (if (teamHasBall) attackDir * 3.8f else -attackDir * 2.4f)
                    val shiftZ = ball.z * 0.34f
                    val tx = (p.homeX + shiftX).coerceIn(-PitchSpec.HALF_LENGTH + 3.5f, PitchSpec.HALF_LENGTH - 3.5f)
                    val tz = (p.homeZ + shiftZ).coerceIn(-PitchSpec.HALF_WIDTH + 1.8f, PitchSpec.HALF_WIDTH - 1.8f)
                    val repositionSpeed = (if (p.team == Team.AWAY) 6.2f * diffMul else 6.4f)
                    movePlayerToward(p, tx, tz, repositionSpeed, dt)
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
        // Home teammate immediately honors P1's "Ask for Pass" call!
        if (p.team == Team.HOME && p1CallPassRequestTimer > 0f && p.aiDecisionTimer <= 0.1f) {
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

        // Decision tick: Shoot or Pass
        if (p.aiDecisionTimer <= 0f) {
            p.aiDecisionTimer = 0.35f

            // Shoot if within range of goal!
            if (distToGoal < 14.5f && (enemyGoalX - p.x) * attackDir > 2.5f) {
                val enemyGk = if (p.team == Team.HOME) players[7] else players[1]
                val cornerZ = if (enemyGk.z >= 0f) -1.9f else 1.9f
                val dx = enemyGoalX - p.x
                val dz = cornerZ - p.z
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
                return
            }

            // Pass under pressure or to an advanced open teammate (prioritizing P1 for Home!)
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

        // Otherwise dribble intelligently toward enemy goal while weaving slightly around pressure
        var steerZ = (-p.z * 0.15f)
        for (opp in players) {
            if (opp.team == p.team) continue
            val dx = opp.x - p.x
            val dz = opp.z - p.z
            val d = hypot(dx, dz)
            if (d < 4.5f && dx * attackDir > -0.5f) {
                steerZ += if (dz >= 0f) -2.8f else 2.8f
            }
        }
        val dribbleSpeed = (if (p.team == Team.AWAY) 6.3f * diffMul else 6.6f)
        movePlayerToward(p, enemyGoalX, (p.z + steerZ).coerceIn(-12.5f, 12.5f), dribbleSpeed, dt)
    }

    private fun updateGoalkeeperAi(gk: PlayerState, dt: Float) {
        val isHome = gk.team == Team.HOME
        val goalLineX = if (isHome) -PitchSpec.HALF_LENGTH + 1.25f else PitchSpec.HALF_LENGTH - 1.25f
        val attackDir = if (isHome) 1f else -1f

        // If GK holds the ball, quickly distribute to a teammate (or P1 if asking!)
        if (ball.ownerId == gk.id) {
            if (gk.aiDecisionTimer <= 0f) {
                val target = if (isHome && p1CallPassRequestTimer > 0f) {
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

        // Track incoming shot & dive if fast shot approaches goal mouth
        val ballHeadingTowardGoal = (isHome && ball.vx < -6f && ball.x < -6f) || (!isHome && ball.vx > 6f && ball.x > 6f)
        if (ballHeadingTowardGoal && ball.ownerId < 0) {
            val timeToLine = abs((goalLineX - ball.x) / ball.vx.coerceAtLeast(0.01f).let {
                if (abs(ball.vx) < 0.1f) 0.1f else ball.vx
            })
            val predictedZ = (ball.z + ball.vz * timeToLine).coerceIn(-PitchSpec.GOAL_HALF_WIDTH, PitchSpec.GOAL_HALF_WIDTH)
            val reactSpeed = (6.4f + 2.8f * difficulty.aiReaction)
            movePlayerToward(gk, goalLineX, predictedZ, reactSpeed, dt)

            // Trigger dive save when shot is close
            val distToBall = hypot(ball.x - gk.x, ball.z - gk.z)
            if (distToBall < 3.6f && gk.diveAnim <= 0.05f && abs(ball.z - gk.z) > 0.7f) {
                gk.diveAnim = 1.0f
                gk.diveDir = if (ball.z > gk.z) 1f else -1f
            }
            // Catch or parry!
            val saveReach = 1.15f + (if (gk.diveAnim > 0.2f) 0.65f else 0f)
            if (distToBall < saveReach && ball.y < PitchSpec.GOAL_HEIGHT) {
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
            if (mate.team != passer.team || mate.id == passer.id || mate.role == PlayerRole.GK) continue
            val dx = mate.x - passer.x
            val dz = mate.z - passer.z
            val dist = hypot(dx, dz)
            if (dist < 3.5f || dist > 23f) continue
            val forwardGain = dx * attackDir
            val openness = nearestOpponentDistance(mate).coerceAtMost(6f)
            val p1Bonus = if (mate.isUserControlled) 3.4f else 0f
            val score = forwardGain * 0.45f + openness * 0.85f + p1Bonus - dist * 0.08f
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
            if (p.team != team || p.isUserControlled || p.role == PlayerRole.GK) continue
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
            if (other.team == player.team) continue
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
            desiredVx = 0f
            desiredVz = 0f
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
            for (j in i + 1 until players.size) {
                val b = players[j]
                val dx = b.x - a.x
                val dz = b.z - a.z
                val d = hypot(dx, dz)
                if (d > 0.001f && d < minDist) {
                    val push = (minDist - d) * 0.5f
                    val nx = dx / d
                    val nz = dz / d
                    a.x -= nx * push
                    a.z -= nz * push
                    b.x += nx * push
                    b.z += nz * push
                }
            }
        }
    }

    private fun updateBallPhysics(dt: Float, checkGoals: Boolean) {
        ball.pickupCooldown = (ball.pickupCooldown - dt).coerceAtLeast(0f)

        if (ball.ownerId >= 0) {
            val owner = players[ball.ownerId]
            val leadDist = 0.72f + owner.speedNorm * 0.18f
            val targetX = owner.x + sin(owner.facing) * leadDist
            val targetZ = owner.z + cos(owner.facing) * leadDist
            val prevX = ball.x
            val prevZ = ball.z
            ball.x += (targetX - ball.x) * (dt * 22f).coerceAtMost(1f)
            ball.z += (targetZ - ball.z) * (dt * 22f).coerceAtMost(1f)
            ball.y = PitchSpec.BALL_RADIUS
            ball.vx = (ball.x - prevX) / dt
            ball.vz = (ball.z - prevZ) / dt
            ball.vy = 0f
            updateBallRoll(ball.vx, ball.vz, dt)
            return
        }

        // Free 3D ball integration with gravity & grass drag
        ball.vy -= 19.5f * dt
        ball.x += ball.vx * dt
        ball.y += ball.vy * dt
        ball.z += ball.vz * dt

        // Ground bounce & lush turf friction
        if (ball.y <= PitchSpec.BALL_RADIUS) {
            ball.y = PitchSpec.BALL_RADIUS
            if (ball.vy < -1.2f) {
                ball.vy = -ball.vy * 0.56f
            } else {
                ball.vy = 0f
            }
            val friction = (1f - 1.55f * dt).coerceAtLeast(0.85f)
            ball.vx *= friction
            ball.vz *= friction
        } else {
            val airDrag = (1f - 0.24f * dt).coerceAtLeast(0.95f)
            ball.vx *= airDrag
            ball.vz *= airDrag
        }

        updateBallRoll(ball.vx, ball.vz, dt)

        // Goal detection & Goalpost collisions
        val inGoalMouthZ = abs(ball.z) < (PitchSpec.GOAL_HALF_WIDTH - PitchSpec.BALL_RADIUS * 0.5f)
        val underCrossbar = ball.y < (PitchSpec.GOAL_HEIGHT - PitchSpec.BALL_RADIUS * 0.4f)

        if (checkGoals && inGoalMouthZ && underCrossbar) {
            if (ball.x > PitchSpec.HALF_LENGTH + 0.15f) {
                onGoalScored(Team.HOME)
                return
            } else if (ball.x < -PitchSpec.HALF_LENGTH - 0.15f) {
                onGoalScored(Team.AWAY)
                return
            }
        }

        // Goalpost cylindrical ricochet
        if (abs(ball.x) > PitchSpec.HALF_LENGTH - 0.35f && abs(ball.x) < PitchSpec.HALF_LENGTH + 0.35f) {
            val nearPostZ = abs(abs(ball.z) - PitchSpec.GOAL_HALF_WIDTH) < 0.35f
            val nearBarY = abs(ball.y - PitchSpec.GOAL_HEIGHT) < 0.32f && abs(ball.z) <= PitchSpec.GOAL_HALF_WIDTH + 0.2f
            if ((nearPostZ && ball.y <= PitchSpec.GOAL_HEIGHT + 0.2f) || nearBarY) {
                ball.vx = -ball.vx * 0.72f
                ball.vz += (if (ball.z > 0f) 1.5f else -1.5f)
                sound.playPostClang()
            }
        }

        // Enclosed 7v7 Society Arena side & end walls (keeps ball briskly in play!)
        if (abs(ball.z) > PitchSpec.HALF_WIDTH - PitchSpec.BALL_RADIUS) {
            ball.z = if (ball.z > 0f) PitchSpec.HALF_WIDTH - PitchSpec.BALL_RADIUS else -PitchSpec.HALF_WIDTH + PitchSpec.BALL_RADIUS
            ball.vz = -ball.vz * 0.76f
        }
        val maxWallX = if (checkGoals) PitchSpec.HALF_LENGTH - PitchSpec.BALL_RADIUS else PitchSpec.HALF_LENGTH + PitchSpec.GOAL_DEPTH - 0.25f
        if (!inGoalMouthZ || !underCrossbar || !checkGoals) {
            if (abs(ball.x) > maxWallX) {
                ball.x = if (ball.x > 0f) maxWallX else -maxWallX
                ball.vx = -ball.vx * 0.74f
            }
        }

        // Loose ball pickup by closest player
        if (checkGoals && ball.pickupCooldown <= 0f && ball.y < 1.35f) {
            var picker: PlayerState? = null
            var bestDist = 1.08f
            for (p in players) {
                if (p.stunTimer > 0f) continue
                val d = hypot(p.x - ball.x, p.z - ball.z)
                val reach = if (p.isUserControlled) 1.18f else if (p.role == PlayerRole.GK) 1.22f else 1.02f
                if (d < reach && d < bestDist) {
                    bestDist = d
                    picker = p
                }
            }
            if (picker != null) {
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
            val scorerId = ball.lastTouchPlayerId
            when {
                scorerId == 0 -> {
                    p1Goals++
                    showFeedback("GOL DO SEU JOGADOR! +XP", 2.2f)
                }
                scorerId in 1..6 && assistCandidateId == scorerId && assistWindowTimer > 0f -> {
                    p1Assists++
                    showFeedback("ASSISTÊNCIA SUA! +XP", 2.2f)
                }
                else -> showFeedback("GOL DO TIME!", 1.8f)
            }
            assistCandidateId = -1
            assistWindowTimer = 0f
            homeScore++
            rightNetRipple = 1.0f
        } else {
            awayScore++
            leftNetRipple = 1.0f
        }
        lastScoringTeam = scoringTeam
        phase = MatchPhase.GOAL_CELEBRATION
        phaseTimer = 2.5f
        ball.ownerId = -1
        ball.vx *= 0.25f
        ball.vz *= 0.25f
        sound.playWhistle()
        sound.playGoalRoar()
    }

    fun buildHudState(p1ScreenX: Float, p1ScreenY: Float, p1FootScreenY: Float, p1Visible: Boolean, fps: Int = 0, frameMs: Float = 0f): HudUiState {
        val p1 = players[0]
        val totalPoss = (homePossessionTime + awayPossessionTime).coerceAtLeast(0.01f)
        val homePossPct = ((homePossessionTime / totalPoss) * 100f).toInt().coerceIn(5, 95)

        val dots = players.map { p ->
            MinimapDot(
                normX = ((p.x + PitchSpec.HALF_LENGTH) / (PitchSpec.HALF_LENGTH * 2f)).coerceIn(0.02f, 0.98f),
                normZ = ((p.z + PitchSpec.HALF_WIDTH) / (PitchSpec.HALF_WIDTH * 2f)).coerceIn(0.04f, 0.96f),
                team = p.team,
                isGk = p.role == PlayerRole.GK,
                isP1 = p.isUserControlled
            )
        }

        return HudUiState(
            homeScore = homeScore,
            awayScore = awayScore,
            remainingSeconds = matchTimeRemaining.toInt(),
            phase = phase,
            lastScoringTeam = lastScoringTeam,
            p1Stamina = p1.stamina,
            p1HasBall = (ball.ownerId == p1.id),
            homeHasBall = (ball.ownerId >= 0 && players[ball.ownerId].team == Team.HOME),
            shotCharge = shotCharge,
            p1CallPassActive = p1CallPassPulse > 0.05f,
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
            p1Passes = p1Passes,
            p1Dribbles = p1Dribbles,
            homePossessionPct = homePossPct,
            p1Goals = p1Goals,
            p1Assists = p1Assists,
            feedbackText = feedbackText,
            fps = fps,
            frameMs = frameMs,
            showFps = showFps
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
        // Diverse, charming chibi appearances matching the reference image's vibrant 7v7 cast
        val homeApps = listOf(
            PlayerAppearance(0.92f, 0.74f, 0.59f, 0.10f, 0.09f, 0.10f, 1.08f, 10), // P1 (black spiky hair)
            PlayerAppearance(0.93f, 0.76f, 0.62f, 0.45f, 0.30f, 0.16f, 1.05f, 1),  // GK Home
            PlayerAppearance(0.45f, 0.28f, 0.19f, 0.08f, 0.08f, 0.09f, 0.96f, 3),  // DEF_L
            PlayerAppearance(0.90f, 0.72f, 0.56f, 0.48f, 0.32f, 0.18f, 1.04f, 4),  // DEF_R
            PlayerAppearance(0.84f, 0.64f, 0.48f, 0.24f, 0.16f, 0.11f, 1.02f, 7),  // MID_L
            PlayerAppearance(0.91f, 0.73f, 0.58f, 0.16f, 0.13f, 0.11f, 1.06f, 8),  // MID_C
            PlayerAppearance(0.76f, 0.54f, 0.38f, 0.12f, 0.10f, 0.09f, 1.04f, 11)  // MID_R
        )
        val awayApps = listOf(
            PlayerAppearance(0.92f, 0.75f, 0.60f, 0.44f, 0.29f, 0.16f, 1.05f, 1),  // GK Away
            PlayerAppearance(0.46f, 0.29f, 0.20f, 0.09f, 0.08f, 0.09f, 0.95f, 2),  // DEF_L
            PlayerAppearance(0.42f, 0.26f, 0.18f, 0.08f, 0.08f, 0.08f, 0.96f, 5),  // DEF_R
            PlayerAppearance(0.92f, 0.75f, 0.60f, 0.50f, 0.34f, 0.19f, 1.06f, 6),  // MID_L
            PlayerAppearance(0.89f, 0.70f, 0.55f, 0.30f, 0.19f, 0.12f, 1.05f, 8),  // MID_C
            PlayerAppearance(0.85f, 0.66f, 0.50f, 0.36f, 0.22f, 0.13f, 1.04f, 7),  // MID_R
            PlayerAppearance(0.88f, 0.70f, 0.54f, 0.26f, 0.17f, 0.11f, 1.07f, 9)   // ATK Away
        )

        // Home 7v7 Formation (id 0 is P1!)
        list.add(PlayerState(0, Team.HOME, PlayerRole.ATK, true, -2.6f, 5.2f, homeApps[0]))
        list.add(PlayerState(1, Team.HOME, PlayerRole.GK, false, -22.6f, 0.0f, homeApps[1]))
        list.add(PlayerState(2, Team.HOME, PlayerRole.DEF_L, false, -13.5f, -5.4f, homeApps[2]))
        list.add(PlayerState(3, Team.HOME, PlayerRole.DEF_R, false, -13.5f, 5.6f, homeApps[3]))
        list.add(PlayerState(4, Team.HOME, PlayerRole.MID_L, false, -7.2f, -9.2f, homeApps[4]))
        list.add(PlayerState(5, Team.HOME, PlayerRole.MID_C, false, -5.8f, -0.4f, homeApps[5]))
        list.add(PlayerState(6, Team.HOME, PlayerRole.MID_R, false, 1.8f, -4.6f, homeApps[6]))

        // Away 7v7 Formation
        list.add(PlayerState(7, Team.AWAY, PlayerRole.GK, false, 22.6f, 0.0f, awayApps[0]))
        list.add(PlayerState(8, Team.AWAY, PlayerRole.DEF_L, false, 13.5f, -5.4f, awayApps[1]))
        list.add(PlayerState(9, Team.AWAY, PlayerRole.DEF_R, false, 13.5f, 5.6f, awayApps[2]))
        list.add(PlayerState(10, Team.AWAY, PlayerRole.MID_L, false, 6.2f, -8.5f, awayApps[3]))
        list.add(PlayerState(11, Team.AWAY, PlayerRole.MID_C, false, 4.8f, 1.4f, awayApps[4]))
        list.add(PlayerState(12, Team.AWAY, PlayerRole.MID_R, false, 8.8f, 6.8f, awayApps[5]))
        list.add(PlayerState(13, Team.AWAY, PlayerRole.ATK, false, 1.6f, 4.4f, awayApps[6]))
        val aiHairStyles = listOf(
            HairStyle.SPIKY, HairStyle.CLASSIC, HairStyle.CURLY, HairStyle.CLASSIC,
            HairStyle.SPIKY, HairStyle.CURLY, HairStyle.LONG,
            HairStyle.CLASSIC, HairStyle.CURLY, HairStyle.SPIKY,
            HairStyle.CLASSIC, HairStyle.MOHAWK, HairStyle.CURLY, HairStyle.SPIKY
        )
        for (player in list) {
            if (!player.isUserControlled) {
                player.appearance = player.appearance.copy(hairStyle = aiHairStyles[player.id])
            }
        }
        return list
    }
}
