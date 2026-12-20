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
import com.example.game.engine.AppearancePresets
import com.example.game.engine.CameraMode
import com.example.game.engine.Difficulty
import com.example.game.engine.GameMode
import com.example.game.engine.HudUiState
import com.example.game.engine.MatchPhase
import com.example.game.engine.MatchRewardSummary
import com.example.game.engine.PlayerProfile
import com.example.game.engine.Team
import com.example.ui.theme.BroadcastBlueBright
import com.example.ui.theme.BroadcastBlueDark
import com.example.ui.theme.BroadcastBlueMid
import com.example.ui.theme.BroadcastCyanBorder
import com.example.ui.theme.ScoreRed
import com.example.ui.theme.StaminaGold
import com.example.ui.theme.TurfBright

/**
 * Broadcast overlays for Kickoff, Goal celebration (featuring custom P1 name),
 * Pause & Settings modal, and Full-Time / Training summary with XP & Level-Up rewards.
 */
@Composable
fun MatchOverlays(
    hud: HudUiState,
    profile: PlayerProfile,
    reward: MatchRewardSummary?,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onBackToMenu: () -> Unit,
    onOpenCupBracket: () -> Unit,
    onDifficultyChange: (Difficulty) -> Unit,
    onCameraModeChange: (CameraMode) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = hud.phase == MatchPhase.PAUSED) {
        onResume()
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. KICKOFF BANNER
        AnimatedVisibility(
            visible = hud.phase == MatchPhase.KICKOFF && hud.gameMode != GameMode.TRAINING,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xDD0B1C32), Color(0xEE18497A), Color(0xDD0B1C32))))
                    .border(1.5.dp, BroadcastCyanBorder, RoundedCornerShape(14.dp))
                    .padding(horizontal = 32.dp, vertical = 14.dp)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (hud.gameMode == GameMode.CHAMPIONSHIP) stringResource(R.string.cup_subtitle) else stringResource(R.string.quick_match_subtitle),
                        style = MaterialTheme.typography.labelSmall.copy(color = StaminaGold, letterSpacing = 1.6.sp)
                    )
                    Text(
                        text = stringResource(R.string.kickoff_banner),
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 36.sp, color = Color.White)
                    )
                }
            }
        }

        // 2. GOAL CELEBRATION SWEEP
        AnimatedVisibility(
            visible = hud.phase == MatchPhase.GOAL_CELEBRATION,
            enter = fadeIn() + scaleIn(initialScale = 0.8f),
            exit = fadeOut() + scaleOut(targetScale = 1.05f),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val isHomeGoal = hud.lastScoringTeam == Team.HOME
            val accent = if (isHomeGoal) TurfBright else ScoreRed
            val scorerLine = when {
                hud.lastScorerWasP1 -> "${profile.name} #${profile.jerseyNumber}!"
                isHomeGoal -> stringResource(R.string.team_home_name)
                else -> hud.awayClub.name
            }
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
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 52.sp, color = StaminaGold)
                    )
                    Text(
                        text = scorerLine,
                        style = MaterialTheme.typography.titleLarge.copy(color = Color.White)
                    )
                    if (hud.gameMode != GameMode.TRAINING) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "${hud.homeScore}  -  ${hud.awayScore}",
                            style = MaterialTheme.typography.headlineMedium.copy(color = accent)
                        )
                    }
                }
            }
        }

        // 3. PAUSE MODAL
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
                        .widthIn(max = 460.dp)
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

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(stringResource(R.string.difficulty_label), style = MaterialTheme.typography.labelLarge.copy(color = Color(0xFFB5DCFF), fontSize = 14.sp))
                        Difficulty.entries.forEach { diff ->
                            FilterChip(
                                selected = hud.difficulty == diff,
                                onClick = { onDifficultyChange(diff) },
                                label = { Text(stringResource(diff.labelRes), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)) },
                                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = TurfBright, selectedLabelColor = Color(0xFF042208)),
                                modifier = Modifier.testTag("diff_${diff.name.lowercase()}")
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(stringResource(R.string.camera_label), style = MaterialTheme.typography.labelLarge.copy(color = Color(0xFFB5DCFF), fontSize = 14.sp))
                        FilterChip(
                            selected = hud.cameraMode == CameraMode.BROADCAST,
                            onClick = { onCameraModeChange(CameraMode.BROADCAST) },
                            label = { Text(stringResource(R.string.cam_broadcast), style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BroadcastBlueBright, selectedLabelColor = Color.White),
                            modifier = Modifier.testTag("cam_broadcast")
                        )
                        FilterChip(
                            selected = hud.cameraMode == CameraMode.DYNAMIC,
                            onClick = { onCameraModeChange(CameraMode.DYNAMIC) },
                            label = { Text(stringResource(R.string.cam_dynamic), style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = BroadcastBlueBright, selectedLabelColor = Color.White),
                            modifier = Modifier.testTag("cam_dynamic")
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = onBackToMenu,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("pause_menu_button")
                        ) {
                            Text(stringResource(R.string.action_back_menu), style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, color = Color.White))
                        }
                        OutlinedButton(
                            onClick = onRestart,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("restart_match_button")
                        ) {
                            Text(stringResource(R.string.action_restart), style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, color = Color.White))
                        }
                        Button(
                            onClick = onResume,
                            colors = ButtonDefaults.buttonColors(containerColor = TurfBright, contentColor = Color(0xFF042208)),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("resume_match_button")
                        ) {
                            Text(stringResource(R.string.action_resume), style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold))
                        }
                    }
                }
            }
        }

        // 4. FULL-TIME / TRAINING SUMMARY WITH XP & LEVEL-UP REWARDS
        if (hud.phase == MatchPhase.FULL_TIME) {
            val isTraining = hud.gameMode == GameMode.TRAINING
            val isCup = hud.gameMode == GameMode.CHAMPIONSHIP
            val headerTitle = when {
                isTraining -> stringResource(R.string.training_done_title)
                reward?.wonCupTrophy == true -> stringResource(R.string.cup_champion_banner)
                else -> stringResource(R.string.fulltime_title)
            }
            val resultText = when {
                isTraining -> "Ótimo treino, ${profile.name}!"
                hud.homeScore > hud.awayScore -> stringResource(R.string.result_victory)
                hud.homeScore < hud.awayScore -> stringResource(R.string.result_defeat)
                else -> stringResource(R.string.result_draw)
            }
            val homeKit = AppearancePresets.homeKits[profile.homeKitIdx]

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xC2060D17))
                    .padding(16.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .testTag("fulltime_modal")
                        .widthIn(max = 490.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.verticalGradient(listOf(BroadcastBlueMid, BroadcastBlueDark)))
                        .border(1.8.dp, StaminaGold, RoundedCornerShape(16.dp))
                        .padding(horizontal = 22.dp, vertical = 14.dp)
                ) {
                    Text(headerTitle, style = MaterialTheme.typography.labelLarge.copy(color = StaminaGold, letterSpacing = 1.6.sp))
                    Text(resultText, style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp, color = Color.White))

                    if (!isTraining) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            ClubShieldBadge(
                                primary = Color(homeKit.primaryR, homeKit.primaryG, homeKit.primaryB),
                                accent = Color(homeKit.accentR, homeKit.accentG, homeKit.accentB),
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("${hud.homeScore}  -  ${hud.awayScore}", style = MaterialTheme.typography.displayLarge.copy(fontSize = 36.sp, color = Color.White))
                            Spacer(modifier = Modifier.width(12.dp))
                            ClubShieldBadge(
                                primary = Color(hud.awayClub.jerseyR, hud.awayClub.jerseyG, hud.awayClub.jerseyB),
                                accent = Color(hud.awayClub.accentR, hud.awayClub.accentG, hud.awayClub.accentB),
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }

                    // XP & Level-Up Reward Strip
                    if (reward != null) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x99103D22))
                                .border(1.dp, TurfBright, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "+${reward.xpGained} XP",
                                style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, color = TurfBright)
                            )
                            if (reward.levelsGained > 0) {
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "${stringResource(R.string.level_up_banner)} (+${reward.pointsGained} PONTOS)",
                                    style = MaterialTheme.typography.labelLarge.copy(color = StaminaGold)
                                )
                            } else {
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "NÍVEL ${profile.level}  •  XP ${profile.xp}/${profile.xpForNextLevel}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = Color.White)
                                )
                            }
                        }
                    }

                    // Match Stats Strip
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x77091424))
                            .padding(vertical = 7.dp, horizontal = 12.dp)
                    ) {
                        StatChip(stringResource(R.string.stat_p1_goals), "${hud.p1Goals}")
                        StatChip(stringResource(R.string.stat_passes), "${hud.p1Passes}")
                        StatChip(stringResource(R.string.stat_dribbles), "${hud.p1Dribbles}")
                        if (!isTraining) {
                            StatChip(stringResource(R.string.stat_possession), "${hud.homePossessionPct}%")
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = onBackToMenu,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("fulltime_menu_button")
                        ) {
                            Text(stringResource(R.string.action_back_menu), style = MaterialTheme.typography.labelLarge.copy(color = Color.White))
                        }

                        if (isCup) {
                            Button(
                                onClick = onOpenCupBracket,
                                colors = ButtonDefaults.buttonColors(containerColor = StaminaGold, contentColor = Color(0xFF211300)),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("cup_continue_button")
                            ) {
                                Text(stringResource(R.string.action_next_round), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold))
                            }
                        } else {
                            Button(
                                onClick = onRestart,
                                colors = ButtonDefaults.buttonColors(containerColor = TurfBright, contentColor = Color(0xFF042208)),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("play_again_button")
                            ) {
                                Text(stringResource(R.string.action_play_again), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold))
                            }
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
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, color = Color.White))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB5DCFF)))
    }
}
