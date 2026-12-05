package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.AvatarState
import com.example.data.MessageEntity
import com.example.ui.components.MarkdownMessageContent
import com.example.ui.components.YasminGlowCard
import com.example.ui.components.YasminPlasmaOrb
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.AmethystSurfaceHigh
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: YasminViewModel,
    onOpenVoiceTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val chatState by viewModel.chatState.collectAsStateWithLifecycle()
    val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val avatarSnapshot by viewModel.avatarSnapshot.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var showConversationsSheet by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.attachImage(uri)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissions()
        if (granted) {
            onOpenVoiceTab()
            viewModel.startVoiceCapture(wakeWordOnly = false)
        } else {
            Toast.makeText(context, "Microphone permission is needed for voice input.", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(messages.size, chatState.streamingReply.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF140B29), ObsidianVoid, ObsidianVoid)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
        ) {
            // Futuristic Top Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    YasminPlasmaOrb(
                        avatarState = avatarSnapshot.state,
                        audioLevel = voiceState.audioLevel,
                        glowIntensity = settings.glowIntensity,
                        size = 44.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = settings.assistantName,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "${settings.personality.label} · ${settings.language.label} · ${settings.activeProvider.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TelemetryCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { viewModel.summarizeCurrentChatToMemory() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("summarize_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Psychology,
                            contentDescription = "Save chat summary to memory",
                            tint = PlasmaOrchid
                        )
                    }
                    IconButton(
                        onClick = { showConversationsSheet = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("chat_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Forum,
                            contentDescription = "Open saved conversations",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = { viewModel.startNewConversation() },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("new_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.AddComment,
                            contentDescription = "Start new conversation",
                            tint = TelemetryCyan
                        )
                    }
                }
            }

            // Real Error / Status Banners
            AnimatedVisibility(visible = chatState.errorBanner != null || chatState.statusBanner != null) {
                val isError = chatState.errorBanner != null
                val bannerText = chatState.errorBanner ?: chatState.statusBanner.orEmpty()
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    color = if (isError) NeonRoseError.copy(alpha = 0.16f) else EmeraldOnline.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, if (isError) NeonRoseError.copy(alpha = 0.5f) else EmeraldOnline.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = bannerText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isError) NeonRoseError else EmeraldOnline,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { viewModel.dismissBanner() },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss notification",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Main Chat Content or Zero-State Hero
            if (messages.isEmpty() && !chatState.isGenerating) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    YasminPlasmaOrb(
                        avatarState = AvatarState.IDLE,
                        audioLevel = 0.15f,
                        glowIntensity = settings.glowIntensity,
                        size = 152.dp,
                        onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Namaste, I am ${settings.assistantName}",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Your personal AI operating assistant · Tap the orb to talk or choose a quick action below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MistLavender
                    )
                    Spacer(modifier = Modifier.height(20.dp))

                    val suggestions = listOf(
                        "Aaj ka mera productivity plan banao",
                        "Open WhatsApp",
                        "Remember that my favorite color is electric violet",
                        "Write a Kotlin coroutine example"
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        suggestions.forEachIndexed { idx, prompt ->
                            YasminGlowCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("suggestion_chip_$idx"),
                                glowAlpha = 0.38f,
                                onClick = { viewModel.sendPrompt(prompt) }
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = PlasmaOrchid,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        ChatBubbleItem(
                            message = msg,
                            assistantName = settings.assistantName,
                            onCopy = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Yasmin Reply", msg.content))
                                Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                            },
                            onSpeak = { viewModel.speakText(msg.content) },
                            onRegenerate = if (msg.id == messages.lastOrNull { it.role == "assistant" }?.id) {
                                { viewModel.regenerateLastReply() }
                            } else null
                        )
                    }

                    // Live Streaming Reply
                    if (chatState.isGenerating) {
                        item(key = "streaming_bubble") {
                            YasminGlowCard(
                                modifier = Modifier.fillMaxWidth(),
                                glowAlpha = 0.72f
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${settings.assistantName} is thinking...",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TelemetryCyan
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                if (chatState.streamingReply.isBlank()) {
                                    LinearProgressIndicator(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(4.dp)),
                                        color = ElectricViolet,
                                        trackColor = AmethystSurfaceHigh
                                    )
                                } else {
                                    MarkdownMessageContent(text = chatState.streamingReply)
                                }
                            }
                        }
                    }

                    // Pending Sensitive Action Confirmation Card
                    chatState.pendingAction?.let { action ->
                        item(key = "pending_action_${action.id}") {
                            YasminGlowCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("action_confirmation_card"),
                                glowAlpha = 0.85f,
                                containerColor = DeepRoyalContainer.copy(alpha = 0.72f)
                            ) {
                                Text(
                                    text = "CONFIRM DEVICE ACTION",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TelemetryCyan
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = action.summary,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Type: ${action.actionType} · Target: ${action.target.ifBlank { "Device" }}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MistLavender
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(
                                        onClick = { viewModel.approvePendingAction() },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("confirm_action_button"),
                                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                                    ) {
                                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Confirm & Run")
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.dismissPendingAction() },
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .testTag("cancel_action_button"),
                                        border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.6f))
                                    ) {
                                        Text("Cancel")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Attached Photo Preview Pill
            AnimatedVisibility(visible = chatState.attachedImageUri != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = chatState.attachedImageUri,
                        contentDescription = "Attached image preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, TelemetryCyan, RoundedCornerShape(12.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Image attached for multimodal Gemini vision",
                        style = MaterialTheme.typography.bodySmall,
                        color = TelemetryCyan,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { viewModel.attachImage(null) }) {
                        Icon(Icons.Default.Close, contentDescription = "Remove attached image")
                    }
                }
            }

            // Floating Glowing Composer Bar
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                shape = RoundedCornerShape(26.dp),
                color = AmethystSurface,
                border = BorderStroke(
                    1.dp,
                    Brush.horizontalGradient(
                        listOf(ElectricViolet.copy(alpha = 0.7f), TelemetryCyan.copy(alpha = 0.5f))
                    )
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("attach_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = "Pick photo for multimodal chat",
                            tint = PlasmaOrchid
                        )
                    }

                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        placeholder = {
                            Text(
                                text = "Ask ${settings.assistantName} anything...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MistLavender
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_prompt_input"),
                        maxLines = 4,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent
                        )
                    )

                    IconButton(
                        onClick = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("composer_mic_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = "Switch to Voice AI",
                            tint = TelemetryCyan
                        )
                    }

                    IconButton(
                        onClick = {
                            if (inputText.isNotBlank() || chatState.attachedImageUri != null) {
                                val toSend = inputText
                                inputText = ""
                                viewModel.sendPrompt(toSend)
                            }
                        },
                        enabled = !chatState.isGenerating && (inputText.isNotBlank() || chatState.attachedImageUri != null),
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (!chatState.isGenerating && (inputText.isNotBlank() || chatState.attachedImageUri != null)) {
                                    ElectricViolet
                                } else {
                                    AmethystSurfaceHigh
                                }
                            )
                            .testTag("send_message_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send message",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }

    // Saved Conversations Bottom Sheet
    if (showConversationsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showConversationsSheet = false },
            containerColor = AmethystSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Saved Conversations (${conversations.size})",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Button(
                        onClick = {
                            viewModel.startNewConversation()
                            showConversationsSheet = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                    ) {
                        Text("New Chat")
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
                if (conversations.isEmpty()) {
                    Text(
                        text = "No saved conversations yet. Start chatting with ${settings.assistantName}!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MistLavender,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(340.dp)
                    ) {
                        items(conversations, key = { it.id }) { conv ->
                            val isSelected = conv.id == chatState.activeConversationId
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        viewModel.selectConversation(conv.id)
                                        showConversationsSheet = false
                                    },
                                color = if (isSelected) DeepRoyalContainer else AmethystSurfaceHigh,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) ElectricViolet else Color.Transparent
                                ),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = conv.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${conv.personalitySnapshot} · ${formatTime(conv.updatedAt)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MistLavender
                                        )
                                    }
                                    IconButton(onClick = { viewModel.deleteConversation(conv.id) }) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Delete conversation",
                                            tint = NeonRoseError
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun ChatBubbleItem(
    message: MessageEntity,
    assistantName: String,
    onCopy: () -> Unit,
    onSpeak: () -> Unit,
    onRegenerate: (() -> Unit)?
) {
    val isUser = message.role == "user"
    val isAction = message.role == "action"

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 560.dp),
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isUser) 20.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 20.dp
            ),
            color = when {
                isUser -> DeepRoyalContainer
                isAction -> Color(0xFF0E293A)
                else -> AmethystSurface
            },
            border = BorderStroke(
                1.dp,
                when {
                    isUser -> ElectricViolet.copy(alpha = 0.65f)
                    isAction -> TelemetryCyan.copy(alpha = 0.55f)
                    else -> ElectricViolet.copy(alpha = 0.32f)
                }
            )
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = when {
                            isUser -> "You"
                            isAction -> "Automation Log"
                            else -> assistantName
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isUser) PlasmaOrchid else TelemetryCyan
                    )
                    Text(
                        text = formatTime(message.timestamp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MistLavender
                    )
                }

                if (!message.imageUri.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    AsyncImage(
                        model = message.imageUri,
                        contentDescription = "User uploaded image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                MarkdownMessageContent(text = message.content)

                if (!isUser) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (message.providerUsed.isNotBlank()) {
                            Text(
                                text = message.providerUsed,
                                style = MaterialTheme.typography.labelSmall,
                                color = MistLavender,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                        }
                        IconButton(onClick = onCopy, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy reply",
                                tint = MistLavender,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(onClick = onSpeak, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.Default.VolumeUp,
                                contentDescription = "Speak reply aloud",
                                tint = TelemetryCyan,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        if (onRegenerate != null) {
                            IconButton(onClick = onRegenerate, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Regenerate reply",
                                    tint = PlasmaOrchid,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatTime(millis: Long): String {
    return SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(millis))
}
