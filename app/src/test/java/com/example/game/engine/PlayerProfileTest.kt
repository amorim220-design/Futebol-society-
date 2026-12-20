package com.example.game.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerProfileTest {

    @Test
    fun levelCurveStartsAtOneAndGrows() {
        assertEquals(0, CareerRules.xpRequiredForLevel(1))
        assertEquals(1, CareerRules.levelForXp(0))
        assertEquals(2, CareerRules.levelForXp(CareerRules.xpRequiredForLevel(2)))
        assertTrue(CareerRules.xpRequiredForLevel(10) > CareerRules.xpRequiredForLevel(5))
        assertEquals(CareerRules.MAX_LEVEL, CareerRules.levelForXp(Int.MAX_VALUE / 2))
    }

    @Test
    fun attributesImproveWithLevel() {
        val level1 = CareerRules.attributesForLevel(1)
        val level10 = CareerRules.attributesForLevel(10)
        assertTrue(level10.pace > level1.pace)
        assertTrue(level10.shooting > level1.shooting)
        assertTrue(level10.passing > level1.passing)
        assertTrue(level10.dribbling > level1.dribbling)
        assertTrue(level10.stamina > level1.stamina)
        assertTrue(level10.overall > level1.overall)
        assertTrue(level10.multiplier(level10.pace) > level1.multiplier(level1.pace))
    }

    @Test
    fun matchRewardCountsResultGoalsAndAssists() {
        val performance = MatchPerformance(
            homeScore = 2,
            awayScore = 1,
            p1Goals = 1,
            p1Assists = 1,
            p1Passes = 10,
            p1Dribbles = 4
        )
        // 40 base + 70 vitória + 35 gol + 25 assistência + 20 passes + 12 dribles
        assertEquals(202, CareerRules.xpForMatch(performance))

        val (career, reward) = CareerRules.applyMatch(CareerProgress(), performance)
        assertEquals(202, career.totalXp)
        assertEquals(1, career.matches)
        assertEquals(1, career.wins)
        assertEquals(1, career.goals)
        assertEquals(1, career.assists)
        assertEquals(202, reward.xpEarned)
        assertTrue(reward.levelAfter >= reward.levelBefore)
    }

    @Test
    fun lockedAppearanceFallsBackUntilUnlocked() {
        val locked = CustomPlayerAppearance(
            hairStyle = HairStyle.MOHAWK,
            kitIndex = AppearanceCatalog.kits.lastIndex,
            number = 99
        )
        val sanitizedAtLevel1 = locked.sanitized(level = 1)
        assertEquals(HairStyle.SPIKY, sanitizedAtLevel1.hairStyle)
        assertEquals(0, sanitizedAtLevel1.kitIndex)
        assertEquals(99, sanitizedAtLevel1.number)

        val sanitizedAtLevel10 = locked.sanitized(level = 10)
        assertEquals(HairStyle.MOHAWK, sanitizedAtLevel10.hairStyle)
        assertEquals(AppearanceCatalog.kits.lastIndex, sanitizedAtLevel10.kitIndex)
    }

    @Test
    fun appearanceMapsToRendererColorsAndNumber() {
        val appearance = CustomPlayerAppearance(
            skinIndex = 4,
            hairStyle = HairStyle.CURLY,
            hairColorIndex = 2,
            kitIndex = 1,
            number = 7,
            bootIndex = 3
        ).toPlayerAppearance(level = 5)

        assertEquals(HairStyle.CURLY, appearance.hairStyle)
        assertEquals(7, appearance.number)
        assertEquals(3, appearance.kitPattern)
        assertTrue(appearance.bootR > appearance.bootG)
    }
}
