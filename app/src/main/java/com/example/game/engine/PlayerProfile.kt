package com.example.game.engine

import kotlin.math.roundToInt

/** Qualidade gráfica escolhida pelo jogador. A escala limita a resolução interna do OpenGL. */
enum class GraphicsQuality(val label: String, val internalScale: Float) {
    LOW("BAIXA", 0.65f),
    MEDIUM("MÉDIA", 0.85f),
    HIGH("ALTA", 1.0f)
}

enum class HairStyle(val label: String, val unlockLevel: Int) {
    SPIKY("Espetado", 1),
    CLASSIC("Clássico", 1),
    CURLY("Cacheado", 1),
    MOHAWK("Moicano", 3),
    LONG("Longo", 5)
}

data class RgbColor(val r: Float, val g: Float, val b: Float)

data class AppearanceOption(
    val label: String,
    val color: RgbColor,
    val unlockLevel: Int = 1
)

data class KitOption(
    val label: String,
    val jersey: RgbColor,
    val accent: RgbColor,
    val shorts: RgbColor,
    val pattern: Int,
    val unlockLevel: Int = 1
)

/**
 * Opções inspiradas na imagem de referência: jogador chibi, uniformes azul-claro/preto
 * e vermelho/branco, goleiros coloridos e arena society noturna.
 */
object AppearanceCatalog {
    val skinTones = listOf(
        AppearanceOption("Claro", RgbColor(0.96f, 0.79f, 0.64f)),
        AppearanceOption("Moreno claro", RgbColor(0.92f, 0.72f, 0.55f)),
        AppearanceOption("Moreno", RgbColor(0.82f, 0.60f, 0.42f)),
        AppearanceOption("Bronzeado", RgbColor(0.68f, 0.45f, 0.30f)),
        AppearanceOption("Escuro", RgbColor(0.48f, 0.30f, 0.20f)),
        AppearanceOption("Ébano", RgbColor(0.34f, 0.21f, 0.15f))
    )

    val hairColors = listOf(
        AppearanceOption("Preto", RgbColor(0.08f, 0.07f, 0.08f)),
        AppearanceOption("Castanho escuro", RgbColor(0.24f, 0.15f, 0.10f)),
        AppearanceOption("Castanho", RgbColor(0.45f, 0.29f, 0.16f)),
        AppearanceOption("Loiro", RgbColor(0.85f, 0.66f, 0.32f)),
        AppearanceOption("Ruivo", RgbColor(0.72f, 0.30f, 0.12f)),
        AppearanceOption("Platinado", RgbColor(0.88f, 0.90f, 0.92f), unlockLevel = 4),
        AppearanceOption("Azul neon", RgbColor(0.10f, 0.45f, 0.95f), unlockLevel = 6)
    )

    val kits = listOf(
        KitOption(
            label = "Azul Society",
            jersey = RgbColor(0.52f, 0.66f, 0.86f),
            accent = RgbColor(0.08f, 0.10f, 0.14f),
            shorts = RgbColor(0.08f, 0.10f, 0.14f),
            pattern = 1
        ),
        KitOption(
            label = "Listrado",
            jersey = RgbColor(0.94f, 0.95f, 0.96f),
            accent = RgbColor(0.06f, 0.07f, 0.09f),
            shorts = RgbColor(0.06f, 0.07f, 0.09f),
            pattern = 3
        ),
        KitOption(
            label = "Vermelho Arena",
            jersey = RgbColor(0.80f, 0.14f, 0.19f),
            accent = RgbColor(0.96f, 0.97f, 0.98f),
            shorts = RgbColor(0.94f, 0.95f, 0.96f),
            pattern = 2
        ),
        KitOption(
            label = "Verde Goleiro",
            jersey = RgbColor(0.24f, 0.84f, 0.26f),
            accent = RgbColor(0.05f, 0.30f, 0.10f),
            shorts = RgbColor(0.10f, 0.12f, 0.16f),
            pattern = 1,
            unlockLevel = 2
        ),
        KitOption(
            label = "Dourado Craque",
            jersey = RgbColor(0.98f, 0.72f, 0.16f),
            accent = RgbColor(0.12f, 0.10f, 0.08f),
            shorts = RgbColor(0.12f, 0.10f, 0.08f),
            pattern = 1,
            unlockLevel = 7
        ),
        KitOption(
            label = "Neon Noturno",
            jersey = RgbColor(0.08f, 0.85f, 0.95f),
            accent = RgbColor(0.55f, 0.16f, 0.95f),
            shorts = RgbColor(0.08f, 0.08f, 0.22f),
            pattern = 3,
            unlockLevel = 10
        )
    )

