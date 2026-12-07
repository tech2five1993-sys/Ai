package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.HomeVisualMode
import com.example.core.YasminDestination
import com.example.ui.components.AnimatedOrbStyleCanvas
import com.example.ui.components.YasminLiveAvatarCanvas
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.MidnightVelvet
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.NeumorphicOnAccentWhite
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun HomeScreen(
    viewModel: YasminViewModel,
    onNavigate: (YasminDestination) -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val avatarSnapshot by viewModel.avatarSnapshot.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val voiceLatency by viewModel.voiceLatency.collectAsStateWithLifecycle()
    val chatState by viewModel.chatState.collectAsStateWithLifecycle()

    var quickPrompt by rememberSaveable { mutableStateOf("") }
    var showQuickKeyboardDialog by remember { mutableStateOf(false) }
    var showCreateImageDialog by remember { mutableStateOf(false) }
    var showWriteDialog by remember { mutableStateOf(false) }
    var didAutoListen by rememberSaveable { mutableStateOf(false) }
    var didAutoGreet by rememberSaveable { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceCapture(liveSession = true)
        }
    }

    fun triggerLiveMic() {
        if (voiceState.isListening || voiceState.isSpeaking || voiceState.isLiveSessionActive) {
            viewModel.stopVoiceCapture()
            return
        }
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            viewModel.startVoiceCapture(liveSession = true)
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Optional Auto Greeting Wave when YASMIN opens
    LaunchedEffect(settings.autoGreetingEnabled) {
        if (settings.autoGreetingEnabled && !didAutoGreet) {
            didAutoGreet = true
            viewModel.triggerGreetingWave()
        }
    }

    // Optional Listen-when-app-opens setting
    LaunchedEffect(settings.listenOnAppOpen) {
        if (settings.listenOnAppOpen && !didAutoListen) {
            didAutoListen = true
            val hasPerm = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasPerm) {
                viewModel.startVoiceCapture(liveSession = true)
            }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "home_studio_pulse")
    val ringScale by pulseTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = if (voiceState.isListening || voiceState.isSpeaking) 1.11f else 1.04f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (settings.reduceMotion) 3200 else 1050),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ring_scale"
    )
    val wavePhase by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(if (settings.reduceMotion) 3600 else 1400),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val neonCyan = Color(0xFF38BDF8)
    val neonBlue = Color(0xFF4F8BFF)
    val neonMagenta = Color(0xFFD946EF)
    val neonPurple = Color(0xFF9333EA)

    val activeAccent = when {
        voiceState.isListening -> TelemetryCyan
        voiceState.isSpeaking -> neonMagenta
        chatState.isGenerating -> PlasmaOrchid
        else -> neonBlue
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0718))
    ) {
        // 1. FULL-BLEED LIVE STAGE (Photorealistic Live Talking Companion / AI Orb / Combined)
        when (settings.homeVisualMode) {
            HomeVisualMode.CHARACTER -> {
                YasminLiveAvatarCanvas(
                    snapshot = avatarSnapshot,
                    settings = settings,
                    onAvatarTapped = { triggerLiveMic() },
                    modifier = Modifier.fillMaxSize()
                )
            }

            HomeVisualMode.ORB -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(DeepRoyalContainer, MidnightVelvet, ObsidianVoid)
                            )
                        )
                        .clickable { triggerLiveMic() },
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedOrbStyleCanvas(
                        style = settings.orbStyle,
                        state = avatarSnapshot.state,
                        audioLevel = voiceState.audioLevel,
                        reduceMotion = settings.reduceMotion,
                        size = 240.dp,
                        modifier = Modifier.padding(bottom = 140.dp)
                    )
                }
            }

            HomeVisualMode.COMBINED -> {
                YasminLiveAvatarCanvas(
                    snapshot = avatarSnapshot,
                    settings = settings,
                    onAvatarTapped = { triggerLiveMic() },
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 74.dp, end = 16.dp)
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(Color(0x990D0A22))
                        .border(
                            1.3.dp,
                            Brush.sweepGradient(listOf(neonCyan, neonMagenta, neonBlue, neonCyan)),
                            CircleShape
                        )
                        .clickable { triggerLiveMic() },
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedOrbStyleCanvas(
                        style = settings.orbStyle,
                        state = avatarSnapshot.state,
                        audioLevel = voiceState.audioLevel,
                        reduceMotion = settings.reduceMotion,
                        size = 60.dp
                    )
                }
            }
        }

        // Top soft vignette so the floating brand & gear bar is always crystal clear
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xCC090616), Color(0x55090616), Color.Transparent)
                    )
                )
        )

        // Bottom smooth dark scrim so the frosted greeting pill, 3 neon buttons & bottom nav glow cleanly
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color(0x880B071C),
                            Color(0xE80A0618),
                            Color(0xFA080514)
                        )
                    )
                )
        )

        // 2. FLOATING TOP HEADER: Neon Y Badge + YASMIN / AI Assistant + Compact Switcher + Settings Gear
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable { onNavigate(YasminDestination.FORGE) }
                    .padding(end = 6.dp)
                    .testTag("home_open_forge")
            ) {
                // Glowing neon circular 'Y' brand badge matching reference UI
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color(0xFF22144A), Color(0xFF0E0924))
                            )
                        )
                        .border(
                            width = 2.2.dp,
                            brush = Brush.linearGradient(listOf(neonCyan, neonMagenta, neonBlue)),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = settings.assistantName.take(1).uppercase().ifBlank { "Y" },
                        color = Color(0xFFF0ABFC),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = settings.assistantName.uppercase(),
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                    val latencyHint = when {
                        voiceLatency.wsConnected && voiceLatency.lastFirstAudioMs > 0L ->
                            "AI Assistant · ${voiceLatency.lastFirstAudioMs}ms"
                        voiceLatency.wsConnected -> "AI Assistant · Live WS"
                        else -> "AI Assistant"
                    }
                    Text(
                        text = latencyHint,
                        color = if (voiceLatency.wsConnected) EmeraldOnline else Color(0xFFD8D4F2),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Compact Girl / Orb / Both switcher
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(Color(0x99110B28))
                        .border(1.dp, Color(0x66A855F7), RoundedCornerShape(999.dp))
                        .padding(horizontal = 3.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        HomeVisualMode.CHARACTER to "Girl",
                        HomeVisualMode.ORB to "Orb",
                        HomeVisualMode.COMBINED to "Both"
                    ).forEach { (mode, shortLabel) ->
                        val selected = settings.homeVisualMode == mode
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (selected) Brush.horizontalGradient(listOf(neonBlue, neonPurple))
                                    else Brush.horizontalGradient(listOf(Color.Transparent, Color.Transparent))
                                )
                                .clickable {
                                    viewModel.updateSettings { it.copy(homeVisualMode = mode) }
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("home_mode_${mode.name.lowercase()}")
                        ) {
                            Text(
                                text = shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) Color.White else Color(0xFFD1CBE8),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                // Glowing circular Settings gear button matching reference UI
                IconButton(
                    onClick = { onNavigate(YasminDestination.SETTINGS) },
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color(0xAA120C2A))
                        .border(
                            width = 1.6.dp,
                            brush = Brush.linearGradient(listOf(neonPurple, neonBlue)),
                            shape = CircleShape
                        )
                        .testTag("home_open_settings")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Settings,
                        contentDescription = "Settings",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // 3. FLOATING BOTTOM GLASS GREETING PILL + 3 GLOWING CIRCULAR CONTROLS
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(start = 16.dp, end = 16.dp, bottom = 92.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val activeError = voiceState.lastError ?: chatState.errorBanner
            val primaryTitle = when {
                activeError != null -> "Check Voice / Connection"
                voiceState.isListening -> "Listening..."
                chatState.isGenerating -> "Thinking..."
                voiceState.isSpeaking -> "${settings.assistantName} is speaking"
                voiceState.isLiveSessionActive -> "Connecting Live..."
                else -> "Hello ${settings.userName}!"
            }
            val secondarySubtitle = when {
                activeError != null -> activeError
                voiceState.partialTranscript.isNotBlank() -> "\"${voiceState.partialTranscript}\""
                chatState.streamingReply.isNotBlank() -> chatState.streamingReply
                voiceState.isSpeaking && chatState.lastVoiceReply.isNotBlank() -> chatState.lastVoiceReply
                voiceState.isListening || voiceState.isLiveSessionActive -> voiceState.statusText
                else -> "How can I help you today?"
            }

            // Translucent Frosted Glass Pill with Glowing Cyan-Blue Soundwave
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xBF0E1A42),
                                Color(0xB818133D),
                                Color(0xBF12183E)
                            )
                        )
                    )
                    .border(
                        width = 1.4.dp,
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                neonCyan.copy(alpha = 0.92f),
                                neonBlue.copy(alpha = 0.78f),
                                neonPurple.copy(alpha = 0.85f)
                            )
                        ),
                        shape = RoundedCornerShape(28.dp)
                    )
                    .clickable { showQuickKeyboardDialog = true }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .testTag("home_greeting_glass_card"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Live 7-bar glowing cyan-blue soundwave icon matching reference screenshot
                Row(
                    modifier = Modifier
                        .width(50.dp)
                        .height(34.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.5.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val baseProfile = listOf(0.28f, 0.56f, 0.78f, 1.0f, 0.72f, 0.48f, 0.28f)
                    val isLiveActive = voiceState.isListening || voiceState.isSpeaking || chatState.isGenerating
                    val voiceBoost = if (isLiveActive) {
                        voiceState.audioLevel.coerceIn(0.22f, 1f)
                    } else 0.16f

                    baseProfile.forEachIndexed { idx, base ->
                        val animWave = if (!settings.reduceMotion) {
                            (sin(wavePhase + idx * 0.85f) * 0.5f + 0.5f)
                        } else 0.5f
                        val barFraction = if (isLiveActive) {
                            (base * 0.55f + animWave * voiceBoost * 0.75f).coerceIn(0.18f, 1f)
                        } else {
                            (base * (0.76f + animWave * 0.24f)).coerceIn(0.22f, 1f)
                        }
                        Box(
                            modifier = Modifier
                                .width(3.6.dp)
                                .height((32f * barFraction).dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(neonCyan, activeAccent, Color(0xFF818CF8))
                                    )
                                )
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = primaryTitle,
                        color = if (activeError != null) NeonRoseError else Color.White,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = secondarySubtitle,
                        color = Color(0xFFE2E8F0).copy(alpha = 0.90f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Normal,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            // Bottom 3 Glowing Circular Buttons: [Keyboard]  [LARGE GLOWING MIC]  [Gallery]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Keyboard / Quick Chat Button
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Color(0xC0120B2B))
                        .border(
                            width = 1.8.dp,
                            brush = Brush.linearGradient(listOf(Color(0xFFC084FC), neonPurple, neonBlue)),
                            shape = CircleShape
                        )
                        .clickable { showQuickKeyboardDialog = true }
                        .testTag("home_keyboard_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Keyboard,
                        contentDescription = "Type or Chat with YASMIN",
                        tint = Color.White,
                        modifier = Modifier.size(25.dp)
                    )
                }

                // Center: Large Luminous Neon Ring Mic Button
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(90.dp)
                ) {
                    // Outer breathing neon glow halo
                    Box(
                        modifier = Modifier
                            .size(88.dp)
                            .scale(if (settings.reduceMotion) 1f else ringScale)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        activeAccent.copy(alpha = 0.55f),
                                        neonMagenta.copy(alpha = 0.28f),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                    // Main circular button with bright cyan-to-magenta neon ring
                    Box(
                        modifier = Modifier
                            .size(74.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(
                                        if (voiceState.isListening || voiceState.isSpeaking) activeAccent else Color(0xFF4F46E5),
                                        Color(0xFF2E1065),
                                        Color(0xFF150A30)
                                    )
                                )
                            )
                            .border(
                                width = 3.2.dp,
                                brush = Brush.sweepGradient(
                                    colors = listOf(
                                        neonCyan,
                                        Color(0xFFFFFFFF),
                                        neonMagenta,
                                        neonPurple,
                                        neonBlue,
                                        neonCyan
                                    )
                                ),
                                shape = CircleShape
                            )
                            .clickable { triggerLiveMic() }
                            .testTag("home_live_mic_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (voiceState.isListening || voiceState.isSpeaking || voiceState.isLiveSessionActive) {
                                Icons.Filled.Stop
                            } else {
                                Icons.Filled.Mic
                            },
                            contentDescription = "Live Voice Talk with YASMIN",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                // Right: Gallery / Create Image Studio Button
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(Color(0xC0120B2B))
                        .border(
                            width = 1.8.dp,
                            brush = Brush.linearGradient(listOf(Color(0xFFC084FC), neonPurple, neonBlue)),
                            shape = CircleShape
                        )
                        .clickable { showCreateImageDialog = true }
                        .testTag("home_gallery_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = "Gallery & Create Image",
                        tint = Color.White,
                        modifier = Modifier.size(25.dp)
                    )
                }
            }
        }
    }

    // Quick Ask / Keyboard Input Dialog (includes instant shortcuts to Full Chat & Write Studio)
    if (showQuickKeyboardDialog) {
        AlertDialog(
            onDismissRequest = { showQuickKeyboardDialog = false },
            containerColor = AmethystSurface,
            title = {
                Text(
                    text = "Ask ${settings.assistantName}",
                    color = StarlightWhite,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = quickPrompt,
                        onValueChange = { quickPrompt = it },
                        placeholder = {
                            Text("Ask anything, ${settings.userName}...", color = MistLavender)
                        },
                        singleLine = false,
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (quickPrompt.isNotBlank()) {
                                    val promptText = quickPrompt.trim()
                                    quickPrompt = ""
                                    showQuickKeyboardDialog = false
                                    viewModel.sendPrompt(promptText)
                                    onNavigate(YasminDestination.CHAT)
                                }
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("home_ask_anything_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                showQuickKeyboardDialog = false
                                onNavigate(YasminDestination.CHAT)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Chat", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                showQuickKeyboardDialog = false
                                showWriteDialog = true
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Write Studio", maxLines = 1)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (quickPrompt.isNotBlank()) {
                            val promptText = quickPrompt.trim()
                            quickPrompt = ""
                            showQuickKeyboardDialog = false
                            viewModel.sendPrompt(promptText)
                            onNavigate(YasminDestination.CHAT)
                        } else {
                            showQuickKeyboardDialog = false
                            onNavigate(YasminDestination.CHAT)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                    modifier = Modifier.testTag("home_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Send", color = NeumorphicOnAccentWhite)
                }
            },
            dismissButton = {
                TextButton(onClick = { showQuickKeyboardDialog = false }) {
                    Text("Cancel", color = MistLavender)
                }
            }
        )
    }

    if (showCreateImageDialog) {
        CreateImageStudioDialog(
            viewModel = viewModel,
            onDismiss = { showCreateImageDialog = false },
            onAskAiWithPhoto = { uri, prompt ->
                viewModel.attachImage(uri)
                viewModel.sendPrompt(prompt)
                onNavigate(YasminDestination.CHAT)
            }
        )
    }

    if (showWriteDialog) {
        WriteStudioDialog(
            onDismiss = { showWriteDialog = false },
            onSubmitPrompt = { generatedPrompt ->
                viewModel.sendPrompt(generatedPrompt)
                onNavigate(YasminDestination.CHAT)
            }
        )
    }
}
