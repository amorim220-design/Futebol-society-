package com.example.game.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.engine.ClubInfo
import com.example.game.engine.GameMode
import com.example.game.engine.HudUiState
import com.example.game.engine.PlayerProfile
import com.example.game.engine.ShotType
import com.example.game.engine.Team
import com.example.game.engine.TrainingDrill
import com.example.ui.theme.BroadcastBlueDark
import com.example.ui.theme.BroadcastCyanBorder
import com.example.ui.theme.BroadcastFontFamily
import com.example.ui.theme.ScoreRed
import com.example.ui.theme.StaminaGold
import com.example.ui.theme.TurfBright
import kotlinx.coroutines.delay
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
    onFinishTraining: () -> Unit,
    onDismissHint: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val fullW = constraints.maxWidth.toFloat()
        val fullH = constraints.maxHeight.toFloat()

        if (hud.p1Visible && hud.gameMode != GameMode.PENALTIES) {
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
                        fontSize = 24.sp,
                        color = TurfBright,
                        shadow = Shadow(color = Color.Black, offset = Offset(1.5f, 1.5f), blurRadius = 4f)
                    ),
                    modifier = Modifier.offset { IntOffset(px - (13.sp.toPx()).roundToInt(), (headPy - 26.dp.toPx().roundToInt()).coerceAtLeast(8)) }
                )
            }

            Text(
                text = profile.name,
                maxLines = 1,
                textAlign = TextAlign.Center,
                style = hudText(15.sp, TurfBright, FontWeight.ExtraBold, shadow = true),
                modifier = Modifier
                    .width(160.dp)
                    .offset { IntOffset(px - 80.dp.toPx().roundToInt(), footPy.coerceAtMost(fullH.toInt() - 22.dp.toPx().roundToInt())) }
            )
        }

        // Name of the move just performed, or the shootout message.
        val callout = hud.penalty?.message ?: hud.skillLabel
        AnimatedVisibility(
            visible = callout.isNotEmpty() && hud.shotFeedbackTimer <= 0f,
            enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(if (hud.penalty != null) Alignment.BottomCenter else Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 60.dp, bottom = 4.dp)
        ) {
            val small = hud.penalty?.canAct == true
            Text(
                callout, style = hudText(if (small) 18.sp else 30.sp, if (small) Color.White else StaminaGold, FontWeight.ExtraBold, 1.sp, shadow = true),
                modifier = Modifier.testTag("skill_callout").clip(SlantShape(bottomLeft = 12.dp, topRight = 12.dp)).background(Color(0xB3071322)).padding(horizontal = 26.dp, vertical = 5.dp)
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
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (hud.gameMode == GameMode.TRAINING) {
                        TrainingHudBanner(
                            hud = hud,
                            onFinishTraining = onFinishTraining
                        )
                    } else {
                        BroadcastScoreboard(hud, profile)
                    }
                    GlassIconButton(Icons.Filled.Pause, stringResource(R.string.cd_pause_menu), onPauseClick, Modifier.testTag("pause_button"))
                    if (hud.gameMode != GameMode.PENALTIES) {
                        GlassIconButton(Icons.Outlined.Videocam, stringResource(R.string.cd_camera_toggle), onCameraClick, Modifier.testTag("camera_toggle_button"))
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
                            .clip(ChipShape)
                            .background(Color(0xD80A233A))
                            .border(1.dp, BroadcastCyanBorder, ChipShape)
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
                            .clip(ChipShape)
                            .background(Color(0xCC5E2A00))
                            .border(1.dp, StaminaGold, ChipShape)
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
                if (hud.gameMode != GameMode.PENALTIES) PlayerOneCard(profile, hud)

                AnimatedVisibility(visible = hud.assistToastActive, enter = fadeIn(), exit = fadeOut()) {
                    Box(
                        modifier = Modifier
                            .clip(CardShape)
                            .background(Color(0xEE7A4F00))
                            .border(1.2.dp, StaminaGold, CardShape)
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
                    RuleHintCard(hud.gameMode == GameMode.PENALTIES, onDismissHint)
                }

                AnimatedVisibility(visible = hud.p1CallPassActive, enter = fadeIn(), exit = fadeOut()) {
                    Box(
                        modifier = Modifier
                            .clip(CardShape)
                            .background(Color(0xCC0D4F6B))
                            .border(1.dp, Color(0xFF7BE8FF), CardShape)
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
            if (hud.gameMode != GameMode.PENALTIES) TacticalMinimap(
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
            .clip(CardShape)
            .background(Brush.horizontalGradient(listOf(Color(0xEE103D22), Color(0xEE0B2239))))
            .border(1.2.dp, TurfBright, CardShape)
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
                .clip(ChipShape)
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

fun ClubInfo.shirtColor() = Color(jerseyR, jerseyG, jerseyB)
fun ClubInfo.accentColor() = Color(accentR, accentG, accentB)

/** Television scoreboard: slanted club plates around the score, clock at the end, competition below. */
@Composable
private fun BroadcastScoreboard(hud: HudUiState, profile: PlayerProfile) {
    val kit = profile.activeHomeKit()
    val home = Color(kit.primaryR, kit.primaryG, kit.primaryB)
    val away = hud.awayClub.shirtColor()
    val penalties = hud.penalty
    val seconds = hud.remainingSeconds
    val clock = when {
        penalties != null -> "PÊN"
        hud.inGoldenGoal -> "OURO"
        else -> "%02d:%02d".format(seconds / 60, seconds % 60)
    }
    val hurry = penalties == null && (hud.inGoldenGoal || seconds <= 15)
    val title = when (hud.gameMode) {
        GameMode.CHAMPIONSHIP -> profile.activeTournament.title
        GameMode.LEAGUE -> "LIGA SOCIETY"
        GameMode.TIME_ATTACK -> "CONTRA O RELÓGIO"
        GameMode.PENALTIES -> "DISPUTA DE PÊNALTIS"
        else -> "COLETIVO 7v7"
    }
    val edge = Color(0xFF3F86C6)
    Column(Modifier.testTag("scoreboard_banner")) {
        Row(horizontalArrangement = Arrangement.spacedBy((-7).dp)) {
            Plate(SlantShape(bottomLeft = 9.dp, bottomRight = 0.dp, topRight = 9.dp), home, edge, 14.dp, 14.dp) {
                ClubShieldBadge(home, Color(kit.accentR, kit.accentG, kit.accentB), Modifier.size(27.dp))
                Spacer(Modifier.width(6.dp))
                Text(profile.currentClub.code, style = hudText(23.sp, weight = FontWeight.ExtraBold, shadow = true))
            }
            Plate(SlantShape(bottomLeft = 9.dp, bottomRight = 9.dp), Color(0xFF0C1C31), edge, 18.dp, 18.dp) {
                Text("${hud.homeScore} - ${hud.awayScore}", style = hudText(25.sp, weight = FontWeight.ExtraBold))
            }
            Plate(SlantShape(topLeft = 9.dp, bottomRight = 9.dp), away, edge, 14.dp, 14.dp) {
                Text(hud.awayClub.code, style = hudText(23.sp, weight = FontWeight.ExtraBold, shadow = true))
                Spacer(Modifier.width(6.dp))
                ClubShieldBadge(away, hud.awayClub.accentColor(), Modifier.size(27.dp))
            }
            Plate(SlantShape(topLeft = 9.dp, bottomRight = 9.dp), Color(0xFF123458), edge, 15.dp, 15.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("TEMPO", style = hudText(9.5.sp, SoftBlue, spacing = 1.sp))
                    Text(clock, style = hudText(19.sp, if (hurry) StaminaGold else Color.White, FontWeight.ExtraBold))
                }
            }
        }
        Box(
            Modifier
                .padding(start = 26.dp)
                .clip(SlantShape(bottomLeft = 7.dp, bottomRight = 7.dp))
                .background(Color(0xE80C2440))
                .padding(horizontal = 18.dp, vertical = 2.dp)
        ) { Text(title, style = hudText(12.sp, spacing = 1.sp)) }
        if (penalties != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(start = 14.dp, top = 5.dp).testTag("penalty_dots")) {
                KickDots(penalties.homeKicks)
                KickDots(penalties.awayKicks)
            }
        }
    }
}

@Composable
private fun Plate(shape: SlantShape, color: Color, edge: Color, start: androidx.compose.ui.unit.Dp, end: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .height(42.dp)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(color.lighten(0.16f), color, color.lighten(-0.18f))))
            .border(1.4.dp, edge, shape)
            .padding(start = start, end = end)
    ) { content() }
}

private fun Color.lighten(by: Float): Color =
    if (by >= 0f) Color(red + (1f - red) * by, green + (1f - green) * by, blue + (1f - blue) * by)
    else Color(red * (1f + by), green * (1f + by), blue * (1f + by))

@Composable
private fun KickDots(kicks: List<Boolean?>) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.clip(ChipShape).background(Color(0xD0081626)).padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        for (k in kicks.takeLast(6)) {
            Box(Modifier.size(11.dp).clip(CircleShape).background(if (k == null) Color(0x44FFFFFF) else if (k) TurfBright else ScoreRed))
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
            moveTo(w * 0.08f, h * 0.10f)
            quadraticTo(w * 0.30f, h * 0.13f, w * 0.5f, h * 0.02f)
            quadraticTo(w * 0.70f, h * 0.13f, w * 0.92f, h * 0.10f)
            lineTo(w * 0.92f, h * 0.50f)
            quadraticTo(w * 0.90f, h * 0.82f, w * 0.5f, h * 0.99f)
            quadraticTo(w * 0.10f, h * 0.82f, w * 0.08f, h * 0.50f)
            close()
        }
        clipPath(shield) {
            drawRect(Brush.verticalGradient(listOf(primary, primary.copy(red = primary.red * 0.72f, green = primary.green * 0.72f, blue = primary.blue * 0.72f))))
            // Clubs whose two colors are alike get white stripes so the crest stays readable.
            val gap = kotlin.math.abs(primary.red - accent.red) + kotlin.math.abs(primary.green - accent.green) + kotlin.math.abs(primary.blue - accent.blue)
            val stripe = if (gap < 0.45f) Color(0xFFF4F6F8) else accent
            for (i in 0..2) drawRect(stripe, Offset(w * (0.20f + i * 0.24f), h * 0.36f), Size(w * 0.12f, h))
            drawRect(stripe, Offset(0f, h * 0.30f), Size(w, h * 0.07f))
            drawCircle(Color.White, w * 0.095f, Offset(w * 0.5f, h * 0.185f))
        }
        drawPath(shield, color = Color(0xFFF2F6FA), style = Stroke(width = w * 0.065f))
    }
}

