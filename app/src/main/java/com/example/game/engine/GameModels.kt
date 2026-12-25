package com.example.game.engine

import com.example.R

enum class Team { HOME, AWAY }

enum class AppScreen {
    MENU,
    TRAINING_HUB,
    CUSTOMIZE,
    EVOLUTION,
    TRANSFERS,
    LEAGUE,
    QUICK_MATCH_SETUP,
    CHAMPIONSHIP_BRACKET,
    PLAYING
}

enum class GameMode {
    TRAINING,
    QUICK_MATCH,
    CHAMPIONSHIP,
    LEAGUE,
    TIME_ATTACK,
    PENALTIES;

    /** Leaving one of these early counts as a defeat. */
    val isOfficial: Boolean get() = this == CHAMPIONSHIP || this == LEAGUE
}

enum class TrainingDrill(
    val title: String,
    val subtitle: String,
    val focusTag: String,
    val durationSeconds: Int
) {
    FINISHING(
        title = "FINALIZAÇÃO",
        subtitle = "Acerte gols rápidos com chutes fortes, colocados e voleios",
        focusTag = "CHUTE",
        durationSeconds = 60
    ),
    PASSING(
        title = "TOQUES & PASSES",
        subtitle = "Conecte passes precisos no alvo iluminado e monte combos",
        focusTag = "PASSE",
        durationSeconds = 60
    ),
    DRIBBLING(
        title = "CONDUÇÃO DE BOLA",
        subtitle = "Conduza e drible passando pelos portais brilhantes sem perder a bola",
        focusTag = "DRIBLE",
        durationSeconds = 60
    ),
    FREE(
        title = "TREINO LIVRE",
        subtitle = "Arena aberta para testar dribles, chutes e jogadas sem tempo",
        focusTag = "LIVRE",
        durationSeconds = 0
    )
}

enum class TournamentType(
    val id: Int,
    val title: String,
    val subtitle: String,
    val rounds: Int,
    val minOvrHint: Int,
    val bonusXp: Int,
    val bonusSkillPoints: Int
) {
    REGIONAL_CUP(
        id = 0,
        title = "COPA SOCIETY REGIONAL",
        subtitle = "Mata-mata 3 fases • Ideal para começar a carreira",
        rounds = 3,
        minOvrHint = 62,
        bonusXp = 260,
        bonusSkillPoints = 2
    ),
    NATIONAL_LEAGUE(
        id = 1,
        title = "LIGA NACIONAL 7v7",
        subtitle = "Torneio nacional de alto ritmo • 3 fases decisivas",
        rounds = 3,
        minOvrHint = 70,
        bonusXp = 420,
        bonusSkillPoints = 3
    ),
    CHAMPIONS_SUPERCUP(
        id = 2,
        title = "SUPERCOPA DOS CAMPEÕES",
        subtitle = "Os gigantes do society • Prêmio máximo de prestígio",
        rounds = 3,
        minOvrHint = 76,
        bonusXp = 620,
        bonusSkillPoints = 4
    )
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
        Triple(0.13f, 0.09f, 0.07f), // Castanho Escuro
        Triple(0.35f, 0.22f, 0.12f), // Castanho
        Triple(0.84f, 0.68f, 0.28f), // Loiro
        Triple(0.72f, 0.25f, 0.12f), // Ruivo
        Triple(0.88f, 0.90f, 0.94f), // Platinado
        Triple(0.16f, 0.58f, 0.96f)  // Azul Neon
    )

    val hairStyleVolumes = listOf(
        0.94f to "Curto",
        1.02f to "Clássico",
        1.10f to "Topete",
        1.20f to "Volumoso"
    )

    val bootColors = listOf(
        Triple(0.13f, 0.14f, 0.16f), // Clássica Preta & Branca
        Triple(0.16f, 0.88f, 0.30f), // Verde Limão
        Triple(0.96f, 0.76f, 0.14f), // Dourada
        Triple(0.16f, 0.62f, 0.98f), // Azul Elétrico
        Triple(0.90f, 0.18f, 0.24f), // Vermelha
        Triple(0.95f, 0.96f, 0.98f)  // Branca
    )

    data class KitPalette(
        val name: String,
        val primaryR: Float, val primaryG: Float, val primaryB: Float,
        val accentR: Float, val accentG: Float, val accentB: Float,
        val shortsR: Float, val shortsG: Float, val shortsB: Float,
        val shortsTrimR: Float = 0.82f, val shortsTrimG: Float = 0.14f, val shortsTrimB: Float = 0.16f,
        val socksR: Float = 0.10f, val socksG: Float = 0.11f, val socksB: Float = 0.13f
    )

    val homeKits = listOf(
        KitPalette(
            name = "Clássico Arena",
            primaryR = 0.56f, primaryG = 0.59f, primaryB = 0.84f,
            accentR = 0.10f, accentG = 0.11f, accentB = 0.13f,
            shortsR = 0.09f, shortsG = 0.10f, shortsB = 0.12f,
            shortsTrimR = 0.84f, shortsTrimG = 0.14f, shortsTrimB = 0.16f,
            socksR = 0.09f, socksG = 0.10f, socksB = 0.12f
        ),
        KitPalette(
            name = "Alvinegro",
            primaryR = 0.94f, primaryG = 0.95f, primaryB = 0.97f,
            accentR = 0.10f, accentG = 0.11f, accentB = 0.14f,
            shortsR = 0.10f, shortsG = 0.11f, shortsB = 0.14f,
            shortsTrimR = 0.94f, shortsTrimG = 0.95f, shortsTrimB = 0.97f,
            socksR = 0.10f, socksG = 0.11f, socksB = 0.14f
        ),
        KitPalette(
            name = "Azul Real",
            primaryR = 0.14f, primaryG = 0.40f, primaryB = 0.84f,
            accentR = 0.95f, accentG = 0.97f, accentB = 1.00f,
            shortsR = 0.94f, shortsG = 0.96f, shortsB = 0.98f,
            shortsTrimR = 0.14f, shortsTrimG = 0.40f, shortsTrimB = 0.84f,
            socksR = 0.14f, socksG = 0.40f, socksB = 0.84f
        ),
        KitPalette(
            name = "Ouro Negro",
            primaryR = 0.95f, primaryG = 0.74f, primaryB = 0.14f,
            accentR = 0.12f, accentG = 0.13f, accentB = 0.16f,
            shortsR = 0.12f, shortsG = 0.13f, shortsB = 0.16f,
            shortsTrimR = 0.95f, shortsTrimG = 0.74f, shortsTrimB = 0.14f,
            socksR = 0.12f, socksG = 0.13f, socksB = 0.16f
        )
    )
}

