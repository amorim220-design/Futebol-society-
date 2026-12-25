package com.example.game.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.engine.HudUiState
import com.example.ui.theme.BroadcastFontFamily
import com.example.ui.theme.StaminaGold
import com.example.ui.theme.TurfBright
import kotlin.math.hypot

/**
 * Multi-touch game controls layer:
 * - Left half: responsive floating virtual analog joystick (smooth 360° control of P1)
 * - Bottom-Right: ergonomic 4-button glassmorphic soccer cluster (PASSE/PEDIR, CHUTE/DESARME, CORRIDA, DRIBLE)
 */
@Composable
fun TouchControlsOverlay(
    hud: HudUiState,
    onJoystickMove: (Float, Float) -> Unit,
    onSprintChanged: (Boolean) -> Unit,
    onPassStart: () -> Unit,
    onPassRelease: () -> Unit,
    onDribbleTap: () -> Unit,
    onSpecialTap: () -> Unit,
    onShootStart: () -> Unit,
    onShootRelease: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Left-side responsive floating virtual analog joystick (leaves top scoreboard & bottom-left radar clear)
        VirtualJoystickZone(
            onMove = onJoystickMove,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.46f)
                .fillMaxHeight(0.76f)
                .padding(bottom = 104.dp) // sits right above the minimap without overlapping it
        )

        // Bottom-Right 4 Translucent Glassmorphic Action Buttons (staggered diamond matching reference)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 16.dp, bottom = 10.dp)
                .size(width = 282.dp, height = 178.dp)
        ) {
            val penalty = hud.penalty
            if (penalty != null) {
                GlassActionButton(
                    label = if (penalty.shooting) "CHUTE" else "DEFENDER",
                    size = 96.dp,
                    accentColor = if (penalty.shooting) Color(0xFFFF7A2F) else Color(0xFF5EDBFF),
                    chargeProgress = hud.shotCharge,
                    isSweetSpot = hud.shotSweetSpot,
                    testTag = "btn_shoot",
                    onPressStart = onShootStart,
                    onPressEnd = onShootRelease,
                    modifier = Modifier.align(Alignment.Center)
                )
            } else {

            // Lit only when the meter is full: super shot with the ball, turbo without it.
            if (hud.special >= 1f) {
                GlassActionButton(
                    label = if (hud.p1HasBall) "SUPER" else "TURBO",
                    size = 62.dp,
                    accentColor = Color(0xFFFFC23C),
                    chargeProgress = 1f,
                    isSweetSpot = true,
                    testTag = "btn_special",
                    onPressStart = onSpecialTap,
                    onPressEnd = {},
                    modifier = Modifier.align(Alignment.TopStart).offset(x = 0.dp, y = 42.dp)
                )
            }

            // Top-Left of cluster: PASSE (or PEDIR when P1 doesn't have the ball)
            val passLabel = if (hud.p1HasBall) {
                stringResource(R.string.btn_pass)
            } else {
                stringResource(R.string.btn_call_pass)
            }
            GlassActionButton(
                label = passLabel,
                size = 72.dp,
                accentColor = if (hud.p1HasBall) Color(0xFF5AE87A) else Color(0xFF5EDBFF),
                chargeProgress = 0f,
                testTag = "btn_pass",
                onPressStart = onPassStart,
                onPressEnd = onPassRelease,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = 112.dp, y = 14.dp)
            )

            // Top-Right of cluster (Hero primary button): CHUTE (or DESARME when defending)
            val shootLabel = if (hud.p1HasBall) {
                stringResource(R.string.btn_shoot)
            } else {
                stringResource(R.string.btn_tackle)
            }
            GlassActionButton(
                label = shootLabel,
                size = 80.dp,
                accentColor = if (hud.p1HasBall) Color(0xFFFF7A2F) else Color(0xFFFF4D5A),
                chargeProgress = hud.shotCharge,
                isSweetSpot = hud.shotSweetSpot,
                testTag = "btn_shoot",
                onPressStart = onShootStart,
                onPressEnd = onShootRelease,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 0.dp, y = 0.dp)
            )

            // Bottom-Left of cluster: CORRIDA (Hold to Sprint)
            GlassActionButton(
                label = stringResource(R.string.btn_sprint),
                size = 70.dp,
                accentColor = StaminaGold,
                chargeProgress = 0f,
                testTag = "btn_sprint",
                onPressStart = { onSprintChanged(true) },
                onPressEnd = { onSprintChanged(false) },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = 78.dp, y = (-2).dp)
            )

            // Bottom-Right of cluster: DRIBLE (Skill Move)
            GlassActionButton(
                label = if (hud.p1HasBall) stringResource(R.string.btn_dribble) else "CARRINHO",
                size = 78.dp,
                accentColor = Color(0xFF9C7CFF),
                chargeProgress = 0f,
                testTag = "btn_dribble",
                onPressStart = { onDribbleTap() },
                onPressEnd = {},
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-34).dp, y = 0.dp)
            )
            }
        }
    }
}

