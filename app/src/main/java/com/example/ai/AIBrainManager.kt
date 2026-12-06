package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.avatar.AvatarManager
import com.example.core.AiProviderType
import com.example.core.AvatarState
import com.example.core.PlannedAction
import com.example.core.YasminSettings
import com.example.data.MemoryManager
import com.example.data.MessageEntity
import kotlinx.coroutines.CancellationException
import java.util.UUID

data class BrainTurnResult(
    val replyText: String,
    val providerUsed: String,
    val plannedAction: PlannedAction? = null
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
     * LiveAudioRecorder and streams YASMIN's instant spoken response.
     */
    suspend fun generateLiveAudioReply(
        wavAudioBytes: ByteArray,
        settings: YasminSettings,
        historyMessages: List<MessageEntity>,
        onDelta: ((String) -> Unit)? = null,
        onStreamChunk: (String) -> Unit
    ): BrainTurnResult {
        avatarManager.setState(AvatarState.THINKING, "Listening & replying...")
        val systemInstruction = buildSystemInstruction(settings, "", liveVoiceMode = true)
        return try {
            val (reply, providerUsed) = geminiManager.streamAudioLiveReply(
                wavAudioBytes = wavAudioBytes,
                systemInstruction = systemInstruction,
                historyMessages = historyMessages,
                onDelta = onDelta,
                onChunk = onStreamChunk
            )
            BrainTurnResult(
                replyText = reply,
                providerUsed = providerUsed,
                plannedAction = null
            )
        } catch (e: CancellationException) {
            avatarManager.setState(AvatarState.IDLE, "Cancelled")
            throw e
        } catch (e: Exception) {
            avatarManager.setState(AvatarState.ERROR, "Connection error")
            throw e
        }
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
        val lower = prompt.lowercase()
        val wantsOpen = lower.contains("open ") || lower.contains("launch ") ||
            lower.contains("kholo") || lower.contains("khol do") || lower.contains("chalu karo")
        if (wantsOpen) {
            val appTargets = listOf(
                "whatsapp" to "WhatsApp",
                "instagram" to "Instagram",
                "gmail" to "Gmail",
                "chrome" to "Chrome",
                "maps" to "Google Maps",
                "google maps" to "Google Maps",
                "camera" to "Camera",
                "settings" to "Settings",
                "dialer" to "Phone",
                "phone" to "Phone",
                "messages" to "Messages",
                "sms" to "Messages",
                "gallery" to "Gallery",
                "file manager" to "File Manager",
                "files" to "File Manager"
            )
            val matched = appTargets.firstOrNull { (key, _) -> lower.contains(key) }
            if (matched != null) {
                val actionType = when (matched.second) {
                    "Camera" -> "OPEN_CAMERA"
                    "Settings" -> "OPEN_SETTINGS"
                    "Phone" -> "OPEN_DIALER"
                    else -> "OPEN_APP"
                }
                return PlannedAction(
                    id = UUID.randomUUID().toString(),
                    actionType = actionType,
                    target = matched.second,
                    summary = "Open ${matched.second} on your Android device",
                    requiresConfirmation = true
                )
            }
        }
        if (lower.contains("read notification") || lower.contains("notifications padho") || lower.contains("mere notification")) {
            return PlannedAction(
                id = UUID.randomUUID().toString(),
                actionType = "READ_NOTIFICATIONS",
                target = "Notifications",
                summary = "Read your recent active Android notifications",
                requiresConfirmation = true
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
        liveVoiceMode: Boolean = false,
        onDelta: ((String) -> Unit)? = null,
        onStreamChunk: (String) -> Unit
    ): BrainTurnResult {
        avatarManager.setState(AvatarState.THINKING, if (liveVoiceMode) "Replying..." else "Thinking...")
        memoryManager.autoCaptureExplicitMemory(prompt)

        val plannedAction = if (attachedImage == null) {
            detectPlannedAction(prompt, settings, fastOnly = liveVoiceMode)
        } else null

        if (plannedAction != null) {
            avatarManager.setState(AvatarState.PROCESSING, "Preparing action plan...")
        }

        val systemInstruction = buildSystemInstruction(settings, prompt, liveVoiceMode)

        try {
            val (reply, usedProvider) = when {
                attachedImage != null -> {
                    geminiManager.streamChatReply(
                        preferredModel = settings.geminiModel,
                        systemInstruction = systemInstruction,
                        historyMessages = historyMessages,
                        userPrompt = prompt,
                        attachedImage = attachedImage,
                        lowLatencyVoice = false,
                        onDelta = onDelta,
                        onChunk = onStreamChunk
                    )
                }

                settings.activeProvider == AiProviderType.OFFLINE -> {
                    val offline = offlineAIManager.generateLocalReply(prompt, settings)
                    onDelta?.invoke(offline.first)
                    onStreamChunk(offline.first)
                    offline
                }

                settings.activeProvider == AiProviderType.GROQ && !liveVoiceMode -> {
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
            return BrainTurnResult(
                replyText = reply,
                providerUsed = usedProvider,
                plannedAction = plannedAction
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
