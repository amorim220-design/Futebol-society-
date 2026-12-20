package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.engine.AppearanceCatalog
import com.example.game.engine.CameraMode
import com.example.game.engine.CareerProgress
import com.example.game.engine.CareerRules
import com.example.game.engine.CustomPlayerAppearance
import com.example.game.engine.Difficulty
import com.example.game.engine.GameSettings
import com.example.game.engine.GraphicsQuality
import com.example.game.engine.HairStyle
import com.example.game.engine.RgbColor
import com.example.ui.theme.BroadcastBlueBright
import com.example.ui.theme.BroadcastBlueDark
import com.example.ui.theme.BroadcastBlueMid
import com.example.ui.theme.BroadcastCyanBorder
import com.example.ui.theme.StaminaGold
import com.example.ui.theme.TurfBright
import kotlin.math.roundToInt

private fun RgbColor.toCompose(): Color = Color(r, g, b)

@Composable
fun MenuScreens(
    state: AppUiState,
    onPlay: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
    onAppearanceChange: (CustomPlayerAppearance) -> Unit,
    onSettingsChange: (GameSettings) -> Unit,
    onResetProgress: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = state.screen != AppScreen.HOME && state.screen != AppScreen.MATCH) {
        onNavigate(AppScreen.HOME)
    }

    when (state.screen) {
        AppScreen.HOME -> HomeMenu(state, onPlay, onNavigate, modifier)
        AppScreen.CUSTOMIZE -> CustomizeMenu(state, onAppearanceChange, onNavigate, modifier)
        AppScreen.CAREER -> CareerMenu(state, onPlay, onNavigate, modifier)
        AppScreen.SETTINGS -> SettingsMenu(state, onSettingsChange, onResetProgress, onNavigate, modifier)
        AppScreen.MATCH -> Unit
    }
}

@Composable
private fun MenuBackground(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF071426), BroadcastBlueDark, Color(0xFF0A2B1E))
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            // Gramado estilizado na base, como na arena society da referência.
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color(0xFF1E6B2E), Color(0xFF123D1E)),
                    startY = h * 0.68f,
                    endY = h
                ),
                topLeft = Offset(0f, h * 0.68f),
                size = Size(w, h * 0.32f)
            )
            for (i in 0..7) {
                if (i % 2 == 0) {
                    drawRect(
                        color = Color.White.copy(alpha = 0.045f),
                        topLeft = Offset(w * i / 8f, h * 0.68f),
                        size = Size(w / 8f, h * 0.32f)
                    )
                }
            }
            drawLine(
                Color.White.copy(alpha = 0.55f),
                Offset(0f, h * 0.68f),
                Offset(w, h * 0.68f),
                strokeWidth = 2f
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = h * 0.13f,
                center = Offset(w * 0.5f, h * 0.92f),
                style = Stroke(width = 2f)
            )
            // Refletores.
            for (x in listOf(0.08f, 0.92f)) {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color.White.copy(alpha = 0.55f), Color.Transparent),
                        center = Offset(w * x, h * 0.08f),
                        radius = w * 0.16f
                    ),
                    radius = w * 0.16f,
                    center = Offset(w * x, h * 0.08f)
                )
            }
        }
        content()
    }
}

@Composable
private fun MenuCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(
                    listOf(BroadcastBlueMid.copy(alpha = 0.94f), BroadcastBlueDark.copy(alpha = 0.96f))
                )
            )
            .border(1.5.dp, BroadcastCyanBorder.copy(alpha = 0.75f), RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
private fun MenuHeader(
    title: String,
    subtitle: String,
    onBack: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .background(Color(0x880B1829), CircleShape)
                    .border(1.dp, BroadcastCyanBorder.copy(alpha = 0.55f), CircleShape)
                    .testTag("menu_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Voltar",
                    tint = Color.White
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium.copy(
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp
                )
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFFBFE3FF))
            )
        }
    }
}

