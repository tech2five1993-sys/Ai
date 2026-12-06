package com.example.viewmodel

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.YasminAppContainer
import com.example.automation.SystemPermissionStatus
import com.example.avatar.AvatarSnapshot
import com.example.core.AvatarState
import com.example.core.BroadcastRoomState
import com.example.core.MemoryCategory
import com.example.core.PlannedAction
import com.example.core.ProviderConnectionStatus
import com.example.core.ProviderHealth
import com.example.core.VoicePreset
import com.example.core.YasminSettings
import com.example.data.ConversationEntity
import com.example.data.MemoryEntity
import com.example.data.MessageEntity
import com.example.voice.VoiceUiSnapshot
import com.example.voice.YasminVoiceForegroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ChatUiState(
    val activeConversationId: Long? = null,
    val isGenerating: Boolean = false,
    val streamingReply: String = "",
    val errorBanner: String? = null,
    val statusBanner: String? = null,
    val pendingAction: PlannedAction? = null,
    val attachedImageUri: Uri? = null,
    val lastVoiceReply: String = ""
)

data class ProvidersHealthState(
    val gemini: ProviderHealth = ProviderHealth(
        ProviderConnectionStatus.READY,
        "Built-in Gemini AI ready (or add your own Gemini API key)"
    ),
    val groq: ProviderHealth = ProviderHealth(
        ProviderConnectionStatus.DISCONNECTED,
        "Add comma-separated Groq API keys for fast chat"
    ),
    val elevenLabs: ProviderHealth = ProviderHealth(
        ProviderConnectionStatus.DISCONNECTED,
        "Optional — 14 built-in voices active"
    ),
    val isTestingGemini: Boolean = false,
    val isTestingGroq: Boolean = false,
    val isTestingElevenLabs: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class YasminViewModel(
    private val container: YasminAppContainer
) : ViewModel() {

    companion object {
        private const val TAG = "YasminViewModel"
    }

    val settings: StateFlow<YasminSettings> = container.settingsManager.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), YasminSettings())

    val conversations: StateFlow<List<ConversationEntity>> = container.memoryManager.conversations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<MemoryEntity>> = container.memoryManager.allMemories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memoryCount: StateFlow<Int> = container.memoryManager.memoryCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val avatarSnapshot: StateFlow<AvatarSnapshot> = container.avatarManager.snapshot
    val voiceState: StateFlow<VoiceUiSnapshot> = container.voiceManager.state
    val broadcastRoomState: StateFlow<BroadcastRoomState> = container.broadcastRoomManager.roomState
    val geminiApiKey: StateFlow<String> = container.securityManager.geminiApiKey
    val groqKeys: StateFlow<List<String>> = container.securityManager.groqKeys
    val elevenLabsKey: StateFlow<String> = container.securityManager.elevenLabsKey
    val activeGroqKeyIndex: StateFlow<Int> = container.groqManager.activeKeyIndex

    private val _chatState = MutableStateFlow(ChatUiState())
    val chatState: StateFlow<ChatUiState> = _chatState.asStateFlow()

    private val _providersHealth = MutableStateFlow(ProvidersHealthState())
    val providersHealth: StateFlow<ProvidersHealthState> = _providersHealth.asStateFlow()

    private val _permissionStatus = MutableStateFlow(container.automationManager.getPermissionStatus())
    val permissionStatus: StateFlow<SystemPermissionStatus> = _permissionStatus.asStateFlow()

    private val _activeConversationId = MutableStateFlow<Long?>(null)

    val activeMessages: StateFlow<List<MessageEntity>> = _activeConversationId
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else container.memoryManager.observeMessages(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var activeGenerationJob: Job? = null

    init {
        viewModelScope.launch {
            conversations.collect { list ->
                if (_activeConversationId.value == null && list.isNotEmpty()) {
                    _activeConversationId.value = list.first().id
                    _chatState.value = _chatState.value.copy(activeConversationId = list.first().id)
                }
            }
        }
        refreshInitialProviderStatuses()
    }

    private fun refreshInitialProviderStatuses() {
        val hasCustomGemini = container.securityManager.geminiApiKey.value.isNotBlank()
        val hasGroq = container.securityManager.groqKeys.value.isNotEmpty()
        val hasEleven = container.securityManager.elevenLabsKey.value.isNotBlank()
        _providersHealth.value = _providersHealth.value.copy(
            gemini = if (hasCustomGemini) {
                ProviderHealth(ProviderConnectionStatus.READY, "Your encrypted Gemini API key saved + built-in fallback")
            } else {
                ProviderHealth(ProviderConnectionStatus.READY, "Built-in Gemini AI ready (optional key can be added)")
            },
            groq = if (hasGroq) {
                ProviderHealth(ProviderConnectionStatus.READY, "${container.securityManager.groqKeys.value.size} encrypted key(s) ready")
            } else {
                ProviderHealth(ProviderConnectionStatus.DISCONNECTED, "No Groq key saved")
            },
            elevenLabs = if (hasEleven) {
                ProviderHealth(ProviderConnectionStatus.READY, "Encrypted ElevenLabs key ready")
            } else {
                ProviderHealth(ProviderConnectionStatus.DISCONNECTED, "Optional — 14 built-in voices active")
            }
        )
    }

    fun refreshPermissions() {
        _permissionStatus.value = container.automationManager.getPermissionStatus()
    }

    fun startNewConversation() {
        viewModelScope.launch {
            val id = container.memoryManager.createConversation(
                title = "New Chat",
                personality = settings.value.personality.label
            )
            _activeConversationId.value = id
            _chatState.value = _chatState.value.copy(
                activeConversationId = id,
                errorBanner = null,
                pendingAction = null
            )
        }
    }

    fun selectConversation(id: Long) {
        _activeConversationId.value = id
        _chatState.value = _chatState.value.copy(
            activeConversationId = id,
            errorBanner = null,
            pendingAction = null
        )
    }

    fun deleteConversation(id: Long) {
        viewModelScope.launch {
            container.memoryManager.deleteConversation(id)
            if (_activeConversationId.value == id) {
                val next = conversations.value.firstOrNull { it.id != id }?.id
                _activeConversationId.value = next
                _chatState.value = _chatState.value.copy(activeConversationId = next)
            }
        }
    }

    fun attachImage(uri: Uri?) {
        _chatState.value = _chatState.value.copy(attachedImageUri = uri)
    }

    fun dismissBanner() {
        _chatState.value = _chatState.value.copy(errorBanner = null, statusBanner = null)
    }

    fun sendPrompt(
        rawText: String,
        speakAfterReply: Boolean = false,
        liveVoiceMode: Boolean = false
    ) {
        val text = rawText.trim()
        val attachedUri = _chatState.value.attachedImageUri
        if (text.isEmpty() && attachedUri == null) return

        val effectivePrompt = text.ifEmpty { "Analyze this image and describe what you see." }
        _chatState.value = _chatState.value.copy(
            attachedImageUri = null,
            errorBanner = null,
            statusBanner = null,
            pendingAction = null
        )

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            val currentSettings = settings.value
            val convId = _activeConversationId.value ?: container.memoryManager.createConversation(
                title = effectivePrompt.take(44),
                personality = currentSettings.personality.label
            ).also {
                _activeConversationId.value = it
                _chatState.value = _chatState.value.copy(activeConversationId = it)
            }

            val existingMessages = container.memoryManager.getMessagesOnce(convId)
            if (existingMessages.isEmpty()) {
                container.memoryManager.updateConversationTitle(convId, effectivePrompt.take(48))
            }

            container.memoryManager.appendMessage(
                conversationId = convId,
                role = "user",
                content = effectivePrompt,
                imageUri = attachedUri?.toString()
            )

            _chatState.value = _chatState.value.copy(
                isGenerating = true,
                streamingReply = ""
            )

            // Instant streaming TTS: starts talking on the very first sentence/clause!
            val useInstantStreamingSpeech = liveVoiceMode && !currentSettings.elevenLabsEnabled
            val speechBuffer = StringBuilder()
            var spokenFirstClause = false
            if (useInstantStreamingSpeech) {
                container.voiceManager.beginStreamingSpeech(currentSettings)
            }

            try {
                val bitmap = attachedUri?.let { loadScaledBitmap(it) }
                val result = container.aiBrainManager.generateReply(
                    prompt = effectivePrompt,
                    settings = currentSettings,
                    historyMessages = existingMessages,
                    attachedImage = bitmap,
                    liveVoiceMode = liveVoiceMode,
                    onDelta = { delta ->
                        if (useInstantStreamingSpeech) {
                            speechBuffer.append(delta)
                            val chunkToSpeak = extractSpeakableClause(
                                buffer = speechBuffer,
                                isFirstClause = !spokenFirstClause
                            )
                            if (chunkToSpeak != null) {
                                spokenFirstClause = true
                                container.voiceManager.enqueueStreamingSentence(chunkToSpeak)
                            }
                        }
                    },
                    onStreamChunk = { partial ->
                        _chatState.value = _chatState.value.copy(
                            streamingReply = partial,
                            lastVoiceReply = if (liveVoiceMode) partial else _chatState.value.lastVoiceReply
                        )
                    }
                )

                if (useInstantStreamingSpeech) {
                    val tail = speechBuffer.toString().trim()
                    if (tail.isNotEmpty()) {
                        container.voiceManager.enqueueStreamingSentence(tail)
                    }
                    container.voiceManager.finishStreamingSpeech()
                }

                container.memoryManager.appendMessage(
                    conversationId = convId,
                    role = "assistant",
                    content = result.replyText,
                    providerUsed = result.providerUsed
                )

                _chatState.value = _chatState.value.copy(
                    isGenerating = false,
                    streamingReply = "",
                    pendingAction = result.plannedAction,
                    lastVoiceReply = result.replyText
                )

                if (!useInstantStreamingSpeech && (speakAfterReply || liveVoiceMode || currentSettings.autoSpeakReplies)) {
                    container.voiceManager.speak(result.replyText, currentSettings)
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                if (useInstantStreamingSpeech) container.voiceManager.finishStreamingSpeech()
                _chatState.value = _chatState.value.copy(
                    isGenerating = false,
                    streamingReply = "",
                    errorBanner = "Response timed out. Please try again."
                )
            } catch (e: CancellationException) {
                if (useInstantStreamingSpeech) container.voiceManager.stopSpeaking(preserveLiveSession = false)
                _chatState.value = _chatState.value.copy(isGenerating = false, streamingReply = "")
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI generation failed", e)
                if (useInstantStreamingSpeech) container.voiceManager.finishStreamingSpeech()
                _chatState.value = _chatState.value.copy(
                    isGenerating = false,
                    streamingReply = "",
                    errorBanner = e.localizedMessage ?: "Failed to generate response."
                )
            }
        }
    }

    /**
     * Extracts the earliest complete sentence (or first natural comma clause >= 38 chars)
     * so TTS begins talking immediately without waiting for the full LLM response.
     */
    private fun extractSpeakableClause(buffer: StringBuilder, isFirstClause: Boolean): String? {
        val text = buffer.toString()
        val endIdx = text.indexOfFirst { it == '.' || it == '!' || it == '?' || it == '।' || it == '\n' }
        if (endIdx >= 8) {
            val clause = text.substring(0, endIdx + 1).trim()
            buffer.delete(0, endIdx + 1)
            return clause
        }
        if (isFirstClause && text.length >= 38) {
            val commaIdx = text.indexOfFirst { it == ',' || it == ';' || it == ':' }
            if (commaIdx >= 16) {
                val clause = text.substring(0, commaIdx + 1).trim()
                buffer.delete(0, commaIdx + 1)
                return clause
            }
        }
        return null
    }

    fun regenerateLastReply() {
        val msgs = activeMessages.value
        val lastUser = msgs.lastOrNull { it.role == "user" } ?: return
        val lastAssistant = msgs.lastOrNull { it.role == "assistant" }
        viewModelScope.launch {
            if (lastAssistant != null && lastAssistant.id > lastUser.id) {
                container.memoryManager.deleteMessage(lastAssistant.id)
            }
            sendPrompt(lastUser.content, speakAfterReply = false)
        }
    }

    fun approvePendingAction() {
        val action = _chatState.value.pendingAction ?: return
        viewModelScope.launch {
            container.avatarManager.setState(AvatarState.PROCESSING, "Executing action...")
            val resultText = container.automationManager.executeConfirmedAction(action)
            val convId = _activeConversationId.value
            if (convId != null) {
                container.memoryManager.appendMessage(
                    conversationId = convId,
                    role = "action",
                    content = "Action (${action.actionType} → ${action.target}): $resultText",
                    providerUsed = "Android Automation"
                )
            }
            _chatState.value = _chatState.value.copy(
                pendingAction = null,
                statusBanner = resultText
            )
            container.avatarManager.setState(AvatarState.HAPPY, "Action complete")
        }
    }

    fun dismissPendingAction() {
        _chatState.value = _chatState.value.copy(pendingAction = null)
        container.avatarManager.setState(AvatarState.IDLE, "Action cancelled")
    }

    fun summarizeCurrentChatToMemory() {
        val convId = _activeConversationId.value ?: return
        viewModelScope.launch {
            _chatState.value = _chatState.value.copy(statusBanner = "Summarizing chat into Permanent Memory...")
            try {
                val summary = container.aiBrainManager.summarizeAndStoreConversation(convId)
                _chatState.value = _chatState.value.copy(statusBanner = "Saved to Memory: ${summary.take(110)}")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _chatState.value = _chatState.value.copy(
                    errorBanner = "Summarization failed: ${e.localizedMessage ?: "Unknown error"}"
                )
            }
        }
    }

    // Live Instant Voice & Avatar Controls
    fun startVoiceCapture(wakeWordOnly: Boolean = false, liveSession: Boolean = true) {
        activeGenerationJob?.cancel()
        container.voiceManager.startListening(
            settings = settings.value,
            wakeWordOnly = wakeWordOnly,
            liveSession = liveSession
        ) { spokenText ->
            sendPrompt(spokenText, speakAfterReply = true, liveVoiceMode = true)
        }
    }

    fun stopVoiceCapture() {
        activeGenerationJob?.cancel()
        container.voiceManager.stopListening()
        container.voiceManager.stopSpeaking(preserveLiveSession = false)
        YasminVoiceForegroundService.stop(container.appContext)
    }

    fun toggleWakeWordForeground(enabled: Boolean) {
        updateSettings { it.copy(wakeWordEnabled = enabled) }
        if (enabled) {
            YasminVoiceForegroundService.start(container.appContext)
            startVoiceCapture(wakeWordOnly = true, liveSession = false)
        } else {
            YasminVoiceForegroundService.stop(container.appContext)
            container.voiceManager.stopListening()
        }
    }

    fun speakText(text: String) {
        container.voiceManager.speak(text, settings.value)
    }

    fun stopSpeaking() {
        container.voiceManager.stopSpeaking(preserveLiveSession = false)
    }

    fun setAvatarState(state: AvatarState) {
        container.avatarManager.setState(state, state.displayLabel)
    }

    fun markForgeWebGlReady(ready: Boolean) {
        container.avatarManager.markWebGlReady(ready)
    }

    // Settings & Encrypted API Keys Management
    fun updateSettings(transform: (YasminSettings) -> YasminSettings) {
        viewModelScope.launch {
            container.settingsManager.updateSettings(transform)
        }
    }

    fun saveGeminiKey(key: String) {
        container.securityManager.saveGeminiKey(key)
        refreshInitialProviderStatuses()
    }

    fun deleteGeminiKey() {
        container.securityManager.deleteGeminiKey()
        refreshInitialProviderStatuses()
    }

    fun saveGroqKeysCommaSeparated(raw: String): Int {
        val count = container.securityManager.saveGroqKeysCommaSeparated(raw)
        refreshInitialProviderStatuses()
        return count
    }

    fun addGroqKey(key: String) {
        if (container.securityManager.addGroqKey(key)) {
            refreshInitialProviderStatuses()
        }
    }

    fun updateGroqKey(index: Int, newKey: String) {
        if (container.securityManager.updateGroqKey(index, newKey)) {
            refreshInitialProviderStatuses()
        }
    }

    fun removeGroqKey(index: Int) {
        container.securityManager.removeGroqKey(index)
        refreshInitialProviderStatuses()
    }

    fun saveElevenLabsKey(key: String) {
        container.securityManager.saveElevenLabsKey(key)
        refreshInitialProviderStatuses()
    }

    fun deleteElevenLabsKey() {
        container.securityManager.deleteElevenLabsKey()
        updateSettings { it.copy(elevenLabsEnabled = false) }
        refreshInitialProviderStatuses()
    }

    fun maskKey(key: String): String = container.securityManager.maskKey(key)
    fun isKeystoreReady(): Boolean = container.securityManager.isKeystoreReady()

    fun testGeminiConnection() {
        viewModelScope.launch {
            _providersHealth.value = _providersHealth.value.copy(isTestingGemini = true)
            val result = container.geminiManager.testConnection()
            _providersHealth.value = _providersHealth.value.copy(
                gemini = result,
                isTestingGemini = false
            )
        }
    }

    fun testGroqConnection() {
        viewModelScope.launch {
            _providersHealth.value = _providersHealth.value.copy(isTestingGroq = true)
            val result = container.groqManager.testConnection()
            _providersHealth.value = _providersHealth.value.copy(
                groq = result,
                isTestingGroq = false
            )
        }
    }

    fun testElevenLabsConnection() {
        viewModelScope.launch {
            _providersHealth.value = _providersHealth.value.copy(isTestingElevenLabs = true)
            val result = container.elevenLabsManager.testConnection()
            _providersHealth.value = _providersHealth.value.copy(
                elevenLabs = result,
                isTestingElevenLabs = false
            )
        }
    }

    fun previewVoicePreset(preset: VoicePreset) {
        container.voiceManager.previewVoicePreset(preset, settings.value)
    }

    fun previewVoice() {
        previewVoicePreset(settings.value.selectedVoice)
    }

    // Memory CRUD & Export
    fun addMemory(category: MemoryCategory, title: String, content: String, importance: Int) {
        if (title.isBlank() || content.isBlank()) return
        viewModelScope.launch {
            container.memoryManager.addMemory(category, title, content, importance)
        }
    }

    fun updateMemory(memory: MemoryEntity) {
        viewModelScope.launch { container.memoryManager.updateMemory(memory) }
    }

    fun deleteMemory(id: Long) {
        viewModelScope.launch { container.memoryManager.deleteMemory(id) }
    }

    suspend fun exportMemoriesJson(): String = container.memoryManager.exportMemoriesAsJson()

    // Automation & Rooms helpers
    fun quickLaunchApp(appName: String) {
        val result = container.automationManager.openAppOrIntent(appName)
        _chatState.value = _chatState.value.copy(statusBanner = result)
    }

    fun openAccessibilitySettings() = container.automationManager.openAccessibilitySettings()
    fun openNotificationSettings() = container.automationManager.openNotificationListenerSettings()
    fun openKeyboardSettings() = container.automationManager.openInputMethodSettings()
    fun showKeyboardPicker() = container.automationManager.showInputMethodPicker()

    fun generateBroadcastRoomCode(): String = container.broadcastRoomManager.generateRoomCode()
    fun joinBroadcastRoom(roomCode: String, serverUrl: String, token: String) {
        container.broadcastRoomManager.joinRoom(
            roomCode = roomCode,
            serverUrl = serverUrl,
            token = token,
            displayName = settings.value.userName.ifBlank { settings.value.assistantName }
        )
    }
    fun leaveBroadcastRoom() = container.broadcastRoomManager.leaveRoom()
    fun toggleBroadcastMute() = container.broadcastRoomManager.toggleMute()

    fun wipeAllLocalData() {
        viewModelScope.launch {
            container.memoryManager.clearAllChats()
            container.memoryManager.clearAllMemories()
            container.securityManager.clearAllSecrets()
            container.settingsManager.resetAll()
            _activeConversationId.value = null
            _chatState.value = ChatUiState(statusBanner = "All local chats, memories, and encrypted keys cleared.")
            refreshInitialProviderStatuses()
        }
    }

    suspend fun loadScaledBitmap(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = container.appContext.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight).coerceAtLeast(1)
            var sampleSize = 1
            while (maxDim / sampleSize > 1024) sampleSize *= 2
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
        }.getOrNull()
    }

    override fun onCleared() {
        super.onCleared()
        container.voiceManager.shutdown()
        container.broadcastRoomManager.leaveRoom()
    }

    class Factory(private val container: YasminAppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return YasminViewModel(container) as T
        }
    }
}
