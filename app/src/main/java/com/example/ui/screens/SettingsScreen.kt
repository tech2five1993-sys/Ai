package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.GeminiManager
import com.example.ai.GroqManager
import com.example.core.AiProviderType
import com.example.core.PersonalityMode
import com.example.core.ResponseStyle
import com.example.core.YasminLanguage
import com.example.ui.components.StatusPill
import com.example.ui.components.YasminGlowCard
import com.example.ui.theme.AmethystSurfaceHigh
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel
import com.example.voice.ElevenLabsManager

private enum class SettingsTab(val label: String) {
    PERSONALITY("Personality"),
    PROVIDERS("AI & Keys"),
    MEMORY("Memory"),
    LISTENING("Voice & UI"),
    CONTROLS("Control & Rooms")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: YasminViewModel,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val providersHealth by viewModel.providersHealth.collectAsStateWithLifecycle()
    val groqKeys by viewModel.groqKeys.collectAsStateWithLifecycle()
    val elevenLabsKey by viewModel.elevenLabsKey.collectAsStateWithLifecycle()
    val activeGroqIndex by viewModel.activeGroqKeyIndex.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf(SettingsTab.PERSONALITY) }

    // Key entry dialogs
    var showAddGroqDialog by remember { mutableStateOf(false) }
    var editingGroqIndex by remember { mutableStateOf<Int?>(null) }
    var groqKeyInput by remember { mutableStateOf("") }

    var showElevenKeyDialog by remember { mutableStateOf(false) }
    var elevenKeyInput by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        viewModel.refreshPermissions()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(Color(0xFF130A26), ObsidianVoid, ObsidianVoid))
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
        ) {
            // Header
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    text = "Settings & Connection Hub",
                    style = MaterialTheme.typography.headlineSmall
                )
                Text(
                    text = "Personality · Encrypted Keys · Room Memory · Phone Control",
                    style = MaterialTheme.typography.labelSmall,
                    color = TelemetryCyan
                )
            }

            // Section Selector Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SettingsTab.entries.forEach { tab ->
                    FilterChip(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        modifier = Modifier.testTag("settings_tab_${tab.name.lowercase()}"),
                        label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricViolet,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (selectedTab) {
                    SettingsTab.PERSONALITY -> {
                        var nameDraft by remember(settings.assistantName) { mutableStateOf(settings.assistantName) }
                        var customDraft by remember(settings.customInstructions) { mutableStateOf(settings.customInstructions) }

                        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Assistant Identity", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = nameDraft,
                                    onValueChange = { nameDraft = it },
                                    label = { Text("Assistant Name") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("assistant_name_input")
                                )
                                Button(
                                    onClick = {
                                        viewModel.updateSettings { it.copy(assistantName = nameDraft) }
                                    },
                                    modifier = Modifier.minimumInteractiveComponentSize(),
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                                ) {
                                    Text("Save")
                                }
                            }
                        }

                        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Personality Mode (11 Options)", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PersonalityMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = settings.personality == mode,
                                        onClick = { viewModel.updateSettings { it.copy(personality = mode) } },
                                        modifier = Modifier.testTag("personality_${mode.name.lowercase()}"),
                                        label = { Text(mode.label, style = MaterialTheme.typography.labelSmall) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ElectricViolet,
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = settings.personality.promptDirective,
                                style = MaterialTheme.typography.bodySmall,
                                color = TelemetryCyan
                            )
                        }

                        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Language & Response Style", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Language", style = MaterialTheme.typography.labelMedium, color = MistLavender)
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                YasminLanguage.entries.forEach { lang ->
                                    FilterChip(
                                        selected = settings.language == lang,
                                        onClick = { viewModel.updateSettings { it.copy(language = lang) } },
                                        label = { Text(lang.label, style = MaterialTheme.typography.labelSmall) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = DeepRoyalContainer,
                                            selectedLabelColor = TelemetryCyan
                                        )
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text("Response Style", style = MaterialTheme.typography.labelMedium, color = MistLavender)
                            Spacer(modifier = Modifier.height(6.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ResponseStyle.entries.forEach { style ->
                                    FilterChip(
                                        selected = settings.responseStyle == style,
                                        onClick = { viewModel.updateSettings { it.copy(responseStyle = style) } },
                                        label = { Text(style.label, style = MaterialTheme.typography.labelSmall) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = DeepRoyalContainer,
                                            selectedLabelColor = TelemetryCyan
                                        )
                                    )
                                }
                            }
                        }

                        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Custom Instructions", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = customDraft,
                                onValueChange = { customDraft = it },
                                label = { Text("Editable system instructions for ${settings.assistantName}") },
                                minLines = 3,
                                maxLines = 6,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("custom_instructions_input")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    viewModel.updateSettings { it.copy(customInstructions = customDraft) }
                                },
                                modifier = Modifier.align(Alignment.End),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                            ) {
                                Text("Save Instructions")
                            }
                        }
                    }

                    SettingsTab.PROVIDERS -> {
                        // Active Brain Switcher
                        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Active Primary AI Brain", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AiProviderType.entries.forEach { provider ->
                                    FilterChip(
                                        selected = settings.activeProvider == provider,
                                        onClick = { viewModel.updateSettings { it.copy(activeProvider = provider) } },
                                        modifier = Modifier.testTag("provider_select_${provider.name.lowercase()}"),
                                        label = { Text(provider.label, style = MaterialTheme.typography.labelSmall) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ElectricViolet,
                                            selectedLabelColor = Color.White
                                        )
                                    )
                                }
                            }
                        }

                        // A. GEMINI (Firebase AI Logic — Zero Key!)
                        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Gemini (Firebase AI Logic)", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Keyless App Check authentication · Streaming & Vision",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MistLavender
                                    )
                                }
                                StatusPill(status = providersHealth.gemini.status)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = providersHealth.gemini.detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = TelemetryCyan
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(
                                    GeminiManager.MODEL_PRIMARY to "gemini-4-hydrogen",
                                    GeminiManager.MODEL_FAST_LITE to "gemini-3.5-flash-lite"
                                ).forEach { (modelId, label) ->
                                    FilterChip(
                                        selected = settings.geminiModel == modelId,
                                        onClick = { viewModel.updateSettings { it.copy(geminiModel = modelId) } },
                                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = { viewModel.testGeminiConnection() },
                                enabled = !providersHealth.isTestingGemini,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("test_gemini_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                            ) {
                                if (providersHealth.isTestingGemini) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text("Test Gemini Connection")
                            }
                        }

                        // B. GROQ (Multi-Key Encrypted Pool + Rotation)
                        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Groq Fast Chat (Multi-Key)", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Key rotation on HTTP 429 + Gemini automatic fallback",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MistLavender
                                    )
                                }
                                StatusPill(status = providersHealth.groq.status)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = providersHealth.groq.detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = TelemetryCyan
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            // Groq Model Selector
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                GroqManager.SUPPORTED_MODELS.forEach { model ->
                                    FilterChip(
                                        selected = settings.groqModel == model,
                                        onClick = { viewModel.updateSettings { it.copy(groqModel = model) } },
                                        label = { Text(model, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            groqKeys.forEachIndexed { idx, key ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = AmethystSurfaceHigh,
                                    border = BorderStroke(
                                        1.dp,
                                        if (idx == activeGroqIndex) TelemetryCyan.copy(alpha = 0.6f) else Color.Transparent
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.VpnKey, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Key #${idx + 1}" + if (idx == activeGroqIndex) " (Active)" else "", style = MaterialTheme.typography.labelSmall, color = TelemetryCyan)
                                            Text(viewModel.maskKey(key), style = MaterialTheme.typography.bodySmall)
                                        }
                                        IconButton(onClick = {
                                            editingGroqIndex = idx
                                            groqKeyInput = ""
                                            showAddGroqDialog = true
                                        }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Update Groq key", tint = MistLavender)
                                        }
                                        IconButton(onClick = { viewModel.removeGroqKey(idx) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete Groq key", tint = NeonRoseError)
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = {
                                        editingGroqIndex = null
                                        groqKeyInput = ""
                                        showAddGroqDialog = true
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("add_groq_key_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Add Key")
                                }
                                Button(
                                    onClick = { viewModel.testGroqConnection() },
                                    enabled = !providersHealth.isTestingGroq,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("test_groq_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                                ) {
                                    if (providersHealth.isTestingGroq) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                                        Spacer(modifier = Modifier.width(6.dp))
                                    }
                                    Text("Validate Keys")
                                }
                            }
                        }

                        // C. ELEVENLABS (Natural Female Voice + Android TTS Fallback)
                        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("ElevenLabs Natural Voice", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        text = "Falls back to Android TTS when disabled or unconfigured",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MistLavender
                                    )
                                }
                                StatusPill(status = providersHealth.elevenLabs.status)
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Enable ElevenLabs Voice", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = settings.elevenLabsEnabled,
                                    onCheckedChange = { enabled ->
                                        viewModel.updateSettings { it.copy(elevenLabsEnabled = enabled) }
                                    },
                                    modifier = Modifier.testTag("elevenlabs_enable_switch")
                                )
                            }
                            Text(
                                text = "Stored Key: ${viewModel.maskKey(elevenLabsKey)} · ${providersHealth.elevenLabs.detail}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TelemetryCyan
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ElevenLabsManager.VOICE_PRESETS.forEach { preset ->
                                    FilterChip(
                                        selected = settings.elevenLabsVoiceId == preset.id,
                                        onClick = {
                                            viewModel.updateSettings {
                                                it.copy(
                                                    elevenLabsVoiceId = preset.id,
                                                    elevenLabsVoiceName = preset.name
                                                )
                                            }
                                        },
                                        label = { Text(preset.name, style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        elevenKeyInput = ""
                                        showElevenKeyDialog = true
                                    },
                                    modifier = Modifier.testTag("save_elevenlabs_key_button")
                                ) {
                                    Text(if (elevenLabsKey.isBlank()) "Save Key" else "Update Key")
                                }
                                if (elevenLabsKey.isNotBlank()) {
                                    OutlinedButton(onClick = { viewModel.deleteElevenLabsKey() }) {
                                        Text("Delete Key", color = NeonRoseError)
                                    }
                                }
                                OutlinedButton(onClick = { viewModel.previewVoice() }) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Preview")
                                }
                                Button(
                                    onClick = { viewModel.testElevenLabsConnection() },
                                    enabled = !providersHealth.isTestingElevenLabs,
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Test")
                                }
                            }
                        }
                    }

                    SettingsTab.MEMORY -> {
                        PermanentMemoryPanel(viewModel = viewModel)
                    }

                    SettingsTab.LISTENING -> {
                        ListeningAndLookFeelPanel(viewModel = viewModel)
                    }

                    SettingsTab.CONTROLS -> {
                        ControlsAndRoomsPanel(viewModel = viewModel)
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }

    // Add / Update Groq Key Dialog
    if (showAddGroqDialog) {
        AlertDialog(
            onDismissRequest = { showAddGroqDialog = false },
            title = { Text(if (editingGroqIndex == null) "Add Groq API Key" else "Update Groq Key #${editingGroqIndex!! + 1}") },
            text = {
                Column {
                    Text(
                        text = "Encrypted locally with Android Keystore (AES-256-GCM).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MistLavender
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = groqKeyInput,
                        onValueChange = { groqKeyInput = it },
                        label = { Text("Groq API Key (gsk_...)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val idx = editingGroqIndex
                        if (idx == null) viewModel.addGroqKey(groqKeyInput)
                        else viewModel.updateGroqKey(idx, groqKeyInput)
                        showAddGroqDialog = false
                    }
                ) { Text("Save Encrypted") }
            },
            dismissButton = {
                TextButton(onClick = { showAddGroqDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Save / Update ElevenLabs Key Dialog
    if (showElevenKeyDialog) {
        AlertDialog(
            onDismissRequest = { showElevenKeyDialog = false },
            title = { Text("Save ElevenLabs API Key") },
            text = {
                Column {
                    Text(
                        text = "Stored securely inside Android Keystore. Used only when ElevenLabs Voice is enabled.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MistLavender
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = elevenKeyInput,
                        onValueChange = { elevenKeyInput = it },
                        label = { Text("ElevenLabs xi-api-key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveElevenLabsKey(elevenKeyInput)
                        showElevenKeyDialog = false
                    }
                ) { Text("Save Encrypted") }
            },
            dismissButton = {
                TextButton(onClick = { showElevenKeyDialog = false }) { Text("Cancel") }
            }
        )
    }
}