@Composable
private fun VirtualJoystickZone(
    onMove: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var active by remember { mutableStateOf(false) }
    var baseCenter by remember { mutableStateOf(Offset.Zero) }
    var knobOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .testTag("virtual_joystick")
            .pointerInput(Unit) {
                val maxRadius = 44.dp.toPx()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    active = true
                    baseCenter = down.position
                    knobOffset = Offset.Zero
                    onMove(0f, 0f)

                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            active = false
                            knobOffset = Offset.Zero
                            onMove(0f, 0f)
                            break
                        }
                        var delta = change.position - baseCenter
                        val dist = hypot(delta.x, delta.y)
                        val clamped = if (dist > maxRadius) {
                            // Dynamic floating anchor follows the thumb so reversing direction is instantaneous!
                            val nx = delta.x / dist
                            val ny = delta.y / dist
                            val overshoot = dist - maxRadius
                            baseCenter = Offset(
                                baseCenter.x + nx * overshoot * 0.72f,
                                baseCenter.y + ny * overshoot * 0.72f
                            )
                            delta = change.position - baseCenter
                            val nd = hypot(delta.x, delta.y).coerceAtLeast(1f)
                            if (nd > maxRadius) Offset(delta.x / nd * maxRadius, delta.y / nd * maxRadius) else delta
                        } else {
                            delta
                        }
                        knobOffset = clamped
                        val rawX = (clamped.x / maxRadius).coerceIn(-1f, 1f)
                        val rawY = (clamped.y / maxRadius).coerceIn(-1f, 1f)
                        val normMag = hypot(rawX, rawY)
                        if (normMag < 0.05f) {
                            onMove(0f, 0f)
                        } else {
                            // Smooth curved analog ramp for agile micro-dribbling and crisp top speed
                            val curved = kotlin.math.sqrt(normMag.coerceAtMost(1f)) * 0.45f + normMag.coerceAtMost(1f) * 0.55f
                            onMove((rawX / normMag) * curved, (rawY / normMag) * curved)
                        }
                        change.consume()
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseR = 46.dp.toPx()
            val knobR = 20.dp.toPx()
            // Subtle idle guide ring in the lower-left play area when not dragging
            val center = if (active) baseCenter else Offset(84.dp.toPx(), size.height - 62.dp.toPx())
            val alpha = if (active) 0.58f else 0.24f

            drawCircle(
                color = Color.White.copy(alpha = alpha * 0.28f),
                radius = baseR,
                center = center
            )
            drawCircle(
                color = Color.White.copy(alpha = alpha),
                radius = baseR,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            val knobPos = center + knobOffset
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (active) 0.92f else 0.50f),
                        TurfBright.copy(alpha = if (active) 0.65f else 0.25f)
                    ),
                    center = knobPos,
                    radius = knobR
                ),
                radius = knobR,
                center = knobPos
            )
        }
    }
}