data class ClubInfo(
    val id: Int,
    val code: String,
    val name: String,
    val jerseyR: Float, val jerseyG: Float, val jerseyB: Float,
    val accentR: Float, val accentG: Float, val accentB: Float,
    val shortsR: Float, val shortsG: Float, val shortsB: Float,
    val rating: Int,
    val prestigeStars: Int = 2,
    val divisionName: String = "Série Regional",
    val xpBonusPct: Int = 0,
    val minPlayerOvr: Int = 62,
    val minCareerGoals: Int = 0,
    val minTrophies: Int = 0,
    val scoutPitch: String = "Queremos você liderando o nosso time!"
) {
    fun toKitPalette(): AppearancePresets.KitPalette = AppearancePresets.KitPalette(
        name = name,
        primaryR = jerseyR, primaryG = jerseyG, primaryB = jerseyB,
        accentR = accentR, accentG = accentG, accentB = accentB,
        shortsR = shortsR, shortsG = shortsG, shortsB = shortsB,
        shortsTrimR = accentR, shortsTrimG = accentG, shortsTrimB = accentB,
        // White shorts go with shirt-colored socks, as most real kits do.
        socksR = if (shortsR + shortsG + shortsB > 2.4f) jerseyR else shortsR,
        socksG = if (shortsR + shortsG + shortsB > 2.4f) jerseyG else shortsG,
        socksB = if (shortsR + shortsG + shortsB > 2.4f) jerseyB else shortsB
    )
}

object ClubCatalog {
    val starterClub = ClubInfo(
        id = -1,
        code = "ATL",
        name = "Atlético Society",
        jerseyR = 0.56f, jerseyG = 0.59f, jerseyB = 0.84f,
        accentR = 0.10f, accentG = 0.11f, accentB = 0.13f,
        shortsR = 0.09f, shortsG = 0.10f, shortsB = 0.12f,
        rating = 68,
        prestigeStars = 1,
        divisionName = "Clube de Base",
        xpBonusPct = 0,
        minPlayerOvr = 60,
        scoutPitch = "Seu clube formador na Arena Society 7v7."
    )

