package com.example.viewmodel

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.YasminAppContainer
import com.example.ai.ScreenTaskExecutor
import com.example.automation.BatterySnapshot
import com.example.automation.BatteryVoiceMonitor
import com.example.automation.ConnectorTestResult
import com.example.automation.InstalledAppInfo
import com.example.automation.ScreenShareService
import com.example.automation.SystemPermissionStatus
import com.example.automation.YasminAccessibilityService
import com.example.avatar.AvatarSnapshot
import com.example.core.AvatarState
import com.example.core.BroadcastRoomState
import com.example.core.DiagnosticCategory
import com.example.core.DiagnosticsLogger
import com.example.core.MemoryCategory
import com.example.core.PlannedAction
import com.example.core.ProviderConnectionStatus
import com.example.core.ProviderHealth
import com.example.core.VoicePreset
import com.example.core.YasminSettings
import com.example.data.ConversationEntity
import com.example.data.MemoryEntity
import com.example.data.MessageEntity
import com.example.voice.ElevenLabsVoicePreset
import com.example.voice.OwnerVoiceprint
import com.example.voice.SystemTtsVoiceItem
import com.example.voice.VoiceFeatureProfile
import com.example.voice.VoiceLatencySnapshot
import com.example.voice.VoiceLatencyTracker
import com.example.voice.VoiceUiSnapshot
import com.example.voice.VoiceprintAnalyzer
import com.example.voice.YasminVoiceForegroundService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class VoiceEnrollmentUiState(
    val recordedCount: Int = 0,
    val isRecording: Boolean = false,
    val liveAmplitude: Float = 0f,
    val statusMessage: String = "",
    val isError: Boolean = false
)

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
        "Gemini 3.8 Live ready (or add your own Gemini API key)"
    ),
    val groq: ProviderHealth = ProviderHealth(
        ProviderConnectionStatus.DISCONNECTED,
        "Add comma-separated Groq API keys for fast chat"
    ),
    val elevenLabs: ProviderHealth = ProviderHealth(
        ProviderConnectionStatus.DISCONNECTED,
        "Optional — Male & Female voices active"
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
    val voiceLatency: StateFlow<VoiceLatencySnapshot> = VoiceLatencyTracker.snapshot
    val systemTtsVoices: StateFlow<List<SystemTtsVoiceItem>> = container.voiceManager.systemVoices
    val elevenLabsVoices: StateFlow<List<ElevenLabsVoicePreset>> = container.elevenLabsManager.availableVoices
    val broadcastRoomState: StateFlow<BroadcastRoomState> = container.broadcastRoomManager.roomState
    val geminiApiKey: StateFlow<String> = container.securityManager.geminiApiKey
    val groqKeys: StateFlow<List<String>> = container.securityManager.groqKeys
    val elevenLabsKey: StateFlow<String> = container.securityManager.elevenLabsKey
    val telegramBotToken: StateFlow<String> = container.securityManager.telegramBotToken
    val githubToken: StateFlow<String> = container.securityManager.githubToken
    val googleConnectorKey: StateFlow<String> = container.securityManager.googleConnectorKey
    val activeGroqKeyIndex: StateFlow<Int> = container.groqManager.activeKeyIndex

    private val batteryVoiceMonitor = BatteryVoiceMonitor(
        context = container.appContext,
        isEnabledProvider = { settings.value.batteryVoiceAlertsEnabled },
        onSpeakAnnouncement = { announcement ->
            container.voiceManager.speak(announcement, settings.value)
        }
    )
    val batterySnapshot: StateFlow<BatterySnapshot> = batteryVoiceMonitor.snapshot

    val savedSkills: StateFlow<List<MemoryEntity>> = memories
        .map { list -> list.filter { it.category == MemoryCategory.SKILL.name } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _connectorStatusMessage = MutableStateFlow<String?>(null)
    val connectorStatusMessage: StateFlow<String?> = _connectorStatusMessage.asStateFlow()

    private val _isConnectorBusy = MutableStateFlow(false)
    val isConnectorBusy: StateFlow<Boolean> = _isConnectorBusy.asStateFlow()

    private val _skillImportStatus = MutableStateFlow<String?>(null)
    val skillImportStatus: StateFlow<String?> = _skillImportStatus.asStateFlow()

    private val _isImportingSkill = MutableStateFlow(false)
    val isImportingSkill: StateFlow<Boolean> = _isImportingSkill.asStateFlow()

    private val _isLoadingElevenLabsVoices = MutableStateFlow(false)
    val isLoadingElevenLabsVoices: StateFlow<Boolean> = _isLoadingElevenLabsVoices.asStateFlow()

    private val _elevenLabsVoicesStatus = MutableStateFlow<String?>(null)
    val elevenLabsVoicesStatus: StateFlow<String?> = _elevenLabsVoicesStatus.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppInfo>> = _installedApps.asStateFlow()

    val isScreenSharing: StateFlow<Boolean> = ScreenShareService.isSharing
    val latestSharedScreen: StateFlow<Bitmap?> = ScreenShareService.latestPreview
    val screenShareStatus: StateFlow<String> = ScreenShareService.statusMessage
    val accessibilityActive: StateFlow<Boolean> = YasminAccessibilityService.isRunning

    private val _isRunningScreenTask = MutableStateFlow(false)
    val isRunningScreenTask: StateFlow<Boolean> = _isRunningScreenTask.asStateFlow()

    private val _screenTaskStatus = MutableStateFlow<String?>(null)
    val screenTaskStatus: StateFlow<String?> = _screenTaskStatus.asStateFlow()

    val savedScreenTasks: StateFlow<List<MemoryEntity>> = memories
        .map { list -> list.filter { ScreenTaskExecutor.isScreenTaskMemory(it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _voiceEnrollment = MutableStateFlow(VoiceEnrollmentUiState())
    val voiceEnrollment: StateFlow<VoiceEnrollmentUiState> = _voiceEnrollment.asStateFlow()
    private val collectedVoiceProfiles = mutableListOf<VoiceFeatureProfile>()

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
    private var greetingJob: Job? = null

    init {
        container.avatarManager.markWebGlReady(true)
        DiagnosticsLogger.updateHealth { it.copy(avatarWebGlReady = true) }
        batteryVoiceMonitor.start()
        viewModelScope.launch {
            conversations.collect { list ->
                if (_activeConversationId.value == null && list.isNotEmpty()) {
                    _activeConversationId.value = list.first().id
                    _chatState.value = _chatState.value.copy(activeConversationId = list.first().id)
                }
            }
        }
        viewModelScope.launch {
            settings.collect { current ->
                if (!_voiceEnrollment.value.isRecording && collectedVoiceProfiles.isEmpty()) {
                    _voiceEnrollment.value = _voiceEnrollment.value.copy(
                        recordedCount = current.enrolledVoiceSamplesCount
                    )
                }
            }
        }
        viewModelScope.launch {
            YasminAccessibilityService.lastAutomationStatus.collect { msg ->
                if (!msg.isNullOrBlank()) {
                    _chatState.value = _chatState.value.copy(statusBanner = msg)
                }
            }
        }
        refreshInitialProviderStatuses()
        viewModelScope.launch {
            container.geminiManager.prewarmConnection()
        }
    }

    private fun refreshInitialProviderStatuses() {
        val hasCustomGemini = container.securityManager.geminiApiKey.value.isNotBlank()
        val hasGroq = container.securityManager.groqKeys.value.isNotEmpty()
        val hasEleven = container.securityManager.elevenLabsKey.value.isNotBlank()
        _providersHealth.value = _providersHealth.value.copy(
            gemini = if (hasCustomGemini) {
                ProviderHealth(ProviderConnectionStatus.READY, "Your encrypted Gemini API key saved · Gemini 3.8 Live ready")
            } else if (container.geminiManager.isFirebaseAvailable()) {
                ProviderHealth(ProviderConnectionStatus.READY, "Built-in Gemini 3.8 Live ready (or paste your key below)")
            } else {
                ProviderHealth(ProviderConnectionStatus.DISCONNECTED, "Standalone APK — paste your free Gemini API key below")
            },
            groq = if (hasGroq) {
                ProviderHealth(ProviderConnectionStatus.READY, "${container.securityManager.groqKeys.value.size} encrypted key(s) ready")
            } else {
                ProviderHealth(ProviderConnectionStatus.DISCONNECTED, "No Groq key saved")
            },
            elevenLabs = if (hasEleven) {
                ProviderHealth(ProviderConnectionStatus.READY, "Encrypted ElevenLabs key ready")
            } else {
                ProviderHealth(ProviderConnectionStatus.DISCONNECTED, "Optional — Male & Female voices active")
            }
        )
    }

    fun refreshPermissions() {
        val status = container.automationManager.getPermissionStatus()
        _permissionStatus.value = status
        DiagnosticsLogger.updateHealth {
            it.copy(micPermissionGranted = status.micGranted)
        }
    }

    /**
     * Runs a live end-to-end diagnostic check across Network, Mic permission,
     * Gemini 3.8 Live AI, Speaker TTS, 3D Avatar WebGL, and Keystore Vault.
     */
    fun runFullSelfCheck() {
        viewModelScope.launch {
            DiagnosticsLogger.updateHealth { it.copy(isChecking = true) }
            val netOk = isInternetConnected()
            val perms = container.automationManager.getPermissionStatus()
            _permissionStatus.value = perms
            val keystoreOk = container.securityManager.isKeystoreReady()
            val ttsOk = container.voiceManager.ttsReady
            val avatarOk = container.avatarManager.snapshot.value.isWebGlReady

            DiagnosticsLogger.updateHealth {
                it.copy(
                    internetConnected = netOk,
                    micPermissionGranted = perms.micGranted,
                    keystoreReady = keystoreOk,
                    ttsReady = ttsOk,
                    avatarWebGlReady = avatarOk
                )
            }

            if (!netOk) {
                DiagnosticsLogger.logError(
                    DiagnosticCategory.SYSTEM,
                    "No Internet Connection",
                    "Device appears offline.",
                    "Wi-Fi ya Mobile Data ON karein, phir dobara try karein."
                )
            }

            val geminiHealth = container.geminiManager.testConnection()
            _providersHealth.value = _providersHealth.value.copy(gemini = geminiHealth)

            DiagnosticsLogger.updateHealth {
                it.copy(
                    isChecking = false,
                    lastCheckedAt = System.currentTimeMillis(),
                    geminiReady = geminiHealth.status == ProviderConnectionStatus.READY,
                    geminiSummary = geminiHealth.detail
                )
            }
        }
    }

    private fun isInternetConnected(): Boolean {
        return runCatching {
            val cm = container.appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(false)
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

    /**
     * Direct Gemini 3.8 Live Audio voice turn (bypasses SpeechRecognizer Error 11 completely).
     */
    fun sendLiveAudioPrompt(wavBytes: ByteArray) {
        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            val currentSettings = settings.value
            val convId = _activeConversationId.value ?: container.memoryManager.createConversation(
                title = "Live Voice Talk",
                personality = currentSettings.personality.label
            ).also {
                _activeConversationId.value = it
                _chatState.value = _chatState.value.copy(activeConversationId = it)
            }

            val existingMessages = container.memoryManager.getMessagesOnce(convId)
            container.memoryManager.appendMessage(
                conversationId = convId,
                role = "user",
                content = "[Voice message]"
            )

            _chatState.value = _chatState.value.copy(
                isGenerating = true,
                streamingReply = "",
                errorBanner = null
            )

            // Ultra-fast sentence-by-sentence streaming speech works for BOTH Android TTS and ElevenLabs
            val useInstantStreamingSpeech = true
            val speechBuffer = StringBuilder()
            var spokenFirstClause = false
            container.voiceManager.beginStreamingSpeech(currentSettings)

            try {
                val liveScreenBmp = if (ScreenShareService.isSharing.value) {
                    ScreenShareService.captureLatestBitmapCopy()
                } else null
                val result = container.aiBrainManager.generateLiveAudioReply(
                    wavAudioBytes = wavBytes,
                    settings = currentSettings,
                    historyMessages = existingMessages,
                    sharedScreenBitmap = liveScreenBmp,
                    savedScreenTasks = savedScreenTasks.value,
                    onDelta = { delta ->
                        speechBuffer.append(delta)
                        val chunkToSpeak = extractSpeakableClause(speechBuffer, !spokenFirstClause)
                        if (chunkToSpeak != null) {
                            spokenFirstClause = true
                            container.voiceManager.enqueueStreamingSentence(chunkToSpeak)
                        }
                    },
                    onStreamChunk = { partial ->
                        _chatState.value = _chatState.value.copy(
                            streamingReply = partial,
                            lastVoiceReply = partial
                        )
                    }
                )

                if (result.isSilentAudio) {
                    container.voiceManager.stopSpeaking(preserveLiveSession = true)
                    _chatState.value = _chatState.value.copy(
                        isGenerating = false,
                        streamingReply = ""
                    )
                    container.voiceManager.resumeLiveListeningIfActive()
                    return@launch
                }

                // Execute visual screen steps if Screen Sharing is active
                var autoActionStatus: String? = null
                if (result.screenSteps.isNotEmpty()) {
                    val logs = ScreenTaskExecutor.executeSteps(
                        steps = result.screenSteps,
                        settings = currentSettings,
                        automationManager = container.automationManager
                    )
                    autoActionStatus = logs.joinToString(" · ")
                    _screenTaskStatus.value = autoActionStatus
                }

                val action = result.plannedAction
                var pendingActionForConfirm: PlannedAction? = null
                if (action != null) {
                    if (!action.requiresConfirmation) {
                        autoActionStatus = container.automationManager.executeConfirmedAction(action, currentSettings)
                        container.memoryManager.appendMessage(
                            conversationId = convId,
                            role = "action",
                            content = "Auto Action (${action.actionType} → ${action.target}): $autoActionStatus",
                            providerUsed = "Phone Control"
                        )
                    } else {
                        pendingActionForConfirm = action
                    }
                }

                val factualToolTypes = setOf("GET_TIME", "GET_BATTERY", "GET_LOCATION", "READ_NOTIFICATIONS")
                val tail = speechBuffer.toString().trim()
                if (tail.isNotEmpty()) {
                    container.voiceManager.enqueueStreamingSentence(tail)
                }
                if (action != null && action.actionType.uppercase() in factualToolTypes && !autoActionStatus.isNullOrBlank()) {
                    container.voiceManager.enqueueStreamingSentence(autoActionStatus)
                }
                container.voiceManager.finishStreamingSpeech()

                val finalReplyText = if (action != null && action.actionType.uppercase() in factualToolTypes && !autoActionStatus.isNullOrBlank()) {
                    "${result.replyText}\n$autoActionStatus".trim()
                } else {
                    result.replyText
                }

                container.memoryManager.appendMessage(
                    conversationId = convId,
                    role = "assistant",
                    content = finalReplyText,
                    providerUsed = result.providerUsed
                )

                // Save remembered task if user taught one via voice
                result.rememberedTask?.let { (taskTitle, taskSteps) ->
                    saveScreenTask(taskTitle, taskSteps)
                }

                _chatState.value = _chatState.value.copy(
                    isGenerating = false,
                    streamingReply = "",
                    pendingAction = pendingActionForConfirm,
                    statusBanner = autoActionStatus ?: _chatState.value.statusBanner,
                    lastVoiceReply = finalReplyText
                )
            } catch (e: TimeoutCancellationException) {
                container.voiceManager.finishStreamingSpeech()
                _chatState.value = _chatState.value.copy(
                    isGenerating = false,
                    streamingReply = "",
                    errorBanner = "Gemini 3.8 Live timed out. Check Settings -> Logs."
                )
                container.voiceManager.resumeLiveListeningIfActive(900L)
            } catch (e: CancellationException) {
                container.voiceManager.stopSpeaking(preserveLiveSession = false)
                _chatState.value = _chatState.value.copy(isGenerating = false, streamingReply = "")
                throw e
            } catch (e: Exception) {
                container.voiceManager.finishStreamingSpeech()
                val msg = e.localizedMessage ?: "Gemini 3.8 Live connection failed."
                _chatState.value = _chatState.value.copy(
                    isGenerating = false,
                    streamingReply = "",
                    errorBanner = msg
                )
                container.voiceManager.resumeLiveListeningIfActive(1200L)
            }
        }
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

            // Sentence-by-sentence streaming TTS for BOTH Android TTS & ElevenLabs
            val useInstantStreamingSpeech = liveVoiceMode || speakAfterReply || currentSettings.autoSpeakReplies
            val speechBuffer = StringBuilder()
            var spokenFirstClause = false
            if (useInstantStreamingSpeech) {
                container.voiceManager.beginStreamingSpeech(currentSettings)
            }

            try {
                // Auto-remember any screen task the user teaches ("yaad rakhna... baad mein kar dena")
                ScreenTaskExecutor.detectRememberTaskIntent(effectivePrompt)?.let { (title, steps) ->
                    saveScreenTask(title, steps)
                }
                val bitmap = attachedUri?.let { loadScaledBitmap(it) }
                val sharedScreenBmp = if (bitmap == null && ScreenShareService.isSharing.value) {
                    ScreenShareService.captureLatestBitmapCopy()
                } else null
                val result = container.aiBrainManager.generateReply(
                    prompt = effectivePrompt,
                    settings = currentSettings,
                    historyMessages = existingMessages,
                    attachedImage = bitmap,
                    sharedScreenBitmap = sharedScreenBmp,
                    savedScreenTasks = savedScreenTasks.value,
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

                var autoActionStatus: String? = null
                if (result.screenSteps.isNotEmpty()) {
                    val logs = ScreenTaskExecutor.executeSteps(
                        steps = result.screenSteps,
                        settings = currentSettings,
                        automationManager = container.automationManager
                    )
                    autoActionStatus = logs.joinToString(" · ")
                    _screenTaskStatus.value = autoActionStatus
                }

                val action = result.plannedAction
                var pendingActionForConfirm: PlannedAction? = null
                if (action != null) {
                    if (!action.requiresConfirmation) {
                        autoActionStatus = container.automationManager.executeConfirmedAction(action, currentSettings)
                        container.memoryManager.appendMessage(
                            conversationId = convId,
                            role = "action",
                            content = "Auto Action (${action.actionType} → ${action.target}): $autoActionStatus",
                            providerUsed = "Phone Control"
                        )
                    } else {
                        pendingActionForConfirm = action
                    }
                }

                val factualToolTypes = setOf("GET_TIME", "GET_BATTERY", "GET_LOCATION", "READ_NOTIFICATIONS")
                if (useInstantStreamingSpeech) {
                    val tail = speechBuffer.toString().trim()
                    if (tail.isNotEmpty()) {
                        container.voiceManager.enqueueStreamingSentence(tail)
                    }
                    if (action != null && action.actionType.uppercase() in factualToolTypes && !autoActionStatus.isNullOrBlank()) {
                        container.voiceManager.enqueueStreamingSentence(autoActionStatus)
                    }
                    container.voiceManager.finishStreamingSpeech()
                }

                val finalReplyText = if (action != null && action.actionType.uppercase() in factualToolTypes && !autoActionStatus.isNullOrBlank()) {
                    "${result.replyText}\n$autoActionStatus".trim()
                } else {
                    result.replyText
                }

                container.memoryManager.appendMessage(
                    conversationId = convId,
                    role = "assistant",
                    content = finalReplyText,
                    providerUsed = result.providerUsed
                )

                _chatState.value = _chatState.value.copy(
                    isGenerating = false,
                    streamingReply = "",
                    pendingAction = pendingActionForConfirm,
                    statusBanner = autoActionStatus ?: _chatState.value.statusBanner,
                    lastVoiceReply = finalReplyText
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                if (useInstantStreamingSpeech) container.voiceManager.finishStreamingSpeech()
                _chatState.value = _chatState.value.copy(
                    isGenerating = false,
                    streamingReply = "",
                    errorBanner = "Response timed out. Check Settings -> Logs."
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

    private fun extractSpeakableClause(buffer: StringBuilder, isFirstClause: Boolean): String? {
        val text = buffer.toString()
        // Ultra-fast flush on sentence boundaries (. ! ? । newline) as soon as >= 4 chars are ready
        val endIdx = text.indexOfFirst { it == '.' || it == '!' || it == '?' || it == '।' || it == '\n' }
        if (endIdx >= 4) {
            val clause = text.substring(0, endIdx + 1).trim()
            buffer.delete(0, endIdx + 1)
            return clause
        }
        if (isFirstClause && text.length >= 18) {
            val commaIdx = text.indexOfFirst { it == ',' || it == ';' || it == ':' }
            if (commaIdx >= 8) {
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
            val resultText = container.automationManager.executeConfirmedAction(action, settings.value)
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

    // Ultra-Fast Live Voice: uses persistent Gemini Live WebSocket when available,
    // with automatic fallback to fast 420ms-VAD Direct Mic streaming.
    fun startVoiceCapture(wakeWordOnly: Boolean = false, liveSession: Boolean = true) {
        activeGenerationJob?.cancel()
        val currentSettings = settings.value
        if (wakeWordOnly) {
            container.voiceManager.startListening(
                settings = currentSettings,
                wakeWordOnly = true,
                liveSession = false
            ) { spokenText ->
                sendPrompt(spokenText, speakAfterReply = true, liveVoiceMode = true)
            }
            return
        }

        if (liveSession) {
            viewModelScope.launch {
                val sysInstruction = container.aiBrainManager.buildSystemInstruction(
                    settings = currentSettings,
                    userQuery = "",
                    liveVoiceMode = true
                )
                container.voiceManager.startRealtimeLiveConversation(
                    settings = currentSettings,
                    systemInstruction = sysInstruction,
                    onLiveTranscriptUpdate = { _, assistantPartial ->
                        if (assistantPartial.isNotBlank()) {
                            _chatState.value = _chatState.value.copy(
                                streamingReply = assistantPartial,
                                lastVoiceReply = assistantPartial
                            )
                        }
                    },
                    onTurnComplete = { userText, assistantText ->
                        handleLiveWebSocketTurnComplete(userText, assistantText)
                    },
                    onFallbackToDirectCapture = {
                        container.voiceManager.startDirectLiveAudioListening(
                            settings = settings.value,
                            onBargeIn = {
                                activeGenerationJob?.cancel()
                            }
                        ) { wavBytes ->
                            sendLiveAudioPrompt(wavBytes)
                        }
                    }
                )
            }
        } else {
            container.voiceManager.startDirectLiveAudioListening(
                settings = currentSettings,
                onBargeIn = {
                    activeGenerationJob?.cancel()
                }
            ) { wavBytes ->
                sendLiveAudioPrompt(wavBytes)
            }
        }
    }

    private fun handleLiveWebSocketTurnComplete(userText: String, assistantText: String) {
        val cleanUser = userText.trim()
        val cleanAssistant = assistantText.trim()
        if (cleanUser.isBlank() && cleanAssistant.isBlank()) return

        viewModelScope.launch {
            val currentSettings = settings.value
            val convId = _activeConversationId.value ?: container.memoryManager.createConversation(
                title = cleanUser.ifBlank { "Gemini Live Talk" }.take(44),
                personality = currentSettings.personality.label
            ).also {
                _activeConversationId.value = it
                _chatState.value = _chatState.value.copy(activeConversationId = it)
            }

            if (cleanUser.isNotBlank()) {
                container.memoryManager.appendMessage(
                    conversationId = convId,
                    role = "user",
                    content = cleanUser
                )
                // Execute hands-free phone control commands immediately if spoken during Live WS!
                val action = container.aiBrainManager.detectPlannedAction(
                    prompt = cleanUser,
                    settings = currentSettings,
                    fastOnly = true
                )
                if (action != null && !action.requiresConfirmation) {
                    val resultText = container.automationManager.executeConfirmedAction(action, currentSettings)
                    container.memoryManager.appendMessage(
                        conversationId = convId,
                        role = "action",
                        content = "Auto Action (${action.actionType} → ${action.target}): $resultText",
                        providerUsed = "Phone Control"
                    )
                    _chatState.value = _chatState.value.copy(statusBanner = resultText)
                }
            }

            if (cleanAssistant.isNotBlank()) {
                container.memoryManager.appendMessage(
                    conversationId = convId,
                    role = "assistant",
                    content = cleanAssistant,
                    providerUsed = "Gemini Live WebSocket"
                )
            }

            _chatState.value = _chatState.value.copy(
                isGenerating = false,
                streamingReply = "",
                lastVoiceReply = cleanAssistant.ifBlank { _chatState.value.lastVoiceReply }
            )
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

    fun triggerGreetingWave() {
        val currentState = container.avatarManager.snapshot.value.state
        if (currentState == AvatarState.SPEAKING || currentState == AvatarState.LISTENING) return
        greetingJob?.cancel()
        container.avatarManager.triggerGreeting("Hello ${settings.value.userName}!")
        greetingJob = viewModelScope.launch {
            delay(2400L)
            if (container.avatarManager.snapshot.value.state == AvatarState.GREETING) {
                container.avatarManager.setState(AvatarState.IDLE, "Ready")
            }
        }
    }

    fun markForgeWebGlReady(ready: Boolean) {
        container.avatarManager.markWebGlReady(ready)
        DiagnosticsLogger.updateHealth { it.copy(avatarWebGlReady = ready) }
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
        DiagnosticsLogger.logInfo(DiagnosticCategory.GEMINI, "Gemini API Key Updated", "Encrypted in Android Keystore")
    }

    fun deleteGeminiKey() {
        container.securityManager.deleteGeminiKey()
        refreshInitialProviderStatuses()
    }

    fun saveGroqKeysCommaSeparated(raw: String): Int {
        val count = container.securityManager.saveGroqKeysCommaSeparated(raw)
        refreshInitialProviderStatuses()
        DiagnosticsLogger.logInfo(DiagnosticCategory.GROQ, "Groq Keys Saved", "$count key(s) encrypted in Keystore")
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
            DiagnosticsLogger.updateHealth {
                it.copy(
                    geminiReady = result.status == ProviderConnectionStatus.READY,
                    geminiSummary = result.detail
                )
            }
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

    fun refreshSystemTtsVoices() {
        container.voiceManager.refreshSystemVoices()
    }

    fun previewSystemVoice(voice: SystemTtsVoiceItem) {
        container.voiceManager.previewSystemVoice(voice, settings.value)
    }

    fun previewElevenLabsVoice(voice: ElevenLabsVoicePreset) {
        container.voiceManager.previewElevenLabsVoice(voice, settings.value)
    }

    fun fetchElevenLabsVoices() {
        viewModelScope.launch {
            _isLoadingElevenLabsVoices.value = true
            _elevenLabsVoicesStatus.value = "Fetching Male & Female voices from ElevenLabs..."
            val result = container.elevenLabsManager.fetchVoices()
            result.onSuccess { list ->
                _elevenLabsVoicesStatus.value = "Loaded ${list.size} ElevenLabs voices (Male & Female)"
            }.onFailure { err ->
                _elevenLabsVoicesStatus.value = err.localizedMessage ?: "Failed to fetch ElevenLabs voices"
            }
            _isLoadingElevenLabsVoices.value = false
        }
    }

    // 5-Sample Owner Voice Enrollment & Voice Lock Security
    fun recordNextVoiceSample() {
        if (_voiceEnrollment.value.isRecording) return
        if (collectedVoiceProfiles.size >= 5) {
            collectedVoiceProfiles.clear()
        }
        val nextNum = collectedVoiceProfiles.size + 1
        _voiceEnrollment.value = VoiceEnrollmentUiState(
            recordedCount = collectedVoiceProfiles.size,
            isRecording = true,
            liveAmplitude = 0f,
            statusMessage = "Recording Sample $nextNum/5... Boliye \"${settings.value.wakeWord}\"",
            isError = false
        )

        container.voiceManager.captureVoiceSampleForSecurity(
            onAmplitude = { amp ->
                _voiceEnrollment.value = _voiceEnrollment.value.copy(liveAmplitude = amp)
            },
            onCaptured = { pcmSamples ->
                viewModelScope.launch(Dispatchers.Default) {
                    val profile = VoiceprintAnalyzer.extractProfile(pcmSamples)
                    if (profile == null) {
                        _voiceEnrollment.value = VoiceEnrollmentUiState(
                            recordedCount = collectedVoiceProfiles.size,
                            isRecording = false,
                            liveAmplitude = 0f,
                            statusMessage = "Awaaz bahut dheemi ya chhoti thi — thoda saaf bolein aur dobara try karein.",
                            isError = true
                        )
                        return@launch
                    }

                    collectedVoiceProfiles.add(profile)
                    val count = collectedVoiceProfiles.size
                    if (count >= 5) {
                        val voiceprint = VoiceprintAnalyzer.buildOwnerVoiceprint(collectedVoiceProfiles)
                        if (voiceprint != null) {
                            val json = voiceprint.toJsonString()
                            container.settingsManager.updateSettings {
                                it.copy(
                                    ownerVoiceprintJson = json,
                                    enrolledVoiceSamplesCount = 5,
                                    voiceLockEnabled = true
                                )
                            }
                            DiagnosticsLogger.logInfo(
                                DiagnosticCategory.VOICE,
                                "Owner Voiceprint Enrolled (5/5)",
                                "Avg pitch: ${voiceprint.averageProfile.fundamentalPitchHz.toInt()} Hz · Voice Lock Active"
                            )
                            _voiceEnrollment.value = VoiceEnrollmentUiState(
                                recordedCount = 5,
                                isRecording = false,
                                liveAmplitude = 0f,
                                statusMessage = "5/5 Samples Saved! Owner Voice Lock ON ho gaya (${voiceprint.averageProfile.fundamentalPitchHz.toInt()} Hz).",
                                isError = false
                            )
                        } else {
                            _voiceEnrollment.value = VoiceEnrollmentUiState(
                                recordedCount = 0,
                                isRecording = false,
                                statusMessage = "Voiceprint build failed — please re-record.",
                                isError = true
                            )
                            collectedVoiceProfiles.clear()
                        }
                    } else {
                        container.settingsManager.updateSettings {
                            it.copy(enrolledVoiceSamplesCount = count)
                        }
                        _voiceEnrollment.value = VoiceEnrollmentUiState(
                            recordedCount = count,
                            isRecording = false,
                            liveAmplitude = 0f,
                            statusMessage = "Sample $count/5 recorded! Ab Sample ${count + 1}/5 record karein.",
                            isError = false
                        )
                    }
                }
            },
            onError = { errMsg ->
                _voiceEnrollment.value = VoiceEnrollmentUiState(
                    recordedCount = collectedVoiceProfiles.size,
                    isRecording = false,
                    liveAmplitude = 0f,
                    statusMessage = errMsg,
                    isError = true
                )
            }
        )
    }

    fun resetOwnerVoiceprint() {
        collectedVoiceProfiles.clear()
        viewModelScope.launch {
            container.settingsManager.updateSettings {
                it.copy(
                    ownerVoiceprintJson = "",
                    enrolledVoiceSamplesCount = 0,
                    voiceLockEnabled = false
                )
            }
            _voiceEnrollment.value = VoiceEnrollmentUiState(
                recordedCount = 0,
                isRecording = false,
                statusMessage = "Voiceprint reset ho gaya. Naye 5 samples record karein.",
                isError = false
            )
        }
    }

    fun testOwnerVoiceMatch() {
        val currentSettings = settings.value
        val savedVoiceprint = OwnerVoiceprint.fromJsonString(currentSettings.ownerVoiceprintJson)
        if (savedVoiceprint == null) {
            _voiceEnrollment.value = _voiceEnrollment.value.copy(
                statusMessage = "Pehle 5 voice samples record karein.",
                isError = true
            )
            return
        }
        if (_voiceEnrollment.value.isRecording) return

        _voiceEnrollment.value = _voiceEnrollment.value.copy(
            isRecording = true,
            liveAmplitude = 0f,
            statusMessage = "Testing Voice Lock... Kuch bolein (${currentSettings.wakeWord})",
            isError = false
        )

        container.voiceManager.captureVoiceSampleForSecurity(
            onAmplitude = { amp ->
                _voiceEnrollment.value = _voiceEnrollment.value.copy(liveAmplitude = amp)
            },
            onCaptured = { pcmSamples ->
                viewModelScope.launch(Dispatchers.Default) {
                    val result = VoiceprintAnalyzer.verifySpeaker(
                        pcm16 = pcmSamples,
                        ownerVoiceprint = savedVoiceprint,
                        sensitivityThreshold = currentSettings.voiceLockSensitivity
                    )
                    _voiceEnrollment.value = _voiceEnrollment.value.copy(
                        isRecording = false,
                        liveAmplitude = 0f,
                        statusMessage = result.detail,
                        isError = !result.isOwner
                    )
                }
            },
            onError = { errMsg ->
                _voiceEnrollment.value = _voiceEnrollment.value.copy(
                    isRecording = false,
                    liveAmplitude = 0f,
                    statusMessage = errMsg,
                    isError = true
                )
            }
        )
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

    // Screen Sharing & Remembered Screen Tasks
    fun startScreenShare(resultCode: Int, data: Intent) {
        ScreenShareService.start(container.appContext, resultCode, data)
        _screenTaskStatus.value = "Screen sharing started! Ab aap kuch bhi bol kar ya task run karwa sakti hain."
    }

    fun stopScreenShare() {
        ScreenShareService.stop(container.appContext)
        _screenTaskStatus.value = "Screen sharing stopped."
    }

    fun saveScreenTask(title: String, instructions: String) {
        val cleanTitle = title.trim().removePrefix(ScreenTaskExecutor.SCREEN_TASK_PREFIX)
        if (cleanTitle.isBlank() || instructions.isBlank()) return
        viewModelScope.launch {
            container.memoryManager.addMemory(
                category = MemoryCategory.INSTRUCTION,
                title = "${ScreenTaskExecutor.SCREEN_TASK_PREFIX}$cleanTitle",
                content = instructions.trim(),
                importance = 5
            )
            _screenTaskStatus.value = "Task '$cleanTitle' permanent memory mein save ho gaya!"
            DiagnosticsLogger.logInfo(
                DiagnosticCategory.SYSTEM,
                "Screen Task Saved",
                "$cleanTitle: ${instructions.take(80)}"
            )
        }
    }

    fun runScreenTaskNow(goal: String) {
        if (_isRunningScreenTask.value) return
        viewModelScope.launch {
            _isRunningScreenTask.value = true
            _screenTaskStatus.value = "Shared screen analyze ho rahi hai..."
            try {
                val res = ScreenTaskExecutor.analyzeScreenAndRunTask(
                    goal = goal,
                    settings = settings.value,
                    savedScreenTasks = savedScreenTasks.value,
                    geminiManager = container.geminiManager,
                    automationManager = container.automationManager,
                    onStatus = { status -> _screenTaskStatus.value = status }
                )
                val stepSummary = if (res.stepsExecuted.isNotEmpty()) {
                    " | Actions: ${res.stepsExecuted.joinToString(", ")}"
                } else ""
                _screenTaskStatus.value = "${res.spokenReply}$stepSummary"
                _chatState.value = _chatState.value.copy(
                    lastVoiceReply = res.spokenReply,
                    statusBanner = "${res.spokenReply}$stepSummary"
                )
                container.voiceManager.speak(res.spokenReply, settings.value)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val err = e.localizedMessage ?: "Screen task failed"
                _screenTaskStatus.value = "Error: $err"
                _chatState.value = _chatState.value.copy(errorBanner = err)
            } finally {
                _isRunningScreenTask.value = false
            }
        }
    }

    // Connected Apps & Automation Helpers
    fun loadInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val apps = container.automationManager.getInstalledLauncherApps()
            _installedApps.value = apps
        }
    }

    fun toggleConnectedCustomApp(packageName: String) {
        updateSettings { current ->
            val set = current.connectedCustomPackagesCsv
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toMutableSet()
            if (set.contains(packageName)) set.remove(packageName) else set.add(packageName)
            current.copy(connectedCustomPackagesCsv = set.joinToString(","))
        }
    }

    fun launchAppByPackage(packageName: String, label: String) {
        val result = container.automationManager.openAppByPackage(packageName, label)
        _chatState.value = _chatState.value.copy(statusBanner = result)
    }

    fun quickLaunchApp(appName: String) {
        val result = container.automationManager.openAppOrIntent(appName)
        _chatState.value = _chatState.value.copy(statusBanner = result)
    }

    fun openAppDetailsSettings() = container.automationManager.openAppDetailsSettings()
    fun openAccessibilitySettings() = container.automationManager.openAccessibilitySettings()
    fun openNotificationSettings() = container.automationManager.openNotificationListenerSettings()
    fun openKeyboardSettings() = container.automationManager.openInputMethodSettings()
    fun showKeyboardPicker() = container.automationManager.showInputMethodPicker()

    fun openExternalUrl(url: String) {
        val result = container.automationManager.openWebUrl(url)
        _chatState.value = _chatState.value.copy(statusBanner = result)
    }

    // Battery & Charging Voice Announcements
    fun announceBatteryNow() {
        batteryVoiceMonitor.announceCurrentBatteryNow()
    }

    fun testBatteryAnnouncement(eventKey: String) {
        batteryVoiceMonitor.testChargingAnnouncement(eventKey)
    }

    // Skills Manager (Custom & GitHub Import)
    fun addCustomSkill(title: String, triggerKeywords: String, instructions: String) {
        if (title.isBlank() || instructions.isBlank()) return
        viewModelScope.launch {
            container.memoryManager.addMemory(
                category = MemoryCategory.SKILL,
                title = title.trim(),
                content = instructions.trim(),
                importance = 5,
                keywords = triggerKeywords.trim()
            )
            _skillImportStatus.value = "Skill '${title.trim()}' saved & active!"
        }
    }

    fun importSkillFromGitHub(url: String) {
        if (url.isBlank() || _isImportingSkill.value) return
        viewModelScope.launch {
            _isImportingSkill.value = true
            _skillImportStatus.value = "GitHub se skill load ho rahi hai..."
            val res = container.connectorsManager.importSkillFromGitHubUrl(
                inputUrl = url,
                githubToken = container.securityManager.githubToken.value
            )
            res.onSuccess { draft ->
                container.memoryManager.addMemory(
                    category = MemoryCategory.SKILL,
                    title = draft.title,
                    content = draft.instructions,
                    importance = 5,
                    keywords = draft.triggerKeywords
                )
                _skillImportStatus.value = "GitHub Skill '${draft.title}' successfully add ho gayi!"
            }.onFailure { err ->
                _skillImportStatus.value = "Import failed: ${err.localizedMessage ?: "URL check karein"}"
            }
            _isImportingSkill.value = false
        }
    }

    fun runSkillNow(skill: MemoryEntity) {
        sendPrompt(
            rawText = "Execute my saved skill '${skill.title}': ${skill.content}",
            speakAfterReply = true,
            liveVoiceMode = false
        )
    }

    // Connectors Hub (Telegram, GitHub, Google, Custom Webhook)
    fun saveTelegramBotToken(token: String) {
        container.securityManager.saveTelegramBotToken(token)
        _connectorStatusMessage.value = if (token.isBlank()) "Telegram token removed." else "Telegram Bot Token encrypted & saved!"
    }

    fun saveGitHubToken(token: String) {
        container.securityManager.saveGitHubToken(token)
        _connectorStatusMessage.value = if (token.isBlank()) "GitHub token removed." else "GitHub Token encrypted & saved!"
    }

    fun saveGoogleConnectorKey(key: String) {
        container.securityManager.saveGoogleConnectorKey(key)
        _connectorStatusMessage.value = if (key.isBlank()) "Google key removed." else "Google Connector Key encrypted & saved!"
    }

    fun testTelegramConnector() {
        viewModelScope.launch {
            _isConnectorBusy.value = true
            val res: ConnectorTestResult = container.connectorsManager.testTelegramBot(
                container.securityManager.telegramBotToken.value
            )
            _connectorStatusMessage.value = res.message
            if (res.success) updateSettings { it.copy(connectorTelegramEnabled = true) }
            _isConnectorBusy.value = false
        }
    }

    fun sendTelegramTestMessage(chatId: String, message: String) {
        viewModelScope.launch {
            _isConnectorBusy.value = true
            val res = container.connectorsManager.sendTelegramMessage(
                botToken = container.securityManager.telegramBotToken.value,
                chatId = chatId.ifBlank { settings.value.connectorTelegramChatId },
                text = message
            )
            _connectorStatusMessage.value = res.message
            _isConnectorBusy.value = false
        }
    }

    fun testGitHubConnector() {
        viewModelScope.launch {
            _isConnectorBusy.value = true
            val res = container.connectorsManager.testGitHubConnection(
                token = container.securityManager.githubToken.value,
                fallbackUsername = settings.value.connectorGitHubUsername
            )
            _connectorStatusMessage.value = res.message
            if (res.success) updateSettings { it.copy(connectorGitHubEnabled = true) }
            _isConnectorBusy.value = false
        }
    }

    fun triggerCustomWebhook(eventName: String, payloadText: String) {
        viewModelScope.launch {
            _isConnectorBusy.value = true
            val res = container.connectorsManager.triggerCustomWebhook(
                webhookUrl = settings.value.connectorWebhookUrl,
                eventName = eventName,
                payloadText = payloadText
            )
            _connectorStatusMessage.value = res.message
            _isConnectorBusy.value = false
        }
    }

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
        batteryVoiceMonitor.stop()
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
