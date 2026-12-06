package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AvatarState
import com.example.ui.components.AnimatedOrbStyleCanvas
import com.example.ui.components.GlowStatusChip
import com.example.ui.components.Yasmin3DAvatarView
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.MidnightVelvet
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel

/**
 * Full-screen Instant Live Voice Conversation powered by the 3D Talking Female Avatar
 * AND the user's selected Orb Style — zero-wait streaming speech + automatic hands-free turns.
 */
@Composable
fun LiveTalkScreen(
    viewModel: YasminViewModel,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val avatarSnapshot by viewModel.avatarSnapshot.collectAsStateWithLifecycle()
    val chatState by viewModel.chatState.collectAsStateWithLifecycle()

    var show3DAvatar by rememberSaveable { mutableStateOf(true) }
    var autoStarted by rememberSaveable { mutableStateOf(false) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceCapture(liveSession = true)
        }
    }

    fun startOrInterruptLive() {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        if (voiceState.isListening) {
            viewModel.stopVoiceCapture()
        } else {
            // Instant barge-in if she is speaking, or start listening right away
            viewModel.startVoiceCapture(liveSession = true)
        }
    }

    LaunchedEffect(Unit) {
        if (!autoStarted) {
            autoStarted = true
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPerm && !voiceState.isListening && !voiceState.isSpeaking) {
                viewModel.startVoiceCapture(liveSession = true)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF1D103B), ObsidianVoid, Color(0xFF07050C))
                )
            )
            .padding(bottom = 86.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                GlowStatusChip(
                    text = if (voiceState.isListening) "LIVE · LISTENING"
                    else if (voiceState.isSpeaking) "LIVE · SPEAKING"
                    else if (chatState.isGenerating) "INSTANT REPLY..."
                    else "LIVE VOICE READY",
                    color = when {
                        voiceState.isListening -> TelemetryCyan
                        voiceState.isSpeaking -> Color(0xFFD946EF)
                        else -> EmeraldOnline
                    }
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = show3DAvatar,
                        onClick = { show3DAvatar = true },
                        label = { Text("3D Model") },
                        leadingIcon = { Icon(Icons.Filled.ViewInAr, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                    FilterChip(
                        selected = !show3DAvatar,
                        onClick = { show3DAvatar = false },
                        label = { Text("Orb") },
                        leadingIcon = { Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp)) }
                    )
                }

                IconButton(
                    onClick = {
                        viewModel.stopVoiceCapture()
                        onClose()
                    },
                    modifier = Modifier.testTag("live_talk_close")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close Live Talk", tint = MistLavender)
                }
            }

            Spacer(Modifier.height(10.dp))

            // Main Stage: Full Talking 3D Model OR Selected Animated Orb
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(30.dp))
                    .background(MidnightVelvet)
                    .border(1.2.dp, GlowingBorderColor.copy(alpha = 0.65f), RoundedCornerShape(30.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (show3DAvatar) {
                    Yasmin3DAvatarView(
                        avatarState = avatarSnapshot.state,
                        lipSyncLevel = avatarSnapshot.lipSyncLevel,
                        characterStyle = settings.homeCharacter,
                        compactMode = true,
                        onReadyChanged = { viewModel.markForgeWebGlReady(it) },
                        onAvatarTapped = { startOrInterruptLive() },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AnimatedOrbStyleCanvas(
                        style = settings.orbStyle,
                        state = avatarSnapshot.state,
                        audioLevel = voiceState.audioLevel,
                        reduceMotion = settings.reduceMotion,
                        size = 250.dp,
                        modifier = Modifier.clickable { startOrInterruptLive() }
                    )
                }

                // Voice preset + personality indicator badge
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = ObsidianVoid.copy(alpha = 0.72f)
                ) {
                    Text(
                        text = "${settings.assistantName} · ${settings.selectedVoice.displayName} (${settings.personality.label})",
                        style = MaterialTheme.typography.labelMedium,
                        color = StarlightWhite,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(Modifier.height(12.dp))

            // Live Subtitle Card (instant user transcript + YASMIN live reply)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, GlowingBorderColor.copy(alpha = 0.5f), RoundedCornerShape(20.dp)),
                shape = RoundedCornerShape(20.dp),
                color = AmethystSurface
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val captionText = when {
                        voiceState.partialTranscript.isNotBlank() -> "You: \"${voiceState.partialTranscript}\""
                        chatState.streamingReply.isNotBlank() -> chatState.streamingReply
                        chatState.lastVoiceReply.isNotBlank() -> chatState.lastVoiceReply
                        voiceState.lastError != null -> voiceState.lastError!!
                        else -> "Boliye ${settings.userName} — main turant sun kar jawab doongi!"
                    }
                    Text(
                        text = captionText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (voiceState.lastError != null) NeonRoseError else StarlightWhite,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Bottom Live Controls Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                // Hands-free Continuous toggle
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Switch(
                        checked = settings.continuousVoiceMode,
                        onCheckedChange = { enabled ->
                            viewModel.updateSettings { it.copy(continuousVoiceMode = enabled) }
                        }
                    )
                    Text("Auto Listen", style = MaterialTheme.typography.labelSmall, color = MistLavender)
                }

                // Giant Instant Talk / Interrupt Button
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = if (voiceState.isListening) {
                                    listOf(TelemetryCyan, Color(0xFF0369A1))
                                } else {
                                    listOf(ElectricViolet, DeepRoyalContainer)
                                }
                            )
                        )
                        .border(2.dp, StarlightWhite.copy(alpha = 0.5f), CircleShape)
                        .clickable { startOrInterruptLive() }
                        .testTag("live_talk_primary_mic"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (voiceState.isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = if (voiceState.isListening) "Stop listening" else "Talk now",
                        tint = StarlightWhite,
                        modifier = Modifier.size(34.dp)
                    )
                }

                // Stop All Button
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = { viewModel.stopVoiceCapture() },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(NeonRoseError.copy(alpha = 0.2f))
                            .border(1.dp, NeonRoseError.copy(alpha = 0.6f), CircleShape)
                            .testTag("live_talk_stop_all")
                    ) {
                        Icon(Icons.Filled.Stop, contentDescription = "Stop voice", tint = NeonRoseError)
                    }
                    Text("Mute / Stop", style = MaterialTheme.typography.labelSmall, color = MistLavender)
                }
            }
        }
    }
}
