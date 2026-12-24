package com.example.game.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.engine.AppearancePresets
import com.example.game.engine.ClubInfo
import com.example.game.engine.GameMode
import com.example.game.engine.HudUiState
import com.example.game.engine.PlayerProfile
import com.example.game.engine.ShotType
import com.example.game.engine.Team
import com.example.game.engine.TrainingDrill
import com.example.ui.theme.BroadcastBlueBright
import com.example.ui.theme.BroadcastBlueDark
import com.example.ui.theme.BroadcastBlueMid
import com.example.ui.theme.BroadcastCyanBorder
import com.example.ui.theme.BroadcastFontFamily
import com.example.ui.theme.ScoreRed
import com.example.ui.theme.ScoreRedDark
import com.example.ui.theme.ScoreSlate
import com.example.ui.theme.StaminaAmber
import com.example.ui.theme.StaminaGold
import com.example.ui.theme.TurfBright
import com.example.ui.theme.UiBodyFontFamily
import kotlin.math.roundToInt

/**
 * Broadcast TV HUD overlay:
 * - Top-Left: Scoreboard (or Training XP bar + Finish Training button) + utility buttons
 * - Top-Right: Custom Player 1 card (custom Name, Position, OVR, Stamina, dynamic custom Chibi Avatar) + rules callout
 * - On-Field: Projected P1 & custom Name labels anchored to Player 1's 3D position + console Shot Power Gauge
 * - Bottom-Left: Tactical 2D pitch radar minimap
 */
