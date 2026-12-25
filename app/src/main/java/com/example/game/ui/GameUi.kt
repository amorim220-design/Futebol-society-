package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.BroadcastCyanBorder
import com.example.ui.theme.BroadcastFontFamily
import com.example.ui.theme.StaminaGold
import com.example.ui.theme.TurfBright

/** Player 1's face rendered from the 3D model; null until the first frame is ready. */
val LocalPortrait = compositionLocalOf<ImageBitmap?> { null }

/** Click sound of the interface, provided by the activity. */
val LocalUiClick = compositionLocalOf<() -> Unit> { {} }

val PanelShape: Shape = CutCornerShape(topStart = 16.dp, bottomEnd = 16.dp)
val CardShape: Shape = CutCornerShape(topStart = 10.dp, bottomEnd = 10.dp)
val ChipShape: Shape = CutCornerShape(topStart = 7.dp, bottomEnd = 7.dp)

val InkNavy = Color(0xFF071322)
val PanelTop = Color(0xF0173F6B)
val PanelBottom = Color(0xF4091A2E)
val SoftBlue = Color(0xFFB9DBFA)

/** Four-sided television graphic: each corner is moved inwards by the given amount. */
class SlantShape(
    private val topLeft: Dp = 0.dp,
    private val topRight: Dp = 0.dp,
    private val bottomRight: Dp = 0.dp,
    private val bottomLeft: Dp = 0.dp
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        Outline.Generic(Path().apply {
            moveTo(topLeft.toPx(), 0f)
            lineTo(size.width - topRight.toPx(), 0f)
            lineTo(size.width - bottomRight.toPx(), size.height)
            lineTo(bottomLeft.toPx(), size.height)
            close()
        })
    }
}

fun hudText(
    size: TextUnit, color: Color = Color.White, weight: FontWeight = FontWeight.Bold,
    spacing: TextUnit = 0.6.sp, shadow: Boolean = false
) = TextStyle(
    fontFamily = BroadcastFontFamily, fontWeight = weight, fontSize = size, lineHeight = size * 1.08f,
    letterSpacing = spacing, color = color,
    shadow = if (shadow) Shadow(Color(0xCC000000), Offset(1.5f, 2f), 5f) else null
)

fun Modifier.gamePanel(accent: Color = BroadcastCyanBorder, shape: Shape = PanelShape): Modifier = this
    .clip(shape)
    .background(Brush.verticalGradient(listOf(PanelTop, PanelBottom)))
    .border(1.4.dp, Brush.verticalGradient(listOf(accent.copy(alpha = 0.95f), accent.copy(alpha = 0.35f))), shape)

/** Main action button of every screen. [highlight] fills it with color; otherwise it is outlined. */
@Composable
fun GameButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    color: Color = TurfBright,
    highlight: Boolean = true,
    enabled: Boolean = true,
    fontSize: TextUnit = 16.sp
) {
    val click = LocalUiClick.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, label = "press")
    val ink = if (highlight) InkNavy else Color.White
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        modifier = modifier
            .scale(scale)
            .heightIn(min = 46.dp)
            .clip(CardShape)
            .background(
                if (highlight) Brush.verticalGradient(listOf(color, color.copy(red = color.red * 0.78f, green = color.green * 0.78f, blue = color.blue * 0.78f)))
                else Brush.verticalGradient(listOf(Color(0xCC1B4470), Color(0xCC0C2138)))
            )
            .border(1.2.dp, if (highlight) Color.White.copy(alpha = 0.55f) else color.copy(alpha = 0.75f), CardShape)
            .clickable(source, null, enabled = enabled, role = Role.Button) { click(); onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = if (highlight) ink else color, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(7.dp))
        }
        Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis, style = hudText(fontSize, ink, FontWeight.ExtraBold))
    }
}

/** Round glass button used by the HUD and the menu corners. */
@Composable
fun GlassIconButton(icon: ImageVector, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Color.White) {
    val click = LocalUiClick.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(44.dp)
            .padding(3.dp)
            .clip(ChipShape)
            .background(Color(0xB00B1F36))
            .border(1.dp, BroadcastCyanBorder.copy(alpha = 0.55f), ChipShape)
            .clickable(role = Role.Button, onClickLabel = description) { click(); onClick() }
    ) {
        Icon(icon, contentDescription = description, tint = tint, modifier = Modifier.size(20.dp))
    }
}

/** Small label such as "FINAL" or "+3 PTS". */
@Composable
fun Badge(text: String, color: Color, modifier: Modifier = Modifier, filled: Boolean = false) {
    Text(
        text,
        maxLines = 1,
        style = hudText(12.sp, if (filled) InkNavy else color, FontWeight.ExtraBold),
        modifier = modifier
            .clip(ChipShape)
            .background(if (filled) color else color.copy(alpha = 0.18f))
            .border(1.dp, color.copy(alpha = 0.8f), ChipShape)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    )
}

@Composable
fun MeterBar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 8.dp, colors: List<Color> = listOf(Color(0xFFE67E00), StaminaGold)) {
    Box(
        modifier
            .height(height)
            .clip(SlantShape(bottomLeft = 3.dp, topRight = 3.dp))
            .background(Color(0xFF081626))
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(Brush.horizontalGradient(colors))
        )
    }
}

/** Frame shared by the inner menu screens: title bar with back button over the live 3D arena. */
@Composable
fun MenuScreen(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = BroadcastCyanBorder,
    backTag: String = "back_button",
    trailing: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    BackHandler(onBack = onBack)
    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xD9050D18), Color(0x99071322), Color(0xD9050D18))))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 18.dp, vertical = 10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", onBack, Modifier.testTag(backTag))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.width(4.dp).height(36.dp).background(accent))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = hudText(25.sp, weight = FontWeight.ExtraBold, spacing = 1.sp))
                Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis, style = hudText(13.sp, SoftBlue, FontWeight.Medium))
            }
            trailing()
        }
        content()
    }
}
