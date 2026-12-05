package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.core.AvatarState
import com.example.ui.components.YasminGlowCard
import com.example.ui.components.YasminPlasmaOrb
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel

@Composable
fun AboutScreen(
    viewModel: YasminViewModel,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val memoryCount by viewModel.memoryCount.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val avatarSnapshot by viewModel.avatarSnapshot.collectAsStateWithLifecycle()
    val perms by viewModel.permissionStatus.collectAsStateWithLifecycle()
    val keystoreReady = remember { viewModel.isKeystoreReady() }

    var showWipeConfirm by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF140B29), ObsidianVoid, ObsidianVoid))
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Identity Hero Card
            YasminGlowCard(modifier = Modifier.fillMaxWidth(), glowAlpha = 0.7f) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    YasminPlasmaOrb(
                        avatarState = AvatarState.HAPPY,
                        audioLevel = 0.1f,
                        glowIntensity = settings.glowIntensity,
                        size = 76.dp
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "${settings.assistantName} AI",
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = "Personal Android Operating Assistant · v${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TelemetryCyan
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "LiaNova Architecture · 5-Tab Workspace · 3D Forge WebGL · Multi-Provider AI",
                            style = MaterialTheme.typography.bodySmall,
                            color = MistLavender
                        )
                    }
                }
            }

            // Live System Diagnostics
            YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                Text("System Diagnostics", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                DiagnosticLine("Primary Cloud AI", "Firebase AI Logic (Gemini 4 Hydrogen / 3.5 Flash-Lite)")
                DiagnosticLine("Android Keystore (AES-256-GCM)", if (keystoreReady) "Active & Verified" else "Unavailable", keystoreReady)
                DiagnosticLine("Permanent Room Memory", "$memoryCount memories · ${conversations.size} chat threads", true)
                DiagnosticLine("3D Forge WebGL Engine", if (avatarSnapshot.isWebGlReady) "Initialized (9 Avatar States)" else "Ready on 3D Forge tab", true)
                DiagnosticLine("Accessibility Control", if (perms.accessibilityEnabled) "Enabled" else "Opt-in (Disabled)", perms.accessibilityEnabled)
                DiagnosticLine("Voice Keyboard (IME)", if (perms.voiceKeyboardEnabled) "Enabled" else "Opt-in (Disabled)", perms.voiceKeyboardEnabled)
            }

            // Security, Privacy & Client-Side Key Limitation Notice
            YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = EmeraldOnline)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Security & Privacy Architecture", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "• Gemini runs through Firebase AI Logic with App Check — no Gemini API key is ever hardcoded or packaged in the APK.\n" +
                        "• Optional Groq & ElevenLabs keys are encrypted locally via Android Keystore (AES-256-GCM) and never written to logs or Git.\n" +
                        "• Client-Side Limitation: Even when encrypted at rest, any API key sent directly from a mobile device can be inspected on rooted hardware. For public production releases, route third-party requests through a secure backend proxy (such as Cloud Run or Firebase Functions).\n" +
                        "• All device automation requires explicit user confirmation and strictly ignores password fields and banking flows.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MistLavender
                )
            }

            // Beginner Quick Guide (Simple Hindi + English)
            YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                Text("Beginner Quick Guide (सरल हिंदी)", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "1. Home टैब में टाइप करें या फोटो चुनकर Gemini से पूछें।\n" +
                        "2. 3D Forge टैब में YASMIN के 3D अवतार को घुमाकर देखें और 9 एक्सप्रेशन टेस्ट करें।\n" +
                        "3. Voice AI टैब में गोले (Orb) पर टैप करके हिंदी, इंग्लिश या Hinglish में बात करें।\n" +
                        "4. Settings टैब में 11 Personality बदलें, Groq/ElevenLabs keys जोड़ें, Memory एक्सपोर्ट करें और Voice Keyboard चालू करें।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MistLavender
                )
            }

            // Data Deletion Control
            OutlinedButton(
                onClick = { showWipeConfirm = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wipe_all_data_button"),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = NeonRoseError)
            ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Clear All Local Chats, Memories & Encrypted Keys")
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("Erase All Local Data?") },
            text = {
                Text("This permanently deletes all saved Room conversations, permanent memories, settings, and encrypted third-party API keys on this device.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.wipeAllLocalData()
                        showWipeConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonRoseError)
                ) { Text("Delete Everything") }
            },
            dismissButton = {
                TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DiagnosticLine(label: String, value: String, highlight: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MistLavender)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlight) EmeraldOnline else TelemetryCyan
        )
    }
}
