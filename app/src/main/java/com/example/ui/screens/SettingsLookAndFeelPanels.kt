package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppThemeMode
import com.example.core.AvatarState
import com.example.core.HomeCharacterStyle
import com.example.core.OrbStyle
import com.example.ui.components.AnimatedOrbStyleCanvas
import com.example.ui.components.YasminGlowCard
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.MidnightVelvet
import com.example.ui.theme.MistLavender
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel

/**
 * Look & feel sub-screen matching screenshots 014156, 014206, 014210, 014235, 014239:
 * - Theme selector
 * - Orb style (opens 13-orb live preview studio)
 * - Home character (opens 3D character style selector)
 * - Reduce motion switch
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LookAndFeelSubPanel(
    viewModel: YasminViewModel,
    onOpenOrbStudio: () -> Unit,
    onOpen3DForge: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var showHomeCharacterDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Palette, contentDescription = null, tint = PlasmaOrchid)
                Spacer(Modifier.width(8.dp))
                Text("Theme", style = MaterialTheme.typography.titleMedium, color = StarlightWhite, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AppThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.themeMode == mode,
                        onClick = { viewModel.updateSettings { it.copy(themeMode = mode) } },
                        label = { Text(mode.label) }
                    )
                }
            }
        }

        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            SettingsActionTile(
                title = "Orb style",
                subtitle = "${settings.orbStyle.label} (13 animated styles)",
                icon = Icons.Filled.AutoAwesome,
                onClick = onOpenOrbStudio,
                testTag = "open_orb_style_studio"
            )
            Spacer(Modifier.height(10.dp))
            SettingsActionTile(
                title = "Home character",
                subtitle = "${settings.homeCharacter.label} — ${settings.homeCharacter.subtitle}",
                icon = Icons.Filled.Face,
                onClick = { showHomeCharacterDialog = true },
                testTag = "open_home_character_modal"
            )
            Spacer(Modifier.height(10.dp))
            SettingsActionTile(
                title = "3D Forge Studio",
                subtitle = "Orbit, test lighting & expressions in 3D",
                icon = Icons.Filled.ViewInAr,
                onClick = onOpen3DForge,
                testTag = "look_feel_open_forge"
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Reduce motion", style = MaterialTheme.typography.titleSmall, color = StarlightWhite)
                    Text("Gentler orb and ring animations", style = MaterialTheme.typography.bodySmall, color = MistLavender)
                }
                Switch(
                    checked = settings.reduceMotion,
                    onCheckedChange = { reduced -> viewModel.updateSettings { it.copy(reduceMotion = reduced) } },
                    modifier = Modifier.testTag("reduce_motion_switch")
                )
            }
        }
    }

    if (showHomeCharacterDialog) {
        HomeCharacterModal(
            current = settings.homeCharacter,
            onSelect = { style ->
                viewModel.updateSettings { it.copy(homeCharacter = style) }
                showHomeCharacterDialog = false
            },
            onDismiss = { showHomeCharacterDialog = false }
        )
    }
}

/**
 * Full Orb Style picker screen with live Idle / Listening / Speaking preview
 * and a 2-column grid of all 13 procedural animated orbs!
 */
@Composable
fun OrbStyleStudioSubPanel(viewModel: YasminViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var previewState by remember { mutableStateOf(AvatarState.IDLE) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Large Live Preview Card
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                AnimatedOrbStyleCanvas(
                    style = settings.orbStyle,
                    state = previewState,
                    audioLevel = if (previewState == AvatarState.SPEAKING) 0.72f else if (previewState == AvatarState.LISTENING) 0.45f else 0.1f,
                    reduceMotion = settings.reduceMotion,
                    size = 160.dp
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = settings.orbStyle.label,
                    style = MaterialTheme.typography.titleLarge,
                    color = StarlightWhite,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        AvatarState.IDLE to "Idle",
                        AvatarState.LISTENING to "Listening",
                        AvatarState.SPEAKING to "Speaking"
                    ).forEach { (st, label) ->
                        FilterChip(
                            selected = previewState == st,
                            onClick = { previewState = st },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }

        // 2-Column Grid of all 13 Orb Styles
        val pairs = OrbStyle.entries.chunked(2)
        pairs.forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowItems.forEach { style ->
                    val selected = settings.orbStyle == style
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) ElectricViolet else GlowingBorderColor.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(22.dp)
                            )
                            .clickable {
                                viewModel.updateSettings { it.copy(orbStyle = style) }
                            }
                            .testTag("orb_style_${style.name.lowercase()}"),
                        shape = RoundedCornerShape(22.dp),
                        color = if (selected) DeepRoyalContainer.copy(alpha = 0.75f) else AmethystSurface
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AnimatedOrbStyleCanvas(
                                style = style,
                                state = previewState,
                                audioLevel = if (previewState == AvatarState.SPEAKING) 0.55f else 0.15f,
                                reduceMotion = settings.reduceMotion,
                                size = 76.dp
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = style.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = StarlightWhite,
                                    fontWeight = FontWeight.Medium
                                )
                                if (selected) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = ElectricViolet,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                if (rowItems.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun HomeCharacterModal(
    current: HomeCharacterStyle,
    onSelect: (HomeCharacterStyle) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .border(1.dp, GlowingBorderColor, RoundedCornerShape(28.dp)),
            shape = RoundedCornerShape(28.dp),
            color = MidnightVelvet
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    "Home character (3D Model)",
                    style = MaterialTheme.typography.headlineSmall,
                    color = StarlightWhite,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Choose YASMIN's live 3D outfit & vibe shown on Home and Live Talk.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MistLavender
                )

                HomeCharacterStyle.entries.forEach { style ->
                    val selected = style == current
                    val swatchColor = when (style) {
                        HomeCharacterStyle.CYBER_YASMIN -> ElectricViolet
                        HomeCharacterStyle.DANCE_GOLD -> Color(0xFFFBBF24)
                        HomeCharacterStyle.CASUAL_HEADPHONES -> TelemetryCyan
                        HomeCharacterStyle.BRIDAL_ROYAL -> Color(0xFFFB7185)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) DeepRoyalContainer else AmethystSurface)
                            .border(
                                1.2.dp,
                                if (selected) ElectricViolet else GlowingBorderColor.copy(alpha = 0.4f),
                                RoundedCornerShape(18.dp)
                            )
                            .clickable { onSelect(style) }
                            .padding(14.dp)
                            .testTag("home_character_${style.jsKey}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(swatchColor.copy(alpha = 0.25f))
                                .border(1.5.dp, swatchColor, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Face, contentDescription = null, tint = swatchColor)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(style.label, style = MaterialTheme.typography.titleSmall, color = StarlightWhite, fontWeight = FontWeight.SemiBold)
                            Text(style.subtitle, style = MaterialTheme.typography.bodySmall, color = MistLavender)
                        }
                        if (selected) {
                            Icon(Icons.Filled.Check, contentDescription = "Selected", tint = ElectricViolet)
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = PlasmaOrchid)
                    }
                }
            }
        }
    }
}