@Composable
private fun HomeMenu(
    state: AppUiState,
    onPlay: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    MenuBackground {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            val wide = maxWidth > 680.dp
            if (wide) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxSize()
                ) {
                    HomeActions(state, onPlay, onNavigate, Modifier.weight(1.15f))
                    PlayerSummaryCard(state, Modifier.weight(0.85f).fillMaxHeight(0.92f))
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                ) {
                    HomeActions(state, onPlay, onNavigate, Modifier.fillMaxWidth())
                    PlayerSummaryCard(state, Modifier.fillMaxWidth().height(330.dp))
                }
            }
        }
    }
}

@Composable
private fun HomeActions(
    state: AppUiState,
    onPlay: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
    ) {
        Text(
            text = "7v7 SOCIETY CUP",
            style = MaterialTheme.typography.labelLarge.copy(
                color = StaminaGold,
                letterSpacing = 2.sp,
                fontWeight = FontWeight.ExtraBold
            )
        )
        Text(
            text = "SOCIETY 7v7",
            style = MaterialTheme.typography.displayLarge.copy(
                color = Color.White,
                fontSize = 52.sp,
                lineHeight = 52.sp,
                fontWeight = FontWeight.ExtraBold
            )
        )
        Text(
            text = "Controle só o seu jogador. Os outros 13 são controlados pela máquina. " +
                "Jogue partidas, ganhe XP e evolua com o tempo.",
            style = MaterialTheme.typography.bodyLarge.copy(color = Color(0xFFD8EEFF))
        )

        Button(
            onClick = onPlay,
            colors = ButtonDefaults.buttonColors(
                containerColor = TurfBright,
                contentColor = Color(0xFF042208)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(58.dp)
                .testTag("menu_play_button")
        ) {
            Icon(Icons.Filled.PlayArrow, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("JOGAR PARTIDA", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { onNavigate(AppScreen.CUSTOMIZE) },
                modifier = Modifier.weight(1f).height(52.dp).testTag("menu_customize_button")
            ) {
                Icon(Icons.Filled.Person, contentDescription = null, tint = Color.White)
                Spacer(Modifier.width(6.dp))
                Text("MEU JOGADOR", color = Color.White, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { onNavigate(AppScreen.CAREER) },
                modifier = Modifier.weight(1f).height(52.dp).testTag("menu_career_button")
            ) {
                Icon(Icons.Filled.Star, contentDescription = null, tint = StaminaGold)
                Spacer(Modifier.width(6.dp))
                Text("CARREIRA", color = Color.White, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { onNavigate(AppScreen.SETTINGS) },
                modifier = Modifier.weight(1f).height(52.dp).testTag("menu_settings_button")
            ) {
                Icon(Icons.Filled.Settings, contentDescription = null, tint = Color.White)
                Spacer(Modifier.width(6.dp))
                Text("AJUSTES", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }

        Text(
            text = "Nível ${state.career.level} • Geral ${state.career.attributes.overall} • " +
                "${state.career.matches} partidas • ${state.career.goals} gols • ${state.career.assists} assistências",
            style = MaterialTheme.typography.labelLarge.copy(color = Color(0xFFBFE3FF))
        )
    }
}

@Composable
private fun PlayerSummaryCard(state: AppUiState, modifier: Modifier = Modifier) {
    MenuCard(modifier = modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "SEU JOGADOR",
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold
                    )
                )
                Text(
                    text = "Nv ${state.career.level}  •  GER ${state.career.attributes.overall}",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = StaminaGold,
                        fontWeight = FontWeight.ExtraBold
                    )
                )
            }
            PlayerPreview(
                appearance = state.appearance,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
            )
            XpBar(state.career)
        }
    }
}

@Composable
private fun XpBar(career: CareerProgress) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "XP ${career.xpIntoLevel}/${career.xpForNextLevel}",
                style = MaterialTheme.typography.labelMedium.copy(color = Color(0xFFD8EEFF))
            )
            Text(
                text = if (career.level >= CareerRules.MAX_LEVEL) "Nível máximo"
                else "Próximo nível: ${career.level + 1}",
                style = MaterialTheme.typography.labelMedium.copy(color = Color(0xFFD8EEFF))
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color(0xFF071426))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(career.levelProgress.coerceAtLeast(0.02f))
                    .fillMaxHeight()
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFF8A00), StaminaGold)))
            )
        }
    }
}

