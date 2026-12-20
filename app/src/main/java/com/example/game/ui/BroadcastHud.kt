package com.example.game.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.engine.AppearanceCatalog
import com.example.game.engine.CustomPlayerAppearance
import com.example.game.engine.HairStyle
import com.example.game.engine.HudUiState
import com.example.game.engine.Team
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
 * Broadcast TV HUD overlay faithfully styled after the 7v7 Society Cup reference:
 * - Top-Left: Scoreboard with original crests, match clock, cup ribbon, and utility buttons
 * - Top-Right: Player 1 stamina card with stylized cartoon avatar + single-player rule callout
 * - On-Field: Projected crisp P1 / PLAYER 1 labels anchored to Player 1's 3D screen position
 * - Bottom-Left: Tactical 2D radar minimap showing all 14 players + ball
 */
@Composable
fun BroadcastHudOverlay(
    hud: HudUiState,
    appearance: CustomPlayerAppearance = CustomPlayerAppearance(),
    playerLevel: Int = 1,
    overall: Int = 57,
    onPauseClick: () -> Unit,
    onCameraClick: () -> Unit,
    onSoundClick: () -> Unit,
    onDismissHint: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val fullW = constraints.maxWidth.toFloat()
        val fullH = constraints.maxHeight.toFloat()

        // Projected crisp P1 floating labels over the 3D field
        if (hud.p1Visible) {
            val px = (hud.p1ScreenX * fullW).roundToInt()
            val headPy = (hud.p1ScreenY * fullH).roundToInt()
            val footPy = (hud.p1FootScreenY * fullH).roundToInt()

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

            Text(
                text = "SEU JOGADOR • Nº ${appearance.number} • Nv $playerLevel • GER $overall",
                style = TextStyle(
                    fontFamily = BroadcastFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 0.8.sp,
                    color = Color(0xFF9EFF8C),
                    shadow = Shadow(color = Color.Black, offset = Offset(1f, 1f), blurRadius = 4f)
                ),
                modifier = Modifier.offset { IntOffset(px - 52, (footPy + 2).coerceAtMost(fullH.toInt() - 24)) }
            )
        }

        // Safe-inset HUD frame
        Box(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            // TOP-LEFT: Broadcast Scoreboard + Quick Utility Actions
            Column(
                modifier = Modifier.align(Alignment.TopStart),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BroadcastScoreboard(
                        homeScore = hud.homeScore,
                        awayScore = hud.awayScore,
                        remainingSeconds = hud.remainingSeconds
                    )

                    // Compact glass utility buttons (48.dp minimum touch targets preserved)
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
            }

            // TOP-RIGHT: Player 1 Status Card + Control Rules Callout
            Column(
                modifier = Modifier.align(Alignment.TopEnd),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PlayerOneCard(
                    stamina = hud.p1Stamina,
                    hasBall = hud.p1HasBall,
                    appearance = appearance,
                    playerLevel = playerLevel,
                    overall = overall
                )

                AnimatedVisibility(
                    visible = hud.showRuleHint,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    RuleHintCard(onClick = onDismissHint)
                }

                AnimatedVisibility(
                    visible = hud.p1CallPassActive,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xCC0D4F6B))
                            .border(1.dp, Color(0xFF7BE8FF), RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.call_pass_toast),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                color = Color(0xFFBFF4FF)
                            )
                        )
                    }
                }
            }

            if (hud.showFps) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x99102238))
                        .border(1.dp, BroadcastCyanBorder.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                        .testTag("fps_meter")
                ) {
                    Text(
                        text = "${hud.fps} FPS • ${"%.1f".format(hud.frameMs)} ms",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = if (hud.fps >= 50) TurfBright else StaminaGold,
                            fontWeight = FontWeight.ExtraBold
                        )
                    )
                }
            }

            AnimatedVisibility(
                visible = hud.feedbackText.isNotEmpty(),
                enter = fadeIn() + scaleIn(initialScale = 0.88f),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 92.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xE60D2B18))
                        .border(1.5.dp, TurfBright, RoundedCornerShape(12.dp))
                        .padding(horizontal = 18.dp, vertical = 7.dp)
                        .testTag("action_feedback")
                ) {
                    Text(
                        text = hud.feedbackText,
                        style = MaterialTheme.typography.titleLarge.copy(
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                    )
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
private fun BroadcastScoreboard(
    homeScore: Int,
    awayScore: Int,
    remainingSeconds: Int
) {
    val mins = remainingSeconds / 60
    val secs = remainingSeconds % 60
    val timeText = "%02d:%02d".format(mins, secs)

    Column(horizontalAlignment = Alignment.Start) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .testTag("scoreboard_banner")
                .clip(RoundedCornerShape(8.dp))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(ScoreSlate, BroadcastBlueDark, ScoreRedDark, BroadcastBlueDark)
                    )
                )
                .border(1.2.dp, BroadcastCyanBorder.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
                .height(40.dp)
        ) {
            // Home Team Badge + Code
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(Brush.verticalGradient(listOf(Color(0xFF475B78), Color(0xFF223045))))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                OriginalTeamCrest(isHome = true, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.team_home_code),
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, color = Color.White)
                )
            }

            // Center Score Box
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .background(Color(0xFF0B1626))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .height(40.dp)
            ) {
                Text(
                    text = "$homeScore - $awayScore",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                )
            }

            // Away Team Code + Badge
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(Brush.verticalGradient(listOf(ScoreRed, ScoreRedDark)))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = stringResource(R.string.team_away_code),
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, color = Color.White)
                )
                Spacer(modifier = Modifier.width(5.dp))
                OriginalTeamCrest(isHome = false, modifier = Modifier.size(24.dp))
            }

            // Match Clock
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
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.sp,
                        color = Color(0xFFB5DCFF)
                    )
                )
                Text(
                    text = timeText,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.sp,
                        lineHeight = 18.sp,
                        color = Color.White
                    )
                )
            }
        }

        // Cup subtitle ribbon underneath scoreboard
        Box(
            modifier = Modifier
                .padding(start = 18.dp)
                .clip(RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                .background(Color(0xDD0B192C))
                .border(0.8.dp, BroadcastCyanBorder.copy(alpha = 0.4f), RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp))
                .padding(horizontal = 12.dp, vertical = 2.dp)
        ) {
            Text(
                text = stringResource(R.string.cup_subtitle),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    color = Color(0xFFE3F2FF)
                )
            )
        }
    }
}