@Composable
fun BroadcastHudOverlay(
    hud: HudUiState,
    profile: PlayerProfile,
    onPauseClick: () -> Unit,
    onCameraClick: () -> Unit,
    onSoundClick: () -> Unit,
    onFinishTraining: () -> Unit,
    onDismissHint: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val fullW = constraints.maxWidth.toFloat()
        val fullH = constraints.maxHeight.toFloat()

        if (hud.p1Visible) {
            val px = (hud.p1ScreenX * fullW).roundToInt()
            val headPy = (hud.p1ScreenY * fullH).roundToInt()
            val footPy = (hud.p1FootScreenY * fullH).roundToInt()

            if (hud.shotCharge > 0.04f) {
                ShotPowerGaugeBar(
                    charge = hud.shotCharge,
                    sweetSpot = hud.shotSweetSpot,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (px - 86).coerceIn(12, (fullW - 184f).toInt().coerceAtLeast(12)),
                                (headPy - 68).coerceAtLeast(12)
                            )
                        }
                        .testTag("shot_power_gauge")
                )
            } else {
                Text(
                    text = "P1",
                    style = TextStyle(
                        fontFamily = BroadcastFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        color = TurfBright,
                        shadow = Shadow(color = Color.Black, offset = Offset(1.5f, 1.5f), blurRadius = 4f)
                    ),
                    modifier = Modifier.offset { IntOffset(px - 22, (headPy - 44).coerceAtLeast(8)) }
                )
            }

            Text(
                text = profile.name,
                style = TextStyle(
                    fontFamily = BroadcastFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 0.8.sp,
                    color = Color(0xFF9EFF8C),
                    shadow = Shadow(color = Color.Black, offset = Offset(1f, 1f), blurRadius = 4f)
                ),
                modifier = Modifier.offset { IntOffset((px - 56).coerceAtLeast(8), (footPy + 2).coerceAtMost(fullH.toInt() - 24)) }
            )
        }

        // Console Shot Power / Speed Telemetry Badge (top-center)
        AnimatedVisibility(
            visible = hud.shotFeedbackTimer > 0f && hud.lastShotType != ShotType.NONE && hud.lastShotKmh > 0,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 56.dp)
        ) {
            ShotFeedbackBadge(
                shotType = hud.lastShotType,
                kmh = hud.lastShotKmh
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // TOP-LEFT: Broadcast Scoreboard (or Training Live Bar) + Utility Icons
            Column(
                modifier = Modifier.align(Alignment.TopStart),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (hud.gameMode == GameMode.TRAINING) {
                        TrainingHudBanner(
                            hud = hud,
                            onFinishTraining = onFinishTraining
                        )
                    } else {
                        BroadcastScoreboard(
                            gameMode = hud.gameMode,
                            homeCode = profile.currentClub.code,
                            tournamentTitle = profile.activeTournament.title,
                            homeKit = profile.activeHomeKit(),
                            awayClub = hud.awayClub,
                            homeScore = hud.homeScore,
                            awayScore = hud.awayScore,
                            remainingSeconds = hud.remainingSeconds
                        )
                    }

                    IconButton(
                        onClick = onPauseClick,
                        modifier = Modifier
                            .testTag("pause_button")
                            .background(Color(0x880B1829), CircleShape)
                            .border(1.dp, BroadcastCyanBorder.copy(alpha = 0.45f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Pause,
                            contentDescription = stringResource(R.string.cd_pause_menu),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = onCameraClick,
                        modifier = Modifier
                            .testTag("camera_toggle_button")
                            .background(Color(0x880B1829), CircleShape)
                            .border(1.dp, BroadcastCyanBorder.copy(alpha = 0.45f), CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Videocam,
                            contentDescription = stringResource(R.string.cd_camera_toggle),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    IconButton(
                        onClick = onSoundClick,
                        modifier = Modifier
                            .testTag("sound_toggle_button")
                            .background(Color(0x880B1829), CircleShape)
                            .border(1.dp, BroadcastCyanBorder.copy(alpha = 0.45f), CircleShape)
                    ) {
                        Icon(
                            imageVector = if (hud.soundEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = stringResource(R.string.cd_sound_toggle),
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Live Training Drill Prompt Pill
                AnimatedVisibility(
                    visible = hud.gameMode == GameMode.TRAINING && hud.drillPrompt.isNotBlank(),
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xD80A233A))
                            .border(1.dp, BroadcastCyanBorder, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                            .testTag("drill_prompt_pill")
                    ) {
                        Text(
                            text = hud.drillPrompt,
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.5.sp, color = Color(0xFFD6F4FF))
                        )
                    }
                }

                // Live Crowd Chanting Indicator Pill
                AnimatedVisibility(
                    visible = hud.crowdChantActive,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xCC5E2A00))
                            .border(1.dp, StaminaGold, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.crowd_chant_banner),
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, color = StaminaGold)
                        )
                    }
                }
            }

            // TOP-RIGHT: Custom Player 1 Status Card + Callouts
            Column(
                modifier = Modifier.align(Alignment.TopEnd),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PlayerOneCard(
                    profile = profile,
                    stamina = hud.p1Stamina,
                    hasBall = hud.p1HasBall,
                    showRating = hud.gameMode != GameMode.TRAINING,
                    liveRating = hud.liveMatchRating
                )

                AnimatedVisibility(visible = hud.assistToastActive, enter = fadeIn(), exit = fadeOut()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xEE7A4F00))
                            .border(1.2.dp, StaminaGold, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("assist_toast_pill")
                    ) {
                        Text(
                            text = "★ ASSISTÊNCIA DE ${profile.name}! ★",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, color = StaminaGold)
                        )
                    }
                }

                AnimatedVisibility(visible = hud.showRuleHint, enter = fadeIn(), exit = fadeOut()) {
                    RuleHintCard(onClick = onDismissHint)
                }

                AnimatedVisibility(visible = hud.p1CallPassActive, enter = fadeIn(), exit = fadeOut()) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xCC0D4F6B))
                            .border(1.dp, Color(0xFF7BE8FF), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "${profile.name} ${stringResource(R.string.call_pass_toast)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, color = Color(0xFFBFF4FF))
                        )
                    }
                }
            }

            // BOTTOM-LEFT: Tactical 2D Pitch Radar Minimap
            TacticalMinimap(
                hud = hud,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 2.dp)
            )
        }
    }
}