@Composable
private fun CustomizeMenu(
    state: AppUiState,
    onAppearanceChange: (CustomPlayerAppearance) -> Unit,
    onNavigate: (AppScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    val appearance = state.appearance
    val level = state.career.level
    MenuBackground {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            MenuHeader(
                title = "MEU JOGADOR",
                subtitle = "Monte sua aparência no estilo da referência. Itens com cadeado abrem ao evoluir.",
                onBack = { onNavigate(AppScreen.HOME) }
            )

            BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
                val wide = maxWidth > 680.dp
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxSize()) {
                        MenuCard(modifier = Modifier.weight(0.8f).fillMaxHeight()) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Text(
                                    text = "PRÉVIA • Nº ${appearance.number}",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                )
                                PlayerPreview(
                                    appearance = appearance,
                                    modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(14.dp))
                                )
                                Text(
                                    text = "Em campo (Média/Alta) você joga com o modelo 3D novo; esta prévia mostra suas escolhas salvas.",
                                    style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFBFE3FF))
                                )
                            }
                        }
                        AppearanceOptions(
                            appearance = appearance,
                            level = level,
                            onAppearanceChange = onAppearanceChange,
                            modifier = Modifier.weight(1.2f).fillMaxHeight()
                        )
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    ) {
                        PlayerPreview(
                            appearance = appearance,
                            modifier = Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(14.dp))
                        )
                        AppearanceOptions(appearance, level, onAppearanceChange, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun AppearanceOptions(
    appearance: CustomPlayerAppearance,
    level: Int,
    onAppearanceChange: (CustomPlayerAppearance) -> Unit,
    modifier: Modifier = Modifier
) {
    MenuCard(modifier = modifier) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.verticalScroll(rememberScrollState())
        ) {
            OptionSection("TOM DE PELE") {
                AppearanceCatalog.skinTones.forEachIndexed { index, option ->
                    ColorChip(
                        label = option.label,
                        color = option.color.toCompose(),
                        selected = appearance.skinIndex == index,
                        unlockLevel = option.unlockLevel,
                        currentLevel = level,
                        onClick = { onAppearanceChange(appearance.copy(skinIndex = index)) }
                    )
                }
            }

            OptionSection("ESTILO DO CABELO") {
                HairStyle.entries.forEach { style ->
                    ChoiceChip(
                        label = style.label,
                        selected = appearance.hairStyle == style,
                        unlockLevel = style.unlockLevel,
                        currentLevel = level,
                        onClick = { onAppearanceChange(appearance.copy(hairStyle = style)) }
                    )
                }
            }

            OptionSection("COR DO CABELO") {
                AppearanceCatalog.hairColors.forEachIndexed { index, option ->
                    ColorChip(
                        label = option.label,
                        color = option.color.toCompose(),
                        selected = appearance.hairColorIndex == index,
                        unlockLevel = option.unlockLevel,
                        currentLevel = level,
                        onClick = { onAppearanceChange(appearance.copy(hairColorIndex = index)) }
                    )
                }
            }

            OptionSection("UNIFORME") {
                AppearanceCatalog.kits.forEachIndexed { index, kit ->
                    ColorChip(
                        label = kit.label,
                        color = kit.jersey.toCompose(),
                        selected = appearance.kitIndex == index,
                        unlockLevel = kit.unlockLevel,
                        currentLevel = level,
                        onClick = { onAppearanceChange(appearance.copy(kitIndex = index)) }
                    )
                }
            }

            OptionSection("CHUTEIRA") {
                AppearanceCatalog.boots.forEachIndexed { index, option ->
                    ColorChip(
                        label = option.label,
                        color = option.color.toCompose(),
                        selected = appearance.bootIndex == index,
                        unlockLevel = option.unlockLevel,
                        currentLevel = level,
                        onClick = { onAppearanceChange(appearance.copy(bootIndex = index)) }
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "NÚMERO DA CAMISA",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                    )
                    Text(
                        text = appearance.number.toString(),
                        style = MaterialTheme.typography.headlineSmall.copy(
                            color = StaminaGold,
                            fontWeight = FontWeight.ExtraBold
                        )
                    )
                }
                Slider(
                    value = appearance.number.toFloat(),
                    onValueChange = {
                        onAppearanceChange(appearance.copy(number = it.roundToInt().coerceIn(1, 99)))
                    },
                    valueRange = 1f..99f,
                    steps = 97,
                    modifier = Modifier.testTag("shirt_number_slider")
                )
            }

            Text(
                text = "A escolha é salva automaticamente. Em campo, nas qualidades Média/Alta, o P1 usa o modelo 3D novo (visual fixo); suas escolhas aparecem na prévia, no cartão do HUD e no jogador da qualidade Baixa.",
                style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFBFE3FF))
            )
        }
    }
}

