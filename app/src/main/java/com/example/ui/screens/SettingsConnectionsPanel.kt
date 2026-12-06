package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.AiProviderType
import com.example.ui.components.StatusPill
import com.example.ui.components.YasminGlowCard
import com.example.ui.theme.AmethystSurfaceHigh
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel

/**
 * Exact 3-Card Connections screen matching the LIA screenshots:
 * 1. Voice - Gemini key (optional user Gemini key + built-in Firebase AI Logic always ready)
 * 2. Chat - Groq keys (comma-separated multi-key rotation)
 * 3. Voice - ElevenLabs key (optional)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConnectionsSubPanel(viewModel: YasminViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val health by viewModel.providersHealth.collectAsStateWithLifecycle()
    val savedGeminiKey by viewModel.geminiApiKey.collectAsStateWithLifecycle()
    val savedGroqKeys by viewModel.groqKeys.collectAsStateWithLifecycle()
    val savedElevenKey by viewModel.elevenLabsKey.collectAsStateWithLifecycle()

    var geminiInput by remember(savedGeminiKey) { mutableStateOf(savedGeminiKey) }
    var showGemini by remember { mutableStateOf(false) }

    var groqInput by remember(savedGroqKeys) { mutableStateOf(savedGroqKeys.joinToString(", ")) }
    var showGroq by remember { mutableStateOf(false) }

    var elevenInput by remember(savedElevenKey) { mutableStateOf(savedElevenKey) }
    var showEleven by remember { mutableStateOf(false) }

    fun openExternal(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Active Chat Engine Selector
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Text("Active AI Engine", style = MaterialTheme.typography.titleSmall, color = StarlightWhite, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiProviderType.entries.forEach { provider ->
                    FilterChip(
                        selected = settings.activeProvider == provider,
                        onClick = { viewModel.updateSettings { it.copy(activeProvider = provider) } },
                        label = { Text(provider.label) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "All API keys you save here are encrypted on-device using Android Keystore (AES-256-GCM).",
                style = MaterialTheme.typography.labelSmall,
                color = MistLavender
            )
        }

        // CARD 1: Voice - Gemini key
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Key, contentDescription = null, tint = PlasmaOrchid, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Voice - Gemini key", style = MaterialTheme.typography.titleMedium, color = StarlightWhite, fontWeight = FontWeight.Bold)
                }
                StatusPill(status = health.gemini.status)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = health.gemini.detail,
                style = MaterialTheme.typography.bodySmall,
                color = TelemetryCyan
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Gemini Live & Chat Model",
                style = MaterialTheme.typography.labelMedium,
                color = MistLavender,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "gemini-3.8-flash" to "Gemini 3.8 Live",
                    "gemini-4-hydrogen" to "Gemini 4",
                    "gemini-3.5-flash-lite" to "3.5 Fast Lite"
                ).forEach { (modelId, label) ->
                    FilterChip(
                        selected = settings.geminiModel == modelId,
                        onClick = {
                            viewModel.updateSettings {
                                it.copy(
                                    geminiModel = modelId,
                                    voiceModel = "$label ($modelId)"
                                )
                            }
                        },
                        label = { Text(label) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Tip: Agar aapne APK bahar (GitHub Actions / sideload) se install kiya hai, toh apni free Google AI Studio Gemini key yahan paste karein taaki Gemini 3.8 Live bina rukawat chale.",
                style = MaterialTheme.typography.labelSmall,
                color = MistLavender
            )
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = geminiInput,
                onValueChange = { geminiInput = it },
                label = { Text("Paste Gemini API key (AIza...)") },
                placeholder = { Text("Optional — built-in Gemini already works!") },
                singleLine = true,
                visualTransformation = if (showGemini) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showGemini = !showGemini }) {
                        Icon(
                            imageVector = if (showGemini) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = "Toggle visibility",
                            tint = MistLavender
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricViolet,
                    unfocusedBorderColor = GlowingBorderColor,
                    focusedContainerColor = AmethystSurfaceHigh,
                    unfocusedContainerColor = AmethystSurfaceHigh
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("connections_gemini_key_input")
            )

            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    viewModel.saveGeminiKey(geminiInput)
                    Toast.makeText(context, "Gemini key encrypted & saved!", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_gemini_key_btn")
            ) {
                Text("Save Gemini key", fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { viewModel.testGeminiConnection() },
                    enabled = !health.isTestingGemini,
                    modifier = Modifier.weight(1f).testTag("test_gemini_btn")
                ) {
                    if (health.isTestingGemini) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Test Connection")
                    }
                }
                if (savedGeminiKey.isNotBlank()) {
                    OutlinedButton(
                        onClick = {
                            geminiInput = ""
                            viewModel.deleteGeminiKey()
                            Toast.makeText(context, "Custom Gemini key removed (built-in active)", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Remove Key", color = NeonRoseError)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { openExternal("https://aistudio.google.com/apikey") }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = PlasmaOrchid, modifier = Modifier.size(16.dp))
                Text("Get a free key at Google AI Studio", style = MaterialTheme.typography.labelLarge, color = PlasmaOrchid)
            }
        }

        // CARD 2: Chat - Groq keys (comma-separated multi-key rotation)
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Key, contentDescription = null, tint = TelemetryCyan, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Chat - Groq keys", style = MaterialTheme.typography.titleMedium, color = StarlightWhite, fontWeight = FontWeight.Bold)
                }
                StatusPill(status = health.groq.status)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Paste one or multiple comma-separated Groq API keys for automatic rate-limit failover (${savedGroqKeys.size} saved).",
                style = MaterialTheme.typography.bodySmall,
                color = MistLavender
            )
            Spacer(Modifier.height(4.dp))
            Text(text = health.groq.detail, style = MaterialTheme.typography.labelSmall, color = TelemetryCyan)
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = groqInput,
                onValueChange = { groqInput = it },
                label = { Text("Groq API key(s) — comma separated") },
                placeholder = { Text("gsk_key1, gsk_key2...") },
                minLines = 2,
                maxLines = 4,
                visualTransformation = if (showGroq) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showGroq = !showGroq }) {
                        Icon(
                            imageVector = if (showGroq) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = "Toggle visibility",
                            tint = MistLavender
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricViolet,
                    unfocusedBorderColor = GlowingBorderColor,
                    focusedContainerColor = AmethystSurfaceHigh,
                    unfocusedContainerColor = AmethystSurfaceHigh
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("connections_groq_keys_input")
            )

            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    val count = viewModel.saveGroqKeysCommaSeparated(groqInput)
                    Toast.makeText(context, "$count Groq key(s) encrypted & saved!", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_groq_keys_btn")
            ) {
                Text("Save Groq keys", fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { viewModel.testGroqConnection() },
                enabled = !health.isTestingGroq && savedGroqKeys.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().testTag("test_groq_btn")
            ) {
                if (health.isTestingGroq) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("Test Groq Connection")
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { openExternal("https://console.groq.com/keys") }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = PlasmaOrchid, modifier = Modifier.size(16.dp))
                Text("Get a free key at Groq", style = MaterialTheme.typography.labelLarge, color = PlasmaOrchid)
            }
        }

        // CARD 3: Voice - ElevenLabs key (optional)
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Key, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Voice - ElevenLabs key (optional)", style = MaterialTheme.typography.titleMedium, color = StarlightWhite, fontWeight = FontWeight.Bold)
                }
                StatusPill(status = health.elevenLabs.status)
            }
            Spacer(Modifier.height(6.dp))
            Text(text = health.elevenLabs.detail, style = MaterialTheme.typography.bodySmall, color = MistLavender)
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = elevenInput,
                onValueChange = { elevenInput = it },
                label = { Text("ElevenLabs API key (sk_...)") },
                singleLine = true,
                visualTransformation = if (showEleven) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showEleven = !showEleven }) {
                        Icon(
                            imageVector = if (showEleven) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = "Toggle visibility",
                            tint = MistLavender
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricViolet,
                    unfocusedBorderColor = GlowingBorderColor,
                    focusedContainerColor = AmethystSurfaceHigh,
                    unfocusedContainerColor = AmethystSurfaceHigh
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("connections_elevenlabs_input")
            )

            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    viewModel.saveElevenLabsKey(elevenInput)
                    Toast.makeText(context, "ElevenLabs key encrypted & saved!", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("save_elevenlabs_key_btn")
            ) {
                Text("Save ElevenLabs key", fontWeight = FontWeight.SemiBold)
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Use ElevenLabs Neural Voice", style = MaterialTheme.typography.bodyMedium, color = StarlightWhite)
                Switch(
                    checked = settings.elevenLabsEnabled,
                    enabled = savedElevenKey.isNotBlank(),
                    onCheckedChange = { enabled ->
                        viewModel.updateSettings { it.copy(elevenLabsEnabled = enabled) }
                    }
                )
            }

            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = { viewModel.testElevenLabsConnection() },
                enabled = !health.isTestingElevenLabs && savedElevenKey.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("test_elevenlabs_btn")
            ) {
                if (health.isTestingElevenLabs) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("Test ElevenLabs Connection")
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { openExternal("https://elevenlabs.io") }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, tint = PlasmaOrchid, modifier = Modifier.size(16.dp))
                Text("Get a key at ElevenLabs", style = MaterialTheme.typography.labelLarge, color = PlasmaOrchid)
            }
        }
    }
}
