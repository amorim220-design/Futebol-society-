package com.example.game.engine

import kotlin.random.Random

/** One line of the league table. */
data class LeagueRow(
    val clubId: Int,
    val wins: Int = 0,
    val draws: Int = 0,
    val losses: Int = 0,
    val goalsFor: Int = 0,
    val goalsAgainst: Int = 0
) {
    val played: Int get() = wins + draws + losses
    val points: Int get() = wins * 3 + draws
    val goalDifference: Int get() = goalsFor - goalsAgainst

    fun withResult(scored: Int, conceded: Int) = copy(
        wins = wins + if (scored > conceded) 1 else 0,
        draws = draws + if (scored == conceded) 1 else 0,
        losses = losses + if (scored < conceded) 1 else 0,
        goalsFor = goalsFor + scored,
        goalsAgainst = goalsAgainst + conceded
    )
}

/**
 * Round-robin season between the eight clubs: seven rounds, everybody meets once.
 * The player always plays for the current club, so a transfer simply changes which row is theirs.
 */
data class LeagueSeason(val round: Int, val rows: List<LeagueRow>) {
    val totalRounds: Int get() = rows.size - 1
    val finished: Boolean get() = round >= totalRounds

    val table: List<LeagueRow>
        get() = rows.sortedWith(
            compareByDescending<LeagueRow> { it.points }.thenByDescending { it.goalDifference }.thenByDescending { it.goalsFor }
        )

    /** Fixtures of a round by the circle method. */
    fun fixtures(ofRound: Int): List<Pair<Int, Int>> {
        val ids = rows.map { it.clubId }
        val n = ids.size
        val turning = ids.drop(1)
        val order = listOf(ids[0]) + List(n - 1) { turning[(it + ofRound) % (n - 1)] }
        return List(n / 2) { order[it] to order[n - 1 - it] }
    }

    fun opponentOf(clubId: Int): Int? {
        if (finished) return null
        val match = fixtures(round).firstOrNull { it.first == clubId || it.second == clubId } ?: return null
        return if (match.first == clubId) match.second else match.first
    }

    fun positionOf(clubId: Int): Int = table.indexOfFirst { it.clubId == clubId } + 1

    /** Applies the player's result and simulates the other matches of the round. */
    fun playRound(myClubId: Int, scored: Int, conceded: Int, random: Random = Random.Default): LeagueSeason {
        if (finished) return this
        val updated = rows.associateBy { it.clubId }.toMutableMap()
        for ((a, b) in fixtures(round)) {
            val (ga, gb) = when (myClubId) {
                a -> scored to conceded
                b -> conceded to scored
                else -> simulate(a, b, random)
            }
            updated[a] = updated.getValue(a).withResult(ga, gb)
            updated[b] = updated.getValue(b).withResult(gb, ga)
        }
        return LeagueSeason(round + 1, rows.map { updated.getValue(it.clubId) })
    }

    private fun simulate(a: Int, b: Int, random: Random): Pair<Int, Int> {
        val edge = (ClubCatalog.findClub(a).rating - ClubCatalog.findClub(b).rating) / 14f
        fun goals(bias: Float): Int = List(5) { random.nextFloat() }.count { it < (0.32f + bias * 0.16f).coerceIn(0.08f, 0.7f) }
        return goals(edge) to goals(-edge)
    }

    fun encode(): String = "$round;" + rows.joinToString(",") {
        "${it.clubId}:${it.wins}:${it.draws}:${it.losses}:${it.goalsFor}:${it.goalsAgainst}"
    }

    companion object {
        fun new(): LeagueSeason = LeagueSeason(0, ClubCatalog.allClubs.map { LeagueRow(it.id) })

        /** Damaged or outdated data starts a fresh season instead of failing. */
        fun decode(raw: String?): LeagueSeason = try {
            val (round, body) = raw!!.split(";")
            val rows = body.split(",").map { line ->
                val n = line.split(":").map { it.toInt() }
                LeagueRow(n[0], n[1], n[2], n[3], n[4], n[5])
            }
            require(rows.map { it.clubId }.toSet() == ClubCatalog.allClubs.map { it.id }.toSet())
            LeagueSeason(round.toInt().coerceIn(0, rows.size - 1), rows)
        } catch (_: Exception) {
            new()
        }
    }
}