@Composable
private fun TrainingHudBanner(
    hud: HudUiState,
    onFinishTraining: () -> Unit
) {
    val isTimed = hud.trainingDrill != TrainingDrill.FREE
    val mins = hud.drillTimeRemaining / 60
    val secs = hud.drillTimeRemaining % 60
    val timerText = "%02d:%02d".format(mins, secs)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .testTag("training_hud_banner")
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xEE103D22), Color(0xEE0B2239))))
            .border(1.2.dp, TurfBright, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Column {
            Text(
                text = "TREINO • ${hud.trainingDrill.title}",
                style = MaterialTheme.typography.labelSmall.copy(color = TurfBright, letterSpacing = 1.sp)
            )
            if (isTimed) {
                val streakStr = if (hud.drillStreak >= 2) "  •  COMBO x${hud.drillStreak}" else ""
                Text(
                    text = "PTS: ${hud.drillScore}$streakStr  •  $timerText",
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 17.sp, color = Color.White)
                )
            } else {
                Text(
                    text = "GOLS: ${hud.p1Goals}  •  XP +${hud.trainingXpEarned}",
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 17.sp, color = Color.White)
                )
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(StaminaGold)
                .clickable(onClick = onFinishTraining)
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag("finish_training_button")
        ) {
            Icon(Icons.Filled.Flag, contentDescription = null, tint = Color(0xFF211300), modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.action_finish_training),
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, color = Color(0xFF211300))
            )
        }
    }
}

@Composable
private fun BroadcastScoreboard(
    gameMode: GameMode,
    homeCode: String,
    tournamentTitle: String,
    homeKit: AppearancePresets.KitPalette,
    awayClub: ClubInfo,
    homeScore: Int,
    awayScore: Int,
    remainingSeconds: Int
) {
    val mins = remainingSeconds / 60
    val secs = remainingSeconds % 60
    val timeText = if (remainingSeconds <= 0 && gameMode == GameMode.CHAMPIONSHIP) "OURO" else "%02d:%02d".format(mins, secs)

    Column(horizontalAlignment = Alignment.Start) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .testTag("scoreboard_banner")
                .clip(RoundedCornerShape(8.dp))
                .background(Brush.horizontalGradient(listOf(ScoreSlate, BroadcastBlueDark, ScoreRedDark, BroadcastBlueDark)))
                .border(1.2.dp, BroadcastCyanBorder.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                .height(40.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(Brush.verticalGradient(listOf(Color(0xFF475B78), Color(0xFF223045))))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                ClubShieldBadge(
                    primary = Color(homeKit.primaryR, homeKit.primaryG, homeKit.primaryB),
                    accent = Color(homeKit.accentR, homeKit.accentG, homeKit.accentB),
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = homeCode,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, color = Color.White)
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .background(Color(0xFF0B1626))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .height(40.dp)
            ) {
                Text(
                    text = "$homeScore - $awayScore",
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                )
            }

            val awayCol = Color(awayClub.jerseyR, awayClub.jerseyG, awayClub.jerseyB)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(Brush.verticalGradient(listOf(awayCol, awayCol.copy(alpha = 0.65f))))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = awayClub.code,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, color = Color.White)
                )
                Spacer(modifier = Modifier.width(5.dp))
                ClubShieldBadge(
                    primary = awayCol,
                    accent = Color(awayClub.accentR, awayClub.accentG, awayClub.accentB),
                    modifier = Modifier.size(24.dp)
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .background(Brush.verticalGradient(listOf(BroadcastBlueMid, BroadcastBlueDark)))
                    .padding(horizontal = 10.dp, vertical = 2.dp)
                    .height(40.dp)
            ) {
                Text(
                    text = stringResource(R.string.hud_time_label),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, color = Color(0xFFB5DCFF))
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.sp,
                        lineHeight = 18.sp,
                        color = if (timeText == "OURO") StaminaGold else Color.White
                    )
                )
            }
        }

        Box(
            modifier = Modifier
                .padding(start = 18.dp)
                .clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                .background(Color(0xDD0B192C))
                .border(0.8.dp, BroadcastCyanBorder.copy(alpha = 0.4f), RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                .padding(horizontal = 12.dp, vertical = 2.dp)
        ) {
            Text(
                text = if (gameMode == GameMode.CHAMPIONSHIP) tournamentTitle else stringResource(R.string.quick_match_subtitle),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, letterSpacing = 1.sp, color = Color(0xFFE3F2FF))
            )
        }
    }
}

