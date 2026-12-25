package com.example.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.engine.PlayerProfile
import com.example.ui.theme.BroadcastCyanBorder
import com.example.ui.theme.StaminaGold
import com.example.ui.theme.TurfBright

/** Main menu: game modes on the left, Player 1 live in 3D on the right. */
@Composable
fun MainMenuOverlay(
    profile: PlayerProfile,
    onOpenTrainingHub: () -> Unit,
    onOpenQuickMatch: () -> Unit,
    onOpenChampionship: () -> Unit,
    onOpenLeague: () -> Unit,
    onStartPenalties: () -> Unit,
    onStartTimeAttack: () -> Unit,
    onOpenCustomize: () -> Unit,
    onOpenEvolution: () -> Unit,
    onOpenTransfers: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleMusic: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.horizontalGradient(0f to Color(0xE6050D18), 0.46f to Color(0x99071322), 0.66f to Color(0x00071322), 1f to Color(0x33050D18)))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("SOCIETY", style = hudText(38.sp, weight = FontWeight.ExtraBold, spacing = 2.sp, shadow = true))
                        Spacer(Modifier.width(8.dp))
                        Text("7v7", style = hudText(38.sp, TurfBright, FontWeight.ExtraBold, shadow = true))
                    }
                    Text("DO CAMPINHO AO TOPO DO MUNDO", style = hudText(12.sp, StaminaGold, spacing = 2.sp))
                }
                PlayerChip(profile, onOpenEvolution)
                Spacer(Modifier.width(6.dp))
                GlassIconButton(
                    if (profile.musicOn) Icons.Filled.MusicNote else Icons.Filled.MusicOff, "Alternar música",
                    onToggleMusic, Modifier.testTag("menu_music_button")
                )
                GlassIconButton(
                    if (profile.soundOn) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff, "Alternar som",
                    onToggleSound, Modifier.testTag("menu_sound_button")
                )
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f).fillMaxWidth(0.60f)
            ) {
                ModeCard(
                    "JOGAR COLETIVO", "Partida 7v7 contra o rival que você escolher", Icons.Filled.SportsSoccer, TurfBright,
                    "mode_quick_card", onOpenQuickMatch, Modifier.weight(1.25f), badge = "JOGAR", hero = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    ModeCard(
                        "CAMPEONATO", "Troféus: ${profile.trophiesWon}", Icons.Filled.EmojiEvents, StaminaGold,
                        "mode_cup_card", onOpenChampionship, Modifier.weight(1f), badge = cupStageLabel(profile.cupStage)
                    )
                    val league = profile.league
                    ModeCard(
                        "LIGA", if (league.finished) "Temporada encerrada" else "Rodada ${league.round + 1} de ${league.totalRounds}",
                        Icons.Filled.FormatListNumbered, BroadcastCyanBorder, "mode_league_card", onOpenLeague, Modifier.weight(1f),
                        badge = "${league.positionOf(profile.currentClubId)}º"
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                    ModeCard(
                        "PÊNALTIS", "Bata e defenda", Icons.Filled.GpsFixed, Color(0xFFFF7A4D),
                        "mode_penalty_card", onStartPenalties, Modifier.weight(1f), badge = "${profile.shootoutsWon} V"
                    )
                    ModeCard(
                        "CONTRA O RELÓGIO", "Gol vale +15 s", Icons.Filled.Timer, Color(0xFFC08BFF),
                        "mode_time_card", onStartTimeAttack, Modifier.weight(1f), badge = "REC ${profile.bestTimeAttack}"
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                val offers = profile.pendingOfferClubIds.size
                GameButton("TREINOS", onOpenTrainingHub, Modifier.weight(1f).testTag("mode_training_card"), Icons.Filled.FitnessCenter, highlight = false, fontSize = 15.sp)
                GameButton("MEU JOGADOR", onOpenCustomize, Modifier.weight(1f).testTag("menu_customize_button"), Icons.Filled.Person, BroadcastCyanBorder, highlight = false, fontSize = 15.sp)
                GameButton(
                    if (profile.skillPoints > 0) "EVOLUÇÃO +${profile.skillPoints}" else "EVOLUÇÃO", onOpenEvolution,
                    Modifier.weight(1f).testTag("menu_evolution_button"), Icons.Filled.TrendingUp, TurfBright, highlight = profile.skillPoints > 0, fontSize = 15.sp
                )
                GameButton(
                    if (offers > 0) "PROPOSTAS ($offers)" else "PROPOSTAS", onOpenTransfers,
                    Modifier.weight(1f).testTag("menu_transfers_button"), Icons.Filled.Handshake, StaminaGold, highlight = offers > 0, fontSize = 15.sp
                )
            }
        }
    }
}

fun cupStageLabel(stage: Int): String = when (stage) {
    0 -> "QUARTAS"
    1 -> "SEMI"
    2 -> "FINAL"
    3 -> "CAMPEÃO"
    else -> "NOVA COPA"
}

@Composable
private fun PlayerChip(profile: PlayerProfile, onClick: () -> Unit) {
    val click = LocalUiClick.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .gamePanel(shape = SlantShape(bottomLeft = 14.dp))
            .clickable(role = Role.Button, onClickLabel = "Evolução") { click(); onClick() }
            .padding(start = 20.dp, end = 8.dp, top = 5.dp, bottom = 5.dp)
    ) {
        Column(Modifier.width(150.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = hudText(17.sp, weight = FontWeight.ExtraBold), modifier = Modifier.weight(1f))
                Text("${profile.overallRating}", style = hudText(20.sp, StaminaGold, FontWeight.ExtraBold))
            }
            MeterBar(profile.xp.toFloat() / profile.xpForNextLevel, Modifier.fillMaxWidth(), 6.dp, listOf(Color(0xFF2FAF4A), TurfBright))
            Text("NÍVEL ${profile.level}  •  ${profile.currentClub.name}", maxLines = 1, overflow = TextOverflow.Ellipsis, style = hudText(11.sp, SoftBlue, FontWeight.Medium))
        }
        Spacer(Modifier.width(8.dp))
        ChibiPortraitAvatar(profile, Modifier.size(46.dp).clip(CircleShape).border(2.dp, BroadcastCyanBorder, CircleShape))
    }
}

@Composable
private fun ModeCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String = "",
    hero: Boolean = false
) {
    val click = LocalUiClick.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .testTag(tag)
            .fillMaxSize()
            .clip(PanelShape)
            .background(
                if (hero) Brush.horizontalGradient(listOf(Color(0xF01C6B36), Color(0xE0104527), Color(0xCC0B2A3C)))
                else Brush.horizontalGradient(listOf(Color(0xEA15395F), Color(0xD20B2036)))
            )
            .border(1.4.dp, Brush.horizontalGradient(listOf(accent, accent.copy(alpha = 0.25f))), PanelShape)
            .clickable(role = Role.Button) { click(); onClick() }
            .padding(horizontal = 14.dp)
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(if (hero) 40.dp else 27.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = hudText(if (hero) 27.sp else 18.sp, weight = FontWeight.ExtraBold, spacing = 0.8.sp))
            Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = hudText(if (hero) 14.sp else 12.5.sp, SoftBlue, FontWeight.Medium, 0.3.sp))
        }
        if (badge.isNotEmpty()) Badge(badge, accent, filled = hero)
    }
}