    val rivals = listOf(
        ClubInfo(
            id = 0, code = "RUB", name = "Rubro FC",
            jerseyR = 0.80f, jerseyG = 0.14f, jerseyB = 0.19f,
            accentR = 0.66f, accentG = 0.10f, accentB = 0.14f,
            shortsR = 0.93f, shortsG = 0.94f, shortsB = 0.95f,
            rating = 74, prestigeStars = 2, divisionName = "Liga Regional",
            xpBonusPct = 15, minPlayerOvr = 65, minCareerGoals = 2,
            scoutPitch = "Seu faro de gol chamou nossa atenção! Venha ser titular no Rubro FC."
        ),
        ClubInfo(
            id = 1, code = "ESM", name = "Esmeralda SC",
            jerseyR = 0.14f, jerseyG = 0.62f, jerseyB = 0.30f,
            accentR = 0.95f, accentG = 0.97f, accentB = 0.95f,
            shortsR = 0.94f, shortsG = 0.96f, shortsB = 0.95f,
            rating = 77, prestigeStars = 3, divisionName = "Liga Regional",
            xpBonusPct = 20, minPlayerOvr = 68, minCareerGoals = 3,
            scoutPitch = "Nosso técnico adorou sua visão de jogo. Assine com o Esmeralda SC!"
        ),
        ClubInfo(
            id = 2, code = "DOU", name = "Dourado FC",
            jerseyR = 0.94f, jerseyG = 0.68f, jerseyB = 0.12f,
            accentR = 0.14f, accentG = 0.15f, accentB = 0.18f,
            shortsR = 0.15f, shortsG = 0.16f, shortsB = 0.20f,
            rating = 80, prestigeStars = 3, divisionName = "Série Nacional",
            xpBonusPct = 25, minPlayerOvr = 71, minCareerGoals = 5,
            scoutPitch = "Proposta oficial! Queremos você como camisa de destaque na Série Nacional."
        ),
        ClubInfo(
            id = 3, code = "VIO", name = "Violetta Club",
            jerseyR = 0.48f, jerseyG = 0.22f, jerseyB = 0.76f,
            accentR = 0.96f, accentG = 0.82f, accentB = 0.22f,
            shortsR = 0.28f, shortsG = 0.14f, shortsB = 0.48f,
            rating = 83, prestigeStars = 4, divisionName = "Série Nacional",
            xpBonusPct = 35, minPlayerOvr = 74, minCareerGoals = 8,
            scoutPitch = "Suas notas altas impressionaram nossos olheiros. Projeto de título garantido!"
        ),
        ClubInfo(
            id = 4, code = "TUR", name = "Turquesa United",
            jerseyR = 0.10f, jerseyG = 0.64f, jerseyB = 0.72f,
            accentR = 0.10f, accentG = 0.14f, accentB = 0.19f,
            shortsR = 0.12f, shortsG = 0.18f, shortsB = 0.24f,
            rating = 85, prestigeStars = 4, divisionName = "Elite Continental",
            xpBonusPct = 40, minPlayerOvr = 77, minCareerGoals = 10, minTrophies = 1,
            scoutPitch = "Clube de elite procurando um craque decisivo para levantar a Supercopa!"
        ),
        ClubInfo(
            id = 5, code = "FUR", name = "Fúria Negra",
            jerseyR = 0.15f, jerseyG = 0.16f, jerseyB = 0.20f,
            accentR = 0.94f, accentG = 0.24f, accentB = 0.22f,
            shortsR = 0.12f, shortsG = 0.13f, shortsB = 0.16f,
            rating = 88, prestigeStars = 5, divisionName = "Elite Continental",
            xpBonusPct = 50, minPlayerOvr = 80, minCareerGoals = 14, minTrophies = 1,
            scoutPitch = "Contrato milionário de superestrela! Venha fazer história na Fúria Negra."
        ),
        ClubInfo(
            id = 6, code = "COR", name = "Coroa Real",
            jerseyR = 0.92f, jerseyG = 0.93f, jerseyB = 0.96f,
            accentR = 0.88f, accentG = 0.66f, accentB = 0.12f,
            shortsR = 0.90f, shortsG = 0.92f, shortsB = 0.95f,
            rating = 91, prestigeStars = 5, divisionName = "Gigante Mundial",
            xpBonusPct = 60, minPlayerOvr = 84, minCareerGoals = 18, minTrophies = 2,
            scoutPitch = "O maior clube do society quer contratar você como o melhor jogador do mundo!"
        )
    )

