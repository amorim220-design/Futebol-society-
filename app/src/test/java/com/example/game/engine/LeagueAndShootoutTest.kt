package com.example.game.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class LeagueAndShootoutTest {

    @Test
    fun seasonMeetsEveryClubOnceAndCrownsAPerfectRun() {
        var season = LeagueSeason.new()
        val met = mutableSetOf<Int>()
        while (!season.finished) {
            met += season.opponentOf(-1)!!
            season = season.playRound(-1, 2, 0, Random(3))
        }
        assertEquals(ClubCatalog.rivals.map { it.id }.toSet(), met)
        assertEquals(1, season.positionOf(-1))
        assertEquals(21, season.table.first().points)
        assertTrue(season.rows.all { it.played == 7 })
        assertNull(season.opponentOf(-1))
    }

    @Test
    fun seasonSurvivesSavingAndIgnoresDamagedData() {
        val season = LeagueSeason.new().playRound(-1, 1, 1, Random(9))
        assertEquals(season, LeagueSeason.decode(season.encode()))
        assertEquals(LeagueSeason.new(), LeagueSeason.decode("lixo"))
        assertEquals(LeagueSeason.new(), LeagueSeason.decode(null))
    }

    @Test
    fun shootoutEndsOnlyWhenTheResultIsCertain() {
        val t = true
        val f = false
        assertFalse(PenaltyShootout.isDecided(listOf(t, t, t), listOf(f, f)))
        assertTrue(PenaltyShootout.isDecided(listOf(t, t, t), listOf(f, f, f)))
        assertFalse(PenaltyShootout.isDecided(listOf(t, t, t, t, t), listOf(t, t, t, t)))
        assertFalse(PenaltyShootout.isDecided(listOf(t, t, t, t, t, t), listOf(t, t, t, t, t)))
        assertTrue(PenaltyShootout.isDecided(listOf(t, t, t, t, t, t), listOf(t, t, t, t, t, f)))
    }
}