@Composable
private fun OptionSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.horizontalScroll(rememberScrollState())
        ) {
            content()
        }
    }
}

@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    unlockLevel: Int,
    currentLevel: Int,
    onClick: () -> Unit
) {
    val locked = unlockLevel > currentLevel
    FilterChip(
        selected = selected,
        enabled = !locked,
        onClick = onClick,
        label = { Text(if (locked) "$label 🔒 Nv $unlockLevel" else label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = TurfBright,
            selectedLabelColor = Color(0xFF042208),
            disabledContainerColor = Color(0xFF24344A),
            disabledLabelColor = Color(0xFF9FB6CC)
        )
    )
}

@Composable
private fun ColorChip(
    label: String,
    color: Color,
    selected: Boolean,
    unlockLevel: Int,
    currentLevel: Int,
    onClick: () -> Unit
) {
    val locked = unlockLevel > currentLevel
    FilterChip(
        selected = selected,
        enabled = !locked,
        onClick = onClick,
        leadingIcon = {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(color)
                    .border(1.dp, Color.White.copy(alpha = 0.75f), CircleShape)
            )
        },
        label = { Text(if (locked) "$label 🔒 Nv $unlockLevel" else label) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = TurfBright,
            selectedLabelColor = Color(0xFF042208),
            disabledContainerColor = Color(0xFF24344A),
            disabledLabelColor = Color(0xFF9FB6CC)
        )
    )
}

