package com.example.game.engine

import com.example.R

enum class Team { HOME, AWAY }

enum class AppScreen {
    MENU,
    CUSTOMIZE,
    EVOLUTION,
    QUICK_MATCH_SETUP,
    CHAMPIONSHIP_BRACKET,
    PLAYING
}

enum class GameMode {
    TRAINING,
    QUICK_MATCH,
    CHAMPIONSHIP
}

enum class PlayerPosition(val code: String, val homeX: Float, val homeZ: Float) {
    ATK("ATK", -2.6f, 5.2f),
    MEI("MEI", -5.8f, 1.0f),
    DEF("DEF", -12.5f, 3.8f)
}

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
    CASUAL(R.string.diff_casual, 0.84f, 0.65f),
    PRO(R.string.diff_pro, 0.96f, 0.85f),
    LEGEND(R.string.diff_legend, 1.08f, 1.0f)
}

enum class CameraMode { BROADCAST, DYNAMIC }

enum class MatchPhase { MENU_PREVIEW, CUSTOMIZE_SHOWCASE, KICKOFF, PLAYING, GOAL_CELEBRATION, PAUSED, FULL_TIME }

/** Preset appearance & kit palettes for Player Customizer */
object AppearancePresets {
    val skinTones = listOf(
        Triple(0.95f, 0.80f, 0.67f), // Claro
        Triple(0.91f, 0.72f, 0.56f), // Bege
        Triple(0.82f, 0.60f, 0.43f), // Moreno claro
        Triple(0.68f, 0.45f, 0.30f), // Moreno
        Triple(0.49f, 0.31f, 0.20f), // Pardo escuro
        Triple(0.32f, 0.20f, 0.14f)  // Negro
    )

    val hairColors = listOf(
        Triple(0.10f, 0.09f, 0.10f), // Preto
        Triple(0.35f, 0.22f, 0.12f), // Castanho
        Triple(0.84f, 0.68f, 0.28f), // Loiro
        Triple(0.72f, 0.25f, 0.12f), // Ruivo
        Triple(0.88f, 0.90f, 0.94f), // Platinado
        Triple(0.16f, 0.58f, 0.96f)  // Azul Neon
    )

    val hairStyleVolumes = listOf(
        0.93f to "Curto",
        1.04f to "Clássico",
        1.14f to "Topete",
        1.24f to "Volumoso"
    )

    val bootColors = listOf(
        Triple(0.16f, 0.88f, 0.30f), // Verde Limão
        Triple(0.96f, 0.76f, 0.14f), // Dourada
        Triple(0.16f, 0.62f, 0.98f), // Azul Elétrico
        Triple(0.90f, 0.18f, 0.24f), // Vermelha
        Triple(0.95f, 0.96f, 0.98f), // Branca
        Triple(0.13f, 0.14f, 0.17f)  // Preta
    )

    data class KitPalette(
        val name: String,
        val primaryR: Float, val primaryG: Float, val primaryB: Float,
        val accentR: Float, val accentG: Float, val accentB: Float,
        val shortsR: Float, val shortsG: Float, val shortsB: Float
    )

    val homeKits = listOf(
        KitPalette("Celeste Arena", 0.52f, 0.66f, 0.86f, 0.11f, 0.13f, 0.17f, 0.11f, 0.13f, 0.17f),
        KitPalette("Alvinegro", 0.94f, 0.95f, 0.97f, 0.10f, 0.11f, 0.14f, 0.10f, 0.11f, 0.14f),
        KitPalette("Azul Real", 0.14f, 0.40f, 0.84f, 0.95f, 0.97f, 1.00f, 0.94f, 0.96f, 0.98f),
        KitPalette("Ouro Negro", 0.95f, 0.74f, 0.14f, 0.12f, 0.13f, 0.16f, 0.12f, 0.13f, 0.16f)
    )
}

data class ClubInfo(
    val id: Int,
    val code: String,
    val name: String,
    val jerseyR: Float, val jerseyG: Float, val jerseyB: Float,
    val accentR: Float, val accentG: Float, val accentB: Float,
    val shortsR: Float, val shortsG: Float, val shortsB: Float,
    val rating: Int
)

object ClubCatalog {
    val rivals = listOf(
        ClubInfo(0, "RUB", "Rubro FC", 0.80f, 0.14f, 0.19f, 0.96f, 0.97f, 0.98f, 0.72f, 0.13f, 0.18f, 76),
        ClubInfo(1, "ESM", "Esmeralda SC", 0.14f, 0.62f, 0.30f, 0.95f, 0.97f, 0.95f, 0.94f, 0.96f, 0.95f, 78),
        ClubInfo(2, "DOU", "Dourado FC", 0.94f, 0.68f, 0.12f, 0.14f, 0.15f, 0.18f, 0.15f, 0.16f, 0.20f, 80),
        ClubInfo(3, "VIO", "Violetta Club", 0.48f, 0.22f, 0.76f, 0.96f, 0.82f, 0.22f, 0.28f, 0.14f, 0.48f, 82),
        ClubInfo(4, "TUR", "Turquesa United", 0.10f, 0.64f, 0.72f, 0.10f, 0.14f, 0.19f, 0.12f, 0.18f, 0.24f, 84),
        ClubInfo(5, "FUR", "Fúria Negra", 0.15f, 0.16f, 0.20f, 0.94f, 0.24f, 0.22f, 0.12f, 0.13f, 0.16f, 86),
        ClubInfo(6, "COR", "Coroa Real", 0.92f, 0.93f, 0.96f, 0.88f, 0.66f, 0.12f, 0.90f, 0.92f, 0.95f, 88)
    )
}

