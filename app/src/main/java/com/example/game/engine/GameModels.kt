package com.example.game.engine

enum class Team { HOME, AWAY }

enum class PlayerRole {
    GK,
    DEF_L,
    DEF_R,
    MID_L,
    MID_C,
    MID_R,
    ATK
}

enum class Difficulty(val labelRes: Int, val aiSpeedMul: Float, val aiReaction: Float) {
    CASUAL(com.example.R.string.diff_casual, 0.84f, 0.65f),
    PRO(com.example.R.string.diff_pro, 0.96f, 0.85f),
    LEGEND(com.example.R.string.diff_legend, 1.08f, 1.0f)
}

enum class CameraMode { BROADCAST, DYNAMIC }

enum class MatchPhase { KICKOFF, PLAYING, GOAL_CELEBRATION, PAUSED, FULL_TIME }

data class PlayerAppearance(
    val skinR: Float,
    val skinG: Float,
    val skinB: Float,
    val hairR: Float,
    val hairG: Float,
    val hairB: Float,
    val hairVolume: Float,
    val number: Int,
    val hairStyle: HairStyle = HairStyle.CLASSIC,
    val kitR: Float = 0.52f,
    val kitG: Float = 0.66f,
    val kitB: Float = 0.86f,
    val kitAccentR: Float = 0.11f,
    val kitAccentG: Float = 0.13f,
    val kitAccentB: Float = 0.17f,
    val shortsR: Float = 0.11f,
    val shortsG: Float = 0.13f,
    val shortsB: Float = 0.17f,
    val kitPattern: Int = 1,
    val bootR: Float = 0.14f,
    val bootG: Float = 0.85f,
    val bootB: Float = 0.28f
)

class PlayerState(
    val id: Int,
    val team: Team,
    val role: PlayerRole,
    val isUserControlled: Boolean,
    val homeX: Float,
    val homeZ: Float,
    var appearance: PlayerAppearance
) {
    var x: Float = homeX
    var y: Float = 0f
    var z: Float = homeZ
    var vx: Float = 0f
    var vz: Float = 0f
    var facing: Float = if (team == Team.HOME) (Math.PI / 2.0).toFloat() else (-Math.PI / 2.0).toFloat()
    var speedNorm: Float = 0f
    var animPhase: Float = id * 0.9f
    var kickAnim: Float = 0f
    var dribbleAnim: Float = 0f
    var tackleCooldown: Float = 0f
    var stunTimer: Float = 0f
    var diveDir: Float = 0f
    var diveAnim: Float = 0f
    var celebrateAnim: Float = 0f
    var stamina: Float = 1f
    var aiDecisionTimer: Float = 0f
}

class BallState {
    var x: Float = 0f
    var y: Float = 0.28f
    var z: Float = 0f
    var vx: Float = 0f
    var vy: Float = 0f
    var vz: Float = 0f
    var ownerId: Int = -1
    var lastTouchTeam: Team = Team.HOME
    var lastTouchPlayerId: Int = 0
    var pickupCooldown: Float = 0f
    var rollYaw: Float = 0f
    var rollPitch: Float = 0f
}

/**
 * Lock-free input state written from Compose touch handlers and read by the 60Hz GL simulation loop.
 */
class PlayerInputState {
    @Volatile var moveX: Float = 0f
    @Volatile var moveZ: Float = 0f
    @Volatile var isSprinting: Boolean = false
    @Volatile var isChargingShot: Boolean = false
    @Volatile var passPressed: Boolean = false
    @Volatile var shootReleased: Boolean = false
    @Volatile var shootPowerQueued: Float = 0f
    @Volatile var dribblePressed: Boolean = false
}

data class MinimapDot(
    val normX: Float, // 0..1 across pitch length
    val normZ: Float, // 0..1 across pitch width
    val team: Team,
    val isGk: Boolean,
    val isP1: Boolean
)

data class HudUiState(
    val homeScore: Int = 0,
    val awayScore: Int = 0,
    val remainingSeconds: Int = 180,
    val phase: MatchPhase = MatchPhase.KICKOFF,
    val lastScoringTeam: Team? = null,
    val p1Stamina: Float = 1f,
    val p1HasBall: Boolean = false,
    val homeHasBall: Boolean = true,
    val shotCharge: Float = 0f,
    val p1CallPassActive: Boolean = false,
    val p1ScreenX: Float = 0.45f,
    val p1ScreenY: Float = 0.72f,
    val p1FootScreenY: Float = 0.80f,
    val p1Visible: Boolean = true,
    val minimapPlayers: List<MinimapDot> = emptyList(),
    val ballNormX: Float = 0.5f,
    val ballNormZ: Float = 0.5f,
    val difficulty: Difficulty = Difficulty.PRO,
    val cameraMode: CameraMode = CameraMode.BROADCAST,
    val soundEnabled: Boolean = true,
    val showRuleHint: Boolean = true,
    val homeShots: Int = 0,
    val awayShots: Int = 0,
    val p1Passes: Int = 0,
    val p1Dribbles: Int = 0,
    val homePossessionPct: Int = 50,
    val p1Goals: Int = 0,
    val p1Assists: Int = 0,
    val feedbackText: String = "",
    val fps: Int = 0,
    val frameMs: Float = 0f,
    val showFps: Boolean = true
)

object PitchSpec {
    const val HALF_LENGTH = 24.0f
    const val HALF_WIDTH = 15.0f
    const val GOAL_HALF_WIDTH = 2.85f
    const val GOAL_HEIGHT = 2.35f
    const val GOAL_DEPTH = 1.9f
    const val BALL_RADIUS = 0.28f
    const val PLAYER_RADIUS = 0.62f
    const val MATCH_DURATION_SECONDS = 180 // 3 minutes of high-energy 7v7 action
}
