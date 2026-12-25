package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.engine.CameraMode
import com.example.game.engine.Difficulty
import com.example.game.engine.GameMode
import com.example.game.engine.HudUiState
import com.example.game.engine.MatchPhase
import com.example.game.engine.MatchRewardSummary
import com.example.game.engine.PlayerProfile
import com.example.game.engine.Team
import com.example.game.engine.TrainingDrill
import com.example.ui.theme.BroadcastCyanBorder
import com.example.ui.theme.ScoreRed
import com.example.ui.theme.StaminaGold
import com.example.ui.theme.TurfBright

/** Banners and dialogs over the match: kickoff, goal, pause and the final report. */
@Composable
fun MatchOverlays(
    hud: HudUiState,
    profile: PlayerProfile,
    reward: MatchRewardSummary?,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onBackToMenu: () -> Unit,
    onContinueCompetition: () -> Unit,
    onOpenTransfers: () -> Unit,
    onDifficultyChange: (Difficulty) -> Unit,
    onCameraModeChange: (CameraMode) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = hud.phase == MatchPhase.PAUSED) { onResume() }
    Box(modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = hud.phase == MatchPhase.KICKOFF && hud.gameMode != GameMode.TRAINING,
            enter = fadeIn() + scaleIn(initialScale = 0.9f), exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) { KickoffBanner(hud, profile) }

        AnimatedVisibility(
            visible = hud.phase == MatchPhase.GOAL_CELEBRATION,
            enter = fadeIn() + scaleIn(initialScale = 0.7f), exit = fadeOut() + scaleOut(targetScale = 1.08f),
            modifier = Modifier.align(Alignment.Center)
        ) { GoalBanner(hud, profile) }

        when (hud.phase) {
            MatchPhase.PAUSED -> PauseDialog(hud, onResume, onRestart, onBackToMenu, onDifficultyChange, onCameraModeChange)
            MatchPhase.FULL_TIME -> FullTimeReport(hud, profile, reward, onRestart, onBackToMenu, onContinueCompetition, onOpenTransfers)
            else -> Unit
        }
    }
}

@Composable
private fun KickoffBanner(hud: HudUiState, profile: PlayerProfile) {
    val kit = profile.activeHomeKit()
    val home = Color(kit.primaryR, kit.primaryG, kit.primaryB)
    val away = hud.awayClub.shirtColor()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(SlantShape(bottomLeft = 26.dp, topRight = 26.dp))
            .background(Brush.horizontalGradient(0f to home.copy(alpha = 0.95f), 0.32f to Color(0xF20B1D33), 0.68f to Color(0xF20B1D33), 1f to away.copy(alpha = 0.95f)))
            .padding(horizontal = 40.dp, vertical = 12.dp)
    ) {
        ClubShieldBadge(home, Color(kit.accentR, kit.accentG, kit.accentB), Modifier.size(58.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 26.dp)) {
            Text("${profile.currentClub.code}  x  ${hud.awayClub.code}", style = hudText(34.sp, weight = FontWeight.ExtraBold, shadow = true))
            Text(if (hud.gameMode == GameMode.TIME_ATTACK) "GOL VALE +15 SEGUNDOS" else "BOLA ROLANDO!", style = hudText(15.sp, StaminaGold, spacing = 2.sp))
        }
        ClubShieldBadge(away, hud.awayClub.accentColor(), Modifier.size(58.dp))
    }
}

@Composable
private fun GoalBanner(hud: HudUiState, profile: PlayerProfile) {
    val ours = hud.lastScoringTeam == Team.HOME
    val accent = if (ours) TurfBright else ScoreRed
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .testTag("goal_celebration_banner")
            .clip(SlantShape(bottomLeft = 34.dp, topRight = 34.dp))
            .background(Brush.horizontalGradient(listOf(Color(0x00071322), if (ours) Color(0xF0135C2B) else Color(0xF07A1520), Color(0x00071322))))
            .padding(horizontal = 90.dp, vertical = 10.dp)
    ) {
        Text(if (ours) "GOOOOOL!" else "GOL DO RIVAL", style = hudText(if (ours) 66.sp else 44.sp, if (ours) StaminaGold else Color.White, FontWeight.ExtraBold, 3.sp, shadow = true))
        Text(
            when {
                hud.lastScorerWasP1 -> "${profile.name}  #${profile.jerseyNumber}"
                ours && hud.lastGoalHadP1Assist -> "ASSISTÊNCIA DE ${profile.name}"
                ours -> profile.currentClub.name
                else -> hud.awayClub.name
            },
            style = hudText(21.sp, weight = FontWeight.ExtraBold, shadow = true)
        )
        if (hud.gameMode == GameMode.TIME_ATTACK) Text(if (ours) "+15 SEGUNDOS" else "-10 SEGUNDOS", style = hudText(19.sp, accent, FontWeight.ExtraBold))
    }
}

