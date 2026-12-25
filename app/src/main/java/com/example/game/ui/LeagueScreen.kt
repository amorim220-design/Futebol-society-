package com.example.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.engine.ClubCatalog
import com.example.game.engine.PlayerProfile
import com.example.ui.theme.BroadcastCyanBorder
import com.example.ui.theme.StaminaGold
import com.example.ui.theme.TurfBright

/** League season: standings on the left, next match on the right. */
@Composable
fun LeagueScreen(
    profile: PlayerProfile,
    onPlayRound: () -> Unit,
    onNewSeason: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val season = profile.league
    val mine = profile.currentClubId
    MenuScreen(
        title = "LIGA SOCIETY",
        subtitle = "Pontos corridos: 7 rodadas, todos contra todos. O campeão leva 500 XP e 4 pontos",
        onBack = onBack, modifier = modifier, backTag = "league_back_button",
        trailing = { Badge("TÍTULOS ${profile.leagueTitles}", StaminaGold) }
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.weight(1f)) {
            Column(Modifier.weight(0.62f).fillMaxHeight().gamePanel().padding(horizontal = 12.dp, vertical = 8.dp)) {
                TableLine("#", "CLUBE", listOf("P", "J", "V", "E", "D", "SG"), SoftBlue, Modifier.weight(1f))
                season.table.forEachIndexed { i, row ->
                    val club = ClubCatalog.findClub(row.clubId)
                    val own = row.clubId == mine
                    TableLine(
                        "${i + 1}", club.name,
                        listOf("${row.points}", "${row.played}", "${row.wins}", "${row.draws}", "${row.losses}", "%+d".format(row.goalDifference)),
                        if (own) TurfBright else if (i == 0) StaminaGold else Color.White,
                        Modifier
                            .weight(1f)
                            .clip(ChipShape)
                            .background(if (own) Color(0x5538B54A) else if (i % 2 == 0) Color(0x33000000) else Color.Transparent),
                        badge = { ClubShieldBadge(club.shirtColor(), club.accentColor(), Modifier.size(19.dp)) }
                    )
                }
            }
            Column(
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.weight(0.38f).fillMaxHeight().gamePanel(if (season.finished) StaminaGold else TurfBright).padding(14.dp)
            ) {
                val rival = season.opponentOf(mine)?.let { ClubCatalog.findClub(it) }
                if (rival == null) {
                    val place = season.positionOf(mine)
                    Text("FIM DA TEMPORADA", style = hudText(16.sp, StaminaGold))
                    Text("${place}º LUGAR", style = hudText(40.sp, weight = FontWeight.ExtraBold))
                    Text(
                        if (place == 1) "CAMPEÃO DA LIGA! A torcida não esquece." else "Uma nova temporada começa quando você quiser.",
                        textAlign = TextAlign.Center, style = hudText(14.sp, SoftBlue, FontWeight.Medium)
                    )
                    GameButton("NOVA TEMPORADA", onNewSeason, Modifier.fillMaxWidth().testTag("league_new_season"), Icons.Filled.Refresh, StaminaGold)
                } else {
                    Text("RODADA ${season.round + 1} DE ${season.totalRounds}", style = hudText(16.sp, StaminaGold))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val club = profile.currentClub
                        ClubShieldBadge(club.shirtColor(), club.accentColor(), Modifier.size(50.dp))
                        Text("  x  ", style = hudText(24.sp, SoftBlue))
                        ClubShieldBadge(rival.shirtColor(), rival.accentColor(), Modifier.size(50.dp))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(rival.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = hudText(21.sp, weight = FontWeight.ExtraBold))
                        Text("FORÇA ${rival.rating}  •  ${season.positionOf(rival.id)}º na tabela", style = hudText(13.sp, SoftBlue, FontWeight.Medium))
                    }
                    GameButton("ENTRAR EM CAMPO", onPlayRound, Modifier.fillMaxWidth().testTag("league_play_button"), Icons.Filled.PlayArrow)
                }
            }
        }
    }
}

@Composable
private fun TableLine(
    pos: String, name: String, cells: List<String>, color: Color, modifier: Modifier = Modifier, badge: @Composable () -> Unit = { Spacer(Modifier.size(19.dp)) }
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
        Text(pos, style = hudText(14.sp, color), modifier = Modifier.width(20.dp))
        badge()
        Spacer(Modifier.width(8.dp))
        Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = hudText(15.sp, color), modifier = Modifier.weight(1f))
        cells.forEachIndexed { i, c ->
            Text(c, textAlign = TextAlign.Center, style = hudText(if (i == 0) 16.sp else 14.sp, if (i == 0) color else color.copy(alpha = 0.85f), if (i == 0) FontWeight.ExtraBold else FontWeight.Medium), modifier = Modifier.width(34.dp))
        }
    }
}