@Composable
private fun CareerMenu(
    state: AppUiState,
    onPlay: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    val career = state.career
    val attrs = career.attributes
    MenuBackground {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            MenuHeader(
                title = "CARREIRA",
                subtitle = "Seu jogador evolui com o tempo: XP por partida, gol, assistência, passe e drible.",
                onBack = { onNavigate(AppScreen.HOME) }
            )

            BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
                val wide = maxWidth > 680.dp
                val summary: @Composable (Modifier) -> Unit = { cardModifier ->
                    MenuCard(modifier = cardModifier) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Text(
                                text = "NÍVEL ${career.level}",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    color = StaminaGold,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            )
                            PlayerPreview(
                                appearance = state.appearance,
                                modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(14.dp))
                            )
                            XpBar(career)
                            Text(
                                text = "${career.matches} partidas • ${career.wins} vitórias • " +
                                    "${career.draws} empates • ${career.goals} gols • ${career.assists} assistências",
                                style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFD8EEFF))
                            )
                        }
                    }
                }
                val details: @Composable (Modifier) -> Unit = { cardModifier ->
                    MenuCard(modifier = cardModifier) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = "ATRIBUTOS • GERAL ${attrs.overall}",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            )
                            AttributeBar("Velocidade", attrs.pace)
                            AttributeBar("Chute", attrs.shooting)
                            AttributeBar("Passe", attrs.passing)
                            AttributeBar("Drible", attrs.dribbling)
                            AttributeBar("Fôlego", attrs.stamina)
                            Text(
                                text = "Os atributos valem em campo: correr, chutar, passar, driblar e aguentar a corrida.",
                                style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFBFE3FF))
                            )

                            Text(
                                text = "PRÓXIMOS DESBLOQUEIOS",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            )
                            val next = CareerRules.nextUnlocks(career.level, count = 4)
                            if (next.isEmpty()) {
                                Text("Tudo desbloqueado. Você é lenda da arena!", color = StaminaGold)
                            } else {
                                next.forEach { unlock ->
                                    Row(
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("🔒 ${unlock.label}", color = Color(0xFFD8EEFF))
                                        Text("Nv ${unlock.level}", color = StaminaGold, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Button(
                                onClick = onPlay,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = TurfBright,
                                    contentColor = Color(0xFF042208)
                                ),
                                modifier = Modifier.fillMaxWidth().height(52.dp)
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text("JOGAR E GANHAR XP", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }

                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxSize()) {
                        summary(Modifier.weight(0.85f).fillMaxHeight())
                        details(Modifier.weight(1.15f).fillMaxHeight())
                    }
                } else {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    ) {
                        summary(Modifier.fillMaxWidth().height(380.dp))
                        details(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun AttributeBar(label: String, value: Int) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
            modifier = Modifier.width(96.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF071426))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((value / 99f).coerceIn(0.03f, 1f))
                    .fillMaxHeight()
                    .background(Brush.horizontalGradient(listOf(BroadcastBlueBright, TurfBright)))
            )
        }
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleMedium.copy(
                color = StaminaGold,
                fontWeight = FontWeight.ExtraBold
            ),
            modifier = Modifier.width(36.dp)
        )
    }
}

