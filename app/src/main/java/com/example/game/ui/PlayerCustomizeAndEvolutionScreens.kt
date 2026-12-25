package com.example.game.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.engine.AppearancePresets
import com.example.game.engine.PlayerPosition
import com.example.game.engine.PlayerProfile
import com.example.ui.theme.BroadcastBlueBright
import com.example.ui.theme.BroadcastBlueDark
import com.example.ui.theme.BroadcastBlueMid
import com.example.ui.theme.BroadcastCyanBorder
import com.example.ui.theme.StaminaAmber
import com.example.ui.theme.StaminaGold
import com.example.ui.theme.TurfBright

/**
 * Live 3D Player Customizer:
 * Left side stays open so you admire your 3D character spinning on the illuminated pitch in real time!
 * Right side lets you edit Name, Jersey Number, Position, Skin Tone, Hair Color/Style, Cleats, and Home Kit.
 */
@Composable
fun PlayerCustomizeScreen(
    profile: PlayerProfile,
    onUpdateProfile: ((PlayerProfile) -> PlayerProfile) -> Unit,
    onRotateCharacter: (Float) -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    Box(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        // Left-side interactive 360° 3D showcase zone (drag horizontally to spin character!)
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth(0.46f)
                .fillMaxHeight()
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, dragAmount ->
                        change.consume()
                        onRotateCharacter(dragAmount * 0.012f)
                    }
                }
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .testTag("customize_back_button")
                        .background(Color(0xAA0A192D), CircleShape)
                        .border(1.dp, BroadcastCyanBorder.copy(alpha = 0.6f), CircleShape)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = Color.White)
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.customizer_title),
                    style = MaterialTheme.typography.headlineMedium.copy(fontSize = 26.sp, color = Color.White)
                )
            }

            // Floating player identity tag + 360° turntable hint under the live 3D athlete
            Box(
                modifier = Modifier
                    .clip(CardShape)
                    .background(Color(0xBB0A192D))
                    .border(1.2.dp, TurfBright.copy(alpha = 0.8f), CardShape)
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Column {
                    Text(
                        text = "${profile.name}  #${profile.jerseyNumber}",
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, color = Color.White)
                    )
                    Text(
                        text = "${profile.position.code} • OVR ${profile.overallRating} • ${AppearancePresets.homeKits[profile.homeKitIdx].name}",
                        style = MaterialTheme.typography.labelSmall.copy(color = StaminaGold)
                    )
                    Text(
                        text = stringResource(R.string.hint_drag_rotate_360),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = Color(0xFFB5DCFF))
                    )
                }
            }
        }

        // Right-side scrollable customization controls panel
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxWidth(0.52f)
                .fillMaxHeight()
                .clip(PanelShape)
                .background(Brush.verticalGradient(listOf(Color(0xEA123257), Color(0xF009182B))))
                .border(1.4.dp, BroadcastCyanBorder.copy(alpha = 0.7f), PanelShape)
                .padding(14.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            ) {
                // Player Name input
                OutlinedTextField(
                    value = profile.name,
                    onValueChange = { raw ->
                        val cleaned = raw.take(16).uppercase()
                        onUpdateProfile { it.copy(name = cleaned.ifBlank { "P1" }) }
                    },
                    label = { Text(stringResource(R.string.label_player_name)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = TurfBright,
                        unfocusedBorderColor = BroadcastCyanBorder.copy(alpha = 0.6f),
                        focusedLabelColor = TurfBright,
                        unfocusedLabelColor = Color(0xFFB8DAFA)
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("player_name_input")
                )

                // Jersey Number + Position Row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.label_jersey_number), style = MaterialTheme.typography.labelLarge.copy(color = Color(0xFFB8DAFA)))
                        IconButton(
                            onClick = {
                                onUpdateProfile { it.copy(jerseyNumber = if (it.jerseyNumber <= 1) 99 else it.jerseyNumber - 1) }
                            },
                            modifier = Modifier.testTag("number_minus")
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "Diminuir número", tint = Color.White)
                        }
                        Text(
                            text = "#${profile.jerseyNumber}",
                            style = MaterialTheme.typography.titleLarge.copy(color = StaminaGold)
                        )
                        IconButton(
                            onClick = {
                                onUpdateProfile { it.copy(jerseyNumber = if (it.jerseyNumber >= 99) 1 else it.jerseyNumber + 1) }
                            },
                            modifier = Modifier.testTag("number_plus")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Aumentar número", tint = Color.White)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        PlayerPosition.entries.forEach { pos ->
                            FilterChip(
                                shape = ChipShape,
                                selected = profile.position == pos,
                                onClick = { onUpdateProfile { it.copy(position = pos) } },
                                label = { Text(pos.code, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = TurfBright,
                                    selectedLabelColor = Color(0xFF042208)
                                ),
                                modifier = Modifier.testTag("pos_${pos.code.lowercase()}")
                            )
                        }
                    }
                }

                // Skin Tone Swatches
                SwatchRow(
                    label = stringResource(R.string.label_skin_tone),
                    colors = AppearancePresets.skinTones.map { Color(it.first, it.second, it.third) },
                    selectedIndex = profile.skinToneIdx,
                    tagPrefix = "skin",
                    onSelect = { idx -> onUpdateProfile { it.copy(skinToneIdx = idx) } }
                )

                // Hair Color Swatches
                SwatchRow(
                    label = stringResource(R.string.label_hair_color),
                    colors = AppearancePresets.hairColors.map { Color(it.first, it.second, it.third) },
                    selectedIndex = profile.hairColorIdx,
                    tagPrefix = "hair_col",
                    onSelect = { idx -> onUpdateProfile { it.copy(hairColorIdx = idx) } }
                )

                // Hair Style Chips
                Text(stringResource(R.string.label_hair_style), style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB8DAFA)))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppearancePresets.hairStyleVolumes.forEachIndexed { idx, (_, styleName) ->
                        FilterChip(
                            shape = ChipShape,
                            selected = profile.hairStyleIdx == idx,
                            onClick = { onUpdateProfile { it.copy(hairStyleIdx = idx) } },
                            label = { Text(styleName, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BroadcastBlueBright,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("hair_style_$idx")
                        )
                    }
                }

                // Boot / Cleats Color Swatches
                SwatchRow(
                    label = stringResource(R.string.label_boot_color),
                    colors = AppearancePresets.bootColors.map { Color(it.first, it.second, it.third) },
                    selectedIndex = profile.bootColorIdx,
                    tagPrefix = "boot",
                    onSelect = { idx -> onUpdateProfile { it.copy(bootColorIdx = idx) } }
                )

                // Home Kit Palette
                Text(stringResource(R.string.label_home_kit), style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB8DAFA)))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppearancePresets.homeKits.forEachIndexed { idx, kit ->
                        FilterChip(
                            shape = ChipShape,
                            selected = profile.homeKitIdx == idx,
                            onClick = { onUpdateProfile { it.copy(homeKitIdx = idx) } },
                            label = { Text(kit.name, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = StaminaGold,
                                selectedLabelColor = Color(0xFF211300)
                            ),
                            modifier = Modifier.testTag("home_kit_$idx")
                        )
                    }
                }
            }

            Button(
                shape = CardShape,
                onClick = onBack,
                colors = ButtonDefaults.buttonColors(containerColor = TurfBright, contentColor = Color(0xFF042208)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_customize_button")
            ) {
                Icon(Icons.Filled.Check, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.btn_save), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold))
            }
        }
    }
}

