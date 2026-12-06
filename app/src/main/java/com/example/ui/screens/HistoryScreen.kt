package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.GlassCard
import com.example.ui.components.GlowStatusChip
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HistoryScreen(
    viewModel: YasminViewModel,
    onOpenChat: () -> Unit
) {
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val chatState by viewModel.chatState.collectAsStateWithLifecycle()

    var query by rememberSaveable { mutableStateOf("") }
    var showMemoriesTab by rememberSaveable { mutableStateOf(false) }

    val formatter = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .padding(bottom = 84.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "History & Memory",
                    style = MaterialTheme.typography.headlineSmall,
                    color = StarlightWhite,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "${conversations.size} chats · ${memories.size} saved memories",
                    style = MaterialTheme.typography.bodySmall,
                    color = MistLavender
                )
            }
            Button(
                onClick = {
                    viewModel.startNewConversation()
                    onOpenChat()
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.testTag("history_new_chat")
            ) {
                Icon(Icons.Filled.AddComment, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("New Chat")
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(
                selected = !showMemoriesTab,
                onClick = { showMemoriesTab = false },
                label = { Text("Chats (${conversations.size})") },
                leadingIcon = { Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
            FilterChip(
                selected = showMemoriesTab,
                onClick = { showMemoriesTab = true },
                label = { Text("Memories (${memories.size})") },
                leadingIcon = { Icon(Icons.Filled.Psychology, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(if (showMemoriesTab) "Search permanent memories..." else "Search chat history...", color = MistLavender) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = PlasmaOrchid) },
            singleLine = true,
            shape = RoundedCornerShape(999.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = ElectricViolet,
                unfocusedBorderColor = GlowingBorderColor,
                focusedContainerColor = AmethystSurface,
                unfocusedContainerColor = AmethystSurface,
                focusedTextColor = StarlightWhite,
                unfocusedTextColor = StarlightWhite
            ),
            modifier = Modifier.fillMaxWidth().testTag("history_search_input")
        )

        Spacer(Modifier.height(12.dp))

        if (!showMemoriesTab) {
            val filtered = conversations.filter {
                query.isBlank() ||
                    it.title.contains(query, ignoreCase = true) ||
                    (it.summary?.contains(query, ignoreCase = true) == true)
            }
            if (filtered.isEmpty()) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("No saved conversations yet.", style = MaterialTheme.typography.titleSmall, color = StarlightWhite)
                    Spacer(Modifier.height(4.dp))
                    Text("Start chatting or talking live with YASMIN and your chats will appear here automatically.", style = MaterialTheme.typography.bodySmall, color = MistLavender)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filtered, key = { it.id }) { conv ->
                        val isActive = conv.id == chatState.activeConversationId
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    width = if (isActive) 1.5.dp else 1.dp,
                                    color = if (isActive) ElectricViolet else GlowingBorderColor.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(20.dp)
                                )
                                .clickable {
                                    viewModel.selectConversation(conv.id)
                                    onOpenChat()
                                },
                            shape = RoundedCornerShape(20.dp),
                            color = AmethystSurface
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = conv.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = StarlightWhite,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        GlowStatusChip(text = conv.personalitySnapshot, color = PlasmaOrchid)
                                        Text(
                                            text = formatter.format(Date(conv.updatedAt)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MistLavender
                                        )
                                    }
                                    if (!conv.summary.isNullOrBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text(
                                            text = conv.summary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MistLavender,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(onClick = { viewModel.deleteConversation(conv.id) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete chat", tint = NeonRoseError)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val filteredMem = memories.filter {
                query.isBlank() ||
                    it.title.contains(query, ignoreCase = true) ||
                    it.content.contains(query, ignoreCase = true)
            }
            if (filteredMem.isEmpty()) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Text("No memories found.", style = MaterialTheme.typography.titleSmall, color = StarlightWhite)
                    Spacer(Modifier.height(4.dp))
                    Text("Say \"Remember that...\" in chat or add memories in Settings -> Chats & memory.", style = MaterialTheme.typography.bodySmall, color = MistLavender)
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filteredMem, key = { it.id }) { mem ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, GlowingBorderColor.copy(alpha = 0.45f), RoundedCornerShape(20.dp)),
                            shape = RoundedCornerShape(20.dp),
                            color = AmethystSurface
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(mem.title, style = MaterialTheme.typography.titleSmall, color = StarlightWhite, fontWeight = FontWeight.SemiBold)
                                        GlowStatusChip(text = mem.category, color = TelemetryCyan)
                                    }
                                    Spacer(Modifier.height(4.dp))
                                    Text(mem.content, style = MaterialTheme.typography.bodySmall, color = MistLavender)
                                }
                                IconButton(onClick = { viewModel.deleteMemory(mem.id) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete memory", tint = NeonRoseError)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
