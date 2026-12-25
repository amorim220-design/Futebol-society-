package com.example.game.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CareerProfileTest {

    @Test
    fun upgradingAttributesImprovesRatingAndGameplay() {
        val rookie = PlayerProfile()
        val trained = rookie.copy(paceLevel = 6, shootingLevel = 6, dribblingLevel = 6, passingLevel = 6, staminaLevel = 6)
        assertEquals(62, rookie.overallRating)
        assertEquals(72, trained.overallRating)
        assertTrue(trained.paceMultiplier > rookie.paceMultiplier)
        assertTrue(trained.staminaDrainMultiplier < rookie.staminaDrainMultiplier)
    }

    @Test
    fun xpNeededGrowsWithLevel() {
        assertEquals(120, PlayerProfile(level = 1).xpForNextLevel)
        assertTrue(PlayerProfile(level = 10).xpForNextLevel > PlayerProfile(level = 9).xpForNextLevel)
    }

    @Test
    fun clubKitReplacesChosenKitAndClubNeverFacesItself() {
        val signed = PlayerProfile(currentClubId = 2, homeKitIdx = 1)
        assertEquals("Dourado FC", signed.activeHomeKit().name)
        assertFalse(ClubCatalog.availableOpponentsFor(2).any { it.id == 2 })
    }

    @Test
    fun outOfRangeAppearanceIsClamped() {
        val look = PlayerProfile(skinToneIdx = 99, hairStyleIdx = -4, bootColorIdx = 50, jerseyNumber = 7).toPlayerAppearance()
        assertEquals(7, look.number)
        assertEquals(AppearancePresets.skinTones.last().first, look.skinR, 0.0001f)
    }
}
