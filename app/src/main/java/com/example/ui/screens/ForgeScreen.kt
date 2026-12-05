package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AvatarState
import com.example.ui.components.YasminGlowCard
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.MistLavender
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel

private class ForgeBridge(
    private val onReady: () -> Unit,
    private val onTap: () -> Unit,
    private val onStateAck: (String) -> Unit
) {
    @JavascriptInterface
    fun onAvatarReady() {
        onReady()
    }

    @JavascriptInterface
    fun onAvatarTapped() {
        onTap()
    }

    @JavascriptInterface
    fun onStateChanged(stateKey: String) {
        onStateAck(stateKey)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ForgeScreen(
    viewModel: YasminViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val avatarSnapshot by viewModel.avatarSnapshot.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var lightingPreset by remember { mutableStateOf("cyber") }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (voiceState.isListening) viewModel.stopVoiceCapture()
            else viewModel.startVoiceCapture(wakeWordOnly = false)
        } else {
            Toast.makeText(context, "Microphone permission is required to talk with the 3D Avatar.", Toast.LENGTH_SHORT).show()
        }
    }

    // Push live AvatarState changes into Three.js WebView via ForgeBridge
    LaunchedEffect(avatarSnapshot.state, webViewRef) {
        webViewRef?.evaluateJavascript(
            "window.setAvatarState && window.setAvatarState('${avatarSnapshot.state.jsKey}');",
            null
        )
    }

    // Push real-time audio lip-sync amplitude into 3D mouth rig
    LaunchedEffect(avatarSnapshot.lipSyncLevel, webViewRef) {
        webViewRef?.evaluateJavascript(
            "window.setLipSync && window.setLipSync(${avatarSnapshot.lipSyncLevel});",
            null
        )
    }

    LaunchedEffect(lightingPreset, webViewRef) {
        webViewRef?.evaluateJavascript(
            "window.setLightingPreset && window.setLightingPreset('$lightingPreset');",
            null
        )
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        // Full-bleed 3D Three.js WebView Stage
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .testTag("forge_3d_webview"),
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(AndroidColor.TRANSPARENT)
                    this.settings.javaScriptEnabled = true
                    this.settings.domStorageEnabled = true
                    this.settings.allowFileAccess = false
                    this.settings.allowContentAccess = false
                    this.settings.cacheMode = WebSettings.LOAD_DEFAULT
                    webChromeClient = WebChromeClient()
                    webViewClient = WebViewClient()
                    addJavascriptInterface(
                        ForgeBridge(
                            onReady = { post { viewModel.markForgeWebGlReady(true) } },
                            onTap = {
                                post {
                                    viewModel.setAvatarState(AvatarState.HAPPY)
                                    viewModel.previewVoice()
                                }
                            },
                            onStateAck = { /* State acknowledged by 3D Forge */ }
                        ),
                        "ForgeBridge"
                    )
                    loadUrl("file:///android_asset/forge/forge.html")
                    webViewRef = this
                }
            }
        )

        // Top Floating Telemetry HUD
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = AmethystSurface.copy(alpha = 0.82f),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.6f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${settings.assistantName} · ${avatarSnapshot.state.displayLabel.uppercase()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (avatarSnapshot.isWebGlReady) TelemetryCyan else MistLavender
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("cyber" to "Cyber", "neon" to "Neon", "studio" to "Studio").forEach { (key, label) ->
                    FilterChip(
                        selected = lightingPreset == key,
                        onClick = { lightingPreset = key },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = DeepRoyalContainer,
                            selectedLabelColor = TelemetryCyan
                        )
                    )
                }
                IconButton(
                    onClick = {
                        webViewRef?.evaluateJavascript("window.resetCamera && window.resetCamera();", null)
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("forge_reset_camera_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.CenterFocusStrong,
                        contentDescription = "Reset 3D camera",
                        tint = Color.White
                    )
                }
            }
        }

        // Bottom Interactive Avatar Control Dock (all 9 states + Live Voice Talk)
        YasminGlowCard(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            glowAlpha = 0.68f,
            containerColor = AmethystSurface.copy(alpha = 0.88f)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "3D Avatar States (Drag avatar to orbit)",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = voiceState.partialTranscript.ifBlank { avatarSnapshot.statusCaption },
                        style = MaterialTheme.typography.bodySmall,
                        color = TelemetryCyan
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (voiceState.isSpeaking) viewModel.stopSpeaking()
                            else viewModel.previewVoice()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("forge_test_lipsync_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepRoyalContainer)
                    ) {
                        Icon(
                            imageVector = if (voiceState.isSpeaking) Icons.Default.Stop else Icons.Default.VolumeUp,
                            contentDescription = "Test avatar lip-sync",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (voiceState.isSpeaking) "Stop" else "Lip-Sync")
                    }
                    Button(
                        onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("forge_talk_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (voiceState.isListening) EmeraldOnline else ElectricViolet
                        )
                    ) {
                        Icon(
                            imageVector = if (voiceState.isListening) Icons.Default.Stop else Icons.Default.Mic,
                            contentDescription = "Talk to 3D avatar",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (voiceState.isListening) "Listening" else "Talk")
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AvatarState.entries.forEach { state ->
                    FilterChip(
                        selected = avatarSnapshot.state == state,
                        onClick = { viewModel.setAvatarState(state) },
                        modifier = Modifier.testTag("avatar_state_${state.jsKey}"),
                        label = {
                            Text(
                                text = state.displayLabel,
                                style = MaterialTheme.typography.labelSmall
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricViolet,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
        }
    }
}
