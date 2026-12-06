package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SentimentVerySatisfied
import androidx.compose.material.icons.filled.TheaterComedy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.PersonalityMode
import com.example.core.ResponseStyle
import com.example.core.VoiceGender
import com.example.core.VoicePreset
import com.example.core.YasminLanguage
import com.example.ui.components.YasminGlowCard
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.AmethystSurfaceHigh
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeumorphicOnAccentWhite
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VoiceAndLanguageSubPanel(
    viewModel: YasminViewModel,
    onOpenPersonalityScreen: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val elevenVoices by viewModel.elevenLabsVoices.collectAsStateWithLifecycle()
    val isLoadingEleven by viewModel.isLoadingElevenLabsVoices.collectAsStateWithLifecycle()
    val elevenStatus by viewModel.elevenLabsVoicesStatus.collectAsStateWithLifecycle()
    val elevenKey by viewModel.elevenLabsKey.collectAsStateWithLifecycle()
    val systemVoices by viewModel.systemTtsVoices.collectAsStateWithLifecycle()

    var showAssistantNameDialog by remember { mutableStateOf(false) }
    var showVoicePickerModal by remember { mutableStateOf(false) }
    var wakeWordDraft by remember(settings.wakeWord) { mutableStateOf(settings.wakeWord) }
    var localVoiceNotice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.refreshSystemTtsVoices()
    }

    val genderFilter = settings.voiceGenderFilter
    val filteredEleven = remember(elevenVoices, genderFilter) {
        if (genderFilter == VoiceGender.ALL) elevenVoices
        else elevenVoices.filter { it.gender == genderFilter }
    }
    val filteredSystem = remember(systemVoices, genderFilter) {
        if (genderFilter == VoiceGender.ALL) systemVoices
        else systemVoices.filter { it.gender == genderFilter }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Identity & Personality group
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            SettingsActionTile(
                title = "Assistant name",
                subtitle = settings.assistantName,
                icon = Icons.Filled.AutoAwesome,
                onClick = { showAssistantNameDialog = true },
                testTag = "voice_assistant_name_row"
            )
            Spacer(Modifier.height(10.dp))
            SettingsActionTile(
                title = "Personality",
                subtitle = "${settings.personality.label} — ${settings.personality.subtitle}",
                icon = Icons.Filled.SentimentVerySatisfied,
                onClick = onOpenPersonalityScreen,
                testTag = "voice_personality_row"
            )
            Spacer(Modifier.height(12.dp))
            Text("Language", style = MaterialTheme.typography.labelMedium, color = TelemetryCyan)
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                YasminLanguage.entries.forEach { lang ->
                    FilterChip(
                        selected = settings.language == lang,
                        onClick = { viewModel.updateSettings { it.copy(language = lang) } },
                        label = { Text(lang.label) }
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("Response style", style = MaterialTheme.typography.labelMedium, color = TelemetryCyan)
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ResponseStyle.entries.forEach { style ->
                    FilterChip(
                        selected = settings.responseStyle == style,
                        onClick = { viewModel.updateSettings { it.copy(responseStyle = style) } },
                        label = { Text(style.label) }
                    )
                }
            }
        }

        // MALE & FEMALE MULTI-VOICE CONTROLS
        Text(
            "MALE & FEMALE VOICE ENGINE",
            style = MaterialTheme.typography.labelMedium,
            color = MistLavender,
            modifier = Modifier.padding(start = 6.dp)
        )
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                "Filter Voices by Gender (Male / Female)",
                style = MaterialTheme.typography.labelMedium,
                color = TelemetryCyan
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                VoiceGender.entries.forEach { gender ->
                    FilterChip(
                        selected = genderFilter == gender,
                        onClick = {
                            viewModel.updateSettings { current ->
                                val switchedVoice = if (gender != VoiceGender.ALL && current.selectedVoice.gender != gender) {
                                    VoicePreset.entries.firstOrNull { it.gender == gender } ?: current.selectedVoice
                                } else {
                                    current.selectedVoice
                                }
                                current.copy(
                                    voiceGenderFilter = gender,
                                    selectedVoice = switchedVoice,
                                    selectedSystemVoiceName = if (switchedVoice != current.selectedVoice) "" else current.selectedSystemVoiceName
                                )
                            }
                            localVoiceNotice = when (gender) {
                                VoiceGender.FEMALE -> "Female voice mode active — Test Voice dabakar suniye!"
                                VoiceGender.MALE -> "Male voice mode active — Test Voice dabakar suniye!"
                                VoiceGender.ALL -> "All Male & Female voices shown."
                            }
                        },
                        label = { Text(gender.label) },
                        modifier = Modifier.testTag("gender_filter_${gender.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            SettingsActionTile(
                title = "Gemini / Groq Built-in Voices",
                subtitle = "${settings.selectedVoice.displayName} · ${settings.selectedVoice.trait} (${settings.selectedVoice.gender.label})",
                icon = Icons.Filled.RecordVoiceOver,
                onClick = { showVoicePickerModal = true },
                testTag = "open_14_voice_modal"
            )

            Spacer(Modifier.height(12.dp))
            Text(
                "Speech Speed (Rate): ${"%.2f".format(settings.speechSpeed)}x",
                style = MaterialTheme.typography.labelSmall,
                color = TelemetryCyan
            )
            Slider(
                value = settings.speechSpeed,
                onValueChange = { v -> viewModel.updateSettings { it.copy(speechSpeed = v) } },
                valueRange = 0.65f..1.65f
            )
            Text(
                "Voice Pitch: ${"%.2f".format(settings.voicePitch)}x",
                style = MaterialTheme.typography.labelSmall,
                color = TelemetryCyan
            )
            Slider(
                value = settings.voicePitch,
                onValueChange = { v -> viewModel.updateSettings { it.copy(voicePitch = v) } },
                valueRange = 0.65f..1.45f
            )
            Text(
                "Voice Volume: ${(settings.voiceVolume * 100).toInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = TelemetryCyan
            )
            Slider(
                value = settings.voiceVolume,
                onValueChange = { v -> viewModel.updateSettings { it.copy(voiceVolume = v) } },
                valueRange = 0.2f..1.0f
            )

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = { viewModel.previewVoice() },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricViolet,
                    contentColor = NeumorphicOnAccentWhite
                ),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth().testTag("voice_test_now_btn")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Test Selected Voice Now (${settings.selectedVoice.displayName})")
            }
            if (!localVoiceNotice.isNullOrBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(localVoiceNotice!!, style = MaterialTheme.typography.labelSmall, color = EmeraldOnline)
            }
        }

        // ELEVENLABS LIVE VOICES (GET /v1/voices · Male & Female · Multilingual v2)
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "ElevenLabs Neural Voices",
                        style = MaterialTheme.typography.titleMedium,
                        color = StarlightWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Hindi & English Multilingual v2 (${filteredEleven.size} voices)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MistLavender
                    )
                }
                Switch(
                    checked = settings.elevenLabsEnabled,
                    enabled = elevenKey.isNotBlank(),
                    onCheckedChange = { enabled ->
                        viewModel.updateSettings { it.copy(elevenLabsEnabled = enabled) }
                    }
                )
            }

            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { viewModel.fetchElevenLabsVoices() },
                enabled = !isLoadingEleven,
                modifier = Modifier.fillMaxWidth().testTag("fetch_elevenlabs_voices_btn")
            ) {
                if (isLoadingEleven) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("Fetching live voices...")
                } else {
                    Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Fetch Live Voices from ElevenLabs API")
                }
            }
            if (!elevenStatus.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(elevenStatus!!, style = MaterialTheme.typography.labelSmall, color = TelemetryCyan)
            }

            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                filteredEleven.take(12).forEach { voice ->
                    val isSelected = settings.elevenLabsEnabled && settings.elevenLabsVoiceId == voice.id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isSelected) DeepRoyalContainer.copy(alpha = 0.85f) else AmethystSurfaceHigh.copy(alpha = 0.55f))
                            .clickable {
                                if (elevenKey.isBlank()) {
                                    localVoiceNotice = "ElevenLabs voice chalane ke liye Settings -> Connections mein ElevenLabs API key save karein."
                                } else {
                                    viewModel.updateSettings {
                                        it.copy(
                                            elevenLabsEnabled = true,
                                            elevenLabsVoiceId = voice.id,
                                            elevenLabsVoiceName = "${voice.name} (${voice.gender.label})"
                                        )
                                    }
                                    viewModel.previewElevenLabsVoice(voice)
                                    localVoiceNotice = "ElevenLabs voice switched to ${voice.name}!"
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(DeepRoyalContainer)
                                .clickable { viewModel.previewElevenLabsVoice(voice) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Test ${voice.name}", tint = PlasmaOrchid, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${voice.name} · ${voice.gender.label}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = StarlightWhite,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "${voice.style} · ${voice.accent}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MistLavender
                            )
                        }
                        if (isSelected) {
                            Icon(Icons.Filled.Check, contentDescription = "Selected", tint = EmeraldOnline, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }

        // SYSTEM HINDI (hi-IN) & ENGLISH (en-IN) MALE/FEMALE NEURAL VOICES
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Android Hindi & English Voices",
                        style = MaterialTheme.typography.titleMedium,
                        color = StarlightWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "hi-IN & en-IN Male/Female system voices (${filteredSystem.size} found)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MistLavender
                    )
                }
                IconButton(onClick = { viewModel.refreshSystemTtsVoices() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh voices", tint = PlasmaOrchid)
                }
            }
            Spacer(Modifier.height(8.dp))
            if (filteredSystem.isEmpty()) {
                Text(
                    "Default system voice active. Phone Settings -> Text-to-Speech mein Hindi/English voice pack install kar sakte hain.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MistLavender
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    filteredSystem.take(12).forEach { sv ->
                        val isSelected = !settings.elevenLabsEnabled && settings.selectedSystemVoiceName == sv.voiceName
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isSelected) DeepRoyalContainer.copy(alpha = 0.85f) else AmethystSurfaceHigh.copy(alpha = 0.55f))
                                .clickable {
                                    viewModel.updateSettings {
                                        it.copy(
                                            elevenLabsEnabled = false,
                                            selectedSystemVoiceName = sv.voiceName
                                        )
                                    }
                                    viewModel.previewSystemVoice(sv)
                                    localVoiceNotice = "System voice active: ${sv.displayName}"
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(DeepRoyalContainer)
                                    .clickable { viewModel.previewSystemVoice(sv) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.PlayArrow, contentDescription = "Test ${sv.displayName}", tint = TelemetryCyan, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sv.displayName, style = MaterialTheme.typography.bodySmall, color = StarlightWhite, fontWeight = FontWeight.Medium)
                                Text(if (sv.isNetwork) "HD Neural (Online)" else "Instant Offline Voice", style = MaterialTheme.typography.labelSmall, color = MistLavender)
                            }
                            if (isSelected) {
                                Icon(Icons.Filled.Check, contentDescription = "Selected", tint = EmeraldOnline, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }

        // LISTENING group
        Text(
            "LISTENING",
            style = MaterialTheme.typography.labelMedium,
            color = MistLavender,
            modifier = Modifier.padding(start = 6.dp)
        )
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Listen when the app opens", style = MaterialTheme.typography.bodyMedium, color = StarlightWhite)
                    Text("Start live mic automatically on Home", style = MaterialTheme.typography.labelSmall, color = MistLavender)
                }
                Switch(
                    checked = settings.listenOnAppOpen,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(listenOnAppOpen = v) } }
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Continuous live talk", style = MaterialTheme.typography.bodyMedium, color = StarlightWhite)
                    Text("Automatically listen again after YASMIN finishes speaking", style = MaterialTheme.typography.labelSmall, color = MistLavender)
                }
                Switch(
                    checked = settings.continuousVoiceMode,
                    onCheckedChange = { v -> viewModel.updateSettings { it.copy(continuousVoiceMode = v) } }
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Wake word listening", style = MaterialTheme.typography.bodyMedium, color = StarlightWhite)
                    Text("Say \"${settings.wakeWord}\" to activate", style = MaterialTheme.typography.labelSmall, color = MistLavender)
                }
                Switch(
                    checked = settings.wakeWordEnabled,
                    onCheckedChange = { enabled -> viewModel.toggleWakeWordForeground(enabled) }
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = wakeWordDraft,
                    onValueChange = { wakeWordDraft = it },
                    label = { Text("Wake word phrase") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { viewModel.updateSettings { it.copy(wakeWord = wakeWordDraft) } },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                ) { Text("Save") }
            }
        }
    }

    if (showAssistantNameDialog) {
        var nameDraft by remember(settings.assistantName) { mutableStateOf(settings.assistantName) }
        AlertDialog(
            onDismissRequest = { showAssistantNameDialog = false },
            title = { Text("Assistant name") },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateSettings { it.copy(assistantName = nameDraft) }
                    showAssistantNameDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAssistantNameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showVoicePickerModal) {
        VoicePickerModal(
            currentVoice = settings.selectedVoice,
            initialGenderFilter = settings.voiceGenderFilter,
            onPreview = { preset -> viewModel.previewVoicePreset(preset) },
            onSelect = { preset ->
                viewModel.updateSettings {
                    it.copy(
                        selectedVoice = preset,
                        selectedSystemVoiceName = "",
                        elevenLabsEnabled = false
                    )
                }
                showVoicePickerModal = false
            },
            onDismiss = {
                viewModel.stopSpeaking()
                showVoicePickerModal = false
            }
        )
    }
}