@Composable
fun ClubShieldBadge(
    primary: Color,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val shield = Path().apply {
            moveTo(w * 0.5f, h * 0.04f)
            lineTo(w * 0.92f, h * 0.20f)
            lineTo(w * 0.86f, h * 0.65f)
            quadraticTo(w * 0.5f, h * 0.98f, w * 0.5f, h * 0.98f)
            quadraticTo(w * 0.5f, h * 0.98f, w * 0.14f, h * 0.65f)
            lineTo(w * 0.08f, h * 0.20f)
            close()
        }
        drawPath(shield, color = primary)
        drawLine(
            color = accent,
            start = Offset(w * 0.22f, h * 0.22f),
            end = Offset(w * 0.78f, h * 0.78f),
            strokeWidth = w * 0.20f,
            cap = StrokeCap.Round
        )
        drawPath(shield, color = Color(0xFFE6F0FA), style = Stroke(width = w * 0.07f))
    }
}

@Composable
private fun PlayerOneCard(
    profile: PlayerProfile,
    stamina: Float,
    hasBall: Boolean,
    showRating: Boolean,
    liveRating: Float
) {
    val ratingColor = when {
        liveRating >= 8.5f -> StaminaGold
        liveRating >= 7.2f -> TurfBright
        else -> BroadcastCyanBorder
    }

    Box(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier.testTag("player_one_card")
    ) {
        Column(
            modifier = Modifier
                .padding(end = 26.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.verticalGradient(listOf(BroadcastBlueBright.copy(alpha = 0.92f), BroadcastBlueDark.copy(alpha = 0.94f))))
                .border(1.2.dp, BroadcastCyanBorder.copy(alpha = 0.75f), RoundedCornerShape(10.dp))
                .padding(start = 12.dp, end = 34.dp, top = 5.dp, bottom = 6.dp)
                .width(198.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = profile.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 16.sp, lineHeight = 17.sp, color = Color.White),
                    modifier = Modifier.weight(1f)
                )
                if (showRating) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(Color(0xCC071322))
                            .border(0.8.dp, ratingColor, RoundedCornerShape(5.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                            .testTag("live_rating_pill")
                    ) {
                        Text(
                            text = "NOTA %.1f".format(liveRating),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, color = ratingColor, fontWeight = FontWeight.ExtraBold)
                        )
                    }
                } else {
                    Text(
                        text = "OVR ${profile.overallRating}",
                        style = MaterialTheme.typography.labelSmall.copy(color = StaminaGold, fontWeight = FontWeight.Bold)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.hud_stamina),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, color = Color(0xFFD7EEFF))
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF0A1624))
                        .border(0.8.dp, Color(0xFF4780B2), RoundedCornerShape(4.dp))
                ) {
                    val fillFraction = stamina.coerceIn(0f, 1f)
                    val barBrush = if (fillFraction > 0.25f) {
                        Brush.horizontalGradient(listOf(StaminaAmber, StaminaGold))
                    } else {
                        Brush.horizontalGradient(listOf(Color(0xFFD93025), Color(0xFFFF6D00)))
                    }
                    Box(modifier = Modifier.fillMaxWidth(fillFraction).height(8.dp).background(barBrush))
                }
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "POS: ${profile.position.code} #${profile.jerseyNumber}",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, color = Color.White)
                )
                Text(
                    text = if (hasBall) "COM A BOLA" else stringResource(R.string.hud_ask_pass_shoot),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.5.sp,
                        color = if (hasBall) TurfBright else Color(0xFFAEE2FF)
                    )
                )
            }
        }

        ChibiPortraitAvatar(
            profile = profile,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .border(2.2.dp, BroadcastCyanBorder, CircleShape)
        )
    }
}

