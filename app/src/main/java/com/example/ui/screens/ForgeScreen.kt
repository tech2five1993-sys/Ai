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
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.core.AvatarState
import com.example.core.HomeCharacterStyle
import com.example.ui.components.GlassCard
import com.example.ui.components.GlowStatusChip
import com.example.ui.components.Yasmin3DAvatarView
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.MidnightVelvet
import com.example.ui.theme.MistLavender
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StarlightWhite
import com.example.viewmodel.YasminViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ForgeScreen(
    viewModel: YasminViewModel,
    onBack: (() -> Unit)? = null
) {
    val avatarSnapshot by viewModel.avatarSnapshot.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var lightingPreset by remember { mutableStateOf("cyber") }
    var resetCounter by remember { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .padding(bottom = 86.dp),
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
                        text = "${settings.assistantName} 3D Forge",
                        style = MaterialTheme.typography.titleLarge,
                        color = StarlightWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Drag to orbit · Tap to greet · Live lip-sync",
                        style = MaterialTheme.typography.bodySmall,
                        color = MistLavender
                    )
                }
            }
            GlowStatusChip(
                text = if (avatarSnapshot.isWebGlReady) "3D Live" else "Loading...",
                color = EmeraldOnline
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .clip(RoundedCornerShape(28.dp))
                .border(1.2.dp, GlowingBorderColor, RoundedCornerShape(28.dp))
                .background(MidnightVelvet)
        ) {
            Yasmin3DAvatarView(
                avatarState = avatarSnapshot.state,
                lipSyncLevel = avatarSnapshot.lipSyncLevel,
                characterStyle = settings.homeCharacter,
                compactMode = false,
                lightingPreset = lightingPreset,
                resetCameraTrigger = resetCounter,
                onReadyChanged = { viewModel.markForgeWebGlReady(it) },
                onAvatarTapped = { viewModel.previewVoice() },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Character Style Selector
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("3D Character Style", style = MaterialTheme.typography.titleSmall, color = StarlightWhite, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HomeCharacterStyle.entries.forEach { style ->
                    FilterChip(
                        selected = settings.homeCharacter == style,
                        onClick = { viewModel.updateSettings { it.copy(homeCharacter = style) } },
                        label = { Text(style.label) }
                    )
                }
            }
        }

        // Controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = { viewModel.previewVoice() },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                modifier = Modifier.weight(1f).testTag("forge_test_speak_btn")
            ) {
                Icon(Icons.Filled.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Test Lip-Sync")
            }
            OutlinedButton(
                onClick = { resetCounter++ },
                modifier = Modifier.weight(1f).testTag("forge_reset_camera_btn")
            ) {
                Icon(Icons.Filled.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text("Reset View")
            }
        }

        // Lighting & Expressions
        GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text("Lighting & Expressions", style = MaterialTheme.typography.titleSmall, color = StarlightWhite, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("cyber" to "Cyber Glow", "studio" to "Studio Light", "neon" to "Neon Rim").forEach { (key, label) ->
                    FilterChip(
                        selected = lightingPreset == key,
                        onClick = { lightingPreset = key },
                        label = { Text(label) }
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
                        onClick = { viewModel.setAvatarState(st) },
                        label = { Text(st.displayLabel) }
                    )
                }
            }
        }
    }
}