    val boots = listOf(
        AppearanceOption("Verde neon", RgbColor(0.14f, 0.85f, 0.28f)),
        AppearanceOption("Preta", RgbColor(0.08f, 0.08f, 0.10f)),
        AppearanceOption("Branca", RgbColor(0.95f, 0.96f, 0.97f)),
        AppearanceOption("Vermelha", RgbColor(0.85f, 0.12f, 0.16f)),
        AppearanceOption("Azul", RgbColor(0.10f, 0.42f, 0.95f)),
        AppearanceOption("Dourada", RgbColor(0.98f, 0.72f, 0.16f), unlockLevel = 8)
    )
}

data class CustomPlayerAppearance(
    val skinIndex: Int = 1,
    val hairStyle: HairStyle = HairStyle.SPIKY,
    val hairColorIndex: Int = 0,
    val kitIndex: Int = 0,
    val number: Int = 10,
    val bootIndex: Int = 0
) {
    fun sanitized(level: Int): CustomPlayerAppearance {
        val safeSkin = skinIndex.coerceIn(AppearanceCatalog.skinTones.indices)
        val safeHairColor = hairColorIndex.coerceIn(AppearanceCatalog.hairColors.indices)
            .takeIf { AppearanceCatalog.hairColors[it].unlockLevel <= level } ?: 0
        val safeKit = kitIndex.coerceIn(AppearanceCatalog.kits.indices)
            .takeIf { AppearanceCatalog.kits[it].unlockLevel <= level } ?: 0
        val safeBoot = bootIndex.coerceIn(AppearanceCatalog.boots.indices)
            .takeIf { AppearanceCatalog.boots[it].unlockLevel <= level } ?: 0
        return copy(
            skinIndex = safeSkin,
            hairStyle = if (hairStyle.unlockLevel <= level) hairStyle else HairStyle.SPIKY,
            hairColorIndex = safeHairColor,
            kitIndex = safeKit,
            number = number.coerceIn(1, 99),
            bootIndex = safeBoot
        )
    }

    fun toPlayerAppearance(level: Int): PlayerAppearance {
        val safe = sanitized(level)
        val skin = AppearanceCatalog.skinTones[safe.skinIndex].color
        val hair = AppearanceCatalog.hairColors[safe.hairColorIndex].color
        val kit = AppearanceCatalog.kits[safe.kitIndex]
        val boot = AppearanceCatalog.boots[safe.bootIndex].color
        val hairVolume = when (safe.hairStyle) {
            HairStyle.SPIKY -> 1.12f
            HairStyle.CLASSIC -> 1.0f
            HairStyle.CURLY -> 1.10f
            HairStyle.MOHAWK -> 1.18f
            HairStyle.LONG -> 1.04f
        }
        return PlayerAppearance(
            skinR = skin.r, skinG = skin.g, skinB = skin.b,
            hairR = hair.r, hairG = hair.g, hairB = hair.b,
            hairVolume = hairVolume,
            number = safe.number,
            hairStyle = safe.hairStyle,
            kitR = kit.jersey.r, kitG = kit.jersey.g, kitB = kit.jersey.b,
            kitAccentR = kit.accent.r, kitAccentG = kit.accent.g, kitAccentB = kit.accent.b,
            shortsR = kit.shorts.r, shortsG = kit.shorts.g, shortsB = kit.shorts.b,
            kitPattern = kit.pattern,
            bootR = boot.r, bootG = boot.g, bootB = boot.b
        )
    }
}

data class PlayerAttributes(
    val pace: Int,
    val shooting: Int,
    val passing: Int,
    val dribbling: Int,
    val stamina: Int
) {
    val overall: Int
        get() = ((pace + shooting + passing + dribbling + stamina) / 5f).roundToInt()

    /** Multiplicador suave: nível inicial perto do jogo original, craque visivelmente melhor. */
    fun multiplier(attribute: Int): Float =
        (0.97f + (attribute - 56) * 0.0025f).coerceIn(0.92f, 1.12f)
}

data class CareerProgress(
    val totalXp: Int = 0,
    val matches: Int = 0,
    val wins: Int = 0,
    val draws: Int = 0,
    val goals: Int = 0,
    val assists: Int = 0
) {
    val level: Int get() = CareerRules.levelForXp(totalXp)
    val attributes: PlayerAttributes get() = CareerRules.attributesForLevel(level)
    val xpIntoLevel: Int get() = totalXp - CareerRules.xpRequiredForLevel(level)
    val xpForNextLevel: Int
        get() = if (level >= CareerRules.MAX_LEVEL) 0
        else CareerRules.xpRequiredForLevel(level + 1) - CareerRules.xpRequiredForLevel(level)
    val levelProgress: Float
        get() = if (xpForNextLevel <= 0) 1f
        else (xpIntoLevel.toFloat() / xpForNextLevel.toFloat()).coerceIn(0f, 1f)
}