@Composable
fun OriginalTeamCrest(
    isHome: Boolean,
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

        if (isHome) {
            // Classic black-and-white vertical striped heraldic shield
            drawPath(shield, color = Color(0xFF121720))
            drawLine(Color.White, Offset(w * 0.36f, h * 0.16f), Offset(w * 0.36f, h * 0.78f), strokeWidth = w * 0.12f)
            drawLine(Color.White, Offset(w * 0.64f, h * 0.16f), Offset(w * 0.64f, h * 0.78f), strokeWidth = w * 0.12f)
            drawPath(shield, color = Color(0xFFE0ECFA), style = Stroke(width = w * 0.07f))
        } else {
            // Classic white & crimson diagonal sash heraldic shield
            drawPath(shield, color = Color(0xFFF6F8FA))
            drawLine(
                color = ScoreRed,
                start = Offset(w * 0.22f, h * 0.22f),
                end = Offset(w * 0.78f, h * 0.78f),
                strokeWidth = w * 0.22f,
                cap = StrokeCap.Round
            )
            drawPath(shield, color = Color(0xFF202226), style = Stroke(width = w * 0.07f))
        }
    }
}

@Composable
private fun PlayerOneCard(
    stamina: Float,
    hasBall: Boolean,
    appearance: CustomPlayerAppearance = CustomPlayerAppearance(),
    playerLevel: Int = 1,
    overall: Int = 57
) {
    Box(
        contentAlignment = Alignment.CenterEnd,
        modifier = Modifier.testTag("player_one_card")
    ) {
        // Main broadcast blue panel
        Column(
            modifier = Modifier
                .padding(end = 26.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            BroadcastBlueBright.copy(alpha = 0.92f),
                            BroadcastBlueDark.copy(alpha = 0.94f)
                        )
                    )
                )
                .border(1.2.dp, BroadcastCyanBorder.copy(alpha = 0.75f), RoundedCornerShape(10.dp))
                .padding(start = 12.dp, end = 34.dp, top = 5.dp, bottom = 6.dp)
                .width(178.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = stringResource(R.string.hud_player_1),
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 18.sp,
                    lineHeight = 19.sp,
                    color = Color.White
                )
            )

            // Stamina bar row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.hud_stamina),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        color = Color(0xFFD7EEFF)
                    )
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
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fillFraction)
                            .height(8.dp)
                            .background(barBrush)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = stringResource(R.string.hud_position_atk),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        color = Color.White
                    )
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

        // Stylized circular chibi Player 1 avatar overlapping right edge
        ChibiPortraitAvatar(
            appearance = appearance,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .border(2.2.dp, BroadcastCyanBorder, CircleShape)
        )
    }
}

