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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import com.example.game.engine.PlayerProfile
import com.example.game.engine.TrainingDrill
import com.example.ui.theme.BroadcastBlueBright
import com.example.ui.theme.BroadcastBlueDark
import com.example.ui.theme.BroadcastBlueMid
import com.example.ui.theme.BroadcastCyanBorder
import com.example.ui.theme.ScoreRed
import com.example.ui.theme.StaminaAmber
import com.example.ui.theme.StaminaGold
import com.example.ui.theme.TurfBright

/**
 * Training Hub Screen: choose between 4 dedicated drills (Finishing, Passing, Dribbling, Free)
 * to earn XP & Skill Points to level up any player attribute.
 */
@Composable
fun TrainingHubScreen(
    profile: PlayerProfile,
    onSelectDrill: (TrainingDrill) -> Unit,
    onOpenEvolution: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xC2060E1A))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(BroadcastBlueMid.copy(alpha = 0.95f), BroadcastBlueDark.copy(alpha = 0.97f))))
                .border(1.5.dp, TurfBright.copy(alpha = 0.72f), RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("training_hub_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = Color.White)
                    }
                    Icon(Icons.Filled.FitnessCenter, contentDescription = null, tint = TurfBright, modifier = Modifier.size(24.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "CENTRO DE TREINAMENTO",
                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 23.sp, color = Color.White)
                        )
                        Text(
                            text = "Conquiste medalhas para ganhar Pontos de Habilidade e evoluir qualquer atributo",
                            style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB8E2FF), fontSize = 11.sp)
                        )
                    }
                }

                Button(
                    onClick = onOpenEvolution,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (profile.skillPoints > 0) StaminaGold else BroadcastBlueBright,
                        contentColor = if (profile.skillPoints > 0) Color(0xFF1F1200) else Color.White
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("training_hub_evolution_button")
                ) {
                    Icon(Icons.Filled.TrendingUp, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (profile.skillPoints > 0) "EVOLUIR (+${profile.skillPoints} PTS)" else "EVOLUÇÃO (OVR ${profile.overallRating})",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 2x2 Drill Grid
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    DrillOptionCard(
                        drill = TrainingDrill.FINISHING,
                        icon = Icons.Filled.GpsFixed,
                        accent = Color(0xFFFF7A29),
                        bestScore = profile.bestFinishingScore,
                        rewardHint = "Bronze +1 • Prata +2 • Ouro +3 PTS",
                        onClick = { onSelectDrill(TrainingDrill.FINISHING) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    DrillOptionCard(
                        drill = TrainingDrill.PASSING,
                        icon = Icons.Filled.Bolt,
                        accent = BroadcastCyanBorder,
                        bestScore = profile.bestPassingScore,
                        rewardHint = "Bronze +1 • Prata +2 • Ouro +3 PTS",
                        onClick = { onSelectDrill(TrainingDrill.PASSING) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) {
                    DrillOptionCard(
                        drill = TrainingDrill.DRIBBLING,
                        icon = Icons.Filled.DirectionsRun,
                        accent = StaminaGold,
                        bestScore = profile.bestDribblingScore,
                        rewardHint = "Bronze +1 • Prata +2 • Ouro +3 PTS",
                        onClick = { onSelectDrill(TrainingDrill.DRIBBLING) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    DrillOptionCard(
                        drill = TrainingDrill.FREE,
                        icon = Icons.Filled.SportsSoccer,
                        accent = TurfBright,
                        bestScore = -1,
                        rewardHint = "Sem tempo • Gols & dribles rendem XP + 1 PT",
                        onClick = { onSelectDrill(TrainingDrill.FREE) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun DrillOptionCard(
    drill: TrainingDrill,
    icon: ImageVector,
    accent: Color,
    bestScore: Int,
    rewardHint: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xE8102A49), Color(0xD80A182B))))
            .border(1.5.dp, accent.copy(alpha = 0.78f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag("drill_card_${drill.name.lowercase()}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.22f))
                        .border(1.2.dp, accent, CircleShape)
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
                }
                Column {
                    Text(
                        text = drill.title,
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, color = Color.White)
                    )
                    val timeLabel = if (drill.durationSeconds > 0) "${drill.durationSeconds}s • FOCO: ${drill.focusTag}" else "LIVRE • SEM TEMPO"
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(color = accent, fontWeight = FontWeight.Bold)
                    )
                }
            }

            if (bestScore >= 0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xAA081423))
                        .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (bestScore > 0) "RECORDE $bestScore" else "NOVO",
                        style = MaterialTheme.typography.labelSmall.copy(color = StaminaGold, fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        Text(
            text = drill.subtitle,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp, lineHeight = 14.sp, color = Color(0xFFCDE3FA))
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = rewardHint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = StaminaGold),
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(accent)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                Text(
                    text = "TREINAR",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp, color = Color(0xFF0A141E), fontWeight = FontWeight.ExtraBold)
                )
            }
        }
    }
}