@Composable
private fun SwatchRow(
    label: String,
    colors: List<Color>,
    selectedIndex: Int,
    tagPrefix: String,
    onSelect: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB8DAFA)))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            colors.forEachIndexed { idx, color ->
                val selected = idx == selectedIndex
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(color)
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) TurfBright else Color.White.copy(alpha = 0.6f),
                            shape = CircleShape
                        )
                        .clickable { onSelect(idx) }
                        .testTag("${tagPrefix}_$idx")
                ) {
                    if (selected) {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = null,
                            tint = if (color.red + color.green + color.blue > 1.8f) Color.Black else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * RPG Player Evolution Screen:
 * Spend Skill Points earned from matches & training to upgrade Pace, Shooting, Dribbling, Passing, and Stamina.
 */
@Composable
fun PlayerEvolutionScreen(
    profile: PlayerProfile,
    onUpgradeAttribute: (PlayerAttribute) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0x99060E1A))
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 18.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .clip(PanelShape)
                .background(Brush.verticalGradient(listOf(BroadcastBlueMid.copy(alpha = 0.95f), BroadcastBlueDark.copy(alpha = 0.97f))))
                .border(1.5.dp, BroadcastCyanBorder.copy(alpha = 0.7f), PanelShape)
                .padding(14.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("evolution_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = Color.White)
                    }
                    Icon(Icons.Filled.TrendingUp, contentDescription = null, tint = TurfBright, modifier = Modifier.size(26.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.evolution_title),
                        style = MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp, color = Color.White)
                    )
                }

                Box(
                    modifier = Modifier
                        .clip(CardShape)
                        .background(if (profile.skillPoints > 0) StaminaGold else Color(0x660A192D))
                        .border(1.2.dp, StaminaGold, CardShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = "${stringResource(R.string.label_points_available)}: ${profile.skillPoints}",
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = if (profile.skillPoints > 0) Color(0xFF1F1200) else Color(0xFFB5DCFF)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                // Left Career Summary Card
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .weight(0.36f)
                        .fillMaxHeight()
                        .clip(CardShape)
                        .background(Color(0x88081628))
                        .border(1.dp, BroadcastCyanBorder.copy(alpha = 0.4f), CardShape)
                        .padding(12.dp)
                ) {
                    ChibiPortraitAvatar(
                        profile = profile,
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .border(2.2.dp, TurfBright, CircleShape)
                    )
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.titleLarge.copy(color = Color.White)
                    )
                    Text(
                        text = "OVR ${profile.overallRating}",
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 36.sp, lineHeight = 36.sp, color = StaminaGold)
                    )
                    Text(
                        text = "NÍVEL ${profile.level}  •  XP ${profile.xp}/${profile.xpForNextLevel}",
                        style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB8DAFA))
                    )
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        MiniCareerStat("GOLS", "${profile.careerGoals}")
                        MiniCareerStat("JOGOS", "${profile.matchesPlayed}")
                        MiniCareerStat("TROFÉUS", "${profile.trophiesWon}")
                    }
                }

                // Right 5 Upgradable Attribute Bars
                Column(
                    verticalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .weight(0.64f)
                        .fillMaxHeight()
                ) {
                    AttributeRow(
                        label = stringResource(R.string.attr_pace),
                        rating = profile.paceRating,
                        level = profile.paceLevel,
                        canUpgrade = profile.skillPoints > 0 && profile.paceLevel < 20,
                        tag = "upgrade_pace",
                        onUpgrade = { onUpgradeAttribute(PlayerAttribute.PACE) }
                    )
                    AttributeRow(
                        label = stringResource(R.string.attr_shooting),
                        rating = profile.shootingRating,
                        level = profile.shootingLevel,
                        canUpgrade = profile.skillPoints > 0 && profile.shootingLevel < 20,
                        tag = "upgrade_shooting",
                        onUpgrade = { onUpgradeAttribute(PlayerAttribute.SHOOTING) }
                    )
                    AttributeRow(
                        label = stringResource(R.string.attr_dribbling),
                        rating = profile.dribblingRating,
                        level = profile.dribblingLevel,
                        canUpgrade = profile.skillPoints > 0 && profile.dribblingLevel < 20,
                        tag = "upgrade_dribbling",
                        onUpgrade = { onUpgradeAttribute(PlayerAttribute.DRIBBLING) }
                    )
                    AttributeRow(
                        label = stringResource(R.string.attr_passing),
                        rating = profile.passingRating,
                        level = profile.passingLevel,
                        canUpgrade = profile.skillPoints > 0 && profile.passingLevel < 20,
                        tag = "upgrade_passing",
                        onUpgrade = { onUpgradeAttribute(PlayerAttribute.PASSING) }
                    )
                    AttributeRow(
                        label = stringResource(R.string.attr_stamina),
                        rating = profile.staminaRating,
                        level = profile.staminaLevel,
                        canUpgrade = profile.skillPoints > 0 && profile.staminaLevel < 20,
                        tag = "upgrade_stamina",
                        onUpgrade = { onUpgradeAttribute(PlayerAttribute.STAMINA) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniCareerStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, color = Color.White))
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, color = Color(0xFFA9D0F5)))
    }
}