@Composable
private fun ChibiPortraitAvatar(
    appearance: CustomPlayerAppearance = CustomPlayerAppearance(),
    modifier: Modifier = Modifier
) {
    val skinOption = AppearanceCatalog.skinTones[
        appearance.skinIndex.coerceIn(AppearanceCatalog.skinTones.indices)
    ].color
    val hairOption = AppearanceCatalog.hairColors[
        appearance.hairColorIndex.coerceIn(AppearanceCatalog.hairColors.indices)
    ].color
    val kitOption = AppearanceCatalog.kits[
        appearance.kitIndex.coerceIn(AppearanceCatalog.kits.indices)
    ]
    val skinColor = Color(skinOption.r, skinOption.g, skinOption.b)
    val hairColor = Color(hairOption.r, hairOption.g, hairOption.b)
    val jerseyColor = Color(kitOption.jersey.r, kitOption.jersey.g, kitOption.jersey.b)
    val accentColor = Color(kitOption.accent.r, kitOption.accent.g, kitOption.accent.b)
    val desc = stringResource(R.string.cd_player_avatar)
    Canvas(
        modifier = modifier.semantics { contentDescription = desc }
    ) {
        val w = size.width
        val h = size.height
        // Blue radial studio backdrop
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF4395D9), Color(0xFF11355D)),
                center = Offset(w * 0.5f, h * 0.45f),
                radius = w * 0.6f
            )
        )
        // Shoulders & Sky-Blue/Black Jersey
        drawOval(
            color = jerseyColor,
            topLeft = Offset(w * 0.16f, h * 0.72f),
            size = Size(w * 0.68f, h * 0.40f)
        )
        drawOval(
            color = accentColor,
            topLeft = Offset(w * 0.36f, h * 0.72f),
            size = Size(w * 0.28f, h * 0.14f)
        )
        // Neck
        drawRect(
            color = skinColor,
            topLeft = Offset(w * 0.42f, h * 0.64f),
            size = Size(w * 0.16f, h * 0.14f)
        )
        // Ears
        drawCircle(skinColor, radius = w * 0.08f, center = Offset(w * 0.22f, h * 0.48f))
        drawCircle(skinColor, radius = w * 0.08f, center = Offset(w * 0.78f, h * 0.48f))
        // Smooth Chibi Face
        drawOval(
            color = skinColor,
            topLeft = Offset(w * 0.24f, h * 0.24f),
            size = Size(w * 0.52f, h * 0.48f)
        )
        // Soft Hair Crown & Quiff
        drawOval(
            color = hairColor,
            topLeft = Offset(w * 0.20f, h * 0.11f),
            size = Size(w * 0.60f, h * 0.30f)
        )
        drawOval(
            color = hairColor.copy(alpha = 0.82f),
            topLeft = Offset(w * 0.28f, h * 0.10f),
            size = Size(w * 0.36f, h * 0.18f)
        )
        when (appearance.hairStyle) {
            HairStyle.SPIKY -> {
                for (i in -2..2) {
                    val spike = Path().apply {
                        moveTo(w * (0.5f + i * 0.09f) - w * 0.055f, h * 0.20f)
                        lineTo(w * (0.5f + i * 0.09f), h * 0.035f)
                        lineTo(w * (0.5f + i * 0.09f) + w * 0.055f, h * 0.20f)
                        close()
                    }
                    drawPath(spike, color = hairColor)
                }
            }
            HairStyle.CURLY -> {
                for (i in 0..6) {
                    val angle = kotlin.math.PI * (0.12 + i * 0.13)
                    drawCircle(
                        hairColor,
                        radius = w * 0.085f,
                        center = Offset(
                            w * 0.5f + kotlin.math.cos(angle).toFloat() * w * 0.24f,
                            h * 0.27f - kotlin.math.sin(angle).toFloat() * h * 0.15f
                        )
                    )
                }
            }
            HairStyle.MOHAWK -> {
                val mohawk = Path().apply {
                    moveTo(w * 0.44f, h * 0.30f)
                    quadraticTo(w * 0.46f, h * 0.02f, w * 0.5f, h * 0.01f)
                    quadraticTo(w * 0.54f, h * 0.02f, w * 0.56f, h * 0.30f)
                    close()
                }
                drawPath(mohawk, color = hairColor)
            }
            HairStyle.LONG -> {
                drawRoundRect(
                    color = hairColor,
                    topLeft = Offset(w * 0.16f, h * 0.16f),
                    size = Size(w * 0.13f, h * 0.58f),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
                )
                drawRoundRect(
                    color = hairColor,
                    topLeft = Offset(w * 0.71f, h * 0.16f),
                    size = Size(w * 0.13f, h * 0.58f),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f)
                )
            }
            HairStyle.CLASSIC -> Unit
        }
        // Expressive Eyes with catchlight
        for (ex in floatArrayOf(0.39f, 0.61f)) {
            drawCircle(Color.White, radius = w * 0.065f, center = Offset(w * ex, h * 0.48f))
            drawCircle(Color(0xFF261A14), radius = w * 0.045f, center = Offset(w * ex, h * 0.485f))
            drawCircle(Color.White, radius = w * 0.018f, center = Offset(w * (ex - 0.015f), h * 0.468f))
        }
        // Friendly smile
        drawArc(
            color = Color(0xFF8C4C3A),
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
            style = TextStyle(
                fontFamily = UiBodyFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 9.5.sp,
                lineHeight = 12.sp,
                color = Color.White
            )
        )
        Text(
            text = stringResource(R.string.hud_rule_ai_others),
            style = TextStyle(
                fontFamily = UiBodyFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 9.sp,
                lineHeight = 12.sp,
                color = Color(0xFFD2E8FF)
            )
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

            // Outer pitch boundary
            drawRoundRect(
                color = lineCol,
                topLeft = Offset.Zero,
                size = Size(w, h),
                cornerRadius = CornerRadius(2.dp.toPx()),
                style = stroke
            )
            // Halfway line & center circle
            drawLine(lineCol, Offset(w * 0.5f, 0f), Offset(w * 0.5f, h), strokeWidth = 1.dp.toPx())
            drawCircle(lineCol, radius = h * 0.16f, center = Offset(w * 0.5f, h * 0.5f), style = stroke)

            // Left & right penalty boxes
            val penW = w * 0.16f
            val penH = h * 0.50f
            drawRect(lineCol, Offset(0f, (h - penH) * 0.5f), Size(penW, penH), style = stroke)
            drawRect(lineCol, Offset(w - penW, (h - penH) * 0.5f), Size(penW, penH), style = stroke)

            // 14 Players on radar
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

            // Ball dot
            val bx = hud.ballNormX * w
            val by = hud.ballNormZ * h
            drawCircle(Color.Black, radius = 3.0.dp.toPx(), center = Offset(bx, by))
            drawCircle(Color.White, radius = 2.1.dp.toPx(), center = Offset(bx, by))
        }
    }
}