/**
 * Career Transfers & Club Contracts Screen:
 * Displays the player's current club contract and incoming transfer offers from stronger clubs
 * as the player increases OVR, scores goals, and wins championships.
 */
@Composable
fun TransferMarketScreen(
    profile: PlayerProfile,
    onAcceptOffer: (Int) -> Unit,
    onDeclineOffer: (Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val currentClub = profile.currentClub
    val offers = profile.pendingOfferClubIds
        .map { ClubCatalog.findClub(it) }
        .filter { it.id != profile.currentClubId }
        .sortedByDescending { it.rating }

    val nextTargetClubs = ClubCatalog.rivals.filter { club ->
        club.id != profile.currentClubId &&
            club.rating > currentClub.rating &&
            club.id !in profile.pendingOfferClubIds
    }.take(3)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xC2060E1A))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(16.dp))
                .background(Brush.verticalGradient(listOf(Color(0xF013365C), Color(0xF50A192D))))
                .border(1.5.dp, StaminaGold.copy(alpha = 0.8f), RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("transfers_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = Color.White)
                    }
                    Icon(Icons.Filled.Handshake, contentDescription = null, tint = StaminaGold, modifier = Modifier.size(26.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "CARREIRA & PROPOSTAS DE CLUBES",
                            style = MaterialTheme.typography.headlineMedium.copy(fontSize = 23.sp, color = Color.White)
                        )
                        Text(
                            text = "Evolua seu OVR, faça gols e conquiste títulos para receber propostas de clubes maiores",
                            style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB8E2FF), fontSize = 11.sp)
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (offers.isNotEmpty()) StaminaGold else Color(0x880B192B))
                        .border(1.dp, StaminaGold, RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "${offers.size} PROPOSTA(S)",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = if (offers.isNotEmpty()) Color(0xFF1F1200) else StaminaGold,
                            fontWeight = FontWeight.ExtraBold
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                // LEFT: Current Club Contract & Career Summary
                Column(
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .weight(0.41f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xDD102C4C), Color(0xDD081628))))
                        .border(1.2.dp, BroadcastCyanBorder.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "CONTRATO ATUAL",
                            style = MaterialTheme.typography.labelSmall.copy(color = BroadcastCyanBorder, letterSpacing = 1.2.sp)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ClubShieldBadge(
                                primary = Color(currentClub.jerseyR, currentClub.jerseyG, currentClub.jerseyB),
                                accent = Color(currentClub.accentR, currentClub.accentG, currentClub.accentB),
                                modifier = Modifier.size(48.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentClub.name,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, color = Color.White)
                                )
                                Text(
                                    text = "${currentClub.divisionName} • OVR ${currentClub.rating}",
                                    style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB8DAFA))
                                )
                                PrestigeStarsRow(stars = currentClub.prestigeStars)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x990F3B20))
                                .border(1.dp, TurfBright.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = if (currentClub.xpBonusPct > 0) "BÔNUS DE CONTRATO: +${currentClub.xpBonusPct}% XP por partida"
                                else "Clube de Base • Assine com um time para ganhar bônus de XP!",
                                style = MaterialTheme.typography.labelSmall.copy(color = TurfBright, fontSize = 10.5.sp)
                            )
                        }
                    }

                    // Career Stats Snapshot
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x88071321))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "CURRÍCULO DE ${profile.name}",
                            style = MaterialTheme.typography.labelSmall.copy(color = StaminaGold, fontWeight = FontWeight.Bold)
                        )
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            CareerMiniStat("OVR", "${profile.overallRating}", StaminaGold)
                            CareerMiniStat("GOLS", "${profile.careerGoals}", TurfBright)
                            CareerMiniStat("ASSIST.", "${profile.careerAssists}", BroadcastCyanBorder)
                            CareerMiniStat(
                                "MÉDIA",
                                if (profile.ratedMatches > 0) "%.1f".format(profile.averageRating) else "--",
                                Color.White
                            )
                            CareerMiniStat("MVP", "${profile.careerMotm}", StaminaAmber)
                        }
                    }
                }

                // RIGHT: Incoming Transfer Offers OR Scout Watchlist
                Column(
                    modifier = Modifier
                        .weight(0.59f)
                        .fillMaxHeight()
                ) {
                    if (offers.isNotEmpty()) {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(offers, key = { it.id }) { club ->
                                TransferOfferCard(
                                    club = club,
                                    onAccept = { onAcceptOffer(club.id) },
                                    onDecline = { onDeclineOffer(club.id) }
                                )
                            }
                        }
                    } else {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x99091628))
                                .border(1.dp, BroadcastCyanBorder.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                                .padding(12.dp)
                        ) {
                            Text(
                                text = if (nextTargetClubs.isEmpty()) "VOCÊ CHEGOU AO TOPO DO SOCIETY!"
                                else "OLHEIROS DE OLHO EM VOCÊ",
                                style = MaterialTheme.typography.titleMedium.copy(color = StaminaGold)
                            )
                            Text(
                                text = if (nextTargetClubs.isEmpty()) "Você já defende o maior gigante do campeonato. Continue empilhando troféus e prêmios de Melhor da Partida!"
                                else "Cumpra as metas abaixo (ou atinja OVR +3 acima da meta treinando) para receber propostas oficiais:",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.5.sp, color = Color(0xFFC5DFF8))
                            )
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                items(nextTargetClubs, key = { it.id }) { club ->
                                    ScoutTargetRow(club = club, profile = profile)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferOfferCard(
    club: ClubInfo,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val clubColor = Color(club.jerseyR, club.jerseyG, club.jerseyB)
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xEE173B63), Color(0xEE0D1E35))))
            .border(1.5.dp, StaminaGold, RoundedCornerShape(14.dp))
            .padding(12.dp)
            .testTag("offer_card_${club.code.lowercase()}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ClubShieldBadge(
                primary = clubColor,
                accent = Color(club.accentR, club.accentG, club.accentB),
                modifier = Modifier.size(44.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = club.name,
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, color = Color.White)
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(TurfBright.copy(alpha = 0.22f))
                            .border(1.dp, TurfBright, RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "+${club.xpBonusPct}% XP",
                            style = MaterialTheme.typography.labelSmall.copy(color = TurfBright, fontWeight = FontWeight.Bold)
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${club.divisionName} • OVR ${club.rating}",
                        style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB8DAFA))
                    )
                    PrestigeStarsRow(stars = club.prestigeStars)
                }
            }
        }

        Text(
            text = "\"${club.scoutPitch}\"",
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, color = Color(0xFFE3F2FF))
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            OutlinedButton(
                onClick = onDecline,
                modifier = Modifier
                    .weight(0.42f)
                    .height(48.dp)
                    .testTag("decline_offer_${club.code.lowercase()}")
            ) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = ScoreRed, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("RECUSAR", style = MaterialTheme.typography.labelLarge.copy(color = Color.White, fontSize = 12.sp))
            }
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(containerColor = TurfBright, contentColor = Color(0xFF042208)),
                modifier = Modifier
                    .weight(0.58f)
                    .height(48.dp)
                    .testTag("accept_offer_${club.code.lowercase()}")
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "ASSINAR CONTRATO",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold, fontSize = 13.sp)
                )
            }
        }
    }
}

