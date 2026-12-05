package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.core.PlannedAction
import com.example.core.ProviderConnectionStatus
import com.example.core.ProviderHealth
import com.example.data.MessageEntity
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

class GeminiManager {

    companion object {
        private const val TAG = "GeminiManager"
        const val MODEL_PRIMARY = "gemini-4-hydrogen"
        const val MODEL_FAST_LITE = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests",
            "deadline exceeded"
        )
    }

    private fun buildModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        systemInstructionText: String? = null,
        responseSchema: Schema? = null,
        maxOutputTokens: Int? = null
    ): GenerativeModel {
        val sysContent = systemInstructionText?.takeIf { it.isNotBlank() }?.let {
            content { text(it) }
        }
        return Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                if (responseSchema != null) {
                    responseMimeType = "application/json"
                    this.responseSchema = responseSchema
                    this.maxOutputTokens = maxOutputTokens ?: 4096
                } else if (maxOutputTokens != null) {
                    this.maxOutputTokens = maxOutputTokens
                }
                thinkingConfig = thinkingConfig {
                    this.thinkingLevel = thinkingLevel
                }
            },
            systemInstruction = sysContent
        )
    }

    private val pingModel by lazy {
        buildModel(
            modelName = MODEL_FAST_LITE,
            thinkingLevel = ThinkingLevel.MINIMAL,
            maxOutputTokens = 64
        )
    }

    private val taskPlanSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "needsAction" to Schema.boolean(description = "True if the user asks to open an app, launch settings/camera/dialer/maps, read notifications, or perform a phone automation step."),
                "actionType" to Schema.enumeration(
                    values = listOf("NONE", "OPEN_APP", "OPEN_SETTINGS", "OPEN_CAMERA", "OPEN_DIALER", "READ_NOTIFICATIONS", "READ_SCREEN", "NAVIGATE_BACK", "SCROLL_DOWN"),
                    description = "The Android action type to execute."
                ),
                "target" to Schema.string(description = "Target app name (e.g. WhatsApp, YouTube, Instagram, Gmail, Chrome, Google Maps, Messages, Gallery, File Manager) or phone number if OPEN_DIALER."),
                "summary" to Schema.string(description = "Short human-readable summary of the planned action for user confirmation.")
            )
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFailover(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, MODEL_PRIMARY) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary Gemini model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, MODEL_FAST_LITE) }
    }

    suspend fun streamChatReply(
        preferredModel: String,
        systemInstruction: String,
        historyMessages: List<MessageEntity>,
        userPrompt: String,
        attachedImage: Bitmap? = null,
        onChunk: (accumulatedText: String) -> Unit
    ): Pair<String, String> {
        val useLiteDirectly = preferredModel == MODEL_FAST_LITE
        val primary = if (useLiteDirectly) {
            buildModel(MODEL_FAST_LITE, ThinkingLevel.MINIMAL, systemInstruction)
        } else {
            buildModel(MODEL_PRIMARY, ThinkingLevel.LOW, systemInstruction)
        }
        val fallback = buildModel(MODEL_FAST_LITE, ThinkingLevel.MINIMAL, systemInstruction)

        val history: List<Content> = historyMessages
            .takeLast(14)
            .filter { it.role == "user" || it.role == "assistant" }
            .map { msg ->
                val role = if (msg.role == "user") "user" else "model"
                content(role) { text(msg.content) }
            }

        val inputContent = content("user") {
            if (attachedImage != null) {
                image(attachedImage)
            }
            text(userPrompt)
        }

        val result = if (useLiteDirectly) {
            withTimeout(FALLBACK_TIMEOUT_MS) {
                val chat = primary.startChat(history = history)
                val sb = StringBuilder()
                chat.sendMessageStream(inputContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                        onChunk(sb.toString())
                    }
                }
                sb.toString() to "Gemini ($MODEL_FAST_LITE)"
            }
        } else {
            runWithFailover(primary, fallback) { model, usedModelId ->
                val chat = model.startChat(history = history)
                val sb = StringBuilder()
                chat.sendMessageStream(inputContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                        onChunk(sb.toString())
                    }
                }
                sb.toString() to "Gemini ($usedModelId)"
            }
        }

        if (result.first.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
        return result
    }

    suspend fun planActionIfNeeded(userPrompt: String): PlannedAction? {
        val plannerPrompt = """
            Analyze if this Android assistant user request explicitly asks to control the phone or open an app right now.
            User request: "$userPrompt"
            If it's a normal conversation or question, set needsAction=false and actionType="NONE".
        """.trimIndent()

        val primary = buildModel(
            modelName = MODEL_FAST_LITE,
            thinkingLevel = ThinkingLevel.MINIMAL,
            responseSchema = taskPlanSchema,
            maxOutputTokens = 1024
        )
        return try {
            val jsonText = withTimeout(12_000L) {
                val sb = StringBuilder()
                primary.generateContentStream(plannerPrompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }
            if (jsonText.isBlank()) return null
            val obj = JSONObject(jsonText)
            val needsAction = obj.optBoolean("needsAction", false)
            val actionType = obj.optString("actionType", "NONE")
            if (!needsAction || actionType == "NONE") return null

            val target = obj.optString("target", "").trim()
            val summary = obj.optString("summary", "Execute $actionType on $target").trim()
            PlannedAction(
                id = UUID.randomUUID().toString(),
                actionType = actionType,
                target = target,
                summary = summary,
                requiresConfirmation = true
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Task planner skipped or unavailable", e)
            null
        }
    }

    suspend fun summarizeConversation(messages: List<MessageEntity>): String {
        if (messages.isEmpty()) return "Empty conversation."
        val transcript = messages.takeLast(24).joinToString("\n") { "${it.role}: ${it.content}" }
        val prompt = "Summarize the key user facts, preferences, and decisions from this conversation in 2-3 concise bullet points:\n\n$transcript"
        val primary = buildModel(MODEL_PRIMARY, ThinkingLevel.LOW, maxOutputTokens = 1024)
        val fallback = buildModel(MODEL_FAST_LITE, ThinkingLevel.MINIMAL, maxOutputTokens = 1024)
        val (summary, _) = runWithFailover(primary, fallback) { model, modelId ->
            val sb = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                sb.append(chunk.text.orEmpty())
            }
            sb.toString() to modelId
        }
        return summary.trim()
    }

    suspend fun testConnection(): ProviderHealth {
        return try {
            val reply = withTimeout(20_000L) {
                val sb = StringBuilder()
                pingModel.generateContentStream("Reply with OK").collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString().trim()
            }
            if (reply.isNotEmpty()) {
                ProviderHealth(
                    status = ProviderConnectionStatus.READY,
                    detail = "Firebase AI Logic online ($MODEL_PRIMARY / $MODEL_FAST_LITE)"
                )
            } else {
                ProviderHealth(
                    status = ProviderConnectionStatus.ERROR,
                    detail = "Received empty response from Firebase AI Logic"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini connection test failed", e)
            ProviderHealth(
                status = ProviderConnectionStatus.ERROR,
                detail = e.localizedMessage ?: "Firebase AI Logic connection failed"
            )
        }
    }
}
