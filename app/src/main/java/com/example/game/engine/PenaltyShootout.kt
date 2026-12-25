package com.example.game.engine

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sign
import kotlin.random.Random

/** Snapshot of the shootout for the HUD. A null entry in the lists is a kick still to be taken. */
data class PenaltyHud(
    val shooting: Boolean,
    val homeKicks: List<Boolean?>,
    val awayKicks: List<Boolean?>,
    val message: String,
    val canAct: Boolean
)

/**
 * Best-of-five shootout with sudden death. Player 1 takes every home kick and also guards the
 * goal against the rival. Both kicks happen at the same goal so the camera never changes side.
 */
class PenaltyShootout(private val engine: SocietyEngine, private val sound: SoundEngine) {

    private enum class Step { AIM, FLIGHT, RUN_UP, INCOMING, RESULT }

    private val home = ArrayList<Boolean>()
    private val away = ArrayList<Boolean>()
    private var step = Step.AIM
    private var shooting = true
    private var timer = 0f
    private var flight = 0f
    private var flightTime = 0.6f
    private var scored = false
    private var saved = false
    private var fromY = 0f
    private var targetZ = 0f
    private var targetY = 0f
    private var keeperZ = 0f
    private var diveAge = -1f
    private var message = ""

    var aimZ = 0f
        private set
    var aimY = 1.2f
        private set
    val showAim: Boolean get() = step == Step.AIM

    private val goalX = PitchSpec.HALF_LENGTH
    private val spotX = PitchSpec.HALF_LENGTH - 8.0f
    private val p1 get() = engine.players[0]
    private val rivalKeeper get() = engine.players[7]
    private val rivalShooter get() = engine.players[13]
    private val ball get() = engine.ball

    fun start() {
        home.clear()
        away.clear()
        prepareKick(true)
    }

    private fun prepareKick(byPlayer: Boolean) {
        shooting = byPlayer
        for (p in engine.players) {
            p.active = p.id == 0 || p.id == (if (byPlayer) 7 else 13)
            p.vx = 0f; p.vz = 0f; p.y = 0f; p.speedNorm = 0f
            p.kickAnim = 0f; p.dribbleAnim = 0f; p.diveAnim = 0f; p.celebrateAnim = 0f
            p.slideAnim = 0f; p.fallAnim = 0f
        }
        val shooter = if (byPlayer) p1 else rivalShooter
        val keeper = if (byPlayer) rivalKeeper else p1
        shooter.x = spotX - 2.4f
        shooter.z = -0.5f
        shooter.facing = (PI / 2).toFloat()
        keeper.x = goalX - 0.35f
        keeper.z = 0f
        keeper.facing = (-PI / 2).toFloat()
        ball.x = spotX; ball.y = PitchSpec.BALL_RADIUS; ball.z = 0f
        ball.vx = 0f; ball.vy = 0f; ball.vz = 0f
        ball.ownerId = -1; ball.powerGlow = 0f
        aimZ = 0f
        aimY = 1.1f
        diveAge = -1f
        scored = false
        saved = false
        flight = 0f
        engine.input.clearActions()
        engine.setPenaltyCharge(0f)
        if (byPlayer) {
            step = Step.AIM
            message = "MIRE COM O DIRECIONAL E SEGURE CHUTE"
        } else {
            step = Step.RUN_UP
            timer = 1.5f + Random.nextFloat() * 0.8f
            targetZ = (if (Random.nextBoolean()) 1f else -1f) * (if (Random.nextFloat() < 0.18f) 0.2f else 1.5f + Random.nextFloat() * 1.35f)
            targetY = 0.35f + Random.nextFloat() * 1.7f
            message = "ESCOLHA O LADO E TOQUE EM DEFENDER"
        }
        sound.playWhistle()
    }