@Composable
private fun ScoutTargetRow(club: ClubInfo, profile: PlayerProfile) {
    val ovrOk = profile.overallRating >= club.minPlayerOvr
    val goalsOk = profile.careerGoals >= club.minCareerGoals
    val trophiesOk = profile.trophiesWon >= club.minTrophies
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0x990D2038))
            .border(1.dp, BroadcastCyanBorder.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        ClubShieldBadge(
            primary = Color(club.jerseyR, club.jerseyG, club.jerseyB),
            accent = Color(club.accentR, club.accentG, club.accentB),
            modifier = Modifier.size(34.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(club.name, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, color = Color.White))
                Text("+${club.xpBonusPct}% XP", style = MaterialTheme.typography.labelSmall.copy(color = TurfBright))
            }
            val trophyStr = if (club.minTrophies > 0) " • Troféus ${profile.trophiesWon}/${club.minTrophies}" else ""
            Text(
                text = "OVR ${profile.overallRating}/${club.minPlayerOvr} • Gols ${profile.careerGoals}/${club.minCareerGoals}$trophyStr",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (ovrOk && goalsOk && trophiesOk) TurfBright else Color(0xFFC0DCFA)
                )
            )
        }
        PrestigeStarsRow(stars = club.prestigeStars)
    }
}

@Composable
private fun PrestigeStarsRow(stars: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        repeat(stars.coerceIn(1, 5)) {
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = null,
                tint = StaminaGold,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
private fun CareerMiniStat(label: String, value: String, tint: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp, color = tint, fontWeight = FontWeight.ExtraBold))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, color = Color(0xFFB5DCFF)))
    }
}