@Composable
private fun GlassActionButton(
    label: String,
    size: Dp,
    accentColor: Color,
    chargeProgress: Float,
    testTag: String,
    onPressStart: () -> Unit,
    onPressEnd: () -> Unit,
    modifier: Modifier = Modifier,
    isSweetSpot: Boolean = false
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = when {
            isSweetSpot -> 1.07f
            pressed -> 0.90f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 550f),
        label = "btnScale"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .testTag(testTag)
            .semantics {
                contentDescription = label
                role = Role.Button
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    onPressStart()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            pressed = false
                            onPressEnd()
                            break
                        }
                        change.consume()
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = this.size.minDimension * 0.48f
            val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
            val activeAccent = if (isSweetSpot) Color(0xFFFFEA00) else accentColor

            // Sweet-spot outer fiery bloom halo
            if (isSweetSpot) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x99FFEA00), Color(0x55FF3D00), Color.Transparent),
                        center = center,
                        radius = r * 1.28f
                    ),
                    radius = r * 1.28f,
                    center = center
                )
            }

            // Frosted translucent glass fill
            drawCircle(
                brush = Brush.verticalGradient(
                    colors = when {
                        isSweetSpot -> listOf(Color(0xBBFFD600), Color(0x99FF3D00))
                        pressed -> listOf(activeAccent.copy(alpha = 0.65f), activeAccent.copy(alpha = 0.35f))
                        else -> listOf(Color(0x8CC9D6CB), Color(0x59586B5C), Color(0x73304236))
                    }
                ),
                radius = r,
                center = center
            )

            // Outer metallic glass rim
            drawCircle(
                color = if (pressed || isSweetSpot) activeAccent else Color(0xAA16241A),
                radius = r,
                center = center,
                style = Stroke(width = if (isSweetSpot) 3.2.dp.toPx() else 2.2.dp.toPx())
            )

            // Curved reflection on the upper half, like polished glass.
            if (!pressed) {
                drawArc(
                    brush = Brush.verticalGradient(listOf(Color(0x80FFFFFF), Color(0x00FFFFFF)), startY = center.y - r, endY = center.y),
                    startAngle = 200f, sweepAngle = 140f, useCenter = false,
                    topLeft = Offset(center.x - r * 0.82f, center.y - r * 0.82f), size = Size(r * 1.64f, r * 1.64f),
                    style = Stroke(width = r * 0.13f, cap = StrokeCap.Round)
                )
            }

            // Inner soft highlight ring
            drawCircle(
                color = activeAccent.copy(alpha = if (pressed || isSweetSpot) 0.95f else 0.38f),
                radius = r - 3.dp.toPx(),
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )

            // Charge power arc around CHUTE button when holding
            if (chargeProgress > 0.02f) {
                val arcPad = 3.dp.toPx()
                drawArc(
                    brush = if (isSweetSpot) {
                        Brush.sweepGradient(listOf(Color(0xFFFFEA00), Color(0xFFFF3D00), Color(0xFFFFFFFF), Color(0xFFFFEA00)))
                    } else {
                        Brush.sweepGradient(listOf(TurfBright, StaminaGold, Color(0xFFFF3D00), TurfBright))
                    },
                    startAngle = -90f,
                    sweepAngle = 360f * chargeProgress.coerceIn(0f, 1f),
                    useCenter = false,
                    topLeft = Offset(arcPad, arcPad),
                    size = Size(this.size.width - arcPad * 2, this.size.height - arcPad * 2),
                    style = Stroke(width = if (isSweetSpot) 5.5.dp.toPx() else 4.5.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        Text(
            text = label,
            style = TextStyle(
                fontFamily = BroadcastFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = if (label.length > 7) 15.sp else if (size >= 78.dp) 21.sp else 18.sp,
                letterSpacing = 0.8.sp,
                color = if (isSweetSpot) Color(0xFF211000) else Color.White,
                shadow = if (isSweetSpot) null else androidx.compose.ui.graphics.Shadow(Color(0xB3000000), Offset(1f, 2f), 4f)
            )
        )
    }
}
