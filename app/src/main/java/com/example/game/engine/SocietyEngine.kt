package com.example.game.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

data class MatchCompletionPayload(
    val mode: GameMode,
    val drill: TrainingDrill,
    val homeScore: Int,
    val awayScore: Int,
    val p1Goals: Int,
    val p1Assists: Int,
    val p1Passes: Int,
    val p1Dribbles: Int,
    val p1Tackles: Int,
    val matchRating: Float,
    val isMotm: Boolean,
    val drillScore: Int
)

/**
 * Core 7v7 Society Soccer physics & AI engine supporting:
 * - MENU_PREVIEW & CUSTOMIZE_SHOWCASE live 3D modes
 * - 4 TRAINING drills (Finishing, Passing, Dribbling, Free) with 3D pitch targets & combos
 * - QUICK_MATCH (7v7 against chosen rival club & difficulty)
 * - CHAMPIONSHIP (knockout tournaments with Golden Goal sudden death on draws)
 * - Live Match Performance Rating (4.5–10.0), real Assist detection, MOTM & RPG scaling
 */
class SocietyEngine(
    private val sound: SoundEngine,
    private val onMatchCompleted: (MatchCompletionPayload) -> Unit
) {
    val input = PlayerInputState()
    val players: List<PlayerState> = createSquads()
    val ball = BallState()

    @Volatile var profile: PlayerProfile = PlayerProfile()
        private set
    @Volatile var gameMode: GameMode = GameMode.QUICK_MATCH
        private set
    @Volatile var trainingDrill: TrainingDrill = TrainingDrill.FREE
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

    var shotCharge: Float = 0f
        private set
    var shotSweetSpot: Boolean = false
        private set
    var shotAimX: Float = 1f
        private set
    var shotAimZ: Float = 0f
        private set
    var lastShotKmh: Int = 0
        private set
    var lastShotType: ShotType = ShotType.NONE
        private set
    var shotFeedbackTimer: Float = 0f
        private set
    private var shotBufferTimer: Float = 0f
    private var queuedShotPower: Float = 0f
    private var queuedShotAimZ: Float = 0f
    private var passBufferTimer: Float = 0f
    private var queuedPassX: Float = 0f
    private var queuedPassZ: Float = 0f
    private var queuedPassMag: Float = 0f

    // Camera feedback (used only in optional Dynamic camera mode)
    var cameraShake: Float = 0f
        private set
    var cameraFovPunch: Float = 0f
        private set

    // Zero-GC Ball speed comet trail ring buffer
    val trailCapacity = 16
    val trailX = FloatArray(trailCapacity)
    val trailY = FloatArray(trailCapacity)
    val trailZ = FloatArray(trailCapacity)
    val trailAlpha = FloatArray(trailCapacity)
    var trailHead: Int = 0
        private set
    private var trailSampleAccum: Float = 0f

    // Zero-GC Particle pool (turf kick-ups, shot sparks, shockwave ring, goal confetti)
    class FxParticle {
        var active = false
        var x = 0f; var y = 0f; var z = 0f
        var vx = 0f; var vy = 0f; var vz = 0f
        var life = 0f; var maxLife = 1f
        var size = 0.25f
        var r = 1f; var g = 1f; var b = 1f
        var r2 = 1f; var g2 = 0.5f; var b2 = 0.1f
        var isRing = false
        var gravity = 12f
    }

    val particles = Array(42) { FxParticle() }
    private var particleCursor = 0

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

    // Training drill state & 3D pitch target beacon
    var drillScore: Int = 0
        private set
    var drillStreak: Int = 0
        private set
    var drillTimeRemaining: Float = 0f
        private set
    var drillTargetX: Float = 0f
        private set
    var drillTargetZ: Float = 0f
    var drillTargetRadius: Float = 0f
        private set
    var drillTargetMode: Int = 0 // 0=off, 1=pass cyan, 2=dribble gold, 3=finish orange
        private set
    private var drillTargetPlayerId: Int = -1
    private var drillSpotIdx: Int = 0
    private var drillLostBallTimer: Float = 0f
    private var drillPrompt: String = ""

    // Match statistics & live performance rating telemetry
    private var homeShots: Int = 0
    private var awayShots: Int = 0
    private var p1Shots: Int = 0
    private var p1Goals: Int = 0
    private var p1Assists: Int = 0
    private var p1Passes: Int = 0
    private var p1Dribbles: Int = 0
    private var p1Tackles: Int = 0
    private var lastHomePasserId: Int = -1
    private var assistWindowTimer: Float = 0f
    private var lastGoalHadP1Assist: Boolean = false
    private var assistToastTimer: Float = 0f
    private var homePossessionTime: Float = 1f
    private var awayPossessionTime: Float = 1f
    private var matchReported: Boolean = false

    /** Special meter: fills with good plays, spent on a super shot or a short turbo. */
    var special: Float = 0f
        private set
    var turboTimer: Float = 0f
        private set
    private var skillLabel: String = ""
    private var skillTimer: Float = 0f
    private var slowMotion: Float = 0f
    private var specialShotTimer: Float = 0f

    val shootout = PenaltyShootout(this, sound)

    private fun showSkill(move: SkillMove) {
        skillLabel = move.label
        skillTimer = 1.1f
    }

    private fun gainSpecial(amount: Float) {
        val before = special
        special = (special + amount).coerceAtMost(1f)
        if (before < 1f && special >= 1f) sound.playSpecialReady()
    }

    fun setPenaltyCharge(value: Float) {
        shotCharge = value
        shotSweetSpot = value in 0.72f..0.92f
    }

    fun onPenaltyGoal(byHome: Boolean) {
        if (byHome) {
            homeScore++
            p1Goals++
            rightNetRipple = 1.25f
            spawnGoalConfetti(PitchSpec.HALF_LENGTH)
        } else {
            awayScore++
            rightNetRipple = 1.0f
        }
        crowdExcitement = 1f
        lastScoringTeam = if (byHome) Team.HOME else Team.AWAY
    }

    fun finishShootout(home: Int, away: Int) {
        homeScore = home
        awayScore = away
        endMatch()
    }

    private fun endMatch() {
        phase = MatchPhase.FULL_TIME
        sound.setCrowdAmbiencePlaying(false)
        sound.playFinalWhistle()
        reportCompletionOnce()
    }

    /** Walking out of an official match is a 0-3 defeat, so quitting never beats losing. */
    fun forfeit() {
        if (!gameMode.isOfficial || phase == MatchPhase.FULL_TIME) return
        homeScore = 0
        awayScore = max(3, awayScore)
        endMatch()
    }

    init {
        applyProfile(profile)
        enterMenuPreview()
    }

    fun currentHomeKit(): AppearancePresets.KitPalette = profile.activeHomeKit()

    fun applyProfile(newProfile: PlayerProfile) {
        profile = newProfile
        val p1 = players[0]
        p1.appearance = newProfile.toPlayerAppearance()
        p1.homeX = newProfile.position.homeX
        p1.homeZ = newProfile.position.homeZ
    }

    /** Menu background: Player 1 alone at midfield with the ball at his feet. */
    fun enterMenuPreview() {
        phase = MatchPhase.MENU_PREVIEW
        sound.setCrowdAmbiencePlaying(false)
        placeForPresentation()
        players[0].facing = -0.22f
        crowdExcitement = 0.2f
    }

    private fun placeForPresentation() {
        for (p in players) {
            p.active = p.isUserControlled
            p.vx = 0f; p.vz = 0f; p.speedNorm = 0f
            p.kickAnim = 0f; p.dribbleAnim = 0f; p.celebrateAnim = 0f
            p.diveAnim = 0f; p.slideAnim = 0f; p.fallAnim = 0f
        }
        val p1 = players[0]
        p1.x = 0f; p1.y = 0f; p1.z = 0f
        ball.x = -0.95f; ball.y = PitchSpec.BALL_RADIUS; ball.z = 0.45f
        ball.vx = 0f; ball.vy = 0f; ball.vz = 0f
        ball.ownerId = -1
        ball.powerGlow = 0f
    }

    @Volatile var showcaseYawOffset: Float = 0f
    @Volatile private var showcaseManualTimer: Float = 0f

    fun rotateShowcase(deltaRadians: Float) {
        showcaseYawOffset += deltaRadians
        showcaseManualTimer = 4.5f
    }

    fun enterCustomizeShowcase() {
        phase = MatchPhase.CUSTOMIZE_SHOWCASE
        sound.setCrowdAmbiencePlaying(false)
        showcaseYawOffset = 0f
        showcaseManualTimer = 0f
        placeForPresentation()
        players[0].facing = 0.08f
    }

    fun startSession(
        mode: GameMode,
        rival: ClubInfo,
        diff: Difficulty,
        drill: TrainingDrill = TrainingDrill.FREE
    ) {
        gameMode = mode
        trainingDrill = drill
        awayClub = rival
        difficulty = diff
        homeScore = 0
        awayScore = 0
        homeShots = 0
        awayShots = 0
        p1Shots = 0
        p1Goals = 0
        p1Assists = 0
        p1Passes = 0
        p1Dribbles = 0
        p1Tackles = 0
        lastHomePasserId = -1
        assistWindowTimer = 0f
        lastGoalHadP1Assist = false
        assistToastTimer = 0f
        homePossessionTime = 1f
        awayPossessionTime = 1f
        lastScoringTeam = null
        lastScorerWasP1 = false
        inGoldenGoal = false
        matchReported = false
        special = 0f
        turboTimer = 0f
        skillTimer = 0f
        slowMotion = 0f
        specialShotTimer = 0f
        input.clearActions()
        matchTimeRemaining = (if (mode == GameMode.TIME_ATTACK) PitchSpec.TIME_ATTACK_SECONDS else PitchSpec.MATCH_DURATION_SECONDS).toFloat()
        drillScore = 0
        drillStreak = 0
        drillSpotIdx = 0
        drillLostBallTimer = 0f
        drillTimeRemaining = drill.durationSeconds.toFloat()
        drillTargetRadius = 0f
        drillTargetMode = 0
        drillTargetPlayerId = -1
        drillPrompt = ""
        shotCharge = 0f
        p1CallPassPulse = 0f
        p1CallPassRequestTimer = 0f
        crowdExcitement = 0.45f
        crowdChantCooldown = 4.5f
        crowdChantBannerTimer = 0f

        configureActivePlayersForMode(mode, drill)
        resetKickoff(Team.HOME)
        if (mode == GameMode.PENALTIES) {
            phase = MatchPhase.PLAYING
            shootout.start()
        }
        sound.setCrowdAmbiencePlaying(true)
        sound.playWhistle()
        if (mode != GameMode.TRAINING) {
            sound.playCrowdChant()
            crowdChantBannerTimer = 2.4f
        }
    }

    private fun configureActivePlayersForMode(mode: GameMode, drill: TrainingDrill) {
        if (mode == GameMode.TRAINING) {
            val activeIds = when (drill) {
                TrainingDrill.FINISHING -> setOf(0, 7, 8)
                TrainingDrill.PASSING -> setOf(0, 3, 4, 5, 6, 11)
                TrainingDrill.DRIBBLING -> setOf(0, 8, 9)
                TrainingDrill.FREE -> setOf(0, 5, 6, 7, 8, 9)
            }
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
        endMatch()
    }

    fun togglePause() {
        if (phase == MatchPhase.FULL_TIME || phase == MatchPhase.MENU_PREVIEW || phase == MatchPhase.CUSTOMIZE_SHOWCASE) return
        if (phase == MatchPhase.PAUSED) {
            phase = prePausePhase
            sound.setCrowdAmbiencePlaying(true)
        } else {
            prePausePhase = phase
            phase = MatchPhase.PAUSED
            sound.setCrowdAmbiencePlaying(false)
        }
    }

    fun setPaused(paused: Boolean) {
        if (phase == MatchPhase.FULL_TIME || phase == MatchPhase.MENU_PREVIEW || phase == MatchPhase.CUSTOMIZE_SHOWCASE) return
        if (paused && phase != MatchPhase.PAUSED) {
            prePausePhase = phase
            phase = MatchPhase.PAUSED
            sound.setCrowdAmbiencePlaying(false)
        } else if (!paused && phase == MatchPhase.PAUSED) {
            phase = prePausePhase
            sound.setCrowdAmbiencePlaying(true)
        }
    }

    fun restartMatch() {
        startSession(gameMode, awayClub, difficulty, trainingDrill)
    }

    fun setSoundEnabled(enabled: Boolean) {
        sound.enabled = enabled
        if (enabled && (phase == MatchPhase.PLAYING || phase == MatchPhase.KICKOFF || phase == MatchPhase.GOAL_CELEBRATION)) {
            sound.setCrowdAmbiencePlaying(true)
        }
    }

    fun isSoundEnabled(): Boolean = sound.enabled

    private fun resetKickoff(startingTeam: Team) {
        phase = MatchPhase.KICKOFF
        phaseTimer = if (gameMode == GameMode.TRAINING) 0.55f else 1.15f
        leftNetRipple = 0f
        rightNetRipple = 0f
        shotCharge = 0f
        shotBufferTimer = 0f
        passBufferTimer = 0f
        p1CallPassRequestTimer = 0f

        for (p in players) {
            p.x = p.homeX
            p.y = 0f
            p.z = p.homeZ
            p.vx = 0f; p.vz = 0f
            p.speedNorm = 0f
            p.kickAnim = 0f; p.dribbleAnim = 0f; p.diveAnim = 0f; p.celebrateAnim = 0f
            p.slideAnim = 0f; p.fallAnim = 0f
            p.stunTimer = 0f; p.tackleCooldown = 0f
            p.stamina = 1f
            p.facing = if (p.team == Team.HOME) (PI * 0.5).toFloat() else (-PI * 0.5).toFloat()
        }

        if (gameMode == GameMode.TRAINING) {
            setupTrainingPositions()
            return
        }

        ball.x = 0f; ball.y = PitchSpec.BALL_RADIUS; ball.z = 0f
        ball.vx = 0f; ball.vy = 0f; ball.vz = 0f
        ball.spinY = 0f; ball.spinZ = 0f; ball.powerGlow = 0f
        ball.pickupCooldown = 0f
        clearTrail()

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

    private fun clearTrail() {
        for (i in 0 until trailCapacity) {
            trailAlpha[i] = 0f
        }
    }

    private fun spawnParticle(
        x: Float, y: Float, z: Float,
        vx: Float, vy: Float, vz: Float,
        life: Float, size: Float,
        r: Float, g: Float, b: Float,
        r2: Float = r, g2: Float = g, b2: Float = b,
        isRing: Boolean = false,
        gravity: Float = 11f
    ) {
        val pt = particles[particleCursor]
        particleCursor = (particleCursor + 1) % particles.size
        pt.active = true
        pt.x = x; pt.y = y; pt.z = z
        pt.vx = vx; pt.vy = vy; pt.vz = vz
        pt.life = life; pt.maxLife = life
        pt.size = size
        pt.r = r; pt.g = g; pt.b = b
        pt.r2 = r2; pt.g2 = g2; pt.b2 = b2
        pt.isRing = isRing
        pt.gravity = gravity
    }

    private fun spawnShotBurst(x: Float, z: Float, dirX: Float, dirZ: Float, power: Float, isPerfect: Boolean) {
        // Expanding turf shockwave ring under striking boot
        spawnParticle(
            x = x, y = 0.05f, z = z,
            vx = 0f, vy = 0f, vz = 0f,
            life = if (isPerfect) 0.42f else 0.28f,
            size = if (isPerfect) 3.4f else 2.0f,
            r = if (isPerfect) 1.0f else 1.0f,
            g = if (isPerfect) 0.88f else 0.92f,
            b = if (isPerfect) 0.30f else 0.65f,
            r2 = if (isPerfect) 1.0f else 0.95f,
            g2 = if (isPerfect) 0.26f else 0.60f,
            b2 = if (isPerfect) 0.06f else 0.20f,
            isRing = true,
            gravity = 0f
        )
        val count = if (isPerfect) 14 else 7
        for (i in 0 until count) {
            val spread = (i - count * 0.5f) / (count * 0.5f)
            val speed = (3.5f + power * 7.5f) * (0.65f + (i % 3) * 0.25f)
            val vx = -dirX * speed * 0.65f + dirZ * spread * 4.5f
            val vz = -dirZ * speed * 0.65f - dirX * spread * 4.5f
            val vy = 2.6f + (i % 4) * 1.4f + power * 2.2f
            val isSpark = isPerfect && (i % 2 == 0)
            spawnParticle(
                x = x, y = 0.24f, z = z,
                vx = vx, vy = vy, vz = vz,
                life = 0.34f + (i % 3) * 0.10f,
                size = if (isSpark) 0.38f else 0.32f,
                r = if (isSpark) 1.0f else 0.30f,
                g = if (isSpark) 0.92f else 0.68f,
                b = if (isSpark) 0.35f else 0.20f,
                r2 = if (isSpark) 1.0f else 0.16f,
                g2 = if (isSpark) 0.32f else 0.42f,
                b2 = if (isSpark) 0.08f else 0.10f,
                isRing = false,
                gravity = if (isSpark) 5.5f else 15f
            )
        }
    }

    private fun spawnGoalConfetti(goalX: Float) {
        val dirIn = if (goalX > 0f) -1f else 1f
        for (i in 0 until 24) {
            val zOff = ((i % 9) - 4) * 0.72f
            val speed = 4.5f + (i % 5) * 1.8f
            val isGold = (i % 3 == 0)
            val isWhite = (i % 3 == 1)
            spawnParticle(
                x = goalX, y = 1.6f + (i % 3) * 0.4f, z = zOff,
                vx = dirIn * speed, vy = 5.5f + (i % 4) * 1.6f, vz = ((i % 7) - 3) * 1.6f,
                life = 1.35f + (i % 3) * 0.25f,
                size = 0.44f,
                r = if (isGold) 1.0f else if (isWhite) 1.0f else 0.28f,
                g = if (isGold) 0.85f else if (isWhite) 0.98f else 0.96f,
                b = if (isGold) 0.18f else if (isWhite) 0.95f else 0.38f,
                r2 = if (isGold) 1.0f else 0.4f,
                g2 = if (isGold) 0.35f else 0.85f,
                b2 = if (isGold) 0.1f else 1.0f,
                isRing = false,
                gravity = 6.2f
            )
        }
    }

    private fun updateParticlesAndTrail(dt: Float) {
        for (pt in particles) {
            if (!pt.active) continue
            pt.life -= dt
            if (pt.life <= 0f) {
                pt.active = false
                continue
            }
            if (!pt.isRing) {
                pt.vy -= pt.gravity * dt
                pt.x += pt.vx * dt
                pt.y = (pt.y + pt.vy * dt).coerceAtLeast(0.08f)
                pt.z += pt.vz * dt
            }
        }
        // Decay ball trail smoothly
        for (i in 0 until trailCapacity) {
            if (trailAlpha[i] > 0f) {
                trailAlpha[i] = (trailAlpha[i] - dt * 3.8f).coerceAtLeast(0f)
            }
        }
        val bSpeed = hypot(ball.vx, ball.vz)
        ball.powerGlow = (ball.powerGlow - dt * 1.45f).coerceAtLeast(0f)
        if (ball.ownerId < 0 && (bSpeed > 18.5f || ball.powerGlow > 0.08f)) {
            trailSampleAccum += dt
            if (trailSampleAccum >= 0.016f) {
                trailSampleAccum = 0f
                trailX[trailHead] = ball.x
                trailY[trailHead] = ball.y
                trailZ[trailHead] = ball.z
                trailAlpha[trailHead] = ((bSpeed - 15f) / 22f + ball.powerGlow * 0.7f).coerceIn(0f, 1f)
                trailHead = (trailHead + 1) % trailCapacity
            }
        }
    }

    fun update(realDt: Float) {
        slowMotion = (slowMotion - realDt).coerceAtLeast(0f)
        val dt = if (slowMotion > 0f) realDt * 0.35f else realDt
        sound.setCrowdLevel(crowdExcitement)
        skillTimer = (skillTimer - realDt).coerceAtLeast(0f)
        turboTimer = (turboTimer - dt).coerceAtLeast(0f)
        specialShotTimer = (specialShotTimer - dt).coerceAtLeast(0f)
        leftNetRipple = (leftNetRipple - dt * 0.85f).coerceAtLeast(0f)
        rightNetRipple = (rightNetRipple - dt * 0.85f).coerceAtLeast(0f)
        p1CallPassPulse = (p1CallPassPulse - dt * 1.35f).coerceAtLeast(0f)
        p1CallPassRequestTimer = (p1CallPassRequestTimer - dt).coerceAtLeast(0f)
        crowdChantBannerTimer = (crowdChantBannerTimer - dt).coerceAtLeast(0f)
        crowdChantCooldown = (crowdChantCooldown - dt).coerceAtLeast(0f)
        crowdExcitement = (crowdExcitement - dt * 0.14f).coerceAtLeast(0.22f)
        shotFeedbackTimer = (shotFeedbackTimer - dt).coerceAtLeast(0f)
        assistWindowTimer = (assistWindowTimer - dt).coerceAtLeast(0f)
        assistToastTimer = (assistToastTimer - dt).coerceAtLeast(0f)
        cameraShake = (cameraShake - dt * 2.6f).coerceAtLeast(0f)
        cameraFovPunch = (cameraFovPunch - dt * 6.5f).coerceAtLeast(0f)

        updateParticlesAndTrail(dt)

        when (phase) {
            MatchPhase.MENU_PREVIEW -> {
                for (p in players) {
                    p.animPhase += dt * 2.2f
                }
                return
            }
            MatchPhase.CUSTOMIZE_SHOWCASE -> {
                val p1 = players[0]
                p1.animPhase += dt * 1.5f
                if (showcaseManualTimer > 0f) {
                    showcaseManualTimer = (showcaseManualTimer - dt).coerceAtLeast(0f)
                    p1.facing = showcaseYawOffset
                } else {
                    p1.facing = showcaseYawOffset + sin(p1.animPhase * 0.42f) * 0.32f
                }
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
                        endMatch()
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

        if (gameMode == GameMode.PENALTIES) {
            shootout.update(dt)
            return
        }

        // Countdown match clock OR timed training drill clock
        if (gameMode == GameMode.TRAINING) {
            if (trainingDrill.durationSeconds > 0) {
                drillTimeRemaining = (drillTimeRemaining - dt).coerceAtLeast(0f)
                if (drillTimeRemaining <= 0f) {
                    endMatch()
                    return
                }
            }
        } else {
            if (!inGoldenGoal) {
                matchTimeRemaining = (matchTimeRemaining - dt).coerceAtLeast(0f)
                if (matchTimeRemaining <= 0f) {
                    if (gameMode == GameMode.CHAMPIONSHIP && homeScore == awayScore) {
                        // Exciting Golden Goal overtime in knockout Cup draws!
                        inGoldenGoal = true
                        triggerCrowdChant()
                    } else {
                        endMatch()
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
        if (gameMode == GameMode.TRAINING) {
            updateTrainingDrillLogic(dt)
        }
    }

    private fun setupTrainingPositions() {
        val p1 = players[0]
        ball.vx = 0f; ball.vy = 0f; ball.vz = 0f
        ball.spinY = 0f; ball.spinZ = 0f; ball.powerGlow = 0f
        ball.pickupCooldown = 0f
        clearTrail()

        when (trainingDrill) {
            TrainingDrill.FINISHING -> {
                val spots = arrayOf(
                    floatArrayOf(9.8f, 0.0f),
                    floatArrayOf(11.4f, -5.6f),
                    floatArrayOf(11.4f, 5.6f),
                    floatArrayOf(6.8f, -2.4f),
                    floatArrayOf(13.2f, 3.8f),
                    floatArrayOf(13.2f, -3.8f)
                )
                val spot = spots[drillSpotIdx % spots.size]
                p1.x = spot[0]; p1.z = spot[1]
                p1.facing = atan2(PitchSpec.HALF_LENGTH - p1.x, -p1.z)
                players[7].x = 22.6f; players[7].z = 0f
                players[8].x = (spot[0] + 4.8f).coerceAtMost(18.5f)
                players[8].z = if (spot[1] >= 0f) -2.8f else 2.8f
                drillTargetX = 23.4f; drillTargetZ = 0f; drillTargetRadius = 2.6f; drillTargetMode = 3
                drillPrompt = "CHUTE NO GOL! SEGURE CHUTE PARA FORÇA PERFEITA"
            }
            TrainingDrill.PASSING -> {
                p1.x = -2.0f; p1.z = 0.0f
                players[3].x = -10.5f; players[3].z = -7.8f
                players[4].x = -10.5f; players[4].z = 7.8f
                players[5].x = 8.5f; players[5].z = -8.2f
                players[6].x = 8.5f; players[6].z = 8.2f
                players[11].x = 3.2f; players[11].z = 0.4f
                pickNextPassingTarget()
                drillPrompt = "TOQUE A BOLA PARA O COMPANHEIRO NO CÍRCULO AZUL!"
            }
            TrainingDrill.DRIBBLING -> {
                p1.x = -14.0f; p1.z = 0.0f
                players[8].x = -3.0f; players[8].z = -4.5f
                players[9].x = 7.0f; players[9].z = 4.5f
                advanceDribbleGate()
                drillPrompt = "CONDUZA A BOLA PELOS PORTAIS DOURADOS!"
            }
            TrainingDrill.FREE -> {
                p1.x = 3.5f; p1.z = 0.0f
                players[5].x = 5.5f; players[5].z = -7.2f
                players[6].x = 5.5f; players[6].z = 7.2f
                players[8].x = 13.8f; players[8].z = -4.2f
                players[9].x = 13.8f; players[9].z = 4.2f
                drillTargetRadius = 0f; drillTargetMode = 0
                drillPrompt = "TREINO LIVRE • PRATIQUE CHUTES, PASSES E DRIBLES"
            }
        }

        ball.x = p1.x + sin(p1.facing) * 0.85f
        ball.y = PitchSpec.BALL_RADIUS
        ball.z = p1.z + cos(p1.facing) * 0.85f
        ball.ownerId = p1.id
        ball.lastTouchTeam = Team.HOME
        ball.lastTouchPlayerId = p1.id
    }

    private fun pickNextPassingTarget() {
        val candidates = intArrayOf(3, 4, 5, 6).filter { it != drillTargetPlayerId }
        val chosen = candidates[drillSpotIdx % candidates.size]
        drillSpotIdx++
        drillTargetPlayerId = chosen
        val mate = players[chosen]
        drillTargetX = mate.x
        drillTargetZ = mate.z
        drillTargetRadius = 2.4f
        drillTargetMode = 1
    }

    private fun advanceDribbleGate() {
        val gates = arrayOf(
            floatArrayOf(-5.5f, -7.2f),
            floatArrayOf(3.0f, 6.8f),
            floatArrayOf(12.0f, -6.2f),
            floatArrayOf(15.5f, 5.5f),
            floatArrayOf(5.0f, -6.5f),
            floatArrayOf(-4.5f, 7.2f),
            floatArrayOf(-12.5f, -5.8f),
            floatArrayOf(0.0f, 0.0f)
        )
        val g = gates[drillSpotIdx % gates.size]
        drillSpotIdx++
        drillTargetX = g[0]
        drillTargetZ = g[1]
        drillTargetRadius = 2.45f
        drillTargetMode = 2
    }

    private fun updateTrainingDrillLogic(dt: Float) {
        val p1 = players[0]
        when (trainingDrill) {
            TrainingDrill.FINISHING -> {
                if (ball.ownerId == p1.id) {
                    drillLostBallTimer = 0f
                } else {
                    drillLostBallTimer += dt
                    val bSpeed = hypot(ball.vx, ball.vz)
                    if (drillLostBallTimer > 2.3f || (ball.ownerId < 0 && bSpeed < 2.2f && drillLostBallTimer > 0.9f)) {
                        drillStreak = 0
                        drillSpotIdx++
                        drillLostBallTimer = 0f
                        setupTrainingPositions()
                    }
                }
            }
            TrainingDrill.PASSING -> {
                if (drillTargetPlayerId in players.indices) {
                    val tm = players[drillTargetPlayerId]
                    drillTargetX = tm.x
                    drillTargetZ = tm.z
                }
                if (ball.ownerId == drillTargetPlayerId && lastHomePasserId == 0) {
                    drillStreak++
                    drillScore += 100 + (drillStreak - 1) * 25
                    lastHomePasserId = -1
                    spawnShotBurst(drillTargetX, drillTargetZ, 0f, 1f, 0.75f, isPerfect = true)
                    sound.playLevelUp()
                    // Teammate immediately zips ball back to P1 and target rotates!
                    val receiver = players[drillTargetPlayerId]
                    val dBack = hypot(p1.x - receiver.x, p1.z - receiver.z)
                    passBallToTarget(receiver, p1.x + p1.vx * 0.25f, p1.z + p1.vz * 0.25f, (15.5f + dBack * 0.35f).coerceIn(16f, 23f))
                    pickNextPassingTarget()
                } else if (ball.ownerId > 0 && players[ball.ownerId].team == Team.HOME && lastHomePasserId == 0) {
                    // Completed pass to another teammate still earns smaller points & returns fast
                    drillScore += 35
                    lastHomePasserId = -1
                    val receiver = players[ball.ownerId]
                    passBallToTarget(receiver, p1.x + p1.vx * 0.22f, p1.z + p1.vz * 0.22f, 17.5f)
                } else if (ball.ownerId >= 0 && players[ball.ownerId].team == Team.AWAY) {
                    drillStreak = 0
                }
            }
            TrainingDrill.DRIBBLING -> {
                if (ball.ownerId == p1.id) {
                    drillLostBallTimer = 0f
                    val distGate = hypot(p1.x - drillTargetX, p1.z - drillTargetZ)
                    if (distGate < drillTargetRadius) {
                        drillStreak++
                        drillScore += 120 + (drillStreak - 1) * 25
                        spawnShotBurst(drillTargetX, drillTargetZ, sin(p1.facing), cos(p1.facing), 0.8f, isPerfect = true)
                        sound.playLevelUp()
                        advanceDribbleGate()
                    }
                } else {
                    drillLostBallTimer += dt
                    if (ball.ownerId >= 0 && players[ball.ownerId].team == Team.AWAY) {
                        drillStreak = 0
                    }
                    if (drillLostBallTimer > 1.8f) {
                        drillLostBallTimer = 0f
                        ball.ownerId = p1.id
                        ball.lastTouchTeam = Team.HOME
                        ball.lastTouchPlayerId = p1.id
                    }
                }
            }
            TrainingDrill.FREE -> Unit
        }
    }

    private fun triggerCrowdChant() {
        crowdChantCooldown = 13.5f
        crowdExcitement = 0.85f
        crowdChantBannerTimer = 2.6f
        sound.playCrowdChant()
    }

    fun computeLiveMatchRating(): Float {
        if (gameMode == GameMode.TRAINING) {
            return (6.0f + (drillScore / 350f) + p1Goals * 0.6f).coerceIn(6.0f, 10.0f)
        }
        val base = 6.0f
        val goalPts = p1Goals * 1.35f
        val assistPts = p1Assists * 1.05f
        val passPts = (p1Passes * 0.08f).coerceAtMost(0.95f)
        val dribblePts = (p1Dribbles * 0.18f).coerceAtMost(0.90f)
        val tacklePts = (p1Tackles * 0.28f).coerceAtMost(0.85f)
        val shotPts = (p1Shots * 0.14f).coerceAtMost(0.55f)
        val teamBonus = when {
            homeScore > awayScore -> 0.45f
            homeScore < awayScore -> -0.25f
            else -> 0.05f
        }
        return (base + goalPts + assistPts + passPts + dribblePts + tacklePts + shotPts + teamBonus)
            .coerceIn(4.5f, 10.0f)
    }

    private fun reportCompletionOnce() {
        if (matchReported) return
        matchReported = true
        val rating = computeLiveMatchRating()
        val bestOtherGoals = max(homeScore - p1Goals, awayScore)
        val bestAiRating = (6.6f + bestOtherGoals * 0.92f + if (awayScore > homeScore) 0.45f else 0f).coerceAtMost(9.2f)
        val isMotm = gameMode != GameMode.TRAINING && gameMode != GameMode.PENALTIES && rating >= 7.6f && rating >= bestAiRating
        val finalDrillScore = if (trainingDrill == TrainingDrill.FREE) {
            p1Goals * 140 + p1Passes * 25 + p1Dribbles * 45
        } else {
            drillScore
        }
        onMatchCompleted(
            MatchCompletionPayload(
                mode = gameMode,
                drill = trainingDrill,
                homeScore = homeScore,
                awayScore = awayScore,
                p1Goals = p1Goals,
                p1Assists = p1Assists,
                p1Passes = p1Passes,
                p1Dribbles = p1Dribbles,
                p1Tackles = p1Tackles,
                matchRating = rating,
                isMotm = isMotm,
                drillScore = finalDrillScore
            )
        )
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
        p1.fallAnim = (p1.fallAnim - dt * 1.1f).coerceAtLeast(0f)
        p1.slideAnim = (p1.slideAnim - dt * 1.55f).coerceAtLeast(0f)

        val hasBall = (ball.ownerId == p1.id)
        val ix = input.moveX
        val iz = input.moveZ
        val mag = hypot(ix, iz).coerceAtMost(1f)

        val turbo = turboTimer > 0f
        val wantsSprint = (input.isSprinting || turbo) && mag > 0.15f && (p1.stamina > 0.05f || turbo)
        if (turbo) {
            p1.stamina = 1f
        } else if (wantsSprint) {
            p1.stamina = (p1.stamina - dt * 0.26f * prof.staminaDrainMultiplier).coerceAtLeast(0f)
        } else {
            val regenBoost = 1f + (prof.staminaLevel - 1) * 0.04f
            val regen = (if (mag < 0.15f) 0.25f else 0.14f) * regenBoost
            p1.stamina = (p1.stamina + dt * regen).coerceAtMost(1f)
        }

        if (input.dribblePressed) {
            input.dribblePressed = false
            if (!hasBall) {
                startSlide(p1, ix, iz, mag)
            } else if (p1.dribbleAnim <= 0.05f && p1.stamina >= 0.10f) {
                performSkillMove(p1, ix, iz, mag)
            }
        }
        if (input.specialPressed) {
            input.specialPressed = false
            useSpecial(p1, iz, hasBall)
        }
        if (p1.slideAnim > 0f) {
            updateSlide(p1, dt)
            return
        }

        val baseSpeed = (if (hasBall) 7.5f else 8.8f) * prof.paceMultiplier * (if (turbo) 1.16f else 1f)
        val sprintMul = if (!wantsSprint) 1.0f else if (hasBall) 1.20f else 1.30f
        val dribbleBoost = if (p1.dribbleAnim > 0.15f) 1.24f else 1.0f
        val targetSpeed = baseSpeed * sprintMul * dribbleBoost * (if (p1.stunTimer > 0f) 0.55f else 1f)

        var desiredVx = if (mag > 0.05f) (ix / max(mag, 0.01f)) * targetSpeed * mag else 0f
        var desiredVz = if (mag > 0.05f) (iz / max(mag, 0.01f)) * targetSpeed * mag else 0f

        // Subtle magnetic assist toward nearby loose balls when running toward them for effortless reception
        if (!hasBall && ball.ownerId < 0 && mag > 0.12f) {
            val bdx = ball.x - p1.x
            val bdz = ball.z - p1.z
            val bDist = hypot(bdx, bdz)
            if (bDist in 0.45f..2.75f) {
                val dot = (bdx / bDist) * (ix / mag) + (bdz / bDist) * (iz / mag)
                if (dot > 0.45f) {
                    val pull = ((2.75f - bDist) / 2.3f).coerceIn(0f, 1f) * 0.34f
                    desiredVx = desiredVx * (1f - pull) + (bdx / bDist) * targetSpeed * pull
                    desiredVz = desiredVz * (1f - pull) + (bdz / bDist) * targetSpeed * pull
                }
            }
        }

        val accelRate = if (mag > 0.05f) 19.5f else 15.5f
        val accel = (dt * accelRate * prof.dribblingMultiplier.coerceAtMost(1.30f)).coerceAtMost(1f)
        p1.vx += (desiredVx - p1.vx) * accel
        p1.vz += (desiredVz - p1.vz) * accel

        p1.x = (p1.x + p1.vx * dt).coerceIn(-PitchSpec.HALF_LENGTH + 0.6f, PitchSpec.HALF_LENGTH - 0.6f)
        p1.z = (p1.z + p1.vz * dt).coerceIn(-PitchSpec.HALF_WIDTH + 0.6f, PitchSpec.HALF_WIDTH - 0.6f)

        val speed = hypot(p1.vx, p1.vz)
        p1.speedNorm = (speed / 8.8f).coerceIn(0f, 1.35f)
        if (speed > 0.30f) {
            val targetFacing = atan2(p1.vx, p1.vz)
            p1.facing = lerpAngle(p1.facing, targetFacing, (dt * 21f).coerceAtMost(1f))
            p1.animPhase += dt * (4.6f + speed * 1.12f)
        } else {
            val toBallAngle = atan2(ball.x - p1.x, ball.z - p1.z)
            p1.facing = lerpAngle(p1.facing, toBallAngle, (dt * 10f).coerceAtMost(1f))
        }

        // Smooth aim tracking, shot charging, and one-touch pass/shot buffering
        shotBufferTimer = (shotBufferTimer - dt).coerceAtLeast(0f)
        passBufferTimer = (passBufferTimer - dt).coerceAtLeast(0f)
        val goalDx = PitchSpec.HALF_LENGTH - p1.x
        val aimCornerZ = if (abs(iz) > 0.16f) {
            (iz * PitchSpec.AIM_LIMIT * 1.05f).coerceIn(-PitchSpec.AIM_LIMIT, PitchSpec.AIM_LIMIT)
        } else {
            val awayGk = players[7]
            if (awayGk.z >= 0f) -PitchSpec.AIM_LIMIT * 0.85f else PitchSpec.AIM_LIMIT * 0.85f
        }
        val aimDz = aimCornerZ - p1.z
        val aimDist = hypot(goalDx, aimDz).coerceAtLeast(0.1f)
        shotAimX = goalDx / aimDist
        shotAimZ = aimDz / aimDist

        val canCharge = hasBall || hypot(ball.x - p1.x, ball.z - p1.z) < 4.8f
        if (canCharge && input.isChargingShot) {
            shotCharge = (shotCharge + dt * 1.22f).coerceAtMost(1f)
            shotSweetSpot = shotCharge in 0.72f..0.92f
        } else if (!input.isChargingShot && !input.shootReleased) {
            shotCharge = (shotCharge - dt * 7f).coerceAtLeast(0f)
            shotSweetSpot = false
        }

        if (input.passPressed) {
            input.passPressed = false
            if (hasBall) {
                performP1Pass(p1, ix, iz, mag)
            } else {
                val dBall = hypot(ball.x - p1.x, ball.z - p1.z)
                if (ball.ownerId < 0 && dBall < 3.6f && ball.y < 1.5f) {
                    // Buffer silky one-touch pass the instant the incoming ball reaches P1
                    passBufferTimer = 0.36f
                    queuedPassX = ix
                    queuedPassZ = iz
                    queuedPassMag = mag
                } else {
                    p1CallPassPulse = 1.0f
                    p1CallPassRequestTimer = 1.6f
                    if (ball.ownerId > 0 && players[ball.ownerId].team == Team.HOME) {
                        val holder = players[ball.ownerId]
                        val distToHolder = hypot(p1.x - holder.x, p1.z - holder.z)
                        val leadTime = (distToHolder / 20f).coerceIn(0.16f, 0.42f)
                        passBallToTarget(
                            holder,
                            p1.x + p1.vx * leadTime,
                            p1.z + p1.vz * leadTime,
                            speed = (16.5f + distToHolder * 0.42f).coerceIn(17.0f, 25.0f)
                        )
                        p1CallPassRequestTimer = 0f
                    }
                }
            }
        }

        if (input.longPassPressed) {
            input.longPassPressed = false
            if (hasBall) {
                performLongPass(p1, ix, iz, mag)
            } else {
                input.passPressed = true
            }
        }

        if (passBufferTimer > 0f && hasBall) {
            passBufferTimer = 0f
            performP1Pass(p1, if (mag > 0.1f) ix else queuedPassX, if (mag > 0.1f) iz else queuedPassZ, max(mag, queuedPassMag))
        }

        if (input.shootReleased) {
            input.shootReleased = false
            val rawCharge = max(shotCharge, input.shootPowerQueued)
            val power = rawCharge.coerceIn(0.24f, 1f)
            shotCharge = 0f
            shotSweetSpot = false
            input.shootPowerQueued = 0f
            if (hasBall) {
                performP1Shot(p1, power, iz, isVolley = false)
            } else {
                val dBall = hypot(ball.x - p1.x, ball.z - p1.z)
                if (dBall < 2.35f && ball.y < 1.90f && ball.ownerId != 7) {
                    // Instant one-touch volley / first-time blast!
                    performP1Shot(p1, power, iz, isVolley = true)
                } else if (dBall < 4.8f && ball.ownerId < 0) {
                    // Buffer shot so P1 unleashes automatically the moment the ball arrives
                    shotBufferTimer = 0.48f
                    queuedShotPower = power
                    queuedShotAimZ = iz
                } else if (p1.tackleCooldown <= 0f) {
                    performP1Tackle(p1)
                }
            }
        }

        // Execute buffered first-time volley shot the instant ball enters strike zone
        if (shotBufferTimer > 0f) {
            val dBall = hypot(ball.x - p1.x, ball.z - p1.z)
            if (hasBall || (dBall < 2.0f && ball.y < 1.75f)) {
                shotBufferTimer = 0f
                performP1Shot(p1, queuedShotPower, queuedShotAimZ, isVolley = !hasBall)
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
            val score = dot * 2.2f - dist * 0.045f + roleBonus
            if (score > bestScore && dot > 0.10f) {
                bestScore = score
                bestMate = mate
            }
        }

        p1Passes++
        gainSpecial(0.05f)
        lastHomePasserId = 0
        assistWindowTimer = 7.5f
        val passMul = profile.passingMultiplier
        if (bestMate != null) {
            val leadX = bestMate.x + bestMate.vx * 0.30f
            val leadZ = bestMate.z + bestMate.vz * 0.30f
            val dist = hypot(leadX - p1.x, leadZ - p1.z)
            val passSpeed = ((15.0f + dist * 0.44f) * passMul).coerceIn(15.5f, 25.5f)
            passBallToTarget(p1, leadX, leadZ, passSpeed)
        } else {
            passBallToTarget(p1, p1.x + dirX * 15f, p1.z + dirZ * 15f, 18.5f * passMul)
        }
    }

    /**
     * Chooses the move from the stick: sideways cuts, backwards spins, no direction with a marker
     * ahead flicks the ball over, and forward is a burst of step-overs.
     */
    private fun performSkillMove(p1: PlayerState, ix: Float, iz: Float, mag: Float) {
        val prof = profile
        val faceX = sin(p1.facing)
        val faceZ = cos(p1.facing)
        val dirX = if (mag > 0.15f) ix / mag else faceX
        val dirZ = if (mag > 0.15f) iz / mag else faceZ
        val dot = dirX * faceX + dirZ * faceZ
        val marker = players.filter { it.active && it.team == Team.AWAY && it.role != PlayerRole.GK }
            .minByOrNull { hypot(it.x - p1.x, it.z - p1.z) }
        val markerDist = marker?.let { hypot(it.x - p1.x, it.z - p1.z) } ?: 99f

        val move = when {
            mag <= 0.15f && markerDist < 4.2f -> SkillMove.RAINBOW
            mag <= 0.15f -> SkillMove.ROULETTE
            dot < -0.35f -> SkillMove.ROULETTE
            dot < 0.72f -> SkillMove.ELASTICO
            else -> SkillMove.STEP_OVER
        }
        p1.dribbleAnim = if (move == SkillMove.ROULETTE) 1f else 0.8f
        p1.stamina = (p1.stamina - 0.14f * prof.staminaDrainMultiplier).coerceAtLeast(0f)
        p1Dribbles++
        showSkill(move)
        sound.playSkill()

        val burst = prof.dribblingMultiplier * when (move) {
            SkillMove.ELASTICO -> 12.6f
            SkillMove.ROULETTE -> 9.6f
            SkillMove.RAINBOW -> 11.8f
            else -> 11.8f
        }
        p1.vx = dirX * burst
        p1.vz = dirZ * burst
        if (move == SkillMove.RAINBOW) {
            ball.ownerId = -1
            ball.pickupCooldown = 0.42f
            ball.lastTouchTeam = Team.HOME
            ball.lastTouchPlayerId = p1.id
            ball.vx = dirX * 10.5f
            ball.vz = dirZ * 10.5f
            ball.vy = 8.0f
            ball.spinY = 0f
            ball.spinZ = 0f
        }

        // A marker caught close by loses balance; better dribblers fool more people.
        if (marker != null && markerDist < 3.0f) {
            val fooled = Random.nextFloat() < (0.50f + (prof.dribblingLevel - 1) * 0.022f) / difficulty.aiReaction.coerceAtLeast(0.6f) * 0.85f
            if (fooled) {
                marker.stunTimer = 0.75f
                marker.tackleCooldown = 1.0f
                gainSpecial(0.17f)
                crowdExcitement = (crowdExcitement + 0.30f).coerceAtMost(1f)
                if (gameMode == GameMode.TRAINING && trainingDrill == TrainingDrill.DRIBBLING) drillScore += 50
            }
        }
        gainSpecial(0.07f)
        crowdExcitement = (crowdExcitement + 0.14f).coerceAtMost(1f)
        if (p1Dribbles % 3 == 0 && crowdChantCooldown <= 4f) triggerCrowdChant()
    }

    private fun startSlide(p: PlayerState, ix: Float, iz: Float, mag: Float) {
        if (p.slideAnim > 0f || p.tackleCooldown > 0f || p.stunTimer > 0f) return
        val toBallX = ball.x - p.x
        val toBallZ = ball.z - p.z
        val d = hypot(toBallX, toBallZ).coerceAtLeast(0.01f)
        // Helps towards a near ball; otherwise the slide follows the stick.
        val assisted = d < 4.2f
        val dirX = if (assisted) toBallX / d else if (mag > 0.15f) ix / mag else sin(p.facing)
        val dirZ = if (assisted) toBallZ / d else if (mag > 0.15f) iz / mag else cos(p.facing)
        p.slideAnim = 1f
        p.tackleCooldown = 2.1f
        p.vx = dirX * 13.2f
        p.vz = dirZ * 13.2f
        p.facing = atan2(dirX, dirZ)
        p.stamina = (p.stamina - 0.16f).coerceAtLeast(0f)
        if (p.isUserControlled) showSkill(SkillMove.SLIDE)
        sound.playSlide()
        for (i in 0 until 4) {
            spawnParticle(p.x, 0.12f, p.z, -p.vx * 0.15f + (i - 1.5f), 2f + i * 0.4f, -p.vz * 0.15f, 0.4f, 0.3f, 0.30f, 0.48f, 0.16f)
        }
    }

    /** A sliding player keeps momentum, wins the ball on contact and may bring the carrier down. */
    private fun updateSlide(p: PlayerState, dt: Float) {
        val drag = (1f - 2.3f * dt).coerceAtLeast(0f)
        p.vx *= drag
        p.vz *= drag
        p.x = (p.x + p.vx * dt).coerceIn(-PitchSpec.HALF_LENGTH + 0.6f, PitchSpec.HALF_LENGTH - 0.6f)
        p.z = (p.z + p.vz * dt).coerceIn(-PitchSpec.HALF_WIDTH + 0.6f, PitchSpec.HALF_WIDTH - 0.6f)
        p.speedNorm = 0f
        if (p.slideAnim < 0.35f || ball.ownerId == p.id || ball.y > 1.1f) return
        val owner = if (ball.ownerId >= 0) players[ball.ownerId] else null
        if (owner != null && (owner.team == p.team || owner.role == PlayerRole.GK)) return
        if (hypot(ball.x - p.x, ball.z - p.z) > 1.45f) return
        if (owner != null && owner.dribbleAnim > 0.35f) return // a dribble in progress jumps the slide

        if (owner != null) {
            owner.stunTimer = 0.95f
            owner.fallAnim = 1f
        }
        ball.ownerId = -1
        ball.pickupCooldown = 0.16f
        ball.lastTouchTeam = p.team
        ball.lastTouchPlayerId = p.id
        ball.vx = p.vx * 0.72f
        ball.vz = p.vz * 0.72f
        ball.vy = 1.2f
        p.slideAnim = 0.34f
        cameraShake = max(cameraShake, 0.35f)
        sound.playTackle()
        if (p.isUserControlled) {
            p1Tackles++
            gainSpecial(0.20f)
            crowdExcitement = (crowdExcitement + 0.25f).coerceAtMost(1f)
        }
    }

    private fun useSpecial(p1: PlayerState, iz: Float, hasBall: Boolean) {
        if (special < 1f || p1.stunTimer > 0f) return
        special = 0f
        if (hasBall && p1.x > -4f) {
            slowMotion = 0.55f
            specialShotTimer = 2.0f
            performP1Shot(p1, 0.86f, iz, isVolley = false)
            lastShotType = ShotType.SPECIAL
            val boost = 1.16f
            ball.vx *= boost
            ball.vz *= boost
            ball.powerGlow = 1f
            cameraShake = 1f
            sound.playSpecial()
        } else {
            turboTimer = 5f
            showSkill(SkillMove.TURBO)
            sound.playSpecial()
        }
    }

    /** Lofted ball to the most advanced open teammate in the aimed direction. */
    private fun performLongPass(p1: PlayerState, aimX: Float, aimZ: Float, aimMag: Float) {
        val dirX = if (aimMag > 0.2f) aimX / aimMag else 1f
        val dirZ = if (aimMag > 0.2f) aimZ / aimMag else 0f
        val target = players.filter { it.active && it.team == Team.HOME && it.id != 0 && it.role != PlayerRole.GK }
            .maxByOrNull { m ->
                val dx = m.x - p1.x
                val dz = m.z - p1.z
                val d = hypot(dx, dz).coerceAtLeast(0.1f)
                (dx / d * dirX + dz / d * dirZ) * 3f + d.coerceAtMost(22f) * 0.10f + nearestOpponentDistance(m) * 0.12f
            }
        val tx = target?.let { it.x + it.vx * 0.9f + 2.2f } ?: (p1.x + dirX * 17f)
        val tz = target?.let { it.z + it.vz * 0.9f } ?: (p1.z + dirZ * 17f)
        val gx = tx.coerceIn(-PitchSpec.HALF_LENGTH + 2f, PitchSpec.HALF_LENGTH - 2f)
        val gz = tz.coerceIn(-PitchSpec.HALF_WIDTH + 1.5f, PitchSpec.HALF_WIDTH - 1.5f)
        val dist = hypot(gx - p1.x, gz - p1.z).coerceAtLeast(4f)
        val airTime = 0.62f + dist * 0.028f
        passBallToTarget(p1, gx, gz, dist / airTime * 1.06f)
        ball.vy = 9.75f * airTime
        ball.spinY = 0f
        ball.spinZ = 0f
        p1Passes++
        lastHomePasserId = 0
        assistWindowTimer = 7.5f
        gainSpecial(0.06f)
        showSkill(SkillMove.LONG_PASS)
    }

    private fun performP1Shot(p1: PlayerState, power: Float, aimZ: Float, isVolley: Boolean) {
        homeShots++
        p1Shots++
        val goalX = PitchSpec.HALF_LENGTH
        val awayGk = players[7]
        val defaultCornerZ = if (awayGk.z >= 0f) -PitchSpec.AIM_LIMIT * 0.87f else PitchSpec.AIM_LIMIT * 0.87f
        val targetZ = if (abs(aimZ) > 0.16f) (aimZ * PitchSpec.AIM_LIMIT * 1.05f).coerceIn(-PitchSpec.AIM_LIMIT, PitchSpec.AIM_LIMIT) else defaultCornerZ

        val isPerfect = power in 0.72f..0.92f
        val isOvercharged = power > 0.92f
        val isFinesse = power < 0.36f && !isVolley

        val dx = goalX - p1.x
        val dz = targetZ - p1.z
        val dist = hypot(dx, dz).coerceAtLeast(0.5f)
        val dirX = dx / dist
        val dirZ = dz / dist

        // Much punchier console-grade shot power curve!
        val baseSpeed = when {
            isPerfect -> 38.5f + power * 4.5f      // Explosive rocket!
            isVolley -> 34.0f + power * 8.0f       // Crashing volley!
            isFinesse -> 24.5f + power * 7.5f      // Crisp low placed finesse!
            isOvercharged -> 36.5f + power * 4.0f  // Massive hit, slight height risk
            else -> 25.5f + power * 13.0f
        }
        val shotSpeed = baseSpeed * profile.shootingMultiplier

        // Real 3D Magnus spin & dipping loft physics
        val loftVy = when {
            isFinesse -> 1.85f + power * 2.6f
            isPerfect -> 3.65f + (dist / 24f) * 2.2f // laser-dipping trajectory!
            isOvercharged -> 5.65f + power * 2.4f    // rises high toward crossbar
            isVolley -> 3.1f + power * 3.8f
            else -> 2.4f + power * 4.1f
        }
        // Steering stick adds genuine bending curve toward far post!
        val curlSign = if (abs(aimZ) > 0.18f) -kotlin.math.sign(aimZ) else if (targetZ > 0f) -1f else 1f
        ball.spinY = curlSign * (if (isFinesse) 11.5f else if (isPerfect) 6.5f else 3.2f)
        ball.spinZ = if (isPerfect) 7.5f else if (isVolley) 6.0f else if (isFinesse) 2.5f else 3.8f

        p1.facing = atan2(dx, dz)
        p1.kickAnim = 1.0f
        ball.ownerId = -1
        ball.pickupCooldown = 0.28f
        ball.lastTouchTeam = Team.HOME
        ball.lastTouchPlayerId = p1.id
        ball.vx = dirX * shotSpeed
        ball.vz = dirZ * shotSpeed
        ball.vy = loftVy
        ball.powerGlow = if (isPerfect || isVolley) 1.0f else (power * 0.85f).coerceIn(0.25f, 0.95f)

        // Feedback telemetry & console hit-stop / camera shake / FOV kick!
        lastShotType = when {
            isVolley -> ShotType.VOLLEY
            isPerfect -> ShotType.PERFECT
            isFinesse -> ShotType.FINESSE
            else -> ShotType.POWER
        }
        // Convert world speed (~25..46 m/s) into authentic broadcast km/h readout (~78..134 km/h)
        lastShotKmh = (shotSpeed * 2.85f).toInt().coerceIn(68, 148)
        shotFeedbackTimer = 1.55f

        val isHeavy = isPerfect || isVolley || power >= 0.65f
        if (isHeavy) {
            sound.playPowerShot()
            cameraShake = if (isPerfect) 0.72f else 0.40f
            cameraFovPunch = if (isPerfect) 2.8f else 1.5f
        } else {
            sound.playShot()
            cameraShake = 0.16f
        }
        spawnShotBurst(ball.x, ball.z, dirX, dirZ, power, isPerfect || isVolley)
        crowdExcitement = (crowdExcitement + if (isPerfect) 0.55f else 0.35f).coerceAtMost(1f)
        if (power > 0.40f || isVolley) {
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

        if (dist < 1.75f && ball.y < 1.35f && !(ball.ownerId >= 0 && players[ball.ownerId].dribbleAnim > 0.35f)) {
            if (ball.ownerId >= 0 && players[ball.ownerId].team == Team.AWAY) {
                players[ball.ownerId].stunTimer = 0.65f
                p1Tackles++
            } else if (ball.ownerId < 0) {
                p1Tackles++
            }
            ball.ownerId = p1.id
            ball.lastTouchTeam = Team.HOME
            ball.lastTouchPlayerId = p1.id
            ball.pickupCooldown = 0.20f
            gainSpecial(0.14f)
            sound.playTackle()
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
            p.fallAnim = (p.fallAnim - dt * 1.05f).coerceAtLeast(0f)
            if (p.slideAnim > 0f) {
                p.slideAnim = (p.slideAnim - dt * 1.55f).coerceAtLeast(0f)
                updateSlide(p, dt)
                continue
            }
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
                // The rival doubles up on Player 1 near its own goal.
                val helpRange = if (ball.x > 8f) 6.5f else 3.6f
                val doubling = p.team == Team.AWAY && ball.ownerId == 0 && gameMode != GameMode.TRAINING &&
                    p.id != awayPresserId && helpRange > hypot(p.x - ball.x, p.z - ball.z)
                val isPresser = (p.id == homePresserId || p.id == awayPresserId || doubling) && !teamHasBall
                val distP1 = hypot(players[0].x - ball.x, players[0].z - ball.z)
                val distSelf = hypot(p.x - ball.x, p.z - ball.z)
                val shouldChaseLoose = (ball.ownerId < 0) &&
                    ((p.team == Team.AWAY && p.id == awayPresserId) ||
                     (p.team == Team.HOME && p.id == homePresserId && distSelf < distP1 - 1.5f))

                if (isPresser || shouldChaseLoose) {
                    val chaseSpeed = (if (p.team == Team.AWAY) 8.3f * diffMul else 6.7f) *
                        (if (p.stunTimer > 0f) 0.45f else 1f)
                    movePlayerToward(p, ball.x, ball.z, chaseSpeed, dt)

                    if (ball.ownerId >= 0 && players[ball.ownerId].team != p.team && p.tackleCooldown <= 0f) {
                        val carrier = players[ball.ownerId]
                        val dCarrier = hypot(carrier.x - p.x, carrier.z - p.z)
                        // Rivals sometimes go to ground from a distance; a well-timed dribble beats them.
                        val slides = p.team == Team.AWAY && gameMode != GameMode.TRAINING && carrier.role != PlayerRole.GK &&
                            dCarrier in 1.5f..2.7f && Random.nextFloat() < dt * 0.55f * difficulty.aiReaction
                        if (slides) {
                            startSlide(p, 0f, 0f, 0f)
                            continue
                        }
                        val evasionThreshold = if (carrier.isUserControlled) 0.25f else 0.35f
                        if (dCarrier < 1.55f && carrier.dribbleAnim < evasionThreshold) {
                            p.tackleCooldown = (if (gameMode == GameMode.TRAINING) 2.2f else 0.85f / difficulty.aiReaction)
                            val dribbleResist = if (carrier.isUserControlled) (1f - (profile.dribblingLevel - 1) * 0.02f).coerceAtLeast(0.65f) else 1f
                            val stealChance = when {
                                carrier.isUserControlled -> 0.62f * difficulty.aiReaction * dribbleResist
                                p.team == Team.AWAY -> 0.30f + 0.12f * difficulty.ordinal
                                else -> 0.36f - 0.06f * difficulty.ordinal
                            }
                            if (Random.nextFloat() < stealChance) {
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
                    moveOffTheBall(p, teamHasBall, attackDir, diffMul, dt)
                }
            }
        }
    }

    /** Keeps the team shape, runs into space when attacking and marks goal-side when defending. */
    private fun moveOffTheBall(p: PlayerState, teamHasBall: Boolean, attackDir: Float, diffMul: Float, dt: Float) {
        var tx = p.homeX + ball.x * 0.46f + (if (teamHasBall) attackDir * 4.2f else -attackDir * 2.6f)
        var tz = p.homeZ + ball.z * 0.34f
        var speed = if (p.team == Team.AWAY) 6.2f * diffMul else 6.5f

        if (teamHasBall && p.role != PlayerRole.DEF_L && p.role != PlayerRole.DEF_R) {
            // Staggered forward runs, bending away from the nearest marker.
            val wave = sin(p.animPhase * 0.09f + p.id * 2.1f)
            tx += attackDir * (2.2f + wave * 2.8f)
            val marker = players.filter { it.active && it.team != p.team }.minByOrNull { hypot(it.x - p.x, it.z - p.z) }
            if (marker != null && hypot(marker.x - p.x, marker.z - p.z) < 3.4f) {
                tz += if (p.z >= marker.z) 2.6f else -2.6f
            }
            speed *= 1.08f
        } else if (!teamHasBall && ball.ownerId >= 0) {
            val threat = players.filter { it.active && it.team != p.team && it.role != PlayerRole.GK && it.id != ball.ownerId }
                .minByOrNull { hypot(it.x - tx, it.z - tz) }
            if (threat != null && hypot(threat.x - tx, threat.z - tz) < 7.5f) {
                val blend = if (p.role == PlayerRole.DEF_L || p.role == PlayerRole.DEF_R) 0.62f else 0.40f
                tx += (threat.x - attackDir * 1.5f - tx) * blend
                tz += (threat.z * 0.92f - tz) * blend
            }
        }
        movePlayerToward(
            p,
            tx.coerceIn(-PitchSpec.HALF_LENGTH + 3.5f, PitchSpec.HALF_LENGTH - 3.5f),
            tz.coerceIn(-PitchSpec.HALF_WIDTH + 1.8f, PitchSpec.HALF_WIDTH - 1.8f),
            speed, dt
        )
    }

    private fun handleAiWithBall(
        p: PlayerState,
        dt: Float,
        attackDir: Float,
        enemyGoalX: Float,
        diffMul: Float
    ) {
        if (p.team == Team.HOME && (p1CallPassRequestTimer > 0f || (gameMode == GameMode.TRAINING && p.aiDecisionTimer <= 0.1f))) {
            val p1 = players[0]
            val distToP1 = hypot(p1.x - p.x, p1.z - p.z)
            if (distToP1 in 2.2f..30f) {
                val leadT = (distToP1 / 20f).coerceIn(0.16f, 0.38f)
                passBallToTarget(p, p1.x + p1.vx * leadT, p1.z + p1.vz * leadT, (15.8f + distToP1 * 0.42f).coerceIn(16.5f, 24.5f))
                p1CallPassRequestTimer = 0f
                return
            }
        }

        val distToGoal = hypot(enemyGoalX - p.x, -p.z)
        val nearestEnemyDist = nearestOpponentDistance(p)

        // Skilled rivals sidestep a challenge instead of waiting for it.
        if (p.team == Team.AWAY && nearestEnemyDist < 2.1f && p.dribbleAnim <= 0f && p.tackleCooldown <= 0f && gameMode != GameMode.TRAINING) {
            p.tackleCooldown = 1.1f
            if (Random.nextFloat() < 0.28f + 0.17f * difficulty.ordinal) {
                p.dribbleAnim = 0.8f
                p.vz += if (p.z > 0f) -7f else 7f
            }
        }

        if (p.aiDecisionTimer <= 0f) {
            p.aiDecisionTimer = 0.24f
            val shootChance = when {
                distToGoal < 8.5f -> 0.85f
                distToGoal < 13f -> 0.42f
                distToGoal < 17.5f -> 0.12f
                else -> 0f
            }
            if (Random.nextFloat() < shootChance && (enemyGoalX - p.x) * attackDir > 1.5f) {
                val enemyGk = if (p.team == Team.HOME) players[7] else players[1]
                val spread = 1.1f - 0.7f * difficulty.aiReaction
                val cornerZ = (if (enemyGk.z >= 0f) -1f else 1f) * PitchSpec.AIM_LIMIT * 0.82f + (Random.nextFloat() - 0.5f) * 2f * spread * 2f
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
                ball.vy = 2.0f + Random.nextFloat() * 2.6f
                if (p.team == Team.HOME) homeShots++ else awayShots++
                sound.playShot()
                sound.playCrowdOoh()
                return
            }

            if (nearestEnemyDist < (if (p.team == Team.AWAY) 2.8f else 3.4f) || (p.team == Team.HOME && isP1OpenForPass(p))) {
                val targetMate = findBestAiPassTarget(p, attackDir)
                val advances = targetMate != null && (targetMate.x - p.x) * attackDir > -3f
                if (targetMate != null && laneClearance(p, targetMate) > 1.05f && (advances || nearestEnemyDist < 1.7f)) {
                    val dist = hypot(targetMate.x - p.x, targetMate.z - p.z)
                    passBallToTarget(
                        p,
                        targetMate.x + targetMate.vx * 0.25f,
                        targetMate.z + targetMate.vz * 0.25f,
                        (14.5f + dist * 0.42f).coerceIn(15f, 23f)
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
        movePlayerToward(p, enemyGoalX, (p.z + steerZ).coerceIn(-12.5f, 12.5f), if (p.team == Team.AWAY) 7.9f * diffMul else 6.9f, dt)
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
                passBallToTarget(gk, target.x, target.z, (15.5f + dist * 0.40f).coerceIn(16f, 24f))
            }
            return
        }

        val towardGoal = if (isHome) -ball.vx else ball.vx
        val shotComing = ball.ownerId < 0 && towardGoal > 9f && (if (isHome) ball.x < 4f else ball.x > -4f)
        if (!shotComing) {
            gk.shotReadTime = 0f
            gk.saveTried = false
            val limit = PitchSpec.GOAL_HALF_WIDTH - 0.7f
            val desiredZ = (ball.z * 0.36f).coerceIn(-limit, limit)
            val stepOutX = if (abs(ball.x - goalLineX) < 10f) goalLineX + attackDir * 1.3f else goalLineX
            movePlayerToward(gk, stepOutX, desiredZ, 5.0f, dt)
            gk.facing = atan2(ball.x - gk.x, ball.z - gk.z)
            return
        }

        // Quality 0..1: rivals follow the difficulty and club, our keeper stays steady.
        val quality = if (isHome) {
            0.56f - difficulty.ordinal * 0.05f
        } else {
            (0.34f + difficulty.ordinal * 0.13f + (awayClub.rating - 74) * 0.008f).coerceIn(0.25f, 0.85f)
        }
        gk.shotReadTime += dt
        val reaction = 0.30f - quality * 0.17f
        val timeToLine = ((goalLineX - ball.x) / ball.vx).coerceIn(0f, 2f)
        val arriveZ = ball.z + ball.vz * timeToLine
        if (gk.shotReadTime > reaction) {
            val limit = PitchSpec.GOAL_HALF_WIDTH + 0.2f
            movePlayerToward(gk, goalLineX, arriveZ.coerceIn(-limit, limit), 5.6f + quality * 3.4f, dt)
            if (gk.diveAnim <= 0.05f && timeToLine < 0.34f && abs(arriveZ - gk.z) > 0.75f) {
                gk.diveAnim = 1.0f
                gk.diveDir = if (arriveZ > gk.z) 1f else -1f
                sound.playSlide()
            }
        }

        val offset = hypot(ball.x - gk.x, ball.z - gk.z)
        val reach = 1.2f + if (gk.diveAnim > 0.2f) 0.95f else 0f
        if (!gk.saveTried && offset < reach && ball.y < PitchSpec.GOAL_HEIGHT) {
            gk.saveTried = true
            val speed = hypot(ball.vx, ball.vz)
            var chance = 0.74f + quality * 0.42f - (speed - 24f).coerceAtLeast(0f) * 0.013f - (offset / reach) * 0.16f
            if (!isHome && specialShotTimer > 0f) chance *= 0.35f
            if (Random.nextFloat() < chance) {
                sound.playSave()
                crowdExcitement = (crowdExcitement + 0.3f).coerceAtMost(1f)
                ball.lastTouchTeam = gk.team
                ball.lastTouchPlayerId = gk.id
                if (speed > 25f && Random.nextFloat() < 0.55f) {
                    // Too hot to hold: the rebound stays alive.
                    ball.vx = attackDir * (6f + Random.nextFloat() * 5f)
                    ball.vz = (Random.nextFloat() - 0.5f) * 16f
                    ball.vy = 3.5f + Random.nextFloat() * 2f
                    ball.pickupCooldown = 0.25f
                } else {
                    ball.ownerId = gk.id
                    ball.vx = 0f; ball.vy = 0f; ball.vz = 0f
                    gk.aiDecisionTimer = 0.65f
                }
            }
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
            val blocked = (2.3f - laneClearance(passer, mate)).coerceAtLeast(0f)
            val progress = if (forwardGain >= 0f) forwardGain * 0.62f else forwardGain * 1.15f
            val score = progress + openness * 0.85f + p1Bonus - dist * 0.08f - blocked * 4.5f
            if (score > bestScore) {
                bestScore = score
                best = mate
            }
        }
        return best
    }

    /** Distance from the pass line to the nearest opponent who could cut it out. */
    private fun laneClearance(from: PlayerState, to: PlayerState): Float {
        val dx = to.x - from.x
        val dz = to.z - from.z
        val len2 = (dx * dx + dz * dz).coerceAtLeast(0.01f)
        var clear = 9f
        for (o in players) {
            if (!o.active || o.team == from.team) continue
            val t = ((o.x - from.x) * dx + (o.z - from.z) * dz) / len2
            if (t < 0.08f || t > 1.05f) continue
            clear = min(clear, hypot(from.x + dx * t - o.x, from.z + dz * t - o.z))
        }
        return clear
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
        val blend = (dt * 11.5f).coerceAtMost(1f)
        p.vx += (desiredVx - p.vx) * blend
        p.vz += (desiredVz - p.vz) * blend
        p.x = (p.x + p.vx * dt).coerceIn(-PitchSpec.HALF_LENGTH + 0.6f, PitchSpec.HALF_LENGTH - 0.6f)
        p.z = (p.z + p.vz * dt).coerceIn(-PitchSpec.HALF_WIDTH + 0.6f, PitchSpec.HALF_WIDTH - 0.6f)

        val spd = hypot(p.vx, p.vz)
        p.speedNorm = (spd / 8.0f).coerceIn(0f, 1.18f)
        if (spd > 0.35f) {
            p.facing = lerpAngle(p.facing, atan2(p.vx, p.vz), (dt * 13f).coerceAtMost(1f))
            p.animPhase += dt * (4.4f + spd * 1.1f)
        } else {
            p.facing = lerpAngle(p.facing, atan2(ball.x - p.x, ball.z - p.z), (dt * 8f).coerceAtMost(1f))
        }
    }

    private fun resolvePlayerSeparation() {
        val minDist = PitchSpec.PLAYER_RADIUS * 1.78f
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
                    val push = (minDist - d) * 0.34f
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
            val leadDist = 0.72f + owner.speedNorm * 0.16f
            val targetX = owner.x + sin(owner.facing) * leadDist
            val targetZ = owner.z + cos(owner.facing) * leadDist
            val prevX = ball.x; val prevZ = ball.z
            val follow = (dt * 28f).coerceAtMost(1f)
            ball.x += (targetX - ball.x) * follow
            ball.z += (targetZ - ball.z) * follow
            ball.y = PitchSpec.BALL_RADIUS
            ball.vx = (ball.x - prevX) / dt
            ball.vz = (ball.z - prevZ) / dt
            ball.vy = 0f
            updateBallRoll(ball.vx, ball.vz, dt)
            return
        }

        // Real 3D gravity + Magnus curve (spinY curls laterally, spinZ dips fast!)
        ball.vy -= (19.5f + ball.spinZ * 1.15f) * dt
        val curSpeedXZ = hypot(ball.vx, ball.vz)
        if (curSpeedXZ > 6.0f && abs(ball.spinY) > 0.1f) {
            val perpX = -ball.vz / curSpeedXZ
            val perpZ = ball.vx / curSpeedXZ
            val curveAccel = ball.spinY * (curSpeedXZ * 0.048f)
            ball.vx += perpX * curveAccel * dt
            ball.vz += perpZ * curveAccel * dt
        }
        ball.spinY *= (1f - 1.25f * dt).coerceAtLeast(0f)
        ball.spinZ *= (1f - 0.95f * dt).coerceAtLeast(0f)

        ball.x += ball.vx * dt
        ball.y += ball.vy * dt
        ball.z += ball.vz * dt

        if (ball.y <= PitchSpec.BALL_RADIUS) {
            ball.y = PitchSpec.BALL_RADIUS
            ball.vy = if (ball.vy < -1.2f) -ball.vy * 0.56f else 0f
            val friction = (1f - 1.48f * dt).coerceAtLeast(0.85f)
            ball.vx *= friction; ball.vz *= friction
            ball.spinY *= 0.88f; ball.spinZ *= 0.85f
        } else {
            val airDrag = (1f - 0.21f * dt).coerceAtLeast(0.95f)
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

        if (abs(ball.x) > PitchSpec.HALF_LENGTH - 0.35f && abs(ball.x) < PitchSpec.HALF_LENGTH + 0.35f) {
            val nearPostZ = abs(abs(ball.z) - PitchSpec.GOAL_HALF_WIDTH) < 0.35f
            val nearBarY = abs(ball.y - PitchSpec.GOAL_HEIGHT) < 0.32f && abs(ball.z) <= PitchSpec.GOAL_HALF_WIDTH + 0.2f
            if ((nearPostZ && ball.y <= PitchSpec.GOAL_HEIGHT + 0.2f) || nearBarY) {
                ball.vx = -ball.vx * 0.74f
                ball.vz += (if (ball.z > 0f) 1.8f else -1.8f)
                cameraShake = 0.65f
                sound.playPostClang()
                sound.playCrowdOoh()
                spawnShotBurst(ball.x, ball.z, -kotlin.math.sign(ball.vx), 0f, 0.7f, isPerfect = true)
            }
        }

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

        val shotSpeed = hypot(ball.vx, ball.vz)
        if (checkGoals && ball.pickupCooldown <= 0f && shotSpeed > 21f) {
            // Nobody traps a hard shot; a body in the way only deflects it.
            for (p in players) {
                if (!p.active || p.team == ball.lastTouchTeam || p.role == PlayerRole.GK || ball.y > 1.7f) continue
                if (hypot(p.x - ball.x, p.z - ball.z) > 0.72f) continue
                val away = kotlin.math.sign(ball.x - p.x)
                ball.vx = away * shotSpeed * 0.30f
                ball.vz += (Random.nextFloat() - 0.5f) * shotSpeed * 0.6f
                ball.vy = 2.5f + Random.nextFloat() * 2f
                ball.pickupCooldown = 0.18f
                ball.powerGlow = 0f
                sound.playPass()
                break
            }
        } else if (checkGoals && ball.pickupCooldown <= 0f && ball.y < 1.45f) {
            var picker: PlayerState? = null
            var bestDist = 1.42f
            for (p in players) {
                if (!p.active || p.stunTimer > 0f || p.slideAnim > 0.4f) continue
                if (p.role == PlayerRole.GK && p.saveTried && shotSpeed > 12f) continue
                val d = hypot(p.x - ball.x, p.z - ball.z)
                val reach = if (p.isUserControlled) 1.38f else if (p.role == PlayerRole.GK) 1.24f else 1.06f
                if (d < reach && d < bestDist) {
                    bestDist = d
                    picker = p
                }
            }
            if (picker != null) {
                ball.ownerId = picker.id
                ball.lastTouchTeam = picker.team
                ball.lastTouchPlayerId = picker.id
                if (picker.team == Team.AWAY) {
                    lastHomePasserId = -1
                    assistWindowTimer = 0f
                }
                if (picker.role == PlayerRole.GK) {
                    picker.aiDecisionTimer = 0.50f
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
        val goalX = if (scoringTeam == Team.HOME) PitchSpec.HALF_LENGTH else -PitchSpec.HALF_LENGTH
        lastGoalHadP1Assist = false
        if (scoringTeam == Team.HOME) {
            homeScore++
            rightNetRipple = 1.25f
            lastScorerWasP1 = (ball.lastTouchPlayerId == 0)
            if (lastScorerWasP1) {
                gainSpecial(0.35f)
                p1Goals++
                if (gameMode == GameMode.TRAINING && trainingDrill == TrainingDrill.FINISHING) {
                    drillStreak++
                    val qualityBonus = if (lastShotType == ShotType.PERFECT || lastShotType == ShotType.VOLLEY) 90 else 0
                    drillScore += 150 + qualityBonus + (drillStreak - 1) * 30
                    drillSpotIdx++
                }
            } else if (lastHomePasserId == 0 && assistWindowTimer > 0f) {
                p1Assists++
                lastGoalHadP1Assist = true
                assistToastTimer = 3.2f
            }
            lastHomePasserId = -1
            assistWindowTimer = 0f
        } else {
            awayScore++
            leftNetRipple = 1.25f
            lastScorerWasP1 = false
        }
        lastScoringTeam = scoringTeam
        if (gameMode == GameMode.TIME_ATTACK) {
            matchTimeRemaining = (matchTimeRemaining + if (scoringTeam == Team.HOME) 15f else -10f).coerceAtLeast(0f)
        }
        crowdExcitement = 1.0f
        cameraShake = 0.95f
        cameraFovPunch = 3.2f
        phase = MatchPhase.GOAL_CELEBRATION
        phaseTimer = when {
            gameMode == GameMode.TRAINING && trainingDrill == TrainingDrill.FINISHING -> 0.85f
            gameMode == GameMode.TRAINING -> 1.35f
            else -> 2.4f
        }
        ball.ownerId = -1
        ball.vx *= 0.22f; ball.vz *= 0.22f
        ball.powerGlow = 0f
        spawnGoalConfetti(goalX)
        sound.playNetSwish()
        sound.playWhistle()
        if (scoringTeam == Team.HOME || gameMode == GameMode.TRAINING) sound.playGoalRoar() else sound.playCrowdOoh()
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

        val liveTrainingXp = if (trainingDrill == TrainingDrill.FREE) {
            p1Goals * 35 + p1Passes * 6 + p1Dribbles * 10
        } else {
            (drillScore / 5).coerceAtLeast(10)
        }

        return HudUiState(
            gameMode = gameMode,
            trainingDrill = trainingDrill,
            drillScore = drillScore,
            drillStreak = drillStreak,
            drillTimeRemaining = drillTimeRemaining.toInt(),
            drillPrompt = drillPrompt,
            awayClub = awayClub,
            homeScore = homeScore,
            awayScore = awayScore,
            remainingSeconds = matchTimeRemaining.toInt(),
            phase = phase,
            lastScoringTeam = lastScoringTeam,
            lastScorerWasP1 = lastScorerWasP1,
            lastGoalHadP1Assist = lastGoalHadP1Assist,
            p1Stamina = p1.stamina,
            p1HasBall = (ball.ownerId == p1.id),
            homeHasBall = (ball.ownerId >= 0 && players[ball.ownerId].team == Team.HOME),
            shotCharge = shotCharge,
            shotSweetSpot = shotSweetSpot,
            lastShotKmh = lastShotKmh,
            lastShotType = lastShotType,
            shotFeedbackTimer = shotFeedbackTimer,
            p1CallPassActive = p1CallPassPulse > 0.05f,
            assistToastActive = assistToastTimer > 0.05f,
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
            p1Assists = p1Assists,
            p1Passes = p1Passes,
            p1Dribbles = p1Dribbles,
            p1Tackles = p1Tackles,
            liveMatchRating = computeLiveMatchRating(),
            trainingXpEarned = liveTrainingXp,
            homePossessionPct = homePossPct,
            special = special,
            turboActive = turboTimer > 0f,
            skillLabel = if (skillTimer > 0f) skillLabel else "",
            inGoldenGoal = inGoldenGoal,
            penalty = if (gameMode == GameMode.PENALTIES) shootout.hud() else null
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
            PlayerAppearance(0.45f, 0.28f, 0.19f, 0.08f, 0.08f, 0.09f, 0.62f, 3),
            PlayerAppearance(0.90f, 0.72f, 0.56f, 0.48f, 0.32f, 0.18f, 1.04f, 4),
            PlayerAppearance(0.84f, 0.64f, 0.48f, 0.24f, 0.16f, 0.11f, 1.02f, 7),
            PlayerAppearance(0.91f, 0.73f, 0.58f, 0.16f, 0.13f, 0.11f, 1.06f, 8),
            PlayerAppearance(0.76f, 0.54f, 0.38f, 0.12f, 0.10f, 0.09f, 1.04f, 11)
        )
        val awayApps = listOf(
            PlayerAppearance(0.92f, 0.75f, 0.60f, 0.44f, 0.29f, 0.16f, 1.05f, 1),
            PlayerAppearance(0.46f, 0.29f, 0.20f, 0.09f, 0.08f, 0.09f, 0.62f, 2),
            PlayerAppearance(0.42f, 0.26f, 0.18f, 0.08f, 0.08f, 0.08f, 0.62f, 5),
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
