package com.example.ui.screens

import android.Manifest
import android.app.Activity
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
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.automation.ScreenShareService
import com.example.core.HomeVisualMode
import com.example.ui.components.AnimatedOrbStyleCanvas
import com.example.ui.components.GlowStatusChip
import com.example.ui.components.YasminLiveAvatarCanvas
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.MidnightVelvet
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.NeumorphicCanvasBottom
import com.example.ui.theme.NeumorphicCanvasTop
import com.example.ui.theme.NeumorphicOnAccentWhite
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel

/**
 * Full-screen Instant Live Voice Conversation powered by Direct Mic VAD + Gemini 3.8 Live
 * with the 3D Talking Female Avatar AND the user's selected Orb Style.
 */
@Composable
fun LiveTalkScreen(
    viewModel: YasminViewModel,
    onClose: () -> Unit,
    onOpenDiagnostics: () -> Unit = {}
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val voiceLatency by viewModel.voiceLatency.collectAsStateWithLifecycle()
    val avatarSnapshot by viewModel.avatarSnapshot.collectAsStateWithLifecycle()
    val chatState by viewModel.chatState.collectAsStateWithLifecycle()
    val isScreenSharing by viewModel.isScreenSharing.collectAsStateWithLifecycle()

    var autoStarted by rememberSaveable { mutableStateOf(false) }

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceCapture(liveSession = true)
        }
    }

    val screenShareLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.startScreenShare(result.resultCode, result.data!!)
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
            // Tap mic again while speaking to immediately send recorded audio to Gemini 3.8 Live
            viewModel.stopVoiceCapture()
        } else {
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

    val activeError = voiceState.lastError ?: chatState.errorBanner

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(NeumorphicCanvasTop, ObsidianVoid, NeumorphicCanvasBottom)
                )
            )
            .padding(bottom = 114.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val latencySuffix = if (voiceLatency.lastFirstAudioMs > 0L) {
                    " · ${voiceLatency.lastFirstAudioMs}ms"
                } else if (voiceLatency.wsConnected) {
                    " · WS"
                } else {
                    ""
                }
                GlowStatusChip(
                    text = when {
                        voiceState.isListening -> "LIVE$latencySuffix"
                        voiceState.isSpeaking -> "SPEAKING$latencySuffix"
                        chatState.isGenerating -> "REPLYING..."
                        else -> "GEMINI LIVE$latencySuffix"
                    },
                    color = when {
                        voiceState.isListening -> TelemetryCyan
                        voiceState.isSpeaking -> Color(0xFFD946EF)
                        activeError != null -> NeonRoseError
                        else -> EmeraldOnline
                    }
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = settings.homeVisualMode == HomeVisualMode.CHARACTER,
                        onClick = { viewModel.updateSettings { it.copy(homeVisualMode = HomeVisualMode.CHARACTER) } },
                        label = { Text("Girl") },
                        leadingIcon = { Icon(Icons.Filled.ViewInAr, contentDescription = null, modifier = Modifier.size(15.dp)) }
                    )
                    FilterChip(
                        selected = settings.homeVisualMode == HomeVisualMode.ORB,
                        onClick = { viewModel.updateSettings { it.copy(homeVisualMode = HomeVisualMode.ORB) } },
                        label = { Text("Orb") },
                        leadingIcon = { Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(15.dp)) }
                    )
                    FilterChip(
                        selected = settings.homeVisualMode == HomeVisualMode.COMBINED,
                        onClick = { viewModel.updateSettings { it.copy(homeVisualMode = HomeVisualMode.COMBINED) } },
                        label = { Text("Both") }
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

            // Live Screen Share Toggle Row (so Yasmin can see screen & execute remembered tasks live)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = isScreenSharing,
                    onClick = {
                        if (isScreenSharing) {
                            viewModel.stopScreenShare()
                        } else {
                            screenShareLauncher.launch(ScreenShareService.createCaptureIntent(context))
                        }
                    },
                    modifier = Modifier.testTag("live_talk_screen_share_chip"),
                    label = {
                        Text(
                            if (isScreenSharing) "Screen Share LIVE (Tap to Stop)"
                            else "Share Screen with ${settings.assistantName}"
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = if (isScreenSharing) Icons.Filled.StopScreenShare else Icons.Filled.ScreenShare,
                            contentDescription = null,
                            tint = if (isScreenSharing) EmeraldOnline else TelemetryCyan,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }

            Spacer(Modifier.height(6.dp))

            // Main Stage: Live Virtual Character, Animated Orb, or Combined Mode
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(30.dp))
                    .background(MidnightVelvet)
                    .border(1.2.dp, GlowingBorderColor.copy(alpha = 0.65f), RoundedCornerShape(30.dp)),
                contentAlignment = Alignment.Center
            ) {
                when (settings.homeVisualMode) {
                    HomeVisualMode.CHARACTER -> {
                        YasminLiveAvatarCanvas(
                            snapshot = avatarSnapshot,
                            settings = settings,
                            onAvatarTapped = { startOrInterruptLive() },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    HomeVisualMode.ORB -> {
                        AnimatedOrbStyleCanvas(
                            style = settings.orbStyle,
                            state = avatarSnapshot.state,
                            audioLevel = voiceState.audioLevel,
                            reduceMotion = settings.reduceMotion,
                            size = 240.dp,
                            modifier = Modifier.clickable { startOrInterruptLive() }
                        )
                    }

                    HomeVisualMode.COMBINED -> {
                        YasminLiveAvatarCanvas(
                            snapshot = avatarSnapshot,
                            settings = settings,
                            onAvatarTapped = { startOrInterruptLive() },
                            modifier = Modifier.fillMaxSize()
                        )
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(14.dp)
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(ObsidianVoid.copy(alpha = 0.62f))
                                .border(1.2.dp, GlowingBorderColor.copy(alpha = 0.7f), CircleShape)
                                .clickable { startOrInterruptLive() },
                            contentAlignment = Alignment.Center
                        ) {
                            AnimatedOrbStyleCanvas(
                                style = settings.orbStyle,
                                state = avatarSnapshot.state,
                                audioLevel = voiceState.audioLevel,
                                reduceMotion = settings.reduceMotion,
                                size = 64.dp
                            )
                        }
                    }
                }

                // Character + Voice preset + Live Viseme indicator badge
                val visemeLabel = if (voiceState.isSpeaking) {
                    " · Lip-Sync [${avatarSnapshot.visemeFrame.viseme.code}]"
                } else ""
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 10.dp),
                    shape = RoundedCornerShape(999.dp),
                    color = ObsidianVoid.copy(alpha = 0.74f)
                ) {
                    Text(
                        text = "${settings.assistantName} · ${settings.homeCharacter.label}$visemeLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = StarlightWhite,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Live Phone Control Tool Feedback Chip (e.g. Torch ON, Battery 63%, Opened WhatsApp)
            val actionBanner = chatState.statusBanner
            if (!actionBanner.isNullOrBlank()) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .border(1.dp, EmeraldOnline.copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
                    shape = RoundedCornerShape(16.dp),
                    color = DeepRoyalContainer.copy(alpha = 0.72f)
                ) {
                    Text(
                        text = "✓ $actionBanner",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldOnline,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            // Live Subtitle Card (instant user cue + YASMIN live reply + Diagnostics button on error)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (activeError != null) NeonRoseError.copy(alpha = 0.65f) else GlowingBorderColor.copy(alpha = 0.5f),
                        RoundedCornerShape(20.dp)
                    ),
                shape = RoundedCornerShape(20.dp),
                color = AmethystSurface
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val captionText = when {
                        activeError != null -> activeError
                        voiceState.partialTranscript.isNotBlank() -> voiceState.partialTranscript
                        chatState.streamingReply.isNotBlank() -> chatState.streamingReply
                        chatState.lastVoiceReply.isNotBlank() -> chatState.lastVoiceReply
                        else -> "Boliye ${settings.userName} — Gemini 3.8 Live sunne ke liye ready hai!"
                    }
                    Text(
                        text = captionText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (activeError != null) NeonRoseError else StarlightWhite,
                        textAlign = TextAlign.Center,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (activeError != null) {
                        OutlinedButton(
                            onClick = onOpenDiagnostics,
                            modifier = Modifier.testTag("live_open_diagnostics_btn")
                        ) {
                            Icon(
                                Icons.Filled.BugReport,
                                contentDescription = null,
                                tint = NeonRoseError,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Problem Dekhein & Fix Karein", color = StarlightWhite)
                        }
                    }
                    val pending = chatState.pendingAction
                    if (pending != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.approvePendingAction() },
                                modifier = Modifier.testTag("live_approve_action_btn")
                            ) {
                                Text("Run: ${pending.summary.take(24)}", color = EmeraldOnline)
                            }
                            OutlinedButton(
                                onClick = { viewModel.dismissPendingAction() },
                                modifier = Modifier.testTag("live_dismiss_action_btn")
                            ) {
                                Text("Cancel", color = MistLavender)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Bottom Live Controls Row with generous clearance above bottom navigation Orb
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Switch(
                        checked = settings.continuousVoiceMode,
                        onCheckedChange = { enabled ->
                            viewModel.updateSettings { it.copy(continuousVoiceMode = enabled) }
                        }
                    )
                    Text("Auto Listen", style = MaterialTheme.typography.labelSmall, color = MistLavender)
                }

                // Instant Talk / Send Button
                Box(
                    modifier = Modifier
                        .size(66.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = if (voiceState.isListening) {
                                    listOf(TelemetryCyan, ElectricViolet)
                                } else {
                                    listOf(ElectricViolet, Color(0xFF3962D6))
                                }
                            )
                        )
                        .border(2.dp, NeumorphicOnAccentWhite.copy(alpha = 0.72f), CircleShape)
                        .clickable { startOrInterruptLive() }
                        .testTag("live_talk_primary_mic"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (voiceState.isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = if (voiceState.isListening) "Stop listening and send" else "Talk now",
                        tint = NeumorphicOnAccentWhite,
                        modifier = Modifier.size(30.dp)
                    )
                }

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