@Composable
private fun AttributeRow(
    label: String,
    rating: Int,
    level: Int,
    canUpgrade: Boolean,
    tag: String,
    onUpgrade: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(Color(0x7709182B))
            .padding(horizontal = 12.dp, vertical = 2.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp, color = Color.White),
            modifier = Modifier.width(96.dp)
        )
        Text(
            text = "$rating",
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, color = StaminaGold),
            modifier = Modifier.width(34.dp)
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(Color(0xFF06111F))
        ) {
            val fraction = ((rating - 50f) / 49f).coerceIn(0.1f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .height(10.dp)
                    .background(Brush.horizontalGradient(listOf(StaminaAmber, TurfBright)))
            )
        }
        Text(
            text = "Nv $level",
            style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFB8DAFA)),
            modifier = Modifier.width(36.dp)
        )
        IconButton(
            onClick = onUpgrade,
            enabled = canUpgrade,
            modifier = Modifier
                .testTag(tag)
                .size(42.dp)
                .background(if (canUpgrade) TurfBright else Color(0x33FFFFFF), CircleShape)
        ) {
            Icon(
                Icons.Filled.Add,
                contentDescription = "Evoluir $label",
                tint = if (canUpgrade) Color(0xFF042208) else Color.White.copy(alpha = 0.4f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