@Composable
fun ChibiPortraitAvatar(
    profile: PlayerProfile,
    modifier: Modifier = Modifier
) {
    val desc = stringResource(R.string.cd_player_avatar)
    val app = profile.toPlayerAppearance()
    val kit = profile.activeHomeKit()
    val skinCol = Color(app.skinR, app.skinG, app.skinB)
    val hairCol = Color(app.hairR, app.hairG, app.hairB)
    val kitCol = Color(kit.primaryR, kit.primaryG, kit.primaryB)
    val collarCol = Color(kit.accentR, kit.accentG, kit.accentB)

    Canvas(modifier = modifier.semantics { contentDescription = desc }) {
        val w = size.width
        val h = size.height
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF4395D9), Color(0xFF11355D)),
                center = Offset(w * 0.5f, h * 0.45f),
                radius = w * 0.6f
            )
        )
        drawOval(color = kitCol, topLeft = Offset(w * 0.16f, h * 0.72f), size = Size(w * 0.68f, h * 0.40f))
        drawOval(color = collarCol, topLeft = Offset(w * 0.36f, h * 0.72f), size = Size(w * 0.28f, h * 0.14f))
        drawRect(color = skinCol, topLeft = Offset(w * 0.42f, h * 0.64f), size = Size(w * 0.16f, h * 0.14f))
        drawCircle(skinCol, radius = w * 0.08f, center = Offset(w * 0.22f, h * 0.48f))
        drawCircle(skinCol, radius = w * 0.08f, center = Offset(w * 0.78f, h * 0.48f))
        drawOval(color = skinCol, topLeft = Offset(w * 0.24f, h * 0.24f), size = Size(w * 0.52f, h * 0.48f))

        val hairH = 0.28f * app.hairVolume
        drawOval(color = hairCol, topLeft = Offset(w * 0.19f, h * (0.28f - hairH * 0.62f)), size = Size(w * 0.62f, h * hairH))
        drawOval(color = hairCol.copy(alpha = 0.9f), topLeft = Offset(w * 0.27f, h * (0.20f - hairH * 0.35f)), size = Size(w * 0.38f, h * (hairH * 0.65f)))

        for (ex in floatArrayOf(0.39f, 0.61f)) {
            drawCircle(Color.White, radius = w * 0.065f, center = Offset(w * ex, h * 0.48f))
            drawCircle(Color(0xFF221712), radius = w * 0.045f, center = Offset(w * ex, h * 0.485f))
            drawCircle(Color.White, radius = w * 0.018f, center = Offset(w * (ex - 0.015f), h * 0.468f))
        }
        drawArc(
            color = Color(0xFF7D4332),
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(w * 0.41f, h * 0.54f),
            size = Size(w * 0.18f, h * 0.10f),
            style = Stroke(width = w * 0.03f, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun RuleHintCard(onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .testTag("rule_hint_card")
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xCC0D233D))
            .border(1.dp, BroadcastCyanBorder.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .width(208.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = stringResource(R.string.hud_rule_control_p1),
            style = TextStyle(fontFamily = UiBodyFontFamily, fontWeight = FontWeight.Bold, fontSize = 9.5.sp, lineHeight = 12.sp, color = Color.White)
        )
        Text(
            text = stringResource(R.string.hud_rule_ai_others),
            style = TextStyle(fontFamily = UiBodyFontFamily, fontWeight = FontWeight.Medium, fontSize = 9.sp, lineHeight = 12.sp, color = Color(0xFFD2E8FF))
        )
    }
}

