package com.example.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.engine.ClubCatalog
import com.example.game.engine.ClubInfo
import com.example.game.engine.Difficulty
import com.example.game.engine.PlayerProfile
import com.example.game.engine.TournamentType
import com.example.ui.theme.BroadcastCyanBorder
import com.example.ui.theme.ScoreRed
import com.example.ui.theme.StaminaGold
import com.example.ui.theme.TurfBright

/**
 * Quick 7v7 Match setup overlay: choose Rival Club (excluding your current club) + Difficulty!
 */
@Composable
fun QuickMatchSetupScreen(
    currentClubId: Int,
    selectedRival: ClubInfo,
    selectedDifficulty: Difficulty,
    onSelectRival: (ClubInfo) -> Unit,
    onSelectDifficulty: (Difficulty) -> Unit,
    onStartMatch: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val opponents = ClubCatalog.availableOpponentsFor(currentClubId)

    MenuScreen("COLETIVO 7v7", "Escolha o adversário e a dificuldade", onBack, modifier, TurfBright, "quick_back_button") {
        Column(verticalArrangement = Arrangement.SpaceBetween, modifier = Modifier.weight(1f).fillMaxWidth()) {
            // Horizontal Club Selector
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(opponents, key = { it.id }) { club ->
                    val selected = club.id == selectedRival.id
                    val clubColor = Color(club.jerseyR, club.jerseyG, club.jerseyB)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(126.dp)
                            .clip(CardShape)
                            .background(if (selected) Brush.verticalGradient(listOf(clubColor.copy(alpha = 0.75f), PanelBottom)) else Brush.verticalGradient(listOf(Color(0xCC12304F), PanelBottom)))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) TurfBright else BroadcastCyanBorder.copy(alpha = 0.35f),
                                shape = CardShape
                            )
                            .clickable { onSelectRival(club) }
                            .padding(10.dp)
                            .testTag("rival_club_${club.code.lowercase()}")
                    ) {
                        ClubShieldBadge(primary = clubColor, accent = Color(club.accentR, club.accentG, club.accentB), modifier = Modifier.size(58.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = club.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 14.sp, color = Color.White)
                        )
                        Text(
                            text = "OVR ${club.rating}",
                            style = MaterialTheme.typography.labelSmall.copy(color = StaminaGold)
                        )
                    }
                }
            }

            // Bottom Row: Difficulty chips + Start Match CTA
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.difficulty_label),
                        style = MaterialTheme.typography.labelLarge.copy(color = Color(0xFFB5DCFF))
                    )
                    Difficulty.entries.forEach { diff ->
                        FilterChip(
                            shape = ChipShape,
                            selected = selectedDifficulty == diff,
                            onClick = { onSelectDifficulty(diff) },
                            label = { Text(stringResource(diff.labelRes), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = TurfBright,
                                selectedLabelColor = Color(0xFF042208)
                            ),
                            modifier = Modifier.testTag("setup_diff_${diff.name.lowercase()}")
                        )
                    }
                }

                Button(
                    shape = CardShape,
                    onClick = onStartMatch,
                    colors = ButtonDefaults.buttonColors(containerColor = TurfBright, contentColor = Color(0xFF042208)),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("start_quick_match_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.btn_start_match),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                    )
                }
            }
        }
    }
}

/**
 * Interactive Multi-Championship Knockout Bracket Screen:
 * Lets the player pick between Copa Regional, Liga Nacional 7v7, and Supercopa dos Campeões!
 */
