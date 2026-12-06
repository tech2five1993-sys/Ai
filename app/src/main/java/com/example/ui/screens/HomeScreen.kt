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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AvatarState
import com.example.core.HomeVisualMode
import com.example.core.YasminDestination
import com.example.ui.components.AnimatedOrbStyleCanvas
import com.example.ui.components.YasminLiveAvatarCanvas
import com.example.ui.components.neumorphicSurface
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.AmethystSurfaceHigh
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.DimIndigoOutline
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.MidnightVelvet
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeumorphicCanvasBottom
import com.example.ui.theme.NeumorphicCanvasTop
import com.example.ui.theme.NeumorphicIconBgBlue
import com.example.ui.theme.NeumorphicOnAccentWhite
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel

@Composable
fun HomeScreen(
    viewModel: YasminViewModel,
    onNavigate: (YasminDestination) -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val avatarSnapshot by viewModel.avatarSnapshot.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val chatState by viewModel.chatState.collectAsStateWithLifecycle()

    var quickPrompt by rememberSaveable { mutableStateOf("") }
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
        if (voiceState.isListening || voiceState.isSpeaking) {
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

    val pulseTransition = rememberInfiniteTransition(label = "home_mic_pulse")
    val ringScale by pulseTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = if (voiceState.isListening || voiceState.isSpeaking) 1.12f else 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (settings.reduceMotion) 3200 else 1100),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ring_scale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(NeumorphicCanvasTop, ObsidianVoid, NeumorphicCanvasBottom)
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Top Header matching LIA Home
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = { onNavigate(YasminDestination.FORGE) },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(AmethystSurface.copy(alpha = 0.8f))
                    .border(1.dp, GlowingBorderColor.copy(alpha = 0.45f), CircleShape)
                    .testTag("home_open_forge")
            ) {
                Icon(
                    imageVector = Icons.Filled.ViewInAr,
                    contentDescription = "Open 3D Forge",
                    tint = PlasmaOrchid
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${settings.assistantName.uppercase()} AI",
                    style = MaterialTheme.typography.titleLarge,
                    color = StarlightWhite,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${settings.personality.label} · ${settings.selectedVoice.displayName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = PlasmaOrchid
                )
            }

            IconButton(
                onClick = { onNavigate(YasminDestination.SETTINGS) },
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(AmethystSurface.copy(alpha = 0.8f))
                    .border(1.dp, GlowingBorderColor.copy(alpha = 0.45f), CircleShape)
                    .testTag("home_open_settings")
            ) {
                Icon(
                    imageVector = Icons.Filled.Settings,
                    contentDescription = "Settings",
                    tint = MistLavender
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // Live Virtual Companion + AI Orb Hero Stage (Character / Orb / Combined)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(340.dp)
                .clip(RoundedCornerShape(28.dp))
                .border(1.2.dp, GlowingBorderColor.copy(alpha = 0.6f), RoundedCornerShape(28.dp))
                .background(MidnightVelvet),
            contentAlignment = Alignment.BottomCenter
        ) {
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
                            size = 192.dp,
                            modifier = Modifier.padding(bottom = 68.dp)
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
                            .padding(top = 10.dp, end = 10.dp)
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(ObsidianVoid.copy(alpha = 0.55f))
                            .border(1.dp, GlowingBorderColor.copy(alpha = 0.65f), CircleShape)
                            .clickable { triggerLiveMic() },
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedOrbStyleCanvas(
                            style = settings.orbStyle,
                            state = avatarSnapshot.state,
                            audioLevel = voiceState.audioLevel,
                            reduceMotion = settings.reduceMotion,
                            size = 56.dp
                        )
                    }
                }
            }

            // Compact Visual Mode Quick Switcher (Character / Orb / Both)
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 10.dp, start = 10.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(ObsidianVoid.copy(alpha = 0.68f))
                    .border(1.dp, GlowingBorderColor.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                    .padding(horizontal = 4.dp, vertical = 3.dp),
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
                            .background(if (selected) ElectricViolet else Color.Transparent)
                            .clickable {
                                viewModel.updateSettings { it.copy(homeVisualMode = mode) }
                            }
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                            .testTag("home_mode_${mode.name.lowercase()}")
                    ) {
                        Text(
                            text = shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) NeumorphicOnAccentWhite else MistLavender,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }

            // Bottom gradient scrim so Mic Ring & live captions stay ultra-legible
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(124.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, ObsidianVoid.copy(alpha = 0.92f))
                        )
                    )
            )

            // Floating Live Mic Ring + Status + Waveform Equalizer
            Column(
                modifier = Modifier.padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val activeColor = when {
                    voiceState.isListening -> TelemetryCyan
                    voiceState.isSpeaking -> Color(0xFFD946EF)
                    chatState.isGenerating -> PlasmaOrchid
                    else -> ElectricViolet
                }

                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(86.dp)
                            .scale(if (settings.reduceMotion) 1f else ringScale)
                            .clip(CircleShape)
                            .background(activeColor.copy(alpha = 0.18f))
                            .border(1.5.dp, activeColor.copy(alpha = 0.65f), CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(66.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    colors = listOf(activeColor, ElectricViolet)
                                )
                            )
                            .border(2.dp, NeumorphicOnAccentWhite.copy(alpha = 0.7f), CircleShape)
                            .clickable { triggerLiveMic() }
                            .testTag("home_live_mic_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (voiceState.isListening || voiceState.isSpeaking) {
                                Icons.Filled.Stop
                            } else {
                                Icons.Filled.Mic
                            },
                            contentDescription = "Live Talk with YASMIN",
                            tint = NeumorphicOnAccentWhite,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                val statusLabel = when {
                    voiceState.isListening -> "Listening..."
                    chatState.isGenerating -> "Thinking..."
                    voiceState.isSpeaking -> "Speaking..."
                    else -> "Tap to talk live with ${settings.assistantName}"
                }
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = StarlightWhite,
                    fontWeight = FontWeight.SemiBold
                )

                // Live animated equalizer dots
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val level = if (voiceState.isListening || voiceState.isSpeaking) {
                        voiceState.audioLevel.coerceAtLeast(0.25f)
                    } else 0.12f
                    val heights = listOf(0.5f, 0.9f, 1.0f, 0.75f, 0.45f)
                    heights.forEach { factor ->
                        Box(
                            modifier = Modifier
                                .width(5.dp)
                                .height((6 + level * 14 * factor).dp)
                                .clip(CircleShape)
                                .background(activeColor)
                        )
                    }
                }
            }
        }

        // Live caption preview if YASMIN is hearing or speaking right on Home
        val liveCaption = when {
            voiceState.partialTranscript.isNotBlank() -> "\"${voiceState.partialTranscript}\""
            chatState.streamingReply.isNotBlank() -> chatState.streamingReply
            voiceState.isSpeaking && chatState.lastVoiceReply.isNotBlank() -> chatState.lastVoiceReply
            else -> null
        }
        if (liveCaption != null) {
            Spacer(Modifier.height(10.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, GlowingBorderColor.copy(alpha = 0.5f), RoundedCornerShape(16.dp)),
                shape = RoundedCornerShape(16.dp),
                color = AmethystSurface.copy(alpha = 0.9f)
            ) {
                Text(
                    text = liveCaption,
                    style = MaterialTheme.typography.bodyMedium,
                    color = StarlightWhite,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Glowing "Ask me anything..." pill bar matching LIA screenshot
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(AmethystSurface)
                .border(1.2.dp, GlowingBorderColor, RoundedCornerShape(999.dp))
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = PlasmaOrchid,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (quickPrompt.isEmpty()) {
                    Text(
                        text = "Ask me anything, ${settings.userName}...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MistLavender.copy(alpha = 0.8f)
                    )
                }
                BasicTextField(
                    value = quickPrompt,
                    onValueChange = { quickPrompt = it },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = StarlightWhite),
                    cursorBrush = SolidColor(ElectricViolet),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (quickPrompt.isNotBlank()) {
                                val text = quickPrompt.trim()
                                quickPrompt = ""
                                viewModel.sendPrompt(text)
                                onNavigate(YasminDestination.CHAT)
                            }
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_ask_anything_input")
                )
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(ElectricViolet)
                    .clickable {
                        if (quickPrompt.isNotBlank()) {
                            val text = quickPrompt.trim()
                            quickPrompt = ""
                            viewModel.sendPrompt(text)
                            onNavigate(YasminDestination.CHAT)
                        } else {
                            onNavigate(YasminDestination.CHAT)
                        }
                    }
                    .testTag("home_send_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send prompt",
                    tint = NeumorphicOnAccentWhite,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // 3 Feature Action Cards: Chat, Create Image, Write
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HomeFeatureCard(
                title = "Chat",
                subtitle = "Ask, think, create",
                icon = Icons.AutoMirrored.Filled.Chat,
                accentColor = ElectricViolet,
                modifier = Modifier.weight(1f).testTag("home_card_chat"),
                onClick = { onNavigate(YasminDestination.CHAT) }
            )
            HomeFeatureCard(
                title = "Create Image",
                subtitle = "Photos into sketches",
                icon = Icons.Filled.Image,
                accentColor = TelemetryCyan,
                modifier = Modifier.weight(1f).testTag("home_card_create_image"),
                onClick = { showCreateImageDialog = true }
            )
            HomeFeatureCard(
                title = "Write",
                subtitle = "Notes, code, content",
                icon = Icons.Filled.Edit,
                accentColor = PlasmaOrchid,
                modifier = Modifier.weight(1f).testTag("home_card_write"),
                onClick = { showWriteDialog = true }
            )
        }

        Spacer(Modifier.height(92.dp))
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

@Composable
private fun HomeFeatureCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(114.dp)
            .neumorphicSurface(cornerRadius = 20.dp, elevation = 7.dp)
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, GlowingBorderColor, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        color = AmethystSurface,
        shape = RoundedCornerShape(20.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(NeumorphicIconBgBlue)
                    .border(0.8.dp, DimIndigoOutline.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = StarlightWhite,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MistLavender,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
