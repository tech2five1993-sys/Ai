package com.example.ui.screens

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.YasminLanguage
import com.example.ui.components.YasminGlowCard
import com.example.ui.components.YasminPlasmaOrb
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel

@Composable
fun VoiceAssistantScreen(
    viewModel: YasminViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val avatarSnapshot by viewModel.avatarSnapshot.collectAsStateWithLifecycle()
    val chatState by viewModel.chatState.collectAsStateWithLifecycle()
    val permissionStatus by viewModel.permissionStatus.collectAsStateWithLifecycle()

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissions()
        if (granted) {
            viewModel.startVoiceCapture(wakeWordOnly = false)
        } else {
            Toast.makeText(context, "Microphone permission is required for Voice AI.", Toast.LENGTH_SHORT).show()
        }
    }

    val wakeMicLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissions()
        if (granted) {
            viewModel.toggleWakeWordForeground(true)
        } else {
            Toast.makeText(context, "Microphone permission is required for wake-word listening.", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(settings.listenOnAppOpen, permissionStatus.micGranted) {
        if (settings.listenOnAppOpen && permissionStatus.micGranted && !voiceState.isListening && !voiceState.isSpeaking) {
            viewModel.startVoiceCapture(wakeWordOnly = false)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFFF6F9FF), ObsidianVoid, Color(0xFFE7EEF8))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header + Engine Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${settings.assistantName} Voice Studio",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "${settings.personality.label} · ${settings.activeProvider.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TelemetryCyan
                    )
                }
                Surface(
                    color = DeepRoyalContainer,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = if (settings.elevenLabsEnabled) "ElevenLabs" else "Android TTS",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricViolet,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Language Quick Selector (Auto / Hindi / English / Hinglish)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                YasminLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = settings.language == lang,
                        onClick = { viewModel.updateSettings { it.copy(language = lang) } },
                        modifier = Modifier.testTag("voice_lang_${lang.name.lowercase()}"),
                        label = { Text(lang.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricViolet,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Interactive Audio-Reactive Plasma Orb (tap for Listen / Barge-In Interrupt)
            YasminPlasmaOrb(
                avatarState = avatarSnapshot.state,
                audioLevel = voiceState.audioLevel,
                glowIntensity = settings.glowIntensity,
                size = 228.dp,
                modifier = Modifier.testTag("voice_main_orb"),
                onClick = {
                    when {
                        voiceState.isSpeaking -> {
                            // Barge-in interruption: stop speaking & start listening immediately
                            viewModel.stopSpeaking()
                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                        voiceState.isListening -> viewModel.stopVoiceCapture()
                        else -> micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = when {
                    chatState.isGenerating -> "${settings.assistantName} is thinking..."
                    voiceState.isSpeaking -> "Speaking — tap orb to interrupt"
                    voiceState.isListening -> voiceState.statusText
                    else -> voiceState.statusText
                },
                style = MaterialTheme.typography.titleMedium,
                color = if (voiceState.lastError != null) NeonRoseError else TelemetryCyan,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Primary Voice Controls Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (voiceState.isListening) {
                            viewModel.stopVoiceCapture()
                        } else {
                            micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("voice_toggle_listen_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (voiceState.isListening) EmeraldOnline else ElectricViolet
                    )
                ) {
                    Icon(
                        imageVector = if (voiceState.isListening) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (voiceState.isListening) "Stop Mic" else "Speak Now")
                }

                OutlinedButton(
                    onClick = { viewModel.stopSpeaking() },
                    enabled = voiceState.isSpeaking,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("voice_interrupt_button"),
                    border = BorderStroke(1.dp, NeonRoseError.copy(alpha = 0.65f))
                ) {
                    Icon(
                        imageVector = Icons.Default.StopCircle,
                        contentDescription = null,
                        tint = if (voiceState.isSpeaking) NeonRoseError else MistLavender,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Interrupt")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Live Transcript & Reply Card
            YasminGlowCard(
                modifier = Modifier.fillMaxWidth(),
                glowAlpha = 0.5f,
                containerColor = AmethystSurface.copy(alpha = 0.9f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = TelemetryCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Live Transcript", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(modifier = Modifier.height(8.dp))
                val heard = voiceState.partialTranscript.ifBlank { voiceState.lastFinalTranscript }
                Text(
                    text = if (heard.isBlank()) "Say something in Hindi, English, or Hinglish..." else "You: $heard",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (heard.isBlank()) MistLavender else StarlightWhite
                )
                if (chatState.streamingReply.isNotBlank() || chatState.lastVoiceReply.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "${settings.assistantName}: ${chatState.streamingReply.ifBlank { chatState.lastVoiceReply }}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TelemetryCyan
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Hands-Free & Wake Word Controls Card
            YasminGlowCard(
                modifier = Modifier.fillMaxWidth(),
                glowAlpha = 0.45f
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Continuous Conversation", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Automatically listen again after ${settings.assistantName} finishes speaking",
                            style = MaterialTheme.typography.bodySmall,
                            color = MistLavender
                        )
                    }
                    Switch(
                        checked = settings.continuousVoiceMode,
                        onCheckedChange = { checked ->
                            viewModel.updateSettings { it.copy(continuousVoiceMode = checked) }
                        },
                        modifier = Modifier.testTag("continuous_voice_switch")
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Hearing,
                            contentDescription = null,
                            tint = ElectricViolet,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Wake Word (\"${settings.wakeWord}\")", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Runs foreground microphone service for hands-free activation",
                                style = MaterialTheme.typography.bodySmall,
                                color = MistLavender
                            )
                        }
                    }
                    Switch(
                        checked = settings.wakeWordEnabled,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                wakeMicLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            } else {
                                viewModel.toggleWakeWordForeground(false)
                            }
                        },
                        modifier = Modifier.testTag("wake_word_switch")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
