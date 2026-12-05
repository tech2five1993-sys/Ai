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

    suspend fun buildSystemInstruction(settings: YasminSettings, userQuery: String): String {
        val memoryContext = memoryManager.buildMemoryContextPrompt(userQuery)
        return buildString {
            appendLine("You are ${settings.assistantName}, an advanced personal Android AI operating assistant.")
            appendLine("Personality (${settings.personality.label}): ${settings.personality.promptDirective}")
            appendLine("Language (${settings.language.label}): ${settings.language.directive}")
            appendLine("Response Style (${settings.responseStyle.label}): ${settings.responseStyle.directive}")
            if (settings.customInstructions.isNotBlank()) {
                appendLine("User Custom Instructions: ${settings.customInstructions.trim()}")
            }
            appendLine("Honesty Rule: Never claim you executed a phone action unless the system confirms it succeeded. If an action needs permission, say so clearly.")
            if (memoryContext.isNotBlank()) {
                appendLine()
                appendLine(memoryContext)
            }
        }
    }

    /**
     * Fast deterministic local matcher for explicit phone control requests, paired with
     * Gemini structured TaskPlanner for natural language commands.
     */
    suspend fun detectPlannedAction(prompt: String, settings: YasminSettings): PlannedAction? {
        val fastLocal = detectDeterministicAction(prompt)
        if (fastLocal != null) return fastLocal
        if (settings.activeProvider == AiProviderType.OFFLINE) return null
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
                "youtube" to "YouTube",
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
        onStreamChunk: (String) -> Unit
    ): BrainTurnResult {
        avatarManager.setState(AvatarState.THINKING, "Thinking...")
        memoryManager.autoCaptureExplicitMemory(prompt)

        val plannedAction = if (attachedImage == null) {
            detectPlannedAction(prompt, settings)
        } else null

        if (plannedAction != null) {
            avatarManager.setState(AvatarState.PROCESSING, "Preparing action plan...")
        }

        val systemInstruction = buildSystemInstruction(settings, prompt)

        try {
            val (reply, usedProvider) = when {
                attachedImage != null -> {
                    // Multimodal vision always uses Gemini via Firebase AI Logic.
                    geminiManager.streamChatReply(
                        preferredModel = settings.geminiModel,
                        systemInstruction = systemInstruction,
                        historyMessages = historyMessages,
                        userPrompt = prompt,
                        attachedImage = attachedImage,
                        onChunk = onStreamChunk
                    )
                }

                settings.activeProvider == AiProviderType.OFFLINE -> {
                    val offline = offlineAIManager.generateLocalReply(prompt, settings)
                    onStreamChunk(offline.first)
                    offline
                }

                settings.activeProvider == AiProviderType.GROQ -> {
                    try {
                        groqManager.streamChatReply(
                            model = settings.groqModel,
                            systemInstruction = systemInstruction,
                            historyMessages = historyMessages,
                            userPrompt = prompt,
                            onChunk = onStreamChunk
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
                        onChunk = onStreamChunk
                    )
                }
            }

            avatarManager.setState(AvatarState.HAPPY, "Ready")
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