@Composable
fun ChampionshipBracketScreen(
    profile: PlayerProfile,
    onSelectTournament: (TournamentType) -> Unit,
    onPlayNextRound: () -> Unit,
    onStartNewCup: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {

    val activeTournament = profile.activeTournament
    val stageNames = listOf(
        stringResource(R.string.stage_qf),
        stringResource(R.string.stage_sf),
        stringResource(R.string.stage_final)
    )

    MenuScreen(
        activeTournament.title, "Prêmio: +${activeTournament.bonusXp} XP e +${activeTournament.bonusSkillPoints} pontos de habilidade",
        onBack, modifier, StaminaGold, "cup_back_button",
        trailing = { Badge("TROFÉUS ${profile.trophiesWon}", StaminaGold) }
    ) {
        Column(verticalArrangement = Arrangement.SpaceBetween, modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Selectable Championships Row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TournamentType.entries.forEach { tournament ->
                        val selected = tournament == activeTournament
                        FilterChip(
                            shape = ChipShape,
                            selected = selected,
                            onClick = { onSelectTournament(tournament) },
                            label = {
                                Text(
                                    text = tournament.title,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StaminaGold,
                                selectedLabelColor = Color(0xFF1F1200)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tournament_tab_${tournament.name.lowercase()}")
                        )
                    }
                }
            }

            // 3 Knockout Stage Cards
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                for (stage in 0..2) {
                    val rivalId = profile.cupRivalIds.getOrElse(stage) { stage }
                    val rival = ClubCatalog.findClub(rivalId)
                    val isCurrent = profile.cupStage == stage
                    val isCompleted = profile.cupStage > stage || profile.cupStage == 3
                    val scoreText = profile.cupHistoryScores.getOrNull(stage)
                    val borderCol = when {
                        isCurrent -> TurfBright
                        isCompleted -> StaminaGold
                        else -> BroadcastCyanBorder.copy(alpha = 0.35f)
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(CardShape)
                            .background(if (isCurrent) Color(0xFF17456E) else Color(0x88091628))
                            .border(if (isCurrent) 2.dp else 1.dp, borderCol, CardShape)
                            .padding(10.dp)
                    ) {
                        Text(
                            text = stageNames[stage],
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, color = if (isCurrent) TurfBright else StaminaGold)
                        )
                        ClubShieldBadge(
                            primary = Color(rival.jerseyR, rival.jerseyG, rival.jerseyB),
                            accent = Color(rival.accentR, rival.accentG, rival.accentB),
                            modifier = Modifier.size(56.dp)
                        )
                        Text(
                            text = "vs ${rival.name}",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium.copy(color = Color.White)
                        )
                        Text(
                            text = scoreText ?: if (isCurrent) "PRÓXIMO JOGO • OVR ${rival.rating}" else "OVR ${rival.rating}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (scoreText != null) TurfBright else Color(0xFFB8DAFA)
                            )
                        )
                    }
                }
            }

            // Bottom Action Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                val statusMsg = when (profile.cupStage) {
                    3 -> stringResource(R.string.cup_champion_banner)
                    -1 -> stringResource(R.string.cup_eliminated_banner)
                    else -> "${activeTournament.subtitle} • Empates vão ao GOL DE OURO!"
                }
                Text(
                    text = statusMsg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 13.sp,
                        color = when (profile.cupStage) {
                            3 -> StaminaGold
                            -1 -> ScoreRed
                            else -> Color(0xFFD2E9FF)
                        }
                    ),
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (profile.cupStage in 0..2) {
                        OutlinedButton(
                            shape = CardShape,
                            onClick = onStartNewCup,
                            modifier = Modifier.height(48.dp).testTag("reset_cup_button")
                        ) {
                            Text(stringResource(R.string.btn_new_cup), style = MaterialTheme.typography.labelLarge.copy(color = Color.White))
                        }
                        Button(
                            shape = CardShape,
                            onClick = onPlayNextRound,
                            colors = ButtonDefaults.buttonColors(containerColor = TurfBright, contentColor = Color(0xFF042208)),
                            modifier = Modifier.height(48.dp).testTag("play_cup_match_button")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.btn_start_match),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                            )
                        }
                    } else {
                        Button(
                            shape = CardShape,
                            onClick = onStartNewCup,
                            colors = ButtonDefaults.buttonColors(containerColor = StaminaGold, contentColor = Color(0xFF211300)),
                            modifier = Modifier.height(48.dp).testTag("start_new_cup_button")
                        ) {
                            Icon(Icons.Filled.EmojiEvents, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.btn_new_cup),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                            )
                        }
                    }
                }
            }
        }
    }
}