@Composable
private fun Dialog(tag: String, accent: Color, maxWidth: Int, content: @Composable ColumnScope.() -> Unit) {
    // Swallows taps so the controls underneath stay quiet while a dialog is open.
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xA6050D18))
            .clickable(interactionSource = null, indication = null) {}
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(9.dp),
            modifier = Modifier
                .testTag(tag)
                .widthIn(max = maxWidth.dp)
                .fillMaxWidth()
                .gamePanel(accent)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 13.dp),
            content = content
        )
    }
}

@Composable
private fun <T> OptionRow(label: String, options: List<Pair<T, String>>, selected: T, tag: String, onSelect: (T) -> Unit) {
    val click = LocalUiClick.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text(label, style = hudText(15.sp, SoftBlue), modifier = Modifier.width(104.dp))
        for ((value, text) in options) {
            val on = value == selected
            Text(
                text, textAlign = TextAlign.Center, maxLines = 1,
                style = hudText(15.sp, if (on) InkNavy else Color.White, FontWeight.ExtraBold),
                modifier = Modifier
                    .testTag("${tag}_${text.lowercase()}")
                    .weight(1f)
                    .clip(ChipShape)
                    .background(if (on) TurfBright else Color(0x99102C49))
                    .border(1.dp, if (on) TurfBright else BroadcastCyanBorder.copy(alpha = 0.4f), ChipShape)
                    .clickable(role = Role.RadioButton) { click(); onSelect(value) }
                    .padding(vertical = 11.dp)
            )
        }
    }
}

@Composable
private fun PauseDialog(
    hud: HudUiState,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onBackToMenu: () -> Unit,
    onDifficultyChange: (Difficulty) -> Unit,
    onCameraModeChange: (CameraMode) -> Unit
) {
    val official = hud.gameMode.isOfficial
    Dialog("pause_modal", BroadcastCyanBorder, 560) {
        Text("PARTIDA PAUSADA", style = hudText(28.sp, weight = FontWeight.ExtraBold, spacing = 1.sp))
        if (!official) {
            OptionRow("DIFICULDADE", Difficulty.entries.map { it to stringResource(it.labelRes) }, hud.difficulty, "diff", onDifficultyChange)
        }
        if (hud.gameMode != GameMode.PENALTIES) {
            OptionRow("CÂMERA", listOf(CameraMode.BROADCAST to "TV", CameraMode.DYNAMIC to "PERTO"), hud.cameraMode, "cam", onCameraModeChange)
        }
        if (official) {
            Text("Jogo oficial: sair agora conta como derrota por 3 a 0.", style = hudText(15.sp, StaminaGold, FontWeight.Medium))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            GameButton(
                if (official) "ABANDONAR" else "MENU", onBackToMenu, Modifier.weight(1f).testTag("pause_menu_button"),
                Icons.Filled.Home, if (official) ScoreRed else BroadcastCyanBorder, highlight = false
            )
            if (!official) GameButton("REINICIAR", onRestart, Modifier.weight(1f).testTag("restart_match_button"), Icons.Filled.Refresh, BroadcastCyanBorder, highlight = false)
            GameButton("CONTINUAR", onResume, Modifier.weight(1.2f).testTag("resume_match_button"), Icons.Filled.PlayArrow)
        }
    }
}

