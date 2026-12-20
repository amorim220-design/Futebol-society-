package com.example

import com.example.game.engine.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class MatchTest {
    private val audio = SoundEngine().apply { enabled = false }
    private var reports = 0
    private val engine = SocietyEngine(audio) { _, _, _, _, _, _ -> reports++ }
    private val p1 = engine.players[0]
    private val ball = engine.ball

    @After fun cleanup() = audio.release()

    private fun kickoff() {
        engine.startSession(GameMode.QUICK_MATCH, ClubCatalog.rivals.first(), Difficulty.PRO)
        repeat(24) { engine.update(.05f) }
        assertEquals(MatchPhase.PLAYING, engine.phase)
        for (p in engine.players) p.active = p.id == 0
    }

    @Test fun samplesMatchPalette() {
        val palette = listOf(Triple(0f,0f,0f), Triple(1f,1f,1f), Triple(1f,0f,0f))
        assertEquals(2, closestPreset(0xFFEF2313.toInt(), palette))
        assertEquals(0, closestPreset(0x131112, palette))
        assertEquals(1, closestPreset(0xFFFEFF, palette))
    }

    @Test fun dragTurnsModelAndDoesNotAffectKickoff() {
        engine.enterCustomizeShowcase()
        engine.rotatePreview(2f)
        engine.update(.03f)
        assertTrue(p1.facing > 2f)
        kickoff()
        assertTrue(p1.facing < 2f)
    }

    @Test fun blockedLaneIsPenalized() {
        val mate = engine.players[5]
        val opponent = engine.players[10]
        p1.x = 0f; p1.z = 0f
        mate.x = 10f; mate.z = 0f
        opponent.x = 4f; opponent.z = 0f
        assertEquals(1f, laneRisk(listOf(opponent), p1, mate), .001f)
        opponent.z = 3f
        assertEquals(0f, laneRisk(listOf(opponent), p1, mate), .001f)
        assertTrue(passLead(3f,17f) < passLead(18f,17f))
    }

    @Test fun onlyCompletedPassCounts() {
        kickoff()
        val mate = engine.players[5]
        mate.active = true; mate.x = 5f; mate.z = p1.z
        engine.input.moveX = 1f
        engine.input.passPressed = true
        engine.update(.01f)
        assertEquals(0,engine.buildHudState(0f,0f,0f,true).p1Passes)
        ball.x = mate.x; ball.z = mate.z; ball.pickupCooldown = 0f
        engine.update(.01f)
        assertEquals(1,engine.buildHudState(0f,0f,0f,true).p1Passes)
    }

    @Test fun sprintNeedsRecovery() {
        assertFalse(sprintReady(false,.04f))
        assertFalse(sprintReady(true,.13f))
        assertTrue(sprintReady(true,.26f))
    }

    @Test fun pauseClearsTouchAndFreezesPhysics() {
        kickoff()
        engine.input.moveX = 1f; engine.input.isSprinting = true
        engine.input.isChargingShot = true
        engine.togglePause()
        val x = ball.x
        engine.update(.08f)
        assertEquals(x,ball.x,0f)
        assertFalse(engine.input.isSprinting || engine.input.isChargingShot)
        assertEquals(0f, engine.input.moveX,0f)
    }

    @Test fun goalWithBallAtFeet() {
        kickoff()
        p1.x = 23.36f; p1.z = 0f; ball.x = 23.9f; ball.z = 0f
        engine.input.moveX = 1f
        repeat(10) { engine.update(.025f) }
        assertEquals(1,engine.homeScore)
    }

    @Test fun trainingOwnEndRebounds() {
        engine.startSession(GameMode.TRAINING,ClubCatalog.rivals.first(),Difficulty.CASUAL)
        repeat(14) { engine.update(.05f) }
        ball.ownerId = -1; ball.x = -23.6f; ball.z = 0f; ball.vx = -20f
        engine.update(.05f)
        assertTrue(ball.vx > 0f && abs(ball.x)<24f)
        assertEquals(0,engine.awayScore)
    }

    @Test fun aimedShotStartsAtBallEvenWhileTurning() {
        kickoff()
        p1.x = 15f; p1.z = 3f; ball.x = 15.5f; ball.z = 2.4f
        engine.input.moveZ = -1f; engine.input.shootReleased = true
        repeat(14) { engine.update(.05f) }
        assertEquals(1,engine.homeScore)
    }

    @Test fun fullMatchesFinishAtDifferentFrameRates() {
        for (hz in listOf(24,60,120)) {
            engine.startSession(GameMode.QUICK_MATCH,ClubCatalog.rivals.first(),Difficulty.PRO)
            repeat(hz * 240) {
                engine.update(1f/hz)
                assertTrue(ball.x.isFinite() && ball.z.isFinite() && ball.y.isFinite())
                assertTrue(abs(ball.x) < 27f && abs(ball.z)<16f)
            }
            assertEquals(MatchPhase.FULL_TIME,engine.phase)
        }
        assertEquals(3,reports)
    }
}
