package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.PlannedAction
import com.example.data.MessageEntity
import com.example.ui.components.GlassCard
import com.example.ui.components.GlowStatusChip
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.AmethystSurfaceHigh
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.DeepRoseContainer
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.NeumorphicOnAccentWhite
import com.example.ui.theme.MidnightVelvet
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel

@Composable
fun ChatScreen(
    viewModel: YasminViewModel,
    onOpenLiveTalk: () -> Unit
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val messages by viewModel.activeMessages.collectAsStateWithLifecycle()
    val chatState by viewModel.chatState.collectAsStateWithLifecycle()
    val memoryCount by viewModel.memoryCount.collectAsStateWithLifecycle()

    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        viewModel.attachImage(uri)
    }

    LaunchedEffect(messages.size, chatState.streamingReply.length) {
        val total = messages.size + (if (chatState.isGenerating) 1 else 0)
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .padding(bottom = 84.dp)
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MidnightVelvet)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${settings.assistantName} Chat",
                    style = MaterialTheme.typography.titleMedium,
                    color = StarlightWhite,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${settings.personality.label} · ${settings.activeProvider.label} · $memoryCount memories",
                    style = MaterialTheme.typography.labelSmall,
                    color = MistLavender,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = { viewModel.summarizeCurrentChatToMemory() },
                    modifier = Modifier.testTag("chat_save_memory")
                ) {
                    Icon(Icons.Filled.BookmarkAdded, contentDescription = "Save summary to memory", tint = TelemetryCyan)
                }
                IconButton(
                    onClick = { viewModel.startNewConversation() },
                    modifier = Modifier.testTag("chat_new_button")
                ) {
                    Icon(Icons.Filled.AddComment, contentDescription = "New chat", tint = PlasmaOrchid)
                }
            }
        }

        // Banners
        chatState.errorBanner?.let { err ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(DeepRoseContainer)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(err, style = MaterialTheme.typography.bodySmall, color = StarlightWhite, modifier = Modifier.weight(1f))
                IconButton(onClick = { viewModel.dismissBanner() }) {
                    Icon(Icons.Filled.Close, contentDescription = "Dismiss", tint = StarlightWhite)
                }
            }
        }

        chatState.statusBanner?.let { status ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(DeepCyanContainer)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(status, style = MaterialTheme.typography.bodySmall, color = StarlightWhite, modifier = Modifier.weight(1f))
                IconButton(onClick = { viewModel.dismissBanner() }) {
                    Icon(Icons.Filled.Close, contentDescription = "Dismiss", tint = StarlightWhite)
                }
            }
        }

        // Messages
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (messages.isEmpty() && !chatState.isGenerating) {
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        Text(
                            text = "Namaste ${settings.userName}! Main ${settings.assistantName} hoon.",
                            style = MaterialTheme.typography.titleMedium,
                            color = StarlightWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Kuch bhi poochiye, photo bhejiye, code likhwaiye, ya live voice ke liye neeche Orb dabaiye.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MistLavender
                        )
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                ChatBubbleItem(
                    message = msg,
                    assistantName = settings.assistantName,
                    onCopy = { clipboard.setText(AnnotatedString(msg.content)) },
                    onSpeak = { viewModel.speakText(msg.content) },
                    onRegenerate = { viewModel.regenerateLastReply() }
                )
            }

            if (chatState.isGenerating) {
                item {
                    ChatBubbleItem(
                        message = MessageEntity(
                            id = -1,
                            conversationId = chatState.activeConversationId ?: 0L,
                            role = "assistant",
                            content = chatState.streamingReply.ifEmpty { "Thinking..." },
                            providerUsed = "Streaming..."
                        ),
                        assistantName = settings.assistantName,
                        onCopy = {},
                        onSpeak = {},
                        onRegenerate = {}
                    )
                }
            }

            chatState.pendingAction?.let { action ->
                item {
                    ActionConfirmationBanner(
                        action = action,
                        onApprove = { viewModel.approvePendingAction() },
                        onDismiss = { viewModel.dismissPendingAction() }
                    )
                }
            }
        }

        // Attached photo preview
        chatState.attachedImageUri?.let { uri ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(AmethystSurfaceHigh)
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AsyncImage(
                    model = uri,
                    contentDescription = "Attached photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp))
                )
                Spacer(Modifier.width(10.dp))
                Text("Photo ready for Gemini Vision", style = MaterialTheme.typography.bodySmall, color = StarlightWhite, modifier = Modifier.weight(1f))
                IconButton(onClick = { viewModel.attachImage(null) }) {
                    Icon(Icons.Filled.Close, contentDescription = "Remove", tint = MistLavender)
                }
            }
        }

        // Composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MidnightVelvet)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = {
                    photoPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                modifier = Modifier.testTag("chat_attach_photo")
            ) {
                Icon(Icons.Filled.Image, contentDescription = "Attach photo", tint = TelemetryCyan)
            }

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Message ${settings.assistantName}...", color = MistLavender) },
                maxLines = 4,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ElectricViolet,
                    unfocusedBorderColor = GlowingBorderColor,
                    focusedContainerColor = AmethystSurface,
                    unfocusedContainerColor = AmethystSurface,
                    focusedTextColor = StarlightWhite,
                    unfocusedTextColor = StarlightWhite
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (inputText.isNotBlank() || chatState.attachedImageUri != null) {
                            val toSend = inputText
                            inputText = ""
                            viewModel.sendPrompt(toSend)
                        }
                    }
                ),
                modifier = Modifier.weight(1f).testTag("chat_message_input")
            )

            if (inputText.isBlank() && chatState.attachedImageUri == null) {
                IconButton(
                    onClick = onOpenLiveTalk,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(DeepRoyalContainer)
                        .testTag("chat_live_voice_btn")
                ) {
                    Icon(Icons.Filled.GraphicEq, contentDescription = "Live Voice", tint = PlasmaOrchid)
                }
            } else {
                IconButton(
                    onClick = {
                        val toSend = inputText
                        inputText = ""
                        viewModel.sendPrompt(toSend)
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(ElectricViolet)
                        .testTag("chat_send_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = NeumorphicOnAccentWhite)
                }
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
    onRegenerate: () -> Unit
) {
    val isUser = message.role == "user"
    val isAction = message.role == "action"

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 330.dp)
                .border(
                    width = 1.dp,
                    color = when {
                        isUser -> ElectricViolet.copy(alpha = 0.6f)
                        isAction -> TelemetryCyan.copy(alpha = 0.6f)
                        else -> GlowingBorderColor.copy(alpha = 0.45f)
                    },
                    shape = RoundedCornerShape(20.dp)
                ),
            shape = RoundedCornerShape(20.dp),
            color = when {
                isUser -> DeepRoyalContainer
                isAction -> DeepCyanContainer
                else -> AmethystSurface
            }
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                if (!isUser) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(bottom = 4.dp)
                    ) {
                        Icon(
                            Icons.Filled.SmartToy,
                            contentDescription = null,
                            tint = if (isAction) TelemetryCyan else PlasmaOrchid,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (isAction) "Automation" else assistantName,
                            style = MaterialTheme.typography.labelMedium,
                            color = PlasmaOrchid,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (!message.providerUsed.isNullOrBlank()) {
                            GlowStatusChip(
                                text = message.providerUsed,
                                color = if (isAction) TelemetryCyan else EmeraldOnline
                            )
                        }
                    }
                }

                if (!message.imageUri.isNullOrBlank()) {
                    AsyncImage(
                        model = message.imageUri,
                        contentDescription = "User photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Spacer(Modifier.height(8.dp))
                }

                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyMedium,
                    color = StarlightWhite
                )

                if (!isUser && !isAction && message.id > 0) {
                    Row(
                        modifier = Modifier.padding(top = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(onClick = onCopy, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy", tint = MistLavender, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = onSpeak, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Speak", tint = PlasmaOrchid, modifier = Modifier.size(16.dp))
                        }
                        IconButton(onClick = onRegenerate, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Filled.Refresh, contentDescription = "Regenerate", tint = MistLavender, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionConfirmationBanner(
    action: PlannedAction,
    onApprove: () -> Unit,
    onDismiss: () -> Unit
) {
    GlassCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Phone Action Confirmation",
            style = MaterialTheme.typography.titleSmall,
            color = TelemetryCyan,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Text(text = action.summary, style = MaterialTheme.typography.bodyMedium, color = StarlightWhite)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = onApprove,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                modifier = Modifier.weight(1f).testTag("approve_action_btn")
            ) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Allow")
            }
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f).testTag("cancel_action_btn")
            ) {
                Text("Cancel", color = NeonRoseError)
            }
        }
    }
}