data class MatchPerformance(
    val homeScore: Int,
    val awayScore: Int,
    val p1Goals: Int,
    val p1Assists: Int,
    val p1Passes: Int,
    val p1Dribbles: Int
)

data class MatchReward(
    val xpEarned: Int,
    val levelBefore: Int,
    val levelAfter: Int,
    val p1Goals: Int,
    val p1Assists: Int,
    val resultLabel: String,
    val unlockedLabels: List<String>
) {
    val leveledUp: Boolean get() = levelAfter > levelBefore
}

data class UnlockItem(val level: Int, val label: String)

object CareerRules {
    const val MAX_LEVEL = 30

    /** XP acumulado necessário para alcançar [level] (nível 1 = 0 XP). */
    fun xpRequiredForLevel(level: Int): Int {
        val safeLevel = level.coerceIn(1, MAX_LEVEL)
        val steps = safeLevel - 1
        return steps * 100 + steps * steps * 25
    }

    fun levelForXp(totalXp: Int): Int {
        val xp = totalXp.coerceAtLeast(0)
        var level = 1
        while (level < MAX_LEVEL && xp >= xpRequiredForLevel(level + 1)) {
            level++
        }
        return level
    }

    fun attributesForLevel(level: Int): PlayerAttributes {
        val safeLevel = level.coerceIn(1, MAX_LEVEL)
        val growth = safeLevel - 1
        fun attr(base: Int, perLevel: Float): Int =
            (base + growth * perLevel).roundToInt().coerceIn(40, 97)
        return PlayerAttributes(
            pace = attr(58, 1.15f),
            shooting = attr(56, 1.30f),
            passing = attr(57, 1.20f),
            dribbling = attr(59, 1.25f),
            stamina = attr(55, 1.35f)
        )
    }

    fun xpForMatch(performance: MatchPerformance): Int {
        val resultXp = when {
            performance.homeScore > performance.awayScore -> 70
            performance.homeScore == performance.awayScore -> 40
            else -> 20
        }
        return 40 + resultXp +
            performance.p1Goals.coerceAtLeast(0) * 35 +
            performance.p1Assists.coerceAtLeast(0) * 25 +
            performance.p1Passes.coerceIn(0, 20) * 2 +
            performance.p1Dribbles.coerceIn(0, 12) * 3
    }

    fun applyMatch(career: CareerProgress, performance: MatchPerformance): Pair<CareerProgress, MatchReward> {
        val levelBefore = career.level
        val xpEarned = xpForMatch(performance)
        val updated = career.copy(
            totalXp = career.totalXp + xpEarned,
            matches = career.matches + 1,
            wins = career.wins + if (performance.homeScore > performance.awayScore) 1 else 0,
            draws = career.draws + if (performance.homeScore == performance.awayScore) 1 else 0,
            goals = career.goals + performance.p1Goals.coerceAtLeast(0),
            assists = career.assists + performance.p1Assists.coerceAtLeast(0)
        )
        val levelAfter = updated.level
        val reward = MatchReward(
            xpEarned = xpEarned,
            levelBefore = levelBefore,
            levelAfter = levelAfter,
            p1Goals = performance.p1Goals,
            p1Assists = performance.p1Assists,
            resultLabel = when {
                performance.homeScore > performance.awayScore -> "Vitória"
                performance.homeScore == performance.awayScore -> "Empate"
                else -> "Derrota"
            },
            unlockedLabels = unlocks.filter { it.level in (levelBefore + 1)..levelAfter }.map { it.label }
        )
        return updated to reward
    }

    val unlocks: List<UnlockItem> = listOf(
        UnlockItem(2, "Uniforme Verde Goleiro"),
        UnlockItem(3, "Cabelo moicano"),
        UnlockItem(4, "Cabelo platinado"),
        UnlockItem(5, "Cabelo longo"),
        UnlockItem(6, "Cabelo azul neon"),
        UnlockItem(7, "Uniforme Dourado Craque"),
        UnlockItem(8, "Chuteira dourada"),
        UnlockItem(10, "Uniforme Neon Noturno")
    )

    fun nextUnlocks(level: Int, count: Int = 3): List<UnlockItem> =
        unlocks.filter { it.level > level }.take(count)
}

data class GameSettings(
    val difficulty: Difficulty = Difficulty.PRO,
    val cameraMode: CameraMode = CameraMode.BROADCAST,
    val soundEnabled: Boolean = true,
    val showFps: Boolean = true,
    val showHints: Boolean = true,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.MEDIUM
)