/** Persistent user player profile: identity, appearance, RPG attributes, career stats, & cup state. */
data class PlayerProfile(
    val name: String = "CRAQUE 10",
    val jerseyNumber: Int = 10,
    val position: PlayerPosition = PlayerPosition.ATK,
    val skinToneIdx: Int = 1,
    val hairColorIdx: Int = 0,
    val hairStyleIdx: Int = 2,
    val bootColorIdx: Int = 0,
    val homeKitIdx: Int = 0,
    val level: Int = 1,
    val xp: Int = 0,
    val skillPoints: Int = 3,
    val paceLevel: Int = 1,
    val shootingLevel: Int = 1,
    val dribblingLevel: Int = 1,
    val passingLevel: Int = 1,
    val staminaLevel: Int = 1,
    val careerGoals: Int = 0,
    val careerPasses: Int = 0,
    val careerDribbles: Int = 0,
    val matchesPlayed: Int = 0,
    val trophiesWon: Int = 0,
    // Active Championship state (0 = QF, 1 = SF, 2 = Final, 3 = Champion, -1 = Eliminated)
    val cupStage: Int = 0,
    val cupRivalIds: List<Int> = listOf(0, 2, 5),
    val cupHistoryScores: List<String> = emptyList()
) {
    val xpForNextLevel: Int get() = 120 + (level - 1) * 55

    fun statRating(attrLevel: Int): Int = (62 + (attrLevel - 1) * 2).coerceAtMost(99)

    val paceRating: Int get() = statRating(paceLevel)
    val shootingRating: Int get() = statRating(shootingLevel)
    val dribblingRating: Int get() = statRating(dribblingLevel)
    val passingRating: Int get() = statRating(passingLevel)
    val staminaRating: Int get() = statRating(staminaLevel)

    val overallRating: Int
        get() = ((paceRating + shootingRating + dribblingRating + passingRating + staminaRating) / 5f).toInt()

    // Gameplay physics multipliers derived directly from RPG attributes!
    val paceMultiplier: Float get() = 1.0f + (paceLevel - 1) * 0.022f
    val shootingMultiplier: Float get() = 1.0f + (shootingLevel - 1) * 0.024f
    val dribblingMultiplier: Float get() = 1.0f + (dribblingLevel - 1) * 0.025f
    val passingMultiplier: Float get() = 1.0f + (passingLevel - 1) * 0.022f
    val staminaDrainMultiplier: Float get() = (1.0f - (staminaLevel - 1) * 0.03f).coerceAtLeast(0.45f)

    fun toPlayerAppearance(): PlayerAppearance {
        val skin = AppearancePresets.skinTones[skinToneIdx.coerceIn(0, AppearancePresets.skinTones.lastIndex)]
        val hair = AppearancePresets.hairColors[hairColorIdx.coerceIn(0, AppearancePresets.hairColors.lastIndex)]
        val vol = AppearancePresets.hairStyleVolumes[hairStyleIdx.coerceIn(0, AppearancePresets.hairStyleVolumes.lastIndex)].first
        val boot = AppearancePresets.bootColors[bootColorIdx.coerceIn(0, AppearancePresets.bootColors.lastIndex)]
        return PlayerAppearance(
            skinR = skin.first, skinG = skin.second, skinB = skin.third,
            hairR = hair.first, hairG = hair.second, hairB = hair.third,
            hairVolume = vol,
            number = jerseyNumber,
            bootR = boot.first, bootG = boot.second, bootB = boot.third
        )
    }
}

data class MatchRewardSummary(
    val xpGained: Int = 0,
    val levelsGained: Int = 0,
    val pointsGained: Int = 0,
    val p1Goals: Int = 0,
    val wonCupTrophy: Boolean = false
)

data class PlayerAppearance(
    val skinR: Float,
    val skinG: Float,
    val skinB: Float,
    val hairR: Float,
    val hairG: Float,
    val hairB: Float,
    val hairVolume: Float,
    val number: Int,
    val bootR: Float = 0.14f,
    val bootG: Float = 0.16f,
    val bootB: Float = 0.20f
)

class PlayerState(
    val id: Int,
    val team: Team,
    val role: PlayerRole,
    val isUserControlled: Boolean,
    var homeX: Float,
    var homeZ: Float,
    var appearance: PlayerAppearance
) {
    var active: Boolean = true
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
    val normX: Float,
    val normZ: Float,
    val team: Team,
    val isGk: Boolean,
    val isP1: Boolean
)

data class HudUiState(
    val gameMode: GameMode = GameMode.QUICK_MATCH,
    val awayClub: ClubInfo = ClubCatalog.rivals[0],
    val homeScore: Int = 0,
    val awayScore: Int = 0,
    val remainingSeconds: Int = 180,
    val phase: MatchPhase = MatchPhase.MENU_PREVIEW,
    val lastScoringTeam: Team? = null,
    val lastScorerWasP1: Boolean = false,
    val p1Stamina: Float = 1f,
    val p1HasBall: Boolean = false,
    val homeHasBall: Boolean = true,
    val shotCharge: Float = 0f,
    val p1CallPassActive: Boolean = false,
    val crowdChantActive: Boolean = false,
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
    val p1Goals: Int = 0,
    val p1Passes: Int = 0,
    val p1Dribbles: Int = 0,
    val trainingXpEarned: Int = 0,
    val homePossessionPct: Int = 50
)

object PitchSpec {
    const val HALF_LENGTH = 24.0f
    const val HALF_WIDTH = 15.0f
    const val GOAL_HALF_WIDTH = 2.85f
    const val GOAL_HEIGHT = 2.35f
    const val GOAL_DEPTH = 1.9f
    const val BALL_RADIUS = 0.28f
    const val PLAYER_RADIUS = 0.62f
    const val MATCH_DURATION_SECONDS = 150 // 2m30s crisp, exciting matches
}