    fun update(dt: Float) {
        for (p in engine.players) if (p.active) {
            p.animPhase += dt * (1.4f + p.speedNorm * 9f)
            p.kickAnim = (p.kickAnim - dt * 2.6f).coerceAtLeast(0f)
        }
        when (step) {
            Step.AIM -> aim(dt)
            Step.RUN_UP -> runUp(dt)
            Step.FLIGHT, Step.INCOMING -> fly(dt)
            Step.RESULT -> {
                timer -= dt
                for (p in engine.players) if (p.active && p.celebrateAnim > 0f) p.celebrateAnim = (p.celebrateAnim + dt * 1.8f) % 1f + 0.001f
                settleBall(dt)
                if (timer <= 0f) next()
            }
        }
    }

    private fun aim(dt: Float) {
        val input = engine.input
        aimZ = (aimZ + input.moveX * dt * 4.6f).coerceIn(-PitchSpec.GOAL_HALF_WIDTH - 0.5f, PitchSpec.GOAL_HALF_WIDTH + 0.5f)
        aimY = (aimY - input.moveZ * dt * 3.2f).coerceIn(0.3f, PitchSpec.GOAL_HEIGHT + 0.35f)
        rivalKeeper.z = kotlin.math.sin(rivalKeeper.animPhase * 0.9f) * 0.35f
        if (input.isChargingShot) engine.setPenaltyCharge((engine.shotCharge + dt * 0.95f).coerceAtMost(1f))
        input.passPressed = false
        input.dribblePressed = false
        if (!input.shootReleased) return
        input.shootReleased = false
        val power = engine.shotCharge.coerceIn(0.2f, 1f)
        engine.setPenaltyCharge(0f)

        val scatter = if (power in 0.72f..0.92f) 0.08f else 0.30f
        targetZ = aimZ + (Random.nextFloat() - 0.5f) * 2f * scatter
        targetY = (aimY + (Random.nextFloat() - 0.5f) * scatter + (power - 0.93f).coerceAtLeast(0f) * 16f).coerceAtLeast(PitchSpec.BALL_RADIUS)
        flightTime = 0.86f - power * 0.42f

        // The keeper guesses a side; better rivals read the kick more often.
        val reads = Random.nextFloat() < when (engine.difficulty) {
            Difficulty.CASUAL -> 0.38f
            Difficulty.PRO -> 0.52f
            Difficulty.LEGEND -> 0.66f
        }
        val side = if (reads) sign(targetZ) else if (Random.nextFloat() < 0.75f) -sign(targetZ) else 0f
        keeperZ = side * (1.15f + flightTime * 1.5f).coerceAtMost(abs(targetZ).coerceAtLeast(0.9f))
        rivalKeeper.diveDir = if (side == 0f) 1f else side
        decide(keeperZ, if (side == 0f) 0.75f else 0.92f)
        kick(p1)
        step = Step.FLIGHT
    }

    private fun runUp(dt: Float) {
        timer -= dt
        val shooter = rivalShooter
        if (timer < 0.55f) {
            shooter.speedNorm = 0.9f
            shooter.x += (spotX - 0.7f - shooter.x) * (dt * 5f).coerceAtMost(1f)
            // Body language gives the side away just before the kick.
            shooter.facing = atan2(goalX - shooter.x, targetZ * 1.6f)
        }
        readDive(dt)
        if (timer > 0f) return
        flightTime = 0.80f - 0.10f * engine.difficulty.ordinal
        shooter.speedNorm = 0f
        kick(shooter)
        step = Step.INCOMING
    }

    /** The player dives by picking a side and pressing the action button. */
    private fun readDive(dt: Float) {
        val input = engine.input
        if (diveAge >= 0f) {
            diveAge += dt
            val reach = p1.diveDir * 2.35f
            p1.z += (reach - p1.z) * (dt * 5.2f).coerceAtMost(1f)
            p1.diveAnim = (diveAge / 0.18f).coerceAtMost(1f)
        } else {
            p1.z = (p1.z + input.moveX * dt * 1.6f).coerceIn(-0.9f, 0.9f)
            val pressed = input.isChargingShot || input.shootReleased || input.passPressed || input.dribblePressed
            if (pressed) {
                diveAge = 0f
                p1.diveDir = if (abs(input.moveX) > 0.15f) sign(input.moveX) else 0f
                sound.playSlide()
            }
        }
        input.passPressed = false
        input.dribblePressed = false
        input.isChargingShot = false
        input.shootReleased = false
    }

