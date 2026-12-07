package com.example.ui.screens

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.MemoryCategory
import com.example.core.ProviderConnectionStatus
import com.example.data.MemoryEntity
import com.example.ui.components.StatusPill
import com.example.ui.components.YasminGlowCard
import com.example.ui.theme.AmethystSurfaceHigh
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PermanentMemoryPanel(viewModel: YasminViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val memories by viewModel.memories.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<MemoryCategory?>(null) }
    var editingMemory by remember { mutableStateOf<MemoryEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.exportMemoriesJson()
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    Toast.makeText(context, "Memories exported to JSON successfully.", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "Export failed: ${it.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val filtered = remember(memories, searchQuery, selectedCategory) {
        memories.filter { mem ->
            val catMatch = selectedCategory == null || mem.category == selectedCategory?.name
            val q = searchQuery.trim().lowercase()
            val queryMatch = q.isEmpty() ||
                mem.title.lowercase().contains(q) ||
                mem.content.lowercase().contains(q) ||
                mem.keywords.lowercase().contains(q)
            catMatch && queryMatch
        }
    }

    YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Permanent Room Memory (${memories.size})", style = MaterialTheme.typography.titleMedium)
                Text(
                    text = "Semantic local retrieval across 6 categories",
                    style = MaterialTheme.typography.bodySmall,
                    color = MistLavender
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = { exportLauncher.launch("yasmin_memories_export.json") },
                    modifier = Modifier.testTag("export_memories_button")
                ) {
                    Icon(Icons.Default.Download, contentDescription = "Export memories as JSON", tint = TelemetryCyan)
                }
                IconButton(
                    onClick = {
                        editingMemory = null
                        showAddDialog = true
                    },
                    modifier = Modifier.testTag("add_memory_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add new memory", tint = ElectricViolet)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text("Search memories...") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(
                selected = selectedCategory == null,
                onClick = { selectedCategory = null },
                label = { Text("All", style = MaterialTheme.typography.labelSmall) }
            )
            MemoryCategory.entries.forEach { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        if (filtered.isEmpty()) {
            Text(
                text = "No saved memories match yet. Tap + to add personal preferences or say \"Remember that...\" in chat.",
                style = MaterialTheme.typography.bodySmall,
                color = MistLavender
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filtered.forEach { mem ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = AmethystSurfaceHigh,
                        border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${mem.category} · Priority ${mem.importance}/5",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TelemetryCyan
                                )
                                Text(mem.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = mem.content,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MistLavender
                                )
                            }
                            IconButton(onClick = {
                                editingMemory = mem
                                showAddDialog = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit memory", tint = MistLavender)
                            }
                            IconButton(onClick = { viewModel.deleteMemory(mem.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete memory", tint = NeonRoseError)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember(editingMemory) { mutableStateOf(editingMemory?.title ?: "") }
        var content by remember(editingMemory) { mutableStateOf(editingMemory?.content ?: "") }
        var category by remember(editingMemory) {
            mutableStateOf(
                editingMemory?.category?.let { runCatching { MemoryCategory.valueOf(it) }.getOrNull() }
                    ?: MemoryCategory.PERSONAL
            )
        }
        var importance by remember(editingMemory) { mutableStateOf((editingMemory?.importance ?: 4).toFloat()) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(if (editingMemory == null) "Add Permanent Memory" else "Edit Memory") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        MemoryCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("Memory Detail") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Importance: ${importance.toInt()}/5", style = MaterialTheme.typography.labelSmall)
                    Slider(value = importance, onValueChange = { importance = it }, valueRange = 1f..5f, steps = 3)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val existing = editingMemory
                        if (existing == null) {
                            viewModel.addMemory(category, title, content, importance.toInt())
                        } else {
                            viewModel.updateMemory(
                                existing.copy(
                                    category = category.name,
                                    title = title.trim(),
                                    content = content.trim(),
                                    importance = importance.toInt()
                                )
                            )
                        }
                        showAddDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun ListeningAndLookFeelPanel(viewModel: YasminViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val perms by viewModel.permissionStatus.collectAsStateWithLifecycle()
    var wakeWordDraft by remember(settings.wakeWord) { mutableStateOf(settings.wakeWord) }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { viewModel.refreshPermissions() }

    YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
        Text("Listening & Wake Word", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Microphone Permission", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = if (perms.micGranted) "Granted" else "Tap to grant RECORD_AUDIO",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (perms.micGranted) EmeraldOnline else NeonRoseError
                )
            }
            if (!perms.micGranted) {
                Button(onClick = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }) {
                    Text("Grant")
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Listen when Voice tab opens", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = settings.listenOnAppOpen,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(listenOnAppOpen = v) } }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Auto-Speak Chat Replies", style = MaterialTheme.typography.bodyMedium)
            Switch(
                checked = settings.autoSpeakReplies,
                onCheckedChange = { v -> viewModel.updateSettings { it.copy(autoSpeakReplies = v) } }
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = wakeWordDraft,
                onValueChange = { wakeWordDraft = it },
                label = { Text("Wake Word") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = { viewModel.updateSettings { it.copy(wakeWord = wakeWordDraft) } },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
            ) { Text("Save") }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    if (voiceState.isListening) viewModel.stopVoiceCapture()
                    else viewModel.startVoiceCapture(wakeWordOnly = false)
                },
                colors = ButtonDefaults.buttonColors(containerColor = DeepRoyalContainer)
            ) {
                Text(if (voiceState.isListening) "Stop Listening" else "Start Listening")
            }
            OutlinedButton(onClick = { viewModel.previewVoice() }) {
                Text("Voice Preview")
            }
        }
    }

    YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
        Text("Voice Tuning & Look and Feel", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(8.dp))
        Text("Speech Speed: ${"%.2f".format(settings.speechSpeed)}x", style = MaterialTheme.typography.labelSmall, color = TelemetryCyan)
        Slider(
            value = settings.speechSpeed,
            onValueChange = { v -> viewModel.updateSettings { it.copy(speechSpeed = v) } },
            valueRange = 0.7f..1.5f
        )
        Text("Voice Volume: ${(settings.voiceVolume * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = TelemetryCyan)
        Slider(
            value = settings.voiceVolume,
            onValueChange = { v -> viewModel.updateSettings { it.copy(voiceVolume = v) } },
            valueRange = 0.2f..1.0f
        )
        Text("Orb & Border Glow Intensity: ${(settings.glowIntensity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = TelemetryCyan)
        Slider(
            value = settings.glowIntensity,
            onValueChange = { v -> viewModel.updateSettings { it.copy(glowIntensity = v) } },
            valueRange = 0.25f..1.0f
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhoneControlSubPanel(viewModel: YasminViewModel) {
    val perms by viewModel.permissionStatus.collectAsStateWithLifecycle()

    YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
        Text("Phone Control & Permissions Dashboard", style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Hands-free control for calls, torch, volume, apps & notifications. Banking and password screens are never accessed.",
            style = MaterialTheme.typography.bodySmall,
            color = MistLavender
        )
        Spacer(modifier = Modifier.height(10.dp))

        PermissionActionRow(
            title = "Accessibility Service",
            enabled = perms.accessibilityEnabled,
            actionLabel = "Open Settings",
            onClick = { viewModel.openAccessibilitySettings() }
        )
        Spacer(modifier = Modifier.height(8.dp))
        PermissionActionRow(
            title = "Notification Reader",
            enabled = perms.notificationAccessEnabled,
            actionLabel = "Open Settings",
            onClick = { viewModel.openNotificationSettings() }
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text("Quick App Launch Integrations", style = MaterialTheme.typography.labelMedium, color = TelemetryCyan)
        Spacer(modifier = Modifier.height(6.dp))
        val apps = listOf(
            "WhatsApp", "Instagram", "Gmail", "Chrome",
            "Google Maps", "Phone", "Messages", "Camera", "Gallery", "Settings", "File Manager"
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            apps.forEach { app ->
                OutlinedButton(
                    onClick = { viewModel.quickLaunchApp(app) },
                    modifier = Modifier.testTag("launch_${app.lowercase().replace(" ", "_")}")
                ) {
                    Text(app, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
fun VoiceKeyboardSubPanel(viewModel: YasminViewModel) {
    val perms by viewModel.permissionStatus.collectAsStateWithLifecycle()

    YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Keyboard, contentDescription = null, tint = TelemetryCyan)
            Spacer(modifier = Modifier.width(8.dp))
            Text("YASMIN Voice Keyboard (IME)", style = MaterialTheme.typography.titleMedium)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (perms.voiceKeyboardEnabled) {
                "Enabled in Android Settings! Switch to Yasmin Voice Keyboard for Hindi, English & Hinglish voice typing."
            } else {
                "Enable 'Yasmin Voice Keyboard' inside Android Keyboard Settings, then choose it with Switch Keyboard."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MistLavender
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { viewModel.openKeyboardSettings() },
                modifier = Modifier.testTag("open_ime_settings_button"),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
            ) { Text("Enable Keyboard") }
            OutlinedButton(
                onClick = { viewModel.showKeyboardPicker() },
                modifier = Modifier.testTag("switch_ime_picker_button")
            ) { Text("Switch Keyboard") }
        }
    }
}

@Composable
fun BroadcastRoomsSubPanel(viewModel: YasminViewModel) {
    val roomState by viewModel.broadcastRoomState.collectAsStateWithLifecycle()

    var roomCodeInput by remember(roomState.roomCode) { mutableStateOf(roomState.roomCode) }
    var serverUrlInput by remember(roomState.serverUrl) { mutableStateOf(roomState.serverUrl) }
    var tokenInput by remember { mutableStateOf("") }

    YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Podcasts, contentDescription = null, tint = ElectricViolet)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Broadcast & Voice Rooms", style = MaterialTheme.typography.titleMedium)
            }
            StatusPill(
                status = when {
                    roomState.isConnected -> ProviderConnectionStatus.READY
                    roomState.statusMessage.startsWith("Connection failed") -> ProviderConnectionStatus.ERROR
                    else -> ProviderConnectionStatus.DISCONNECTED
                }
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = roomState.statusMessage,
            style = MaterialTheme.typography.bodySmall,
            color = TelemetryCyan
        )
        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = serverUrlInput,
            onValueChange = { serverUrlInput = it },
            label = { Text("Live RTC Signaling Server (wss://...)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = roomCodeInput,
                onValueChange = { roomCodeInput = it },
                label = { Text("Room Code") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { roomCodeInput = viewModel.generateBroadcastRoomCode() },
                modifier = Modifier.minimumInteractiveComponentSize()
            ) { Text("Create") }
        }
        Spacer(modifier = Modifier.height(6.dp))
        OutlinedTextField(
            value = tokenInput,
            onValueChange = { tokenInput = it },
            label = { Text("Optional Bearer / Room Token") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!roomState.isConnected) {
                Button(
                    onClick = { viewModel.joinBroadcastRoom(roomCodeInput, serverUrlInput, tokenInput) },
                    enabled = !roomState.isConnecting,
                    modifier = Modifier.testTag("join_room_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                ) {
                    Text(if (roomState.isConnecting) "Connecting..." else "Join Room")
                }
            } else {
                Button(
                    onClick = { viewModel.leaveBroadcastRoom() },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonRoseError)
                ) { Text("Leave Room") }
                OutlinedButton(onClick = { viewModel.toggleBroadcastMute() }) {
                    Icon(
                        imageVector = if (roomState.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (roomState.isMuted) "Unmute" else "Mute")
                }
            }
        }

        if (roomState.participants.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Text("Participants (${roomState.participants.size})", style = MaterialTheme.typography.labelMedium)
            roomState.participants.forEach { p ->
                Text(
                    text = "• ${p.name} (${if (p.isMuted) "Muted" else "Live"})",
                    style = MaterialTheme.typography.bodySmall,
                    color = EmeraldOnline
                )
            }
        }
    }
}

@Composable
fun ControlsAndRoomsPanel(viewModel: YasminViewModel) {
    PhoneControlSubPanel(viewModel)
    Spacer(modifier = Modifier.height(12.dp))
    VoiceKeyboardSubPanel(viewModel)
    Spacer(modifier = Modifier.height(12.dp))
    BroadcastRoomsSubPanel(viewModel)
}

@Composable
private fun PermissionActionRow(
    title: String,
    enabled: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = if (enabled) "Active" else "Not enabled",
                style = MaterialTheme.typography.labelSmall,
                color = if (enabled) EmeraldOnline else MistLavender
            )
        }
        OutlinedButton(onClick = onClick) { Text(actionLabel) }
    }
}