@Composable
private fun SettingsMenu(
    state: AppUiState,
    onSettingsChange: (GameSettings) -> Unit,
    onResetProgress: () -> Unit,
    onNavigate: (AppScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    val settings = state.settings
    var confirmingReset by remember { mutableStateOf(false) }

    MenuBackground {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            MenuHeader(
                title = "CONFIGURAÇÕES",
                subtitle = "Dificuldade, câmera, som e desempenho. Tudo salvo automaticamente.",
                onBack = { onNavigate(AppScreen.HOME) }
            )

            MenuCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .align(Alignment.CenterHorizontally)
                    .weight(1f)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OptionSection("DIFICULDADE") {
                        Difficulty.entries.forEach { difficulty ->
                            ChoiceChip(
                                label = when (difficulty) {
                                    Difficulty.CASUAL -> "Amador"
                                    Difficulty.PRO -> "Craque"
                                    Difficulty.LEGEND -> "Lenda"
                                },
                                selected = settings.difficulty == difficulty,
                                unlockLevel = 1,
                                currentLevel = 99,
                                onClick = { onSettingsChange(settings.copy(difficulty = difficulty)) }
                            )
                        }
                    }

                    OptionSection("CÂMERA") {
                        ChoiceChip(
                            label = "TV Broadcast",
                            selected = settings.cameraMode == CameraMode.BROADCAST,
                            unlockLevel = 1,
                            currentLevel = 99,
                            onClick = { onSettingsChange(settings.copy(cameraMode = CameraMode.BROADCAST)) }
                        )
                        ChoiceChip(
                            label = "Dinâmica Pro",
                            selected = settings.cameraMode == CameraMode.DYNAMIC,
                            unlockLevel = 1,
                            currentLevel = 99,
                            onClick = { onSettingsChange(settings.copy(cameraMode = CameraMode.DYNAMIC)) }
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OptionSection("QUALIDADE GRÁFICA") {
                            GraphicsQuality.entries.forEach { quality ->
                                ChoiceChip(
                                    label = quality.label.lowercase().replaceFirstChar { it.uppercase() },
                                    selected = settings.graphicsQuality == quality,
                                    unlockLevel = 1,
                                    currentLevel = 99,
                                    onClick = { onSettingsChange(settings.copy(graphicsQuality = quality)) }
                                )
                            }
                        }
                        Text(
                            text = "Baixa e Média reduzem a resolução interna para manter a fluidez. " +
                                "Se o quadro ficar pesado, o jogo baixa a resolução sozinho e volta quando aliviar.",
                            style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFBFE3FF))
                        )
                    }

                    SettingSwitch(
                        title = "Som do jogo",
                        subtitle = "Apito, chute, passe e torcida",
                        checked = settings.soundEnabled,
                        onCheckedChange = { onSettingsChange(settings.copy(soundEnabled = it)) }
                    )
                    SettingSwitch(
                        title = "Medidor de FPS",
                        subtitle = "Mostra FPS e tempo de quadro durante a partida",
                        checked = settings.showFps,
                        onCheckedChange = { onSettingsChange(settings.copy(showFps = it)) }
                    )
                    SettingSwitch(
                        title = "Dicas em campo",
                        subtitle = "Cartão com as regras do P1",
                        checked = settings.showHints,
                        onCheckedChange = { onSettingsChange(settings.copy(showHints = it)) }
                    )

                    Spacer(Modifier.height(4.dp))
                    if (!confirmingReset) {
                        OutlinedButton(
                            onClick = { confirmingReset = true },
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Text("APAGAR CARREIRA E APARÊNCIA", color = Color(0xFFFF9A9A))
                        }
                    } else {
                        Text(
                            text = "Tem certeza? Nível, XP, gols e aparência voltam ao começo.",
                            style = MaterialTheme.typography.bodyMedium.copy(color = Color(0xFFFFD2D2))
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { confirmingReset = false },
                                modifier = Modifier.weight(1f).height(50.dp)
                            ) {
                                Text("CANCELAR", color = Color.White)
                            }
                            Button(
                                onClick = {
                                    confirmingReset = false
                                    onResetProgress()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC4202B)),
                                modifier = Modifier.weight(1f).height(50.dp)
                            ) {
                                Text("APAGAR TUDO", fontWeight = FontWeight.ExtraBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(color = Color.White)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFBFE3FF))
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Prévia chibi desenhada em Canvas, coerente com o jogador 3D e a imagem de referência. */
@Composable
fun PlayerPreview(
    appearance: CustomPlayerAppearance,
    modifier: Modifier = Modifier
) {
    val skin = AppearanceCatalog.skinTones[
        appearance.skinIndex.coerceIn(AppearanceCatalog.skinTones.indices)
    ].color.toCompose()
    val hair = AppearanceCatalog.hairColors[
        appearance.hairColorIndex.coerceIn(AppearanceCatalog.hairColors.indices)
    ].color.toCompose()
    val kit = AppearanceCatalog.kits[
        appearance.kitIndex.coerceIn(AppearanceCatalog.kits.indices)
    ]
    val jersey = kit.jersey.toCompose()
    val accent = kit.accent.toCompose()
    val shorts = kit.shorts.toCompose()
    val boot = AppearanceCatalog.boots[
        appearance.bootIndex.coerceIn(AppearanceCatalog.boots.indices)
    ].color.toCompose()

    BoxWithConstraints(modifier = modifier.background(Color(0xFF0D2A4A))) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w * 0.5f

            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color(0xFF164A7A), Color(0xFF0B2A4A), Color(0xFF14532D))
                )
            )
            drawOval(
                color = Color(0xFF1E7A34),
                topLeft = Offset(w * 0.08f, h * 0.80f),
                size = Size(w * 0.84f, h * 0.17f)
            )
            drawOval(
                color = Color.Black.copy(alpha = 0.28f),
                topLeft = Offset(cx - w * 0.20f, h * 0.88f),
                size = Size(w * 0.40f, h * 0.055f)
            )

            // Pernas, meias e chuteiras.
            for (side in listOf(-1f, 1f)) {
                val legX = cx + side * w * 0.085f
                drawRoundRect(
                    color = skin,
                    topLeft = Offset(legX - w * 0.045f, h * 0.66f),
                    size = Size(w * 0.09f, h * 0.15f),
                    cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
                )
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(legX - w * 0.047f, h * 0.77f),
                    size = Size(w * 0.094f, h * 0.10f),
                    cornerRadius = CornerRadius(w * 0.035f, w * 0.035f)
                )
                drawOval(
                    color = boot,
                    topLeft = Offset(legX - w * 0.075f, h * 0.865f),
                    size = Size(w * 0.17f, h * 0.055f)
                )
            }

            // Braços com manga do uniforme.
            for (side in listOf(-1f, 1f)) {
                val shoulderX = cx + side * w * 0.19f
                drawLine(
                    color = jersey,
                    start = Offset(shoulderX, h * 0.43f),
                    end = Offset(cx + side * w * 0.27f, h * 0.55f),
                    strokeWidth = w * 0.105f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = skin,
                    start = Offset(cx + side * w * 0.27f, h * 0.55f),
                    end = Offset(cx + side * w * 0.30f, h * 0.66f),
                    strokeWidth = w * 0.075f,
                    cap = StrokeCap.Round
                )
                drawCircle(skin, radius = w * 0.045f, center = Offset(cx + side * w * 0.30f, h * 0.675f))
            }

            // Shorts e camisa.
            drawRoundRect(
                color = shorts,
                topLeft = Offset(cx - w * 0.17f, h * 0.60f),
                size = Size(w * 0.34f, h * 0.13f),
                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
            )
            val torso = Path().apply {
                moveTo(cx - w * 0.20f, h * 0.40f)
                lineTo(cx + w * 0.20f, h * 0.40f)
                lineTo(cx + w * 0.17f, h * 0.64f)
                lineTo(cx - w * 0.17f, h * 0.64f)
                close()
            }
            drawPath(torso, color = jersey)
            if (kit.pattern == 3) {
                for (stripeX in listOf(-0.11f, 0f, 0.11f)) {
                    drawLine(
                        color = accent,
                        start = Offset(cx + w * stripeX, h * 0.41f),
                        end = Offset(cx + w * stripeX * 0.9f, h * 0.635f),
                        strokeWidth = w * 0.055f
                    )
                }
            } else {
                drawOval(
                    color = accent,
                    topLeft = Offset(cx - w * 0.09f, h * 0.385f),
                    size = Size(w * 0.18f, h * 0.055f)
                )
                drawLine(
                    color = accent,
                    start = Offset(cx - w * 0.185f, h * 0.47f),
                    end = Offset(cx - w * 0.165f, h * 0.63f),
                    strokeWidth = w * 0.035f
                )
                drawLine(
                    color = accent,
                    start = Offset(cx + w * 0.185f, h * 0.47f),
                    end = Offset(cx + w * 0.165f, h * 0.63f),
                    strokeWidth = w * 0.035f
                )
            }

            // Pescoço, orelhas e cabeça grande estilo chibi.
            drawRoundRect(
                color = skin,
                topLeft = Offset(cx - w * 0.055f, h * 0.345f),
                size = Size(w * 0.11f, h * 0.08f),
                cornerRadius = CornerRadius(w * 0.03f, w * 0.03f)
            )
            drawCircle(skin, radius = w * 0.055f, center = Offset(cx - w * 0.205f, h * 0.255f))
            drawCircle(skin, radius = w * 0.055f, center = Offset(cx + w * 0.205f, h * 0.255f))
            drawOval(
                color = skin,
                topLeft = Offset(cx - w * 0.21f, h * 0.075f),
                size = Size(w * 0.42f, h * 0.34f)
            )

            // Cabelo: cada estilo tem silhueta própria, igual ao 3D.
            when (appearance.hairStyle) {
                HairStyle.SPIKY -> {
                    drawOval(
                        color = hair,
                        topLeft = Offset(cx - w * 0.215f, h * 0.045f),
                        size = Size(w * 0.43f, h * 0.20f)
                    )
                    for (i in -2..2) {
                        val spike = Path().apply {
                            moveTo(cx + w * i * 0.075f - w * 0.045f, h * 0.105f)
                            lineTo(cx + w * i * 0.075f, h * (0.005f + kotlin.math.abs(i) * 0.012f))
                            lineTo(cx + w * i * 0.075f + w * 0.045f, h * 0.105f)
                            close()
                        }
                        drawPath(spike, color = hair)
                    }
                }
                HairStyle.CLASSIC -> {
                    drawOval(
                        color = hair,
                        topLeft = Offset(cx - w * 0.22f, h * 0.045f),
                        size = Size(w * 0.44f, h * 0.22f)
                    )
                    drawOval(
                        color = hair.copy(alpha = 0.82f),
                        topLeft = Offset(cx - w * 0.10f, h * 0.035f),
                        size = Size(w * 0.28f, h * 0.13f)
                    )
                }
                HairStyle.CURLY -> {
                    for (i in 0..8) {
                        val angle = kotlin.math.PI * (0.08 + i * 0.105)
                        val x = cx + kotlin.math.cos(angle).toFloat() * w * 0.19f
                        val y = h * 0.16f - kotlin.math.sin(angle).toFloat() * h * 0.105f
                        drawCircle(hair, radius = w * 0.075f, center = Offset(x, y))
                    }
                    drawCircle(hair, radius = w * 0.085f, center = Offset(cx, h * 0.075f))
                }
                HairStyle.MOHAWK -> {
                    drawOval(
                        color = hair.copy(alpha = 0.30f),
                        topLeft = Offset(cx - w * 0.21f, h * 0.075f),
                        size = Size(w * 0.42f, h * 0.16f)
                    )
                    val mohawk = Path().apply {
                        moveTo(cx - w * 0.055f, h * 0.20f)
                        quadraticTo(cx - w * 0.045f, h * 0.015f, cx, h * 0.005f)
                        quadraticTo(cx + w * 0.045f, h * 0.015f, cx + w * 0.055f, h * 0.20f)
                        close()
                    }
                    drawPath(mohawk, color = hair)
                }
                HairStyle.LONG -> {
                    drawRoundRect(
                        color = hair,
                        topLeft = Offset(cx - w * 0.245f, h * 0.055f),
                        size = Size(w * 0.49f, h * 0.43f),
                        cornerRadius = CornerRadius(w * 0.16f, w * 0.16f)
                    )
                    drawOval(
                        color = skin,
                        topLeft = Offset(cx - w * 0.185f, h * 0.105f),
                        size = Size(w * 0.37f, h * 0.31f)
                    )
                    drawOval(
                        color = hair,
                        topLeft = Offset(cx - w * 0.21f, h * 0.045f),
                        size = Size(w * 0.42f, h * 0.19f)
                    )
                }
            }

            // Olhos e sorriso.
            for (side in listOf(-1f, 1f)) {
                val eyeX = cx + side * w * 0.082f
                drawCircle(Color.White, radius = w * 0.043f, center = Offset(eyeX, h * 0.255f))
                drawCircle(Color(0xFF261A14), radius = w * 0.029f, center = Offset(eyeX, h * 0.258f))
                drawCircle(Color.White, radius = w * 0.010f, center = Offset(eyeX - w * 0.010f, h * 0.246f))
            }
            drawArc(
                color = Color(0xFF8C4C3A),
                startAngle = 20f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(cx - w * 0.055f, h * 0.295f),
                size = Size(w * 0.11f, h * 0.065f),
                style = Stroke(width = w * 0.018f, cap = StrokeCap.Round)
            )
        }

        Text(
            text = appearance.number.toString(),
            style = MaterialTheme.typography.headlineMedium.copy(
                color = if (kit.pattern == 3) accent else Color.White,
                fontWeight = FontWeight.ExtraBold
            ),
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = maxHeight * 0.045f)
        )
    }
}