/** Player 1 card: name, stamina, special meter and position, with the 3D portrait on the right. */
@Composable
private fun PlayerOneCard(profile: PlayerProfile, hud: HudUiState) {
    val rating = hud.liveMatchRating
    val ratingColor = if (rating >= 8.5f) StaminaGold else if (rating >= 7.2f) TurfBright else BroadcastCyanBorder
    val shape = SlantShape(bottomLeft = 22.dp)
    Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.testTag("player_one_card")) {
        Column(
            Modifier
                .padding(end = 34.dp)
                .width(236.dp)
                .clip(shape)
                .background(Color(0xE60B2038))
                .border(1.4.dp, Color(0xFF3F86C6), shape)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xFF3A93D4), Color(0xFF1D5F99))))
                    .padding(start = 18.dp, end = 44.dp, top = 3.dp, bottom = 3.dp)
            ) {
                if (hud.gameMode != GameMode.TRAINING && hud.gameMode != GameMode.PENALTIES) {
                    Text("%.1f".format(rating), style = hudText(14.sp, InkNavy, FontWeight.ExtraBold), modifier = Modifier
                        .testTag("live_rating_pill").clip(ChipShape).background(ratingColor).padding(horizontal = 7.dp, vertical = 1.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Text(profile.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = hudText(20.sp, weight = FontWeight.ExtraBold))
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 44.dp, top = 5.dp, bottom = 6.dp)
            ) {
                MeterRow("FÔLEGO", hud.p1Stamina, if (hud.p1Stamina > 0.25f) listOf(Color(0xFFF08A1C), Color(0xFFFFD34D)) else listOf(Color(0xFFD93025), Color(0xFFFF6D00)))
                MeterRow(
                    if (hud.turboActive) "TURBO!" else "ESPECIAL", if (hud.turboActive) 1f else hud.special,
                    if (hud.special >= 1f || hud.turboActive) listOf(Color(0xFFFF5A2A), Color(0xFFFFD34D)) else listOf(Color(0xFF6A5CFF), Color(0xFFB58CFF))
                )
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Row {
                        Text("POSIÇÃO: ", style = hudText(12.5.sp))
                        Text(profile.position.code, style = hudText(12.5.sp, StaminaGold))
                    }
                    Text(if (hud.p1HasBall) "COM A BOLA" else "PEÇA O PASSE", style = hudText(12.5.sp, if (hud.p1HasBall) TurfBright else SoftBlue))
                }
            }
        }
        ChibiPortraitAvatar(
            profile = profile,
            modifier = Modifier.size(76.dp).clip(CircleShape).border(3.dp, Color(0xFF4FA3E3), CircleShape)
        )
    }
}

