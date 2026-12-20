package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.engine.CameraMode
import com.example.game.engine.CareerProgress
import com.example.game.engine.MatchReward
import com.example.game.engine.Difficulty
import com.example.game.engine.HudUiState
import com.example.game.engine.MatchPhase
import com.example.game.engine.Team
import com.example.ui.theme.BroadcastBlueBright
import com.example.ui.theme.BroadcastBlueDark
import com.example.ui.theme.BroadcastBlueMid
import com.example.ui.theme.BroadcastCyanBorder
import com.example.ui.theme.ScoreRed
import com.example.ui.theme.StaminaGold
import com.example.ui.theme.TurfBright

/**
 * Broadcast overlays for Kickoff banner, Goal celebration sweep, Pause & Settings menu,
 * and Full-Time match summary with real stats.
 */
@Composable
fun MatchOverlays(
    hud: HudUiState,
    reward: MatchReward? = null,
    career: CareerProgress = CareerProgress(),
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onExitToMenu: () -> Unit = {},
    onDifficultyChange: (Difficulty) -> Unit,
    onCameraModeChange: (CameraMode) -> Unit,
    modifier: Modifier = Modifier
) {
    // Handle Android Back button to toggle/dismiss pause overlay cleanly
    BackHandler(enabled = hud.phase == MatchPhase.PAUSED) {
        onResume()
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. KICKOFF BANNER
        AnimatedVisibility(
            visible = hud.phase == MatchPhase.KICKOFF,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xDD0B1C32), Color(0xEE18497A), Color(0xDD0B1C32))
                        )
                    )
                    .border(1.5.dp, BroadcastCyanBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 32.dp, vertical = 14.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.cup_subtitle),
                        style = MaterialTheme.typography.labelSmall.copy(color = StaminaGold, letterSpacing = 1.6.sp)
                    )
                    Text(
                        text = stringResource(R.string.kickoff_banner),
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 36.sp, color = Color.White)
                    )
                }
            }
        }

        // 2. GOAL CELEBRATION BROADCAST SWEEP
        AnimatedVisibility(
            visible = hud.phase == MatchPhase.GOAL_CELEBRATION,
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 1.05f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val isHomeGoal = hud.lastScoringTeam == Team.HOME
            val accent = if (isHomeGoal) TurfBright else ScoreRed
            Box(
                modifier = Modifier
                    .testTag("goal_celebration_banner")
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(0xEE091524),
                                if (isHomeGoal) Color(0xEE114D24) else Color(0xEE6E121B),
                                Color(0xEE091524)
                            )
                        )
                    )
                    .border(2.dp, accent, RoundedCornerShape(16.dp))
                    .padding(horizontal = 38.dp, vertical = 18.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = stringResource(R.string.goal_banner),
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 52.sp,
                            color = StaminaGold
                        )
                    )
                    Text(
                        text = if (isHomeGoal) stringResource(R.string.team_home_name) else stringResource(R.string.team_away_name),
                        style = MaterialTheme.typography.titleLarge.copy(color = Color.White)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${hud.homeScore}  -  ${hud.awayScore}",
                        style = MaterialTheme.typography.headlineMedium.copy(color = accent)
                    )
                }
            }
        }

        // 3. PAUSE & MATCH SETTINGS MODAL
        if (hud.phase == MatchPhase.PAUSED) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xAA060D17))
                    .padding(16.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .testTag("pause_modal")
                        .widthIn(max = 440.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.verticalGradient(listOf(BroadcastBlueMid, BroadcastBlueDark)))
                        .border(1.5.dp, BroadcastCyanBorder.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                        .padding(horizontal = 22.dp, vertical = 16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.pause_title),
                        style = MaterialTheme.typography.headlineMedium.copy(color = Color.White)
                    )

                    // Difficulty Selector
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.difficulty_label),
                            style = MaterialTheme.typography.labelLarge.copy(color = Color(0xFFB5DCFF), fontSize = 14.sp)
                        )
                        Difficulty.entries.forEach { diff ->
                            FilterChip(
                                selected = hud.difficulty == diff,
                                onClick = { onDifficultyChange(diff) },
                                label = {
                                    Text(
                                        text = stringResource(diff.labelRes),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TurfBright,
                                    selectedLabelColor = Color(0xFF042208)
                                ),
                                modifier = Modifier.testTag("diff_${diff.name.lowercase()}")
                            )
                        }
                    }

                    // Camera Mode Selector
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.camera_label),
                            style = MaterialTheme.typography.labelLarge.copy(color = Color(0xFFB5DCFF), fontSize = 14.sp)
                        )
                        FilterChip(
                            selected = hud.cameraMode == CameraMode.BROADCAST,
                            onClick = { onCameraModeChange(CameraMode.BROADCAST) },
                            label = { Text(stringResource(R.string.cam_broadcast), style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BroadcastBlueBright,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("cam_broadcast")
                        )
                        FilterChip(
                            selected = hud.cameraMode == CameraMode.DYNAMIC,
                            onClick = { onCameraModeChange(CameraMode.DYNAMIC) },
                            label = { Text(stringResource(R.string.cam_dynamic), style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BroadcastBlueBright,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("cam_dynamic")
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = onRestart,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("restart_match_button")
                        ) {
                            Text(
                                text = stringResource(R.string.action_restart),
                                style = MaterialTheme.typography.labelLarge.copy(color = Color.White)
                            )
                        }
                        Button(
                            onClick = onResume,
                            colors = ButtonDefaults.buttonColors(containerColor = TurfBright, contentColor = Color(0xFF042208)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("resume_match_button")
                        ) {
                            Text(
                                text = stringResource(R.string.action_resume),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onExitToMenu,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pause_exit_menu_button")
                    ) {
                        Text(
                            text = "VOLTAR AO MENU",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                        )
                    }
                }
            }
        }

        // 4. FULL-TIME MATCH SUMMARY MODAL
        if (hud.phase == MatchPhase.FULL_TIME) {
            val resultRes = when {
                hud.homeScore > hud.awayScore -> R.string.result_victory
                hud.homeScore < hud.awayScore -> R.string.result_defeat
                else -> R.string.result_draw
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xB8060D17))
                    .padding(16.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .testTag("fulltime_modal")
                        .widthIn(max = 460.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.verticalGradient(listOf(BroadcastBlueMid, BroadcastBlueDark)))
                        .border(1.8.dp, StaminaGold, RoundedCornerShape(16.dp))
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                ) {
                    Text(
                        text = stringResource(R.string.fulltime_title),
                        style = MaterialTheme.typography.labelLarge.copy(color = StaminaGold, letterSpacing = 1.6.sp)
                    )
                    Text(
                        text = stringResource(resultRes),
                        style = MaterialTheme.typography.headlineMedium.copy(color = Color.White)
                    )

                    // Final Score Header with Crests
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        OriginalTeamCrest(isHome = true, modifier = Modifier.size(34.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "${hud.homeScore}  -  ${hud.awayScore}",
                            style = MaterialTheme.typography.displayLarge.copy(fontSize = 40.sp, color = Color.White)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        OriginalTeamCrest(isHome = false, modifier = Modifier.size(34.dp))
                    }

                    // Match stats bar
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x77091424))
                            .padding(vertical = 8.dp, horizontal = 12.dp)
                    ) {
                        StatChip(stringResource(R.string.stat_shots), "${hud.homeShots} - ${hud.awayShots}")
                        StatChip(stringResource(R.string.stat_possession), "${hud.homePossessionPct}%")
                        StatChip(stringResource(R.string.stat_passes), "${hud.p1Passes}")
                        StatChip(stringResource(R.string.stat_dribbles), "${hud.p1Dribbles}")
                    }

                    if (reward != null) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xCC0D2B18))
                                .border(1.2.dp, TurfBright.copy(alpha = 0.8f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("career_reward_card")
                        ) {
                            Text(
                                text = "+${reward.xpEarned} XP DE CARREIRA",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    color = StaminaGold,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            )
                            Text(
                                text = "Seu jogador: ${reward.p1Goals} gol(s) • ${reward.p1Assists} assistência(s)",
                                style = MaterialTheme.typography.bodyMedium.copy(color = Color.White)
                            )
                            if (reward.leveledUp) {
                                Text(
                                    text = "SUBIU PARA O NÍVEL ${reward.levelAfter}! Atributos melhoraram.",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = TurfBright,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                )
                            } else {
                                Text(
                                    text = "Nível ${career.level} • faltam ${career.xpForNextLevel - career.xpIntoLevel} XP para o próximo",
                                    style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFBFE3FF))
                                )
                            }
                            reward.unlockedLabels.forEach { unlocked ->
                                Text(
                                    text = "Desbloqueado: $unlocked",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = StaminaGold,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = onExitToMenu,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("fulltime_exit_menu_button")
                        ) {
                            Text(
                                text = "MENU",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            )
                        }
                        Button(
                            onClick = onRestart,
                            colors = ButtonDefaults.buttonColors(containerColor = TurfBright, contentColor = Color(0xFF042208)),
                            modifier = Modifier
                                .weight(1.4f)
                                .height(48.dp)
                                .testTag("play_again_button")
                        ) {
                            Text(
                                text = stringResource(R.string.action_play_again),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, color = Color.White)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB5DCFF))
        )
    }
}