    val allClubs: List<ClubInfo> = listOf(starterClub) + rivals

    fun findClub(id: Int): ClubInfo = allClubs.firstOrNull { it.id == id } ?: starterClub

    fun availableOpponentsFor(currentClubId: Int): List<ClubInfo> =
        allClubs.filter { it.id != currentClubId }.sortedBy { it.rating }
}

/** Persistent user player profile: identity, appearance, RPG attributes, career stats, club & cup state. */
data class PlayerProfile(
    val name: String = "CRAQUE 10",
    val jerseyNumber: Int = 10,
    val position: PlayerPosition = PlayerPosition.ATK,
    val skinToneIdx: Int = 1,
    val hairColorIdx: Int = 0,
    val hairStyleIdx: Int = 1,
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
    val careerAssists: Int = 0,
    val careerPasses: Int = 0,
    val careerDribbles: Int = 0,
    val careerMotm: Int = 0,
    val matchesPlayed: Int = 0,
    val ratingSumTenths: Int = 0,
    val ratedMatches: Int = 0,
    val trophiesWon: Int = 0,
    // Career Club & Transfers
    val currentClubId: Int = -1,
    val pendingOfferClubIds: List<Int> = emptyList(),
    val dismissedOfferClubIds: List<Int> = emptyList(),
    // Training best scores
    val bestFinishingScore: Int = 0,
    val bestPassingScore: Int = 0,
    val bestDribblingScore: Int = 0,
    // Active Championship state (0 = QF, 1 = SF, 2 = Final, 3 = Champion, -1 = Eliminated)
    val activeTournamentId: Int = 0,
    val cupStage: Int = 0,
    val cupRivalIds: List<Int> = listOf(0, 2, 5),
    val cupHistoryScores: List<String> = emptyList(),
    // League season and records of the extra modes
    val leagueData: String = "",
    val leagueTitles: Int = 0,
    val bestTimeAttack: Int = 0,
    val shootoutsWon: Int = 0,
    // Audio preferences
    val soundOn: Boolean = true,
    val musicOn: Boolean = true
) {
    val league: LeagueSeason by lazy { LeagueSeason.decode(leagueData) }

    val xpForNextLevel: Int get() = 120 + (level - 1) * 55

    fun statRating(attrLevel: Int): Int = (62 + (attrLevel - 1) * 2).coerceAtMost(99)

    val paceRating: Int get() = statRating(paceLevel)
    val shootingRating: Int get() = statRating(shootingLevel)
    val dribblingRating: Int get() = statRating(dribblingLevel)
    val passingRating: Int get() = statRating(passingLevel)
    val staminaRating: Int get() = statRating(staminaLevel)

    val overallRating: Int
        get() = ((paceRating + shootingRating + dribblingRating + passingRating + staminaRating) / 5f).toInt()

    val currentClub: ClubInfo get() = ClubCatalog.findClub(currentClubId)

    val activeTournament: TournamentType
        get() = TournamentType.entries.firstOrNull { it.id == activeTournamentId } ?: TournamentType.REGIONAL_CUP

    val averageRating: Float
        get() = if (ratedMatches > 0) (ratingSumTenths / 10f) / ratedMatches else 0f

    // Gameplay physics multipliers derived directly from RPG attributes!
    val paceMultiplier: Float get() = 1.0f + (paceLevel - 1) * 0.022f
    val shootingMultiplier: Float get() = 1.0f + (shootingLevel - 1) * 0.024f
    val dribblingMultiplier: Float get() = 1.0f + (dribblingLevel - 1) * 0.025f
    val passingMultiplier: Float get() = 1.0f + (passingLevel - 1) * 0.022f
    val staminaDrainMultiplier: Float get() = (1.0f - (staminaLevel - 1) * 0.03f).coerceAtLeast(0.45f)

    fun activeHomeKit(): AppearancePresets.KitPalette =
        if (currentClubId >= 0) currentClub.toKitPalette()
        else AppearancePresets.homeKits[homeKitIdx.coerceIn(0, AppearancePresets.homeKits.lastIndex)]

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
    val p1Assists: Int = 0,
    val p1Tackles: Int = 0,
    val matchRating: Float = 6.5f,
    val isMotm: Boolean = false,
    val wonCupTrophy: Boolean = false,
    val drillScore: Int = 0,
    val drillMedal: String = "",
    val newOfferClubs: List<ClubInfo> = emptyList(),
    val headline: String = ""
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
    var slideAnim: Float = 0f
    var fallAnim: Float = 0f
    var shotReadTime: Float = 0f
    var saveTried: Boolean = false
    var celebrateAnim: Float = 0f
    var stamina: Float = 1f
    var aiDecisionTimer: Float = 0f
}

