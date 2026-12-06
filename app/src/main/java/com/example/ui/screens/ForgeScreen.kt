package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.WavingHand
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AvatarBackgroundStyle
import com.example.core.AvatarState
import com.example.core.HomeCharacterStyle
import com.example.core.HomeVisualMode
import com.example.ui.components.GlassCard
import com.example.ui.components.GlowStatusChip
import com.example.ui.components.YasminLiveAvatarCanvas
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ForgeScreen(
    viewModel: YasminViewModel,
    onBack: (() -> Unit)? = null
) {
    val avatarSnapshot by viewModel.avatarSnapshot.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .padding(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("forge_back_btn")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = StarlightWhite)
                    }
                }
                Column {
                    Text(
                        text = "${settings.assistantName} Avatar Studio",
                        style = MaterialTheme.typography.titleLarge,
                        color = StarlightWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "60 FPS Live Companion · Real-Time Lip-Sync",
                        style = MaterialTheme.typography.bodySmall,
                        color = MistLavender
                    )
                }
            }
            GlowStatusChip(
                text = "Viseme: ${avatarSnapshot.visemeFrame.viseme.code}",
                color = if (avatarSnapshot.state == AvatarState.SPEAKING) PlasmaOrchid else EmeraldOnline
            )
        }

        // Full Live Interactive Avatar Stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(355.dp)
                .clip(RoundedCornerShape(28.dp))
                .border(1.2.dp, GlowingBorderColor, RoundedCornerShape(28.dp))
                .background(MidnightVelvet)
        ) {
            YasminLiveAvatarCanvas(
                snapshot = avatarSnapshot,
                settings = settings,
                onAvatarTapped = { viewModel.triggerGreetingWave() },
                modifier = Modifier.fillMaxSize()
            )

            Surface(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp),
                shape = RoundedCornerShape(999.dp),
                color = ObsidianVoid.copy(alpha = 0.72f)
            ) {
                Text(
                    text = "${settings.homeCharacter.label} · ${avatarSnapshot.state.displayLabel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = StarlightWhite,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        // Quick Interactive Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { viewModel.previewVoice() },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                modifier = Modifier
                    .weight(1f)
                    .testTag("forge_test_speak_btn")
            ) {
                Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Test Lip-Sync")
            }
            OutlinedButton(
                onClick = { viewModel.triggerGreetingWave() },
                modifier = Modifier
                    .weight(1f)
                    .testTag("forge_wave_hello_btn")
            ) {
                Icon(Icons.Filled.WavingHand, contentDescription = null, tint = TelemetryCyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Wave Hello", color = StarlightWhite)
            }
        }

        // 6 Character Styles Selector
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Live Character Style",
                style = MaterialTheme.typography.titleSmall,
                color = StarlightWhite,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = settings.homeCharacter.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MistLavender
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HomeCharacterStyle.entries.forEach { style ->
                    FilterChip(
                        selected = settings.homeCharacter == style,
                        onClick = { viewModel.updateSettings { it.copy(homeCharacter = style) } },
                        label = { Text(style.label) },
                        modifier = Modifier.testTag("forge_style_${style.jsKey}")
                    )
                }
            }
        }

        // Home Visual Mode Selector
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Home Screen Visual Mode",
                style = MaterialTheme.typography.titleSmall,
                color = StarlightWhite,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HomeVisualMode.entries.forEach { mode ->
                    FilterChip(
                        selected = settings.homeVisualMode == mode,
                        onClick = { viewModel.updateSettings { it.copy(homeVisualMode = mode) } },
                        label = { Text(mode.label) }
                    )
                }
            }
        }

        // Studio Background & Real-Time Expressions
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Background & Facial Expressions",
                style = MaterialTheme.typography.titleSmall,
                color = StarlightWhite,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AvatarBackgroundStyle.entries.forEach { bg ->
                    FilterChip(
                        selected = settings.avatarBackground == bg,
                        onClick = { viewModel.updateSettings { it.copy(avatarBackground = bg) } },
                        label = { Text(bg.label) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AvatarState.entries.forEach { st ->
                    FilterChip(
                        selected = avatarSnapshot.state == st,
                        onClick = {
                            if (st == AvatarState.GREETING) {
                                viewModel.triggerGreetingWave()
                            } else {
                                viewModel.setAvatarState(st)
                            }
                        },
                        label = { Text(st.displayLabel) }
                    )
                }
            }
        }
    }
}