/**
 * 14-Voice Modal with Male & Female filter chips + circular Play preview buttons.
 */
@Composable
fun VoicePickerModal(
    currentVoice: VoicePreset,
    initialGenderFilter: VoiceGender = VoiceGender.ALL,
    onPreview: (VoicePreset) -> Unit,
    onSelect: (VoicePreset) -> Unit,
    onDismiss: () -> Unit
) {
    var pendingVoice by remember { mutableStateOf(currentVoice) }
    var modalFilter by remember { mutableStateOf(initialGenderFilter) }
    val visiblePresets = remember(modalFilter) {
        if (modalFilter == VoiceGender.ALL) VoicePreset.entries
        else VoicePreset.entries.filter { it.gender == modalFilter }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .heightIn(max = 640.dp)
                .border(1.dp, GlowingBorderColor, RoundedCornerShape(28.dp)),
            shape = RoundedCornerShape(28.dp),
            color = AmethystSurface
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text(
                    text = "Voice (Male & Female)",
                    style = MaterialTheme.typography.headlineSmall,
                    color = StarlightWhite,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Tap play to preview any Male or Female voice, then pick your favourite.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MistLavender
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoiceGender.entries.forEach { g ->
                        FilterChip(
                            selected = modalFilter == g,
                            onClick = { modalFilter = g },
                            label = { Text(g.label) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(visiblePresets) { preset ->
                        val selected = preset == pendingVoice
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) DeepRoyalContainer.copy(alpha = 0.85f) else Color.Transparent)
                                .clickable { pendingVoice = preset }
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                                .testTag("voice_option_${preset.name.lowercase()}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(DeepRoyalContainer)
                                    .clickable {
                                        pendingVoice = preset
                                        onPreview(preset)
                                    }
                                    .testTag("play_voice_${preset.name.lowercase()}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = "Preview ${preset.displayName}",
                                    tint = PlasmaOrchid,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = preset.displayName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = StarlightWhite,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = preset.trait,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MistLavender
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = "Selected",
                                    tint = PlasmaOrchid,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = MistLavender)
                    }
                    Spacer(Modifier.width(8.dp))
                    TextButton(
                        onClick = { onSelect(pendingVoice) },
                        modifier = Modifier.testTag("confirm_voice_preset_btn")
                    ) {
                        Text(
                            "Use ${pendingVoice.displayName}",
                            color = PlasmaOrchid,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/**
 * Full-screen 11-Personality Selector.
 */
@Composable
fun PersonalityPickerSubPanel(viewModel: YasminViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    var customDraft by remember(settings.customInstructions) { mutableStateOf(settings.customInstructions) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PersonalityMode.entries.forEach { mode ->
            val selected = settings.personality == mode
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .border(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) ElectricViolet else GlowingBorderColor.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(20.dp)
                    )
                    .clickable {
                        viewModel.updateSettings { it.copy(personality = mode) }
                    }
                    .testTag("personality_card_${mode.name.lowercase()}"),
                shape = RoundedCornerShape(20.dp),
                color = if (selected) DeepRoyalContainer.copy(alpha = 0.72f) else AmethystSurface
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(ElectricViolet.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = personalityIcon(mode),
                            contentDescription = mode.label,
                            tint = PlasmaOrchid,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mode.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = StarlightWhite,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = mode.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MistLavender
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Selected",
                            tint = ElectricViolet,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }

        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Text("Create your custom personality", style = MaterialTheme.typography.titleSmall, color = StarlightWhite, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = customDraft,
                onValueChange = { customDraft = it },
                label = { Text("Custom behavior instructions") },
                placeholder = { Text("e.g. Call me Boss, speak sweet Hinglish, be super witty...") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    viewModel.updateSettings {
                        it.copy(
                            personality = PersonalityMode.CUSTOM,
                            customInstructions = customDraft
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Custom Personality")
            }
        }
    }
}

private fun personalityIcon(mode: PersonalityMode): ImageVector = when (mode) {
    PersonalityMode.NORMAL -> Icons.Filled.Face
    PersonalityMode.FRIENDLY -> Icons.Filled.SentimentVerySatisfied
    PersonalityMode.PROFESSIONAL -> Icons.Filled.Work
    PersonalityMode.FUNNY -> Icons.Filled.TheaterComedy
    PersonalityMode.COMPANION -> Icons.Filled.AutoAwesome
    PersonalityMode.GF_MODE -> Icons.Filled.Favorite
    PersonalityMode.TEACHER -> Icons.Filled.School
    PersonalityMode.DEVELOPER -> Icons.Filled.Code
    PersonalityMode.HUNGRY -> Icons.Filled.Restaurant
    PersonalityMode.NAUTANKI -> Icons.Filled.TheaterComedy
    PersonalityMode.CUSTOM -> Icons.Filled.Tune
}

@Composable
internal fun SettingsActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    badgeText: String? = null,
    badgeColor: Color = TelemetryCyan,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AmethystSurfaceHigh.copy(alpha = 0.78f))
            .border(1.dp, GlowingBorderColor.copy(alpha = 0.85f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(DeepRoyalContainer)
                .border(0.8.dp, GlowingBorderColor, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = ElectricViolet, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = StarlightWhite, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MistLavender)
        }
        if (badgeText != null) {
            Surface(
                color = badgeColor.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = badgeColor,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MistLavender)
    }
}