enum class ShotType { NONE, FINESSE, POWER, PERFECT, VOLLEY, SPECIAL }

/** Dribbles picked by the stick direction relative to where the player is running. */
enum class SkillMove(val label: String) {
    STEP_OVER("PEDALADA!"),
    ELASTICO("ELÁSTICO!"),
    ROULETTE("GIRO!"),
    RAINBOW("CHAPÉU!"),
    SLIDE("CARRINHO!"),
    LONG_PASS("LANÇAMENTO!"),
    TURBO("TURBO!")
}

class BallState {
    var x: Float = 0f
    var y: Float = 0.28f
    var z: Float = 0f
    var vx: Float = 0f
    var vy: Float = 0f
    var vz: Float = 0f
    var spinY: Float = 0f // lateral Magnus curl (rad/s)
    var spinZ: Float = 0f // topspin dip (+) / backspin float (-)
    var ownerId: Int = -1
    var lastTouchTeam: Team = Team.HOME
    var lastTouchPlayerId: Int = 0
    var pickupCooldown: Float = 0f
    var rollYaw: Float = 0f
    var rollPitch: Float = 0f
    var powerGlow: Float = 0f // 0..1 trail intensity decaying after shot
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
    @Volatile var longPassPressed: Boolean = false
    @Volatile var specialPressed: Boolean = false

    fun clearActions() {
        isChargingShot = false
        passPressed = false
        shootReleased = false
        shootPowerQueued = 0f
        dribblePressed = false
        longPassPressed = false
        specialPressed = false
    }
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
    val trainingDrill: TrainingDrill = TrainingDrill.FREE,
    val drillScore: Int = 0,
    val drillStreak: Int = 0,
    val drillTimeRemaining: Int = 0,
    val drillPrompt: String = "",
    val awayClub: ClubInfo = ClubCatalog.rivals[0],
    val homeScore: Int = 0,
    val awayScore: Int = 0,
    val remainingSeconds: Int = 180,
    val phase: MatchPhase = MatchPhase.MENU_PREVIEW,
    val lastScoringTeam: Team? = null,
    val lastScorerWasP1: Boolean = false,
    val lastGoalHadP1Assist: Boolean = false,
    val p1Stamina: Float = 1f,
    val p1HasBall: Boolean = false,
    val homeHasBall: Boolean = true,
    val shotCharge: Float = 0f,
    val shotSweetSpot: Boolean = false,
    val lastShotKmh: Int = 0,
    val lastShotType: ShotType = ShotType.NONE,
    val shotFeedbackTimer: Float = 0f,
    val p1CallPassActive: Boolean = false,
    val assistToastActive: Boolean = false,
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
    val p1Assists: Int = 0,
    val p1Passes: Int = 0,
    val p1Dribbles: Int = 0,
    val p1Tackles: Int = 0,
    val liveMatchRating: Float = 6.0f,
    val trainingXpEarned: Int = 0,
    val homePossessionPct: Int = 50,
    val special: Float = 0f,
    val turboActive: Boolean = false,
    val skillLabel: String = "",
    val inGoldenGoal: Boolean = false,
    val penalty: PenaltyHud? = null
)

object PitchSpec {
    const val HALF_LENGTH = 24.0f
    const val HALF_WIDTH = 15.0f
    const val GOAL_HALF_WIDTH = 3.3f
    const val GOAL_HEIGHT = 2.95f
    const val GOAL_DEPTH = 2.2f
    const val BALL_RADIUS = 0.31f
    const val PLAYER_RADIUS = 0.70f
    const val MATCH_DURATION_SECONDS = 150
    const val TIME_ATTACK_SECONDS = 60

    /** Furthest point a shot may aim at without touching the post. */
    const val AIM_LIMIT = GOAL_HALF_WIDTH - 0.28f
}