@Composable
private fun FullTimeReport(
    hud: HudUiState,
    profile: PlayerProfile,
    reward: MatchRewardSummary?,
    onRestart: () -> Unit,
    onBackToMenu: () -> Unit,
    onContinueCompetition: () -> Unit,
    onOpenTransfers: () -> Unit
) {
    val training = hud.gameMode == GameMode.TRAINING
    val shootout = hud.gameMode == GameMode.PENALTIES
    val won = hud.homeScore > hud.awayScore
    val accent = if (training || won) StaminaGold else if (hud.homeScore == hud.awayScore) BroadcastCyanBorder else ScoreRed
    val offers = reward?.newOfferClubs.orEmpty()
    val title = when {
        reward?.headline?.isNotEmpty() == true -> reward.headline
        training -> "TREINO CONCLUÍDO"
        won -> "VITÓRIA!"
        hud.homeScore == hud.awayScore -> "EMPATE"
        else -> "DERROTA"
    }
    Dialog("fulltime_modal", accent, 640) {
        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = hudText(30.sp, accent, FontWeight.ExtraBold, 1.5.sp))

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
            ChibiPortraitAvatar(profile, Modifier.size(64.dp).clip(CircleShape).border(2.5.dp, accent, CircleShape))
            Spacer(Modifier.width(18.dp))
            if (training) {
                Text(
                    if (hud.trainingDrill == TrainingDrill.FREE) "${hud.p1Goals} GOLS" else "${reward?.drillScore ?: hud.drillScore} PONTOS",
                    style = hudText(38.sp, weight = FontWeight.ExtraBold)
                )
                val medal = reward?.drillMedal.orEmpty()
                if (medal.isNotEmpty()) {
                    Spacer(Modifier.width(16.dp))
                    Badge("MEDALHA $medal", when (medal) { "OURO" -> StaminaGold; "PRATA" -> Color(0xFFDCE6F2); "BRONZE" -> Color(0xFFE69850); else -> TurfBright }, filled = true)
                }
            } else {
                val kit = profile.activeHomeKit()
                ClubShieldBadge(Color(kit.primaryR, kit.primaryG, kit.primaryB), Color(kit.accentR, kit.accentG, kit.accentB), Modifier.size(42.dp))
                Text("  ${hud.homeScore} - ${hud.awayScore}  ", style = hudText(46.sp, weight = FontWeight.ExtraBold))
                ClubShieldBadge(hud.awayClub.shirtColor(), hud.awayClub.accentColor(), Modifier.size(42.dp))
                if (!shootout) {
                    Spacer(Modifier.width(20.dp))
                    val rating = reward?.matchRating ?: hud.liveMatchRating
                    val color = if (rating >= 8.5f) StaminaGold else if (rating >= 7.2f) TurfBright else BroadcastCyanBorder
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.testTag("match_rating_badge")) {
                        Text("NOTA", style = hudText(12.sp, color))
                        Text("%.1f".format(rating), style = hudText(32.sp, color, FontWeight.ExtraBold))
                    }
                }
            }
        }

        if (reward?.isMotm == true) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.testTag("motm_ribbon").clip(SlantShape(bottomLeft = 10.dp, topRight = 10.dp)).background(StaminaGold).padding(horizontal = 24.dp, vertical = 3.dp)
            ) {
                Icon(Icons.Filled.Star, null, tint = InkNavy, modifier = Modifier.size(18.dp))
                Text(" CRAQUE DO JOGO  •  +100 XP E +1 PONTO", style = hudText(15.sp, InkNavy, FontWeight.ExtraBold))
            }
        }

        if (!shootout) {
            Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth().clip(CardShape).background(Color(0x66050D18)).padding(vertical = 6.dp)) {
                Stat("GOLS", hud.p1Goals)
                Stat("PASSES", hud.p1Passes)
                Stat("DRIBLES", hud.p1Dribbles)
                if (!training) {
                    Stat("ASSIST.", hud.p1Assists)
                    Stat("DESARMES", hud.p1Tackles)
                    Stat("POSSE %", hud.homePossessionPct)
                }
            }
        }

        if (reward != null) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("+${reward.xpGained} XP", style = hudText(20.sp, TurfBright, FontWeight.ExtraBold))
                    Spacer(Modifier.weight(1f))
                    Text(
                        if (reward.levelsGained > 0) "SUBIU PARA O NÍVEL ${profile.level}!" else "NÍVEL ${profile.level}",
                        style = hudText(15.sp, if (reward.levelsGained > 0) StaminaGold else SoftBlue, FontWeight.ExtraBold)
                    )
                    if (reward.pointsGained > 0) {
                        Spacer(Modifier.width(10.dp))
                        Badge("+${reward.pointsGained} PONTOS", StaminaGold, filled = true)
                    }
                }
                MeterBar(profile.xp.toFloat() / profile.xpForNextLevel, Modifier.fillMaxWidth(), 9.dp, listOf(Color(0xFF2FAF4A), TurfBright))
            }
        }
        if (offers.isNotEmpty()) {
            Text(
                "NOVA PROPOSTA: ${offers.joinToString { it.name }}", maxLines = 1, overflow = TextOverflow.Ellipsis,
                style = hudText(16.sp, StaminaGold, FontWeight.ExtraBold), modifier = Modifier.testTag("new_offer_alert_banner")
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            GameButton("MENU", onBackToMenu, Modifier.weight(1f).testTag("fulltime_menu_button"), Icons.Filled.Home, BroadcastCyanBorder, highlight = false)
            if (offers.isNotEmpty()) GameButton("VER PROPOSTAS", onOpenTransfers, Modifier.weight(1.2f).testTag("fulltime_transfers_button"), Icons.Filled.Handshake, StaminaGold)
            if (hud.gameMode.isOfficial) GameButton("CONTINUAR", onContinueCompetition, Modifier.weight(1.2f).testTag("cup_continue_button"), Icons.Filled.EmojiEvents)
            else GameButton("JOGAR DE NOVO", onRestart, Modifier.weight(1.2f).testTag("play_again_button"), Icons.Filled.Refresh)
        }
    }
}

@Composable
private fun Stat(label: String, value: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$value", style = hudText(21.sp, weight = FontWeight.ExtraBold))
        Text(label, style = hudText(11.5.sp, SoftBlue))
    }
}
