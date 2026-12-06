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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.WavingHand
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AppThemeMode
import com.example.core.AvatarBackgroundStyle
import com.example.core.AvatarState
import com.example.core.CharacterPosition
import com.example.core.HomeVisualMode
import com.example.core.LipSyncQuality
import com.example.core.OrbStyle
import com.example.ui.components.AnimatedOrbStyleCanvas
import com.example.ui.components.YasminGlowCard
import com.example.ui.components.YasminLiveAvatarCanvas
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.MidnightVelvet
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeumorphicOnAccentWhite
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel

/**
 * Comprehensive Phase 8 Look & Feel, Character Behavior, and Voice Lip-Sync Settings panel.
 * Every toggle, slider, and selector persists cleanly in DataStore and drives live avatar rendering.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LookAndFeelSubPanel(
    viewModel: YasminViewModel,
    onOpenOrbStudio: () -> Unit,
    onOpenCharacterStudio: () -> Unit,
    onOpen3DForge: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val avatarSnapshot by viewModel.avatarSnapshot.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // LIVE PREVIEW STAGE: Every Look & Feel change updates immediately right here!
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(MidnightVelvet)
                    .border(1.dp, GlowingBorderColor.copy(alpha = 0.65f), RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                when (settings.homeVisualMode) {
                    HomeVisualMode.CHARACTER -> {
                        YasminLiveAvatarCanvas(
                            snapshot = avatarSnapshot,
                            settings = settings,
                            onAvatarTapped = { viewModel.triggerGreetingWave() },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    HomeVisualMode.ORB -> {
                        AnimatedOrbStyleCanvas(
                            style = settings.orbStyle,
                            state = avatarSnapshot.state,
                            audioLevel = voiceState.audioLevel,
                            reduceMotion = settings.reduceMotion,
                            size = 152.dp
                        )
                    }
                    HomeVisualMode.COMBINED -> {
                        YasminLiveAvatarCanvas(
                            snapshot = avatarSnapshot,
                            settings = settings,
                            onAvatarTapped = { viewModel.triggerGreetingWave() },
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(ObsidianVoid.copy(alpha = 0.72f))
                                .border(1.dp, GlowingBorderColor, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedOrbStyleCanvas(
                                style = settings.orbStyle,
                                state = avatarSnapshot.state,
                                audioLevel = voiceState.audioLevel,
                                reduceMotion = settings.reduceMotion,
                                size = 48.dp
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { viewModel.previewVoice() },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricViolet,
                        contentColor = NeumorphicOnAccentWhite
                    ),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f).testTag("look_feel_test_lipsync")
                ) {
                    Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Test Lip-Sync")
                }
                OutlinedButton(
                    onClick = { viewModel.triggerGreetingWave() },
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f).testTag("look_feel_test_wave")
                ) {
                    Icon(Icons.Filled.WavingHand, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Wave Hello", color = StarlightWhite)
                }
            }
        }

        // 1. LOOK & FEEL: Visual Mode, Character Picker, Size, Position, Background & Theme
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Palette, contentDescription = null, tint = PlasmaOrchid)
                Spacer(Modifier.width(8.dp))
                Text("Look & Feel", style = MaterialTheme.typography.titleMedium, color = StarlightWhite, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))

            // Orb and Character Visual Mode (Phase 5)
            Text("Orb & Character Mode", style = MaterialTheme.typography.labelMedium, color = TelemetryCyan)
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HomeVisualMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.homeVisualMode == mode,
                        onClick = { viewModel.updateSettings { it.copy(homeVisualMode = mode) } },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("visual_mode_${mode.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            SettingsActionTile(
                title = "Home Character",
                subtitle = "${settings.homeCharacter.label} — ${settings.homeCharacter.outfitTitle}",
                icon = Icons.Filled.Face,
                badgeText = "6 Styles",
                badgeColor = EmeraldOnline,
                onClick = onOpenCharacterStudio,
                testTag = "open_home_character_studio"
            )
            Spacer(Modifier.height(10.dp))
            SettingsActionTile(
                title = "Orb Style",
                subtitle = "${settings.orbStyle.label} (13 animated plasma styles)",
                icon = Icons.Filled.AutoAwesome,
                onClick = onOpenOrbStudio,
                testTag = "open_orb_style_studio"
            )
            Spacer(Modifier.height(10.dp))
            SettingsActionTile(
                title = "Avatar Studio (Forge)",
                subtitle = "Full-screen avatar expressions & live lip-sync test",
                icon = Icons.Filled.ViewInAr,
                onClick = onOpen3DForge,
                testTag = "look_feel_open_forge"
            )

            Spacer(Modifier.height(12.dp))
            AvatarToggleRow(
                title = "Character Animation",
                subtitle = "Enable smooth real-time skeletal & facial animation",
                checked = settings.characterAnimationEnabled,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(characterAnimationEnabled = v) } },
                testTag = "toggle_character_animation"
            )

            Spacer(Modifier.height(10.dp))
            Text(
                "Character Size: ${(settings.characterSizeScale * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = TelemetryCyan
            )
            Slider(
                value = settings.characterSizeScale,
                onValueChange = { s -> viewModel.updateSettings { it.copy(characterSizeScale = s) } },
                valueRange = 0.75f..1.25f,
                modifier = Modifier.testTag("slider_character_size")
            )

            Text("Character Position", style = MaterialTheme.typography.labelMedium, color = TelemetryCyan)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CharacterPosition.entries.forEach { pos ->
                    FilterChip(
                        selected = settings.characterPosition == pos,
                        onClick = { viewModel.updateSettings { it.copy(characterPosition = pos) } },
                        label = { Text(pos.label) },
                        modifier = Modifier.testTag("char_pos_${pos.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("Background", style = MaterialTheme.typography.labelMedium, color = TelemetryCyan)
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AvatarBackgroundStyle.entries.forEach { bg ->
                    FilterChip(
                        selected = settings.avatarBackground == bg,
                        onClick = { viewModel.updateSettings { it.copy(avatarBackground = bg) } },
                        label = { Text(bg.label) },
                        modifier = Modifier.testTag("avatar_bg_${bg.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("App Theme", style = MaterialTheme.typography.labelMedium, color = TelemetryCyan)
            Spacer(Modifier.height(6.dp))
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

            Spacer(Modifier.height(8.dp))
            AvatarToggleRow(
                title = "Reduce Motion",
                subtitle = "Gentler background particles & orb transitions",
                checked = settings.reduceMotion,
                onCheckedChange = { reduced -> viewModel.updateSettings { it.copy(reduceMotion = reduced) } },
                testTag = "reduce_motion_switch"
            )
        }

        // 2. CHARACTER BEHAVIOR (Phase 8)
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.SentimentSatisfiedAlt, contentDescription = null, tint = EmeraldOnline)
                Spacer(Modifier.width(8.dp))
                Text("Character Behavior", style = MaterialTheme.typography.titleMedium, color = StarlightWhite, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))

            AvatarToggleRow(
                title = "Automatic Greeting",
                subtitle = "Smile and wave hello when you open YASMIN",
                checked = settings.autoGreetingEnabled,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoGreetingEnabled = v) } },
                testTag = "toggle_auto_greeting"
            )
            AvatarToggleRow(
                title = "Eye Contact",
                subtitle = "Keep natural eye focus toward you during conversation",
                checked = settings.eyeContactEnabled,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(eyeContactEnabled = v) } },
                testTag = "toggle_eye_contact"
            )
            AvatarToggleRow(
                title = "Natural Blinking",
                subtitle = "Organic randomized blinking & smooth eyelids",
                checked = settings.naturalBlinkingEnabled,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(naturalBlinkingEnabled = v) } },
                testTag = "toggle_natural_blinking"
            )
            AvatarToggleRow(
                title = "Idle Animation",
                subtitle = "Gentle breathing, hair sway & relaxed micro-motion",
                checked = settings.idleAnimationEnabled,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(idleAnimationEnabled = v) } },
                testTag = "toggle_idle_animation"
            )
            AvatarToggleRow(
                title = "Speaking Gestures",
                subtitle = "Natural head & hand movement while speaking",
                checked = settings.speakingGesturesEnabled,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(speakingGesturesEnabled = v) } },
                testTag = "toggle_speaking_gestures"
            )
            AvatarToggleRow(
                title = "Facial Expressions",
                subtitle = "Real-time smile, listening, thinking & concerned expressions",
                checked = settings.facialExpressionsEnabled,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(facialExpressionsEnabled = v) } },
                testTag = "toggle_facial_expressions"
            )
        }

        // 3. VOICE SYNCHRONIZATION & LIP SYNC (Phase 8)
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = TelemetryCyan)
                Spacer(Modifier.width(8.dp))
                Text("Voice Synchronization & Lip Sync", style = MaterialTheme.typography.titleMedium, color = StarlightWhite, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))

            AvatarToggleRow(
                title = "Real-Time Lip Sync",
                subtitle = "Phoneme-to-viseme mouth movement (A, E, I, O, U, M, F, V, W)",
                checked = settings.lipSyncEnabled,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(lipSyncEnabled = v) } },
                testTag = "toggle_lip_sync"
            )
            AvatarToggleRow(
                title = "Audio Synchronization",
                subtitle = "Lock visemes to live TTS word callbacks & audio clock",
                checked = settings.audioSyncEnabled,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(audioSyncEnabled = v) } },
                testTag = "toggle_audio_sync"
            )
            AvatarToggleRow(
                title = "Speaking Animation",
                subtitle = "Synchronized jaw, eyebrows & head rhythm while speaking",
                checked = settings.speakingAnimationEnabled,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(speakingAnimationEnabled = v) } },
                testTag = "toggle_speaking_animation"
            )

            Spacer(Modifier.height(10.dp))
            Text("Lip Sync Quality", style = MaterialTheme.typography.labelMedium, color = TelemetryCyan)
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LipSyncQuality.entries.forEach { q ->
                    FilterChip(
                        selected = settings.lipSyncQuality == q,
                        onClick = { viewModel.updateSettings { it.copy(lipSyncQuality = q) } },
                        label = { Text(q.label) },
                        modifier = Modifier.testTag("lipsync_quality_${q.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                "Mouth Movement Sensitivity: ${(settings.mouthSensitivity * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = TelemetryCyan
            )
            Slider(
                value = settings.mouthSensitivity,
                onValueChange = { s -> viewModel.updateSettings { it.copy(mouthSensitivity = s) } },
                valueRange = 0.60f..1.50f,
                modifier = Modifier.testTag("slider_mouth_sensitivity")
            )
        }
    }
}

@Composable
private fun AvatarToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = StarlightWhite)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MistLavender)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

/**
 * Full Orb Style picker screen with live Idle / Listening / Speaking preview
 * and a 2-column grid of all 13 procedural animated orbs (preserved intact!).
 */
@Composable
fun OrbStyleStudioSubPanel(viewModel: YasminViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var previewState by remember { mutableStateOf(AvatarState.IDLE) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