@Composable
private fun MeterRow(label: String, value: Float, colors: List<Color>) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = hudText(12.sp), modifier = Modifier.width(56.dp))
        MeterBar(value, Modifier.weight(1f), 9.dp, colors)
    }
}

@Composable
fun ChibiPortraitAvatar(
    profile: PlayerProfile,
    modifier: Modifier = Modifier
) {
    val desc = stringResource(R.string.cd_player_avatar)
    val portrait = LocalPortrait.current
    if (portrait != null) {
        Image(portrait, contentDescription = desc, contentScale = ContentScale.Crop, modifier = modifier)
        return
    }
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
private fun RuleHintCard(penalties: Boolean, onClick: () -> Unit) {
    // Tips leave on their own once there was time to read them.
    LaunchedEffect(Unit) {
        delay(9000)
        onClick()
    }
    val tips = if (penalties) listOf("DIRECIONAL: MIRA", "SEGURE E SOLTE NA FAIXA DOURADA", "NA DEFESA: ESCOLHA O LADO E TOQUE")
    else listOf("VOCÊ CONTROLA SÓ O SEU JOGADOR", "SEGURE PASSE PARA LANÇAR A BOLA", "DRIBLE MUDA COM A DIREÇÃO", "SEM A BOLA, DRIBLE VIRA CARRINHO")
    Column(
        Modifier
            .testTag("rule_hint_card")
            .width(248.dp)
            .clip(CardShape)
            .background(Color(0xD80C2440))
            .border(1.2.dp, Color(0xFF3F86C6), CardShape)
            .clickable(onClickLabel = "Fechar dicas", onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        for (t in tips) Text("• $t", style = hudText(12.5.sp, spacing = 0.3.sp))
        Text("TOQUE PARA FECHAR", style = hudText(10.sp, StaminaGold))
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
            .width(164.dp)
            .height(100.dp)
            .background(Brush.verticalGradient(listOf(Color(0xC7213D22), Color(0xC7142A17))))
            .border(1.4.dp, Color(0xCCDDE8DD))
            .padding(3.dp)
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

            val boxW = w * 0.065f
            val boxH = h * 0.27f
            for (x in floatArrayOf(0f, w - boxW)) drawRect(lineCol, Offset(x, (h - boxH) * 0.5f), Size(boxW, boxH), style = stroke)
            drawArc(lineCol, -58f, 116f, false, Offset(penW - h * 0.13f, h * 0.37f), Size(h * 0.26f, h * 0.26f), style = stroke)
            drawArc(lineCol, 122f, 116f, false, Offset(w - penW - h * 0.13f, h * 0.37f), Size(h * 0.26f, h * 0.26f), style = stroke)

            for (dot in hud.minimapPlayers) {
                val cx = dot.normX * w
                val cy = dot.normZ * h
                val fill = when {
                    dot.isGk && dot.team == Team.HOME -> Color(0xFF39E640)
                    dot.isGk && dot.team == Team.AWAY -> Color(0xFFFF8C1A)
                    dot.team == Team.HOME -> Color(0xFF4A90D9)
                    else -> Color(0xFFD6343C)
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
        ShotType.SPECIAL -> "SUPERCHUTE!"
        ShotType.PERFECT -> "CHUTE PERFEITO!"
        ShotType.VOLLEY -> "VOLEIO!"
        ShotType.POWER -> "BOMBA!"
        ShotType.FINESSE -> "COLOCADO!"
        ShotType.NONE -> ""
    }
    val bgBrush = when (shotType) {
        ShotType.PERFECT, ShotType.SPECIAL -> Brush.horizontalGradient(listOf(Color(0xEEFF6D00), Color(0xEEFFC400), Color(0xEEFF3D00)))
        ShotType.VOLLEY -> Brush.horizontalGradient(listOf(Color(0xEE00B8D4), Color(0xEE00E5FF)))
        ShotType.POWER -> Brush.horizontalGradient(listOf(Color(0xEED50000), Color(0xEEFF6D00)))
        ShotType.FINESSE -> Brush.horizontalGradient(listOf(Color(0xEE00897B), Color(0xEE43A047)))
        ShotType.NONE -> Brush.horizontalGradient(listOf(BroadcastBlueDark, BroadcastBlueDark))
    }
    val borderColor = when (shotType) {
        ShotType.PERFECT, ShotType.SPECIAL -> Color(0xFFFFF59D)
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
            .clip(CardShape)
            .background(bgBrush)
            .border(1.6.dp, borderColor, CardShape)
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
                .clip(ChipShape)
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

