package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.ui.theme.BroadcastBlueBright
import com.example.ui.theme.BroadcastBlueDark
import com.example.ui.theme.BroadcastBlueMid
import com.example.ui.theme.BroadcastCyanBorder
import com.example.ui.theme.ScoreRed
import com.example.ui.theme.StaminaAmber
import com.example.ui.theme.StaminaGold
import com.example.ui.theme.TurfBright

/**
 * Broadcast Main Menu floating over the live animated 3D night stadium.
 * Full Player Career Hub: Club contract, Transfers, Training Hub, Quick 7v7 Match,
 * Multi-Championships, Customizer, and RPG Evolution.
 */
@Composable
fun MainMenuOverlay(
    profile: PlayerProfile,
    soundEnabled: Boolean,
    onOpenTrainingHub: () -> Unit,
    onOpenQuickMatch: () -> Unit,
    onOpenChampionship: () -> Unit,
    onOpenCustomize: () -> Unit,
    onOpenEvolution: () -> Unit,
    onOpenTransfers: () -> Unit,
    onToggleSound: () -> Unit,
    modifier: Modifier = Modifier
) {
    val club = profile.currentClub
    val offerCount = profile.pendingOfferClubIds.size

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xB8060E1A), Color(0x66060E1A), Color(0xB8060E1A))
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Title Bar
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.app_name).uppercase(),
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 30.sp, lineHeight = 30.sp, color = Color.White)
                    )
                    Text(
                        text = "MODO CARREIRA 7v7 • TREINOS, PROPOSTAS & CAMPEONATOS",
                        style = MaterialTheme.typography.labelSmall.copy(color = StaminaGold, letterSpacing = 1.2.sp)
                    )
                }

                IconButton(
                    onClick = onToggleSound,
                    modifier = Modifier
                        .testTag("menu_sound_button")
                        .background(Color(0x990D223B), CircleShape)
                        .border(1.dp, BroadcastCyanBorder.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                        contentDescription = stringResource(R.string.cd_sound_toggle),
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Main 2-Column Content: Left Player Career Hero Card | Right 3 Game Mode Cards
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                // LEFT: Player Career Hero Card + Club, Customize & Evolution Buttons
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .weight(0.47f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xE0143A64), Color(0xE60B1D34))))
                        .border(1.5.dp, BroadcastCyanBorder.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                        .padding(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ChibiPortraitAvatar(
                                profile = profile,
                                modifier = Modifier
                                    .size(62.dp)
                                    .clip(CircleShape)
                                    .border(2.2.dp, StaminaGold, CircleShape)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = profile.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 20.sp, color = Color.White),
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(StaminaGold)
                                            .padding(horizontal = 6.dp, vertical = 1.dp)
                                    ) {
                                        Text(
                                            text = "OVR ${profile.overallRating}",
                                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, color = Color(0xFF1F1200))
                                        )
                                    }
                                }
                                Text(
                                    text = "#${profile.jerseyNumber} • ${profile.position.code} • NÍVEL ${profile.level}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB8E2FF), fontSize = 10.5.sp)
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                val xpFrac = (profile.xp.toFloat() / profile.xpForNextLevel.coerceAtLeast(1)).coerceIn(0f, 1f)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFF071322))
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(xpFrac)
                                            .height(6.dp)
                                            .background(Brush.horizontalGradient(listOf(StaminaAmber, TurfBright)))
                                    )
                                }
                                Text(
                                    text = "XP ${profile.xp}/${profile.xpForNextLevel}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFD5E9FF), fontSize = 9.5.sp)
                                )
                            }
                        }

                        // Active Club Strip & Career Metrics
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x88081526))
                                .border(1.dp, BroadcastCyanBorder.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                ClubShieldBadge(
                                    primary = Color(club.jerseyR, club.jerseyG, club.jerseyB),
                                    accent = Color(club.accentR, club.accentG, club.accentB),
                                    modifier = Modifier.size(26.dp)
                                )
                                Column {
                                    Text(
                                        text = club.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, color = Color.White)
                                    )
                                    Text(
                                        text = if (club.xpBonusPct > 0) "${club.divisionName} • +${club.xpBonusPct}% XP" else club.divisionName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, color = TurfBright)
                                    )
                                }
                            }
                            val avgStr = if (profile.ratedMatches > 0) "%.1f".format(profile.averageRating) else "--"
                            Text(
                                text = "G:${profile.careerGoals} • A:${profile.careerAssists} • ★$avgStr • MVP:${profile.careerMotm}",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, color = StaminaGold)
                            )
                        }
                    }

                    // Bottom Action Row: Club/Transfers, Customize, Evolution
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = onOpenTransfers,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (offerCount > 0) StaminaGold else Color(0xCC133A63),
                                contentColor = if (offerCount > 0) Color(0xFF1F1200) else Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("menu_transfers_button")
                        ) {
                            Icon(Icons.Filled.Handshake, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (offerCount > 0) "PROPOSTAS DE CLUBES ($offerCount NOVA!)" else "CARREIRA & PROPOSTAS DE CLUBES",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedButton(
                                onClick = onOpenCustomize,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("menu_customize_button")
                            ) {
                                Icon(Icons.Filled.Person, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.btn_customize),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp, color = Color.White)
                                )
                            }

                            Button(
                                onClick = onOpenEvolution,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (profile.skillPoints > 0) TurfBright else BroadcastBlueBright,
                                    contentColor = if (profile.skillPoints > 0) Color(0xFF042208) else Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("menu_evolution_button")
                            ) {
                                Icon(Icons.Filled.TrendingUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                val ptsSuffix = if (profile.skillPoints > 0) " (+${profile.skillPoints})" else ""
                                Text(
                                    text = "${stringResource(R.string.btn_evolution)}$ptsSuffix",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold)
                                )
                            }
                        }
                    }
                }

                // RIGHT: 3 Core Game Mode Selection Cards
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(0.53f).fillMaxHeight()
                ) {
                    ModeCard(
                        title = "TREINOS & HABILIDADES",
                        subtitle = "Finalização, Toques, Condução e Treino Livre • Ganhe pontos",
                        badge = "4 MODOS",
                        icon = Icons.Filled.FitnessCenter,
                        accent = TurfBright,
                        testTag = "mode_training_card",
                        onClick = onOpenTrainingHub,
                        modifier = Modifier.weight(1f)
                    )
                    ModeCard(
                        title = stringResource(R.string.mode_quick_title),
                        subtitle = stringResource(R.string.mode_quick_desc),
                        badge = "7v7",
                        icon = Icons.Filled.SportsSoccer,
                        accent = BroadcastCyanBorder,
                        testTag = "mode_quick_card",
                        onClick = onOpenQuickMatch,
                        modifier = Modifier.weight(1f)
                    )
                    val cupBadge = when (profile.cupStage) {
                        0 -> "QUARTAS"
                        1 -> "SEMIFINAL"
                        2 -> "FINAL"
                        3 -> "CAMPEÃO"
                        else -> "NOVA COPA"
                    }
                    ModeCard(
                        title = "CAMPEONATOS",
                        subtitle = "${profile.activeTournament.title} • Troféus: ${profile.trophiesWon}",
                        badge = cupBadge,
                        icon = Icons.Filled.EmojiEvents,
                        accent = StaminaGold,
                        testTag = "mode_cup_card",
                        onClick = onOpenChampionship,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun ModeCard(
    title: String,
    subtitle: String,
    badge: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xE0102845), Color(0xCC0A182B))))
            .border(1.4.dp, accent.copy(alpha = 0.72f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.20f))
                .border(1.2.dp, accent, CircleShape)
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, color = Color.White)
            )
            Text(
                text = subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp, color = Color(0xFFC5DFF8))
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.22f))
                .border(1.dp, accent, RoundedCornerShape(8.dp))
                .padding(horizontal = 9.dp, vertical = 4.dp)
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, color = accent)
            )
        }
    }
}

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
    BackHandler(onBack = onBack)
    val opponents = ClubCatalog.availableOpponentsFor(currentClubId)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xBB060E1A))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(BroadcastBlueMid.copy(alpha = 0.94f), BroadcastBlueDark.copy(alpha = 0.96f))))
                .border(1.5.dp, BroadcastCyanBorder.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("quick_back_button")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = Color.White)
                }
                Text(
                    text = "${stringResource(R.string.mode_quick_title)}  •  ${stringResource(R.string.choose_opponent)}",
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp, color = Color.White)
                )
            }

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
                            .width(118.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) Color(0xFF1A4E82) else Color(0x880B1A2E))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) TurfBright else BroadcastCyanBorder.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { onSelectRival(club) }
                            .padding(10.dp)
                            .testTag("rival_club_${club.code.lowercase()}")
                    ) {
                        ClubShieldBadge(primary = clubColor, accent = Color(club.accentR, club.accentG, club.accentB), modifier = Modifier.size(38.dp))
                        Spacer(modifier = Modifier.height(6.dp))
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
    BackHandler(onBack = onBack)

    val activeTournament = profile.activeTournament
    val stageNames = listOf(
        stringResource(R.string.stage_qf),
        stringResource(R.string.stage_sf),
        stringResource(R.string.stage_final)
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xBB060E1A))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(Color(0xEE143860), Color(0xF20A192D))))
                .border(1.6.dp, StaminaGold.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            // Top Bar + Tournament Selector Tabs
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("cup_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = Color.White)
                        }
                        Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = StaminaGold, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = activeTournament.title,
                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 22.sp, color = Color.White)
                        )
                    }
                    Text(
                        text = "PRÊMIO: +${activeTournament.bonusXp} XP • +${activeTournament.bonusSkillPoints} PTS  |  TROFÉUS: ${profile.trophiesWon}",
                        style = MaterialTheme.typography.labelSmall.copy(color = StaminaGold, fontWeight = FontWeight.Bold)
                    )
                }

                // Selectable Championships Row
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    TournamentType.entries.forEach { tournament ->
                        val selected = tournament == activeTournament
                        FilterChip(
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
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isCurrent) Color(0xFF17456E) else Color(0x88091628))
                            .border(if (isCurrent) 2.dp else 1.dp, borderCol, RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = stageNames[stage],
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, color = if (isCurrent) TurfBright else StaminaGold)
                        )
                        ClubShieldBadge(
                            primary = Color(rival.jerseyR, rival.jerseyG, rival.jerseyB),
                            accent = Color(rival.accentR, rival.accentG, rival.accentB),
                            modifier = Modifier.size(38.dp)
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
                            onClick = onStartNewCup,
                            modifier = Modifier.height(48.dp).testTag("reset_cup_button")
                        ) {
                            Text(stringResource(R.string.btn_new_cup), style = MaterialTheme.typography.labelLarge.copy(color = Color.White))
                        }
                        Button(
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