    private fun kick(shooter: PlayerState) {
        shooter.kickAnim = 1f
        shooter.x = spotX - 0.75f
        fromY = ball.y
        flight = 0f
        ball.powerGlow = 0.9f
        message = ""
        sound.playPowerShot()
    }

    private fun decide(keeperAt: Float, reach: Float) {
        val inside = abs(targetZ) < PitchSpec.GOAL_HALF_WIDTH - 0.12f && targetY < PitchSpec.GOAL_HEIGHT - 0.12f
        saved = inside && abs(targetZ - keeperAt) < reach && targetY < 2.35f
        scored = inside && !saved
    }

    private fun fly(dt: Float) {
        flight += dt
        val t = (flight / flightTime).coerceAtMost(1f)
        ball.x = spotX + (goalX - spotX) * t
        ball.z = targetZ * t
        ball.y = fromY + (targetY - fromY) * t + 0.55f * 4f * t * (1f - t)
        ball.rollPitch = (ball.rollPitch + dt * 900f) % 360f
        if (step == Step.FLIGHT) {
            val d = ((flight - 0.10f) / 0.32f).coerceIn(0f, 1f)
            rivalKeeper.z += (keeperZ - rivalKeeper.z) * (dt * 9f).coerceAtMost(1f)
            rivalKeeper.diveAnim = if (abs(keeperZ) > 0.3f) d else 0f
        } else {
            readDive(dt)
        }
        if (t < 1f) return

        if (step == Step.INCOMING) decide(p1.z, if (diveAge >= 0f && p1.diveDir != 0f) 1.15f else 0.85f)
        (if (shooting) home else away).add(scored)
        val happyForUs = scored == shooting
        message = when {
            scored -> if (shooting) "GOOOOL!" else "GOL DO RIVAL"
            saved -> if (shooting) "O GOLEIRO PEGOU!" else "QUE DEFESA!"
            else -> "PRA FORA!"
        }
        if (happyForUs) p1.celebrateAnim = 0.01f
        if (scored) {
            sound.playNetSwish()
            engine.onPenaltyGoal(shooting)
        } else {
            sound.playCrowdOoh()
        }
        if (happyForUs) sound.playGoalRoar()
        ball.vx = if (scored) 3f else if (saved) -5f else 16f
        ball.vy = if (saved) 3f else 0f
        ball.vz = if (saved) sign(targetZ) * 3f else 0f
        step = Step.RESULT
        timer = 2.0f
    }

    private fun settleBall(dt: Float) {
        ball.vy -= 18f * dt
        ball.x += ball.vx * dt
        ball.y = (ball.y + ball.vy * dt).coerceAtLeast(PitchSpec.BALL_RADIUS)
        ball.z += ball.vz * dt
        if (scored) ball.x = ball.x.coerceAtMost(goalX + PitchSpec.GOAL_DEPTH * 0.7f)
        ball.vx *= 1f - 1.4f * dt
    }

    private fun next() {
        if (isDecided(home, away)) {
            engine.finishShootout(home.count { it }, away.count { it })
        } else {
            prepareKick(home.size <= away.size)
        }
    }

    fun hud(): PenaltyHud {
        val slots = maxOf(KICKS, home.size, away.size)
        return PenaltyHud(
            shooting = shooting,
            homeKicks = List(slots) { home.getOrNull(it) },
            awayKicks = List(slots) { away.getOrNull(it) },
            message = message,
            canAct = step == Step.AIM || step == Step.RUN_UP || step == Step.INCOMING
        )
    }

    companion object {
        const val KICKS = 5

        /** True when the trailing side can no longer catch up, or a sudden-death pair is uneven. */
        fun isDecided(home: List<Boolean>, away: List<Boolean>): Boolean {
            val h = home.count { it }
            val a = away.count { it }
            if (home.size <= KICKS && away.size <= KICKS) {
                val leftHome = KICKS - home.size
                val leftAway = KICKS - away.size
                if (h > a + leftAway || a > h + leftHome) return true
                return leftHome == 0 && leftAway == 0 && h != a
            }
            return home.size == away.size && h != a
        }
    }
}
