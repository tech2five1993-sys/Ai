package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.WavingHand
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.avatar.AvatarSnapshot
import com.example.core.AvatarState
import com.example.core.HomeCharacterStyle
import com.example.ui.components.GlowStatusChip
import com.example.ui.components.YasminGlowCard
import com.example.ui.components.YasminLiveAvatarCanvas
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.MidnightVelvet
import com.example.ui.theme.MistLavender
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel

/**
 * Dedicated Character Selection Studio inside Settings -> Look & Feel -> Home Character.
 * Displays an interactive live animated stage + horizontal carousel of all 6 original characters,
 * each rendered live with blinking, breathing, smiling, and real-time voice lip-sync preview.
 */
@Composable
fun CharacterSelectionSubPanel(viewModel: YasminViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val liveSnapshot by viewModel.avatarSnapshot.collectAsStateWithLifecycle()

    var previewCharacter by remember(settings.homeCharacter) { mutableStateOf(settings.homeCharacter) }
    var previewEmotion by remember { mutableStateOf(AvatarState.GREETING) }
    var savedBanner by remember { mutableStateOf<String?>(null) }

    val effectiveSnapshot = remember(liveSnapshot, previewEmotion) {
        if (liveSnapshot.state == AvatarState.SPEAKING) {
            liveSnapshot
        } else {
            liveSnapshot.copy(state = previewEmotion)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Live Interactive Full Preview Stage
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = previewCharacter.label,
                        style = MaterialTheme.typography.titleLarge,
                        color = StarlightWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = previewCharacter.outfitTitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = PlasmaOrchid
                    )
                }
                GlowStatusChip(
                    text = if (previewCharacter == settings.homeCharacter) "ACTIVE" else "PREVIEW",
                    color = if (previewCharacter == settings.homeCharacter) EmeraldOnline else TelemetryCyan
                )
            }

            Spacer(Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .border(1.2.dp, GlowingBorderColor.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
                    .background(MidnightVelvet)
            ) {
                YasminLiveAvatarCanvas(
                    snapshot = effectiveSnapshot,
                    settings = settings,
                    characterStyleOverride = previewCharacter,
                    onAvatarTapped = {
                        previewEmotion = AvatarState.GREETING
                        viewModel.triggerGreetingWave()
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Live Viseme / Emotion chip
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = ObsidianVoid.copy(alpha = 0.74f)
                ) {
                    val visemeLabel = if (effectiveSnapshot.state == AvatarState.SPEAKING) {
                        "Lip-Sync: ${effectiveSnapshot.visemeFrame.viseme.code}"
                    } else {
                        "Expression: ${effectiveSnapshot.state.displayLabel}"
                    }
                    Text(
                        text = "${previewCharacter.subtitle} · $visemeLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = StarlightWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Quick Emotion & Real Voice Lip-Sync Test Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    AvatarState.GREETING to "Greet",
                    AvatarState.HAPPY to "Smile",
                    AvatarState.LISTENING to "Listen",
                    AvatarState.THINKING to "Think"
                ).forEach { (st, label) ->
                    FilterChip(
                        selected = previewEmotion == st && liveSnapshot.state != AvatarState.SPEAKING,
                        onClick = { previewEmotion = st },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.previewVoice() },
                    modifier = Modifier.weight(1f).testTag("character_preview_speak_btn")
                ) {
                    Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Test Lip-Sync")
                }
                OutlinedButton(
                    onClick = {
                        previewEmotion = AvatarState.GREETING
                        viewModel.triggerGreetingWave()
                    },
                    modifier = Modifier.weight(1f).testTag("character_preview_wave_btn")
                ) {
                    Icon(Icons.Filled.WavingHand, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Wave Hello")
                }
            }
        }

        // 2. Horizontal Character Carousel (All 6 Original Animated Characters)
        Text(
            text = "CHOOSE CHARACTER STYLE (${HomeCharacterStyle.entries.size} LIVE AVATARS)",
            style = MaterialTheme.typography.labelMedium,
            color = TelemetryCyan,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 6.dp)
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(HomeCharacterStyle.entries, key = { it.name }) { style ->
                val isSelected = style == settings.homeCharacter
                val isPreviewing = style == previewCharacter
                val cardSnapshot = remember(isSelected) {
                    AvatarSnapshot(state = if (isSelected) AvatarState.HAPPY else AvatarState.IDLE)
                }

                Surface(
                    modifier = Modifier
                        .width(172.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .border(
                            width = if (isSelected || isPreviewing) 2.dp else 1.dp,
                            color = when {
                                isSelected -> EmeraldOnline
                                isPreviewing -> ElectricViolet
                                else -> GlowingBorderColor.copy(alpha = 0.45f)
                            },
                            shape = RoundedCornerShape(24.dp)
                        )
                        .clickable {
                            previewCharacter = style
                            savedBanner = null
                        }
                        .testTag("character_card_${style.jsKey}"),
                    shape = RoundedCornerShape(24.dp),
                    color = if (isPreviewing) DeepRoyalContainer.copy(alpha = 0.85f) else AmethystSurface
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(164.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(MidnightVelvet)
                        ) {
                            YasminLiveAvatarCanvas(
                                snapshot = cardSnapshot,
                                settings = settings,
                                characterStyleOverride = style,
                                isPreviewCard = true,
                                modifier = Modifier.fillMaxSize()
                            )

                            // Bottom soft fade
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(34.dp)
                                    .align(Alignment.BottomCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, ObsidianVoid.copy(alpha = 0.72f))
                                        )
                                    )
                            )

                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(EmeraldOnline),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "Selected character",
                                        tint = ObsidianVoid,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = style.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = StarlightWhite,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = style.outfitTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = PlasmaOrchid,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = style.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MistLavender,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 3. Save Selected Character & Restore Default Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    viewModel.updateSettings { it.copy(homeCharacter = previewCharacter) }
                    savedBanner = "${previewCharacter.label} saved as your permanent Home Character!"
                    viewModel.triggerGreetingWave()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                modifier = Modifier.weight(1.4f).testTag("character_save_btn")
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (previewCharacter == settings.homeCharacter) "Selected"
                    else "Select & Save"
                )
            }

            OutlinedButton(
                onClick = {
                    previewCharacter = HomeCharacterStyle.HEADPHONES_GIRL
                    viewModel.updateSettings {
                        it.copy(
                            homeCharacter = HomeCharacterStyle.HEADPHONES_GIRL,
                            characterSizeScale = 1.0f,
                            characterPosition = com.example.core.CharacterPosition.CENTER
                        )
                    }
                    savedBanner = "Default character restored (Headphones Girl)."
                },
                modifier = Modifier.weight(1f).testTag("character_restore_default_btn")
            ) {
                Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Default")
            }
        }

        if (savedBanner != null) {
            Text(
                text = savedBanner.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = EmeraldOnline,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }
    }
}
