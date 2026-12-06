package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.avatar.AvatarManager
import com.example.core.AiProviderType
import com.example.core.AvatarState
import com.example.core.PlannedAction
import com.example.core.YasminSettings
import com.example.data.MemoryEntity
import com.example.data.MemoryManager
import com.example.data.MessageEntity
import kotlinx.coroutines.CancellationException
import java.util.UUID

data class BrainTurnResult(
    val replyText: String,
    val providerUsed: String,
    val plannedAction: PlannedAction? = null,
    val screenSteps: List<ScreenStepAction> = emptyList(),
    val rememberedTask: Pair<String, String>? = null
)

class AIBrainManager(
    private val geminiManager: GeminiManager,
    private val groqManager: GroqManager,
    private val offlineAIManager: OfflineAIManager,
    private val memoryManager: MemoryManager,
    private val avatarManager: AvatarManager
) {
    companion object {
        private const val TAG = "AIBrainManager"
        private val ACTION_TAG_REGEX = Regex("\\[\\[ACTION:([A-Z_]+)\\|([^|\\]]*)\\|?([^\\]]*)\\]\\]")
        private val REMEMBER_TASK_REGEX = Regex("\\[\\[REMEMBER_TASK:([^|\\]]+)\\|([^\\]]+)\\]\\]")
    }

    suspend fun buildSystemInstruction(
        settings: YasminSettings,
        userQuery: String,
        liveVoiceMode: Boolean = false
    ): String {
        val memoryContext = if (userQuery.isNotBlank()) memoryManager.buildMemoryContextPrompt(userQuery) else ""
        return buildString {
            appendLine("You are ${settings.assistantName}, a futuristic, expressive personal Android AI assistant.")
            appendLine("The user's name is ${settings.userName}. Address them naturally as ${settings.userName} when appropriate.")
            appendLine("Personality (${settings.personality.label}): ${settings.personality.promptDirective}")
            appendLine("Language (${settings.language.label}): ${settings.language.directive}")
            appendLine("Response Style (${settings.responseStyle.label}): ${settings.responseStyle.directive}")
            if (liveVoiceMode) {
                appendLine("LIVE VOICE MODE: You are talking live out loud right now using Gemini 3.8 Live. Respond immediately in 1 to 3 short, natural, spoken sentences. Do NOT use markdown, asterisks, emojis, or bullet lists so speech starts smoothly and instantaneously.")
            }
            if (settings.customInstructions.isNotBlank()) {
                appendLine("User Custom Instructions: ${settings.customInstructions.trim()}")
            }
            appendLine("Honesty Rule: Never claim you executed a phone action unless the system confirms it succeeded.")
            if (memoryContext.isNotBlank()) {
                appendLine()
                appendLine(memoryContext)
            }
        }
    }

    /**
     * Direct Gemini 3.8 Live Audio turn: takes raw recorded WAV audio bytes directly from
     * LiveAudioRecorder, streams YASMIN's instant spoken response, AND extracts any [[ACTION:...]] voice command!
     */
    suspend fun generateLiveAudioReply(
        wavAudioBytes: ByteArray,
        settings: YasminSettings,
        historyMessages: List<MessageEntity>,
        sharedScreenBitmap: Bitmap? = null,
        savedScreenTasks: List<MemoryEntity> = emptyList(),
        onDelta: ((String) -> Unit)? = null,
        onStreamChunk: (String) -> Unit
    ): BrainTurnResult {
        avatarManager.setState(AvatarState.THINKING, if (sharedScreenBitmap != null) "Seeing screen & replying..." else "Listening & replying...")
        val baseSystem = buildSystemInstruction(settings, "", liveVoiceMode = true)
        val systemInstruction = if (sharedScreenBitmap != null) {
            baseSystem + ScreenTaskExecutor.buildLiveScreenSystemContext(savedScreenTasks)
        } else if (savedScreenTasks.isNotEmpty()) {
            baseSystem + "\nSaved Screen Tasks:\n" + savedScreenTasks.joinToString("\n") {
                "- ${ScreenTaskExecutor.cleanTaskTitle(it)}: ${it.content}"
            }
        } else {
            baseSystem
        }
        return try {
            val (rawReply, providerUsed) = geminiManager.streamAudioLiveReply(
                wavAudioBytes = wavAudioBytes,
                systemInstruction = systemInstruction,
                historyMessages = historyMessages,
                attachedScreenBitmap = sharedScreenBitmap,
                onDelta = { delta ->
                    // Never speak internal [[...]] control tags out loud
                    if (!delta.contains("[[")) onDelta?.invoke(delta)
                },
                onChunk = { partial ->
                    onStreamChunk(stripControlTags(partial))
                }
            )
            val extractedAction = extractActionTag(rawReply)
            val screenSteps = ScreenTaskExecutor.parseScreenSteps(rawReply)
            val rememberedTask = extractRememberTaskTag(rawReply)
            val cleanReply = stripControlTags(rawReply)
            BrainTurnResult(
                replyText = cleanReply.ifBlank { "Thik hai, main abhi kar rahi hoon." },
                providerUsed = providerUsed,
                plannedAction = extractedAction,
                screenSteps = screenSteps,
                rememberedTask = rememberedTask
            )
        } catch (e: CancellationException) {
            avatarManager.setState(AvatarState.IDLE, "Cancelled")
            throw e
        } catch (e: Exception) {
            avatarManager.setState(AvatarState.ERROR, "Connection error")
            throw e
        }
    }

    private fun stripControlTags(text: String): String =
        ScreenTaskExecutor.stripScreenSteps(text)
            .replace(ACTION_TAG_REGEX, "")
            .replace(REMEMBER_TASK_REGEX, "")
            .replace("[[ACTION:", "")
            .replace("[[SCREEN_STEP:", "")
            .replace("[[REMEMBER_TASK:", "")
            .trim()

    private fun extractRememberTaskTag(rawText: String): Pair<String, String>? {
        val m = REMEMBER_TASK_REGEX.find(rawText) ?: return null
        val title = m.groupValues.getOrNull(1)?.trim().orEmpty()
        val steps = m.groupValues.getOrNull(2)?.trim().orEmpty()
        return if (title.isNotBlank() && steps.isNotBlank()) title to steps else null
    }

    private fun extractActionTag(rawText: String): PlannedAction? {
        val match = ACTION_TAG_REGEX.find(rawText) ?: return null
        val type = match.groupValues.getOrNull(1)?.trim().orEmpty()
        val target = match.groupValues.getOrNull(2)?.trim().orEmpty()
        val param = match.groupValues.getOrNull(3)?.trim().orEmpty()
        if (type.isBlank() || type == "NONE") return null
        return PlannedAction(
            id = UUID.randomUUID().toString(),
            actionType = type,
            target = target,
            parameter = param,
            summary = when (type) {
                "MAKE_CALL" -> "Call $target"
                "SEND_WHATSAPP" -> "WhatsApp $target: $param"
                "REPLY_NOTIFICATION" -> "Reply to $target: $param"
                "PLAY_YOUTUBE" -> "Play '$target' on YouTube"
                "READ_NOTIFICATIONS" -> "Read recent notifications"
                else -> "Open $target"
            },
            requiresConfirmation = true
        )
    }

    suspend fun detectPlannedAction(
        prompt: String,
        settings: YasminSettings,
        fastOnly: Boolean = false
    ): PlannedAction? {
        val fastLocal = detectDeterministicAction(prompt)
        if (fastLocal != null) return fastLocal
        if (fastOnly || settings.activeProvider == AiProviderType.OFFLINE) return null
        return geminiManager.planActionIfNeeded(prompt)
    }

    private fun detectDeterministicAction(prompt: String): PlannedAction? {
        val trimmed = prompt.trim()
        val lower = trimmed.lowercase()

        // 1. YouTube song / video playback
        val ytRegex = Regex("(?i)(?:youtube\\s+(?:par|pe|mein|on)?\\s*(.+?)\\s*(?:chalao|play|bajao|lagao|search)|play\\s+(.+?)\\s+on\\s+youtube)")
        ytRegex.find(trimmed)?.let { m ->
            val query = m.groupValues.drop(1).firstOrNull { it.isNotBlank() }?.trim().orEmpty()
            if (query.isNotBlank()) {
                return PlannedAction(
                    id = UUID.randomUUID().toString(),
                    actionType = "PLAY_YOUTUBE",
                    target = query,
                    summary = "Play '$query' on YouTube",
                    requiresConfirmation = false
                )
            }
        }

        // 2. WhatsApp messaging ("WhatsApp par Rahul ko hi bhejo" / "Send WhatsApp to Rahul saying hello")
        if (lower.contains("whatsapp") && (lower.contains("bhejo") || lower.contains("send") || lower.contains("message") || lower.contains("msg"))) {
            val waHindi = Regex("(?i)whatsapp\\s+(?:par|pe|mein)?\\s*([a-zA-Z0-9 +]+?)\\s+ko\\s+(.+?)\\s*(?:message\\s*)?(?:bhejo|send|likho)").find(trimmed)
            val waEng = Regex("(?i)(?:send\\s+)?whatsapp\\s+(?:message\\s+)?to\\s+([a-zA-Z0-9 +]+?)(?:\\s+saying|\\s+that|:)?\\s+(.+)").find(trimmed)
            val target = waHindi?.groupValues?.getOrNull(1)?.trim()
                ?: waEng?.groupValues?.getOrNull(1)?.trim()
                ?: ""
            val msg = waHindi?.groupValues?.getOrNull(2)?.trim()
                ?: waEng?.groupValues?.getOrNull(2)?.trim()
                ?: trimmed
            return PlannedAction(
                id = UUID.randomUUID().toString(),
                actionType = "SEND_WHATSAPP",
                target = target,
                parameter = msg,
                summary = "Send WhatsApp message to ${target.ifBlank { "selected contact" }}: \"$msg\"",
                requiresConfirmation = true
            )
        }

        // 3. Direct reply to incoming notification
        if ((lower.contains("reply") || lower.contains("jawab bhejo")) &&
            (lower.contains("whatsapp") || lower.contains("notification") || lower.contains("messenger") || lower.contains("instagram") || lower.contains("telegram"))
        ) {
            val replyBody = trimmed.substringAfter("reply", "").substringAfter(":", "").trim()
                .ifBlank { trimmed.substringAfter("ki ", "").trim() }
            return PlannedAction(
                id = UUID.randomUUID().toString(),
                actionType = "REPLY_NOTIFICATION",
                target = when {
                    lower.contains("whatsapp") -> "WhatsApp"
                    lower.contains("instagram") -> "Instagram"
                    lower.contains("messenger") -> "Messenger"
                    lower.contains("telegram") -> "Telegram"
                    else -> ""
                },
                parameter = replyBody,
                summary = "Direct reply to notification: \"$replyBody\"",
                requiresConfirmation = true
            )
        }

        // 4. Phone Calls ("Papa ko call lagao" / "Call Rahul" / "Call 9876543210")
        val callHindi = Regex("(?i)([a-zA-Z0-9 +]+?)\\s+ko\\s+(?:phone\\s+|call\\s+)(?:lagao|karo|milao)").find(trimmed)
        val callEng = Regex("(?i)^(?:please\\s+)?call\\s+([a-zA-Z0-9 +]{2,})$").find(trimmed)
        val callTarget = callHindi?.groupValues?.getOrNull(1)?.trim() ?: callEng?.groupValues?.getOrNull(1)?.trim()
        if (!callTarget.isNullOrBlank()) {
            return PlannedAction(
                id = UUID.randomUUID().toString(),
                actionType = "MAKE_CALL",
                target = callTarget,
                summary = "Call $callTarget via Phone",
                requiresConfirmation = true
            )
        }

        // 5. Read Notifications (WhatsApp / Messenger / Instagram / Telegram / System)
        if (lower.contains("read notification") || lower.contains("notifications padho") ||
            lower.contains("notification padho") || lower.contains("mere notification") ||
            lower.contains("whatsapp message padho") || lower.contains("messages padho")
        ) {
            val appFilter = when {
                lower.contains("whatsapp") -> "WhatsApp"
                lower.contains("instagram") -> "Instagram"
                lower.contains("messenger") -> "Messenger"
                lower.contains("telegram") -> "Telegram"
                else -> "Notifications"
            }
            return PlannedAction(
                id = UUID.randomUUID().toString(),
                actionType = "READ_NOTIFICATIONS",
                target = appFilter,
                parameter = appFilter,
                summary = "Read recent $appFilter notifications",
                requiresConfirmation = false
            )
        }

        // 6. Open any installed app ("Open <app>" / "<app> kholo")
        val openEng = Regex("(?i)^(?:open|launch|start)\\s+(.+)$").find(trimmed)
        val openHindi = Regex("(?i)^(.+?)\\s+(?:app\\s+)?(?:kholo|khol do|chalu karo|open karo)$").find(trimmed)
        val openTarget = openEng?.groupValues?.getOrNull(1)?.trim()
            ?: openHindi?.groupValues?.getOrNull(1)?.trim()
        if (!openTarget.isNullOrBlank() && openTarget.length <= 36) {
            val actionType = when (openTarget.lowercase()) {
                "camera" -> "OPEN_CAMERA"
                "settings" -> "OPEN_SETTINGS"
                "phone", "dialer" -> "OPEN_DIALER"
                else -> "OPEN_APP"
            }
            return PlannedAction(
                id = UUID.randomUUID().toString(),
                actionType = actionType,
                target = openTarget,
                summary = "Open $openTarget on your phone",
                requiresConfirmation = false
            )
        }

        if (lower.contains("read screen") || lower.contains("screen padho")) {
            return PlannedAction(
                id = UUID.randomUUID().toString(),
                actionType = "READ_SCREEN",
                target = "Current Screen",
                summary = "Read visible text via Yasmin Accessibility Service",
                requiresConfirmation = true
            )
        }
        return null
    }

    suspend fun generateReply(
        prompt: String,
        settings: YasminSettings,
        historyMessages: List<MessageEntity>,
        attachedImage: Bitmap? = null,
        sharedScreenBitmap: Bitmap? = null,
        savedScreenTasks: List<MemoryEntity> = emptyList(),
        liveVoiceMode: Boolean = false,
        onDelta: ((String) -> Unit)? = null,
        onStreamChunk: (String) -> Unit
    ): BrainTurnResult {
        avatarManager.setState(
            AvatarState.THINKING,
            when {
                sharedScreenBitmap != null -> "Seeing screen..."
                liveVoiceMode -> "Replying..."
                else -> "Thinking..."
            }
        )
        memoryManager.autoCaptureExplicitMemory(prompt)

        val effectiveImage = attachedImage ?: sharedScreenBitmap
        val plannedAction = if (attachedImage == null) {
            detectPlannedAction(prompt, settings, fastOnly = liveVoiceMode)
        } else null

        if (plannedAction != null) {
            avatarManager.setState(AvatarState.PROCESSING, "Preparing action plan...")
        }

        val baseSystem = buildSystemInstruction(settings, prompt, liveVoiceMode)
        val systemInstruction = if (sharedScreenBitmap != null) {
            baseSystem + ScreenTaskExecutor.buildLiveScreenSystemContext(savedScreenTasks)
        } else if (savedScreenTasks.isNotEmpty()) {
            baseSystem + "\nSaved Screen Tasks:\n" + savedScreenTasks.joinToString("\n") {
                "- ${ScreenTaskExecutor.cleanTaskTitle(it)}: ${it.content}"
            }
        } else {
            baseSystem
        }

        try {
            val (rawReply, usedProvider) = when {
                effectiveImage != null -> {
                    geminiManager.streamChatReply(
                        preferredModel = settings.geminiModel,
                        systemInstruction = systemInstruction,
                        historyMessages = historyMessages,
                        userPrompt = prompt,
                        attachedImage = effectiveImage,
                        lowLatencyVoice = liveVoiceMode,
                        onDelta = { delta ->
                            if (!delta.contains("[[")) onDelta?.invoke(delta)
                        },
                        onChunk = { partial ->
                            onStreamChunk(stripControlTags(partial))
                        }
                    )
                }

                settings.activeProvider == AiProviderType.OFFLINE -> {
                    val offline = offlineAIManager.generateLocalReply(prompt, settings)
                    onDelta?.invoke(offline.first)
                    onStreamChunk(offline.first)
                    offline
                }

                settings.activeProvider == AiProviderType.GROQ -> {
                    try {
                        var lastLen = 0
                        groqManager.streamChatReply(
                            model = settings.groqModel,
                            systemInstruction = systemInstruction,
                            historyMessages = historyMessages,
                            userPrompt = prompt,
                            onChunk = { accumulated ->
                                if (accumulated.length > lastLen) {
                                    onDelta?.invoke(accumulated.substring(lastLen))
                                    lastLen = accumulated.length
                                }
                                onStreamChunk(accumulated)
                            }
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "Groq unavailable, automatically falling back to Gemini", e)
                        geminiManager.streamChatReply(
                            preferredModel = settings.geminiModel,
                            systemInstruction = systemInstruction,
                            historyMessages = historyMessages,
                            userPrompt = prompt,
                            lowLatencyVoice = liveVoiceMode,
                            onDelta = onDelta,
                            onChunk = onStreamChunk
                        )
                    }
                }

                else -> {
                    geminiManager.streamChatReply(
                        preferredModel = settings.geminiModel,
                        systemInstruction = systemInstruction,
                        historyMessages = historyMessages,
                        userPrompt = prompt,
                        lowLatencyVoice = liveVoiceMode,
                        onDelta = onDelta,
                        onChunk = onStreamChunk
                    )
                }
            }

            if (!liveVoiceMode) {
                avatarManager.setState(AvatarState.HAPPY, "Ready")
            }
            val parsedSteps = ScreenTaskExecutor.parseScreenSteps(rawReply)
            val parsedRemember = extractRememberTaskTag(rawReply)
            val cleanReply = stripControlTags(rawReply)
            return BrainTurnResult(
                replyText = cleanReply.ifBlank { rawReply },
                providerUsed = usedProvider,
                plannedAction = plannedAction,
                screenSteps = parsedSteps,
                rememberedTask = parsedRemember
            )
        } catch (e: CancellationException) {
            avatarManager.setState(AvatarState.IDLE, "Cancelled")
            throw e
        } catch (e: Exception) {
            avatarManager.setState(AvatarState.ERROR, "Provider error")
            throw e
        }
    }

    suspend fun summarizeAndStoreConversation(conversationId: Long): String {
        val messages = memoryManager.getMessagesOnce(conversationId)
        if (messages.isEmpty()) return "No messages to summarize yet."
        val summary = geminiManager.summarizeConversation(messages)
        if (summary.isNotBlank()) {
            memoryManager.updateConversationSummary(conversationId, summary)
            memoryManager.addMemory(
                category = com.example.core.MemoryCategory.CONVERSATION,
                title = "Chat Summary #$conversationId",
                content = summary,
                importance = 3
            )
        }
        return summary
    }
}