@Composable
private fun TacticalMinimap(
    hud: HudUiState,
    modifier: Modifier = Modifier
) {
    val desc = stringResource(R.string.cd_minimap)
    Box(
        modifier = modifier
            .testTag("tactical_minimap")
            .width(152.dp)
            .height(94.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0x99122918))
            .border(1.2.dp, Color(0xAAFFFFFF), RoundedCornerShape(6.dp))
            .padding(4.dp)
            .semantics { contentDescription = desc }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val lineCol = Color(0xAAFFFFFF)
            val stroke = Stroke(width = 1.2.dp.toPx())

            drawRoundRect(color = lineCol, topLeft = Offset.Zero, size = Size(w, h), cornerRadius = CornerRadius(2.dp.toPx()), style = stroke)
            drawLine(lineCol, Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), strokeWidth = 1.dp.toPx())
            drawCircle(lineCol, radius = h * 0.16f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)

            val penW = w * 0.16f
            val penH = h * 0.50f
            drawRect(lineCol, Offset(0f, (h - penH) * 0.5f), Size(penW, penH), style = stroke)
            drawRect(lineCol, Offset(w - penW, (h - penH) * 0.5f), Size(penW, penH), style = stroke)

            for (dot in hud.minimapPlayers) {
                val cx = dot.normX * w
                val cy = dot.normZ * h
                val fill = when {
                    dot.isGk && dot.team == Team.HOME -> Color(0xFF39E640)
                    dot.isGk && dot.team == Team.AWAY -> Color(0xFFFF8C1A)
                    dot.team == Team.HOME -> Color(0xFF3A9DFF)
                    else -> Color(0xFFE8313D)
                }
                if (dot.isP1) {
                    drawCircle(TurfBright, radius = 5.4.dp.toPx(), center = Offset(cx, cy))
                    drawCircle(Color(0xFF1565C0), radius = 3.5.dp.toPx(), center = Offset(cx, cy))
                } else {
                    drawCircle(Color.Black.copy(alpha = 0.55f), radius = 3.6.dp.toPx(), center = Offset(cx, cy))
                    drawCircle(fill, radius = 2.9.dp.toPx(), center = Offset(cx, cy))
                }
            }

            val bx = hud.ballNormX * w
            val by = hud.ballNormZ * h
            drawCircle(Color.Black, radius = 3.0.dp.toPx(), center = Offset(bx, by))
            drawCircle(Color.White, radius = 2.1.dp.toPx(), center = Offset(bx, by))
        }
    }
}

