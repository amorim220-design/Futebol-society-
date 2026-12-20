package com.example.game.engine

import kotlin.math.hypot

/** Score an obstructed passing lane below an equally good free teammate. */
internal fun laneRisk(players: List<PlayerState>, passer: PlayerState, mate: PlayerState): Float {
    val dx = mate.x - passer.x
    val dz = mate.z - passer.z
    val length2 = dx * dx + dz * dz
    if (length2 < 0.01f) return 1f
    var risk = 0f
    for (p in players) {
        if (!p.active || p.team == passer.team || p.stunTimer > 0f) continue
        val x = p.x - passer.x
        val z = p.z - passer.z
        val t = (x * dx + z * dz) / length2
        if (t !in 0.06f..0.97f) continue
        val separation = hypot(x - t * dx, z - t * dz)
        risk = maxOf(risk, (1f - separation / 1.6f).coerceAtLeast(0f))
    }
    return risk
}

internal fun sprintReady(wasExhausted: Boolean, stamina: Float): Boolean =
    stamina >= if (wasExhausted) 0.23f else 0.055f

internal fun passLead(distance: Float, speed: Float): Float =
    (0.78f * distance / speed.coerceAtLeast(1f)).coerceIn(0.04f, 0.60f)