@Composable
private fun ShotPowerGaugeBar(
    charge: Float,
    sweetSpot: Boolean,
    modifier: Modifier = Modifier
) {
    val c = charge.coerceIn(0f, 1f)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.width(172.dp)
    ) {
        Text(
            text = when {
                sweetSpot -> "CHUTE PERFEITO!"
                c > 0.92f -> "FORÇA MÁXIMA!"
                c > 0.45f -> "BOMBA"
                else -> "COLOCADO"
            },
            style = TextStyle(
                fontFamily = BroadcastFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 11.sp,
                letterSpacing = 0.8.sp,
                color = if (sweetSpot) StaminaGold else Color.White,
                shadow = Shadow(color = Color.Black, offset = Offset(1f, 1f), blurRadius = 4f)
            )
        )
        Spacer(modifier = Modifier.height(3.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(Color(0xDD081320))
                .border(
                    width = if (sweetSpot) 2.dp else 1.2.dp,
                    color = if (sweetSpot) Color(0xFFFFD54F) else Color(0xCCFFFFFF),
                    shape = RoundedCornerShape(7.dp)
                )
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height

                // Power fill bar
                val fillW = w * c
                val barBrush = Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0.0f to TurfBright,
                        0.50f to StaminaGold,
                        0.76f to Color(0xFFFF9100),
                        1.0f to Color(0xFFFF1744)
                    )
                )
                drawRoundRect(
                    brush = barBrush,
                    topLeft = Offset.Zero,
                    size = Size(fillW, h),
                    cornerRadius = CornerRadius(h * 0.5f, h * 0.5f)
                )

                // Golden Sweet-Spot Zone (72% - 92%)
                val szStart = w * 0.72f
                val szEnd = w * 0.92f
                drawRect(
                    color = Color(0x55FFF176),
                    topLeft = Offset(szStart, 0f),
                    size = Size(szEnd - szStart, h)
                )
                drawLine(
                    color = Color(0xFFFFEA00),
                    start = Offset(szStart, 0f),
                    end = Offset(szStart, h),
                    strokeWidth = 2.dp.toPx()
                )
                drawLine(
                    color = Color(0xFFFFEA00),
                    start = Offset(szEnd, 0f),
                    end = Offset(szEnd, h),
                    strokeWidth = 2.dp.toPx()
                )

                // Glowing moving cursor marker
                val markerX = fillW.coerceIn(2.dp.toPx(), w - 2.dp.toPx())
                drawRect(
                    color = if (sweetSpot) Color.White else Color(0xFFE0F7FA),
                    topLeft = Offset(markerX - 2.dp.toPx(), 0f),
                    size = Size(4.dp.toPx(), h)
                )
            }
        }
    }
}

@Composable
private fun ShotFeedbackBadge(
    shotType: ShotType,
    kmh: Int
) {
    val label = when (shotType) {
        ShotType.PERFECT -> "CHUTE PERFEITO!"
        ShotType.VOLLEY -> "VOLEIO!"
        ShotType.POWER -> "BOMBA!"
        ShotType.FINESSE -> "COLOCADO!"
        ShotType.NONE -> ""
    }
    val bgBrush = when (shotType) {
        ShotType.PERFECT -> Brush.horizontalGradient(listOf(Color(0xEEFF6D00), Color(0xEEFFC400), Color(0xEEFF3D00)))
        ShotType.VOLLEY -> Brush.horizontalGradient(listOf(Color(0xEE00B8D4), Color(0xEE00E5FF)))
        ShotType.POWER -> Brush.horizontalGradient(listOf(Color(0xEED50000), Color(0xEEFF6D00)))
        ShotType.FINESSE -> Brush.horizontalGradient(listOf(Color(0xEE00897B), Color(0xEE43A047)))
        ShotType.NONE -> Brush.horizontalGradient(listOf(BroadcastBlueDark, BroadcastBlueDark))
    }
    val borderColor = when (shotType) {
        ShotType.PERFECT -> Color(0xFFFFF59D)
        ShotType.VOLLEY -> Color(0xFFB2EBF2)
        ShotType.POWER -> Color(0xFFFFAB91)
        ShotType.FINESSE -> Color(0xFFB9F6CA)
        ShotType.NONE -> BroadcastCyanBorder
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .testTag("shot_feedback_badge")
            .clip(RoundedCornerShape(14.dp))
            .background(bgBrush)
            .border(1.6.dp, borderColor, RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = TextStyle(
                fontFamily = BroadcastFontFamily,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                letterSpacing = 1.sp,
                color = if (shotType == ShotType.PERFECT || shotType == ShotType.VOLLEY) Color(0xFF1A1000) else Color.White,
                shadow = Shadow(
                    color = if (shotType == ShotType.PERFECT || shotType == ShotType.VOLLEY) Color.Transparent else Color.Black.copy(alpha = 0.6f),
                    offset = Offset(1f, 1f),
                    blurRadius = 3f
                )
            )
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xCC0A1422))
                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(
                text = "$kmh km/h",
                style = TextStyle(
                    fontFamily = BroadcastFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp,
                    color = if (shotType == ShotType.PERFECT) StaminaGold else Color.White
                )
            )
        }
    }
}

