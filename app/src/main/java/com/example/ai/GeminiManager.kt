package com.example.ai

import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.core.PlannedAction
import com.example.core.ProviderConnectionStatus
import com.example.core.ProviderHealth
import com.example.core.SecurityManager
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

class GeminiManager(
    private val securityManager: SecurityManager
) {

    companion object {
        private const val TAG = "GeminiManager"
        const val MODEL_PRIMARY = "gemini-4-hydrogen"
        const val MODEL_FAST_LITE = "gemini-3.5-flash-lite"
        private const val REST_FAST_MODEL = "gemini-2.5-flash"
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

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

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
                "target" to Schema.string(description = "Target app name (e.g. WhatsApp, Instagram, Gmail, Chrome, Google Maps, Messages, Gallery, File Manager) or phone number if OPEN_DIALER."),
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

    /**
     * Streams a Gemini reply.
     * - If the user explicitly saved a personal Gemini API key in Connections, streams directly via
     *   Gemini REST SSE with automatic fallback to keyless Firebase AI Logic on failure.
     * - Otherwise uses keyless Firebase AI Logic directly.
     * - When [lowLatencyVoice] is true, uses fastest minimal-thinking path for instant live talk.
     */
    suspend fun streamChatReply(
        preferredModel: String,
        systemInstruction: String,
        historyMessages: List<MessageEntity>,
        userPrompt: String,
        attachedImage: Bitmap? = null,
        lowLatencyVoice: Boolean = false,
        onDelta: ((deltaText: String) -> Unit)? = null,
        onChunk: (accumulatedText: String) -> Unit
    ): Pair<String, String> {
        val customKey = securityManager.geminiApiKey.value.trim()
        if (customKey.isNotEmpty()) {
            try {
                return streamViaCustomGeminiKey(
                    apiKey = customKey,
                    systemInstruction = systemInstruction,
                    historyMessages = historyMessages,
                    userPrompt = userPrompt,
                    attachedImage = attachedImage,
                    lowLatencyVoice = lowLatencyVoice,
                    onDelta = onDelta,
                    onChunk = onChunk
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Custom Gemini API key stream failed; falling back to Firebase AI Logic", e)
            }
        }

        val useLiteDirectly = lowLatencyVoice || preferredModel == MODEL_FAST_LITE
        val maxTokens = if (lowLatencyVoice) 360 else null
        val primary = if (useLiteDirectly) {
            buildModel(MODEL_FAST_LITE, ThinkingLevel.MINIMAL, systemInstruction, maxOutputTokens = maxTokens)
        } else {
            buildModel(MODEL_PRIMARY, ThinkingLevel.LOW, systemInstruction, maxOutputTokens = maxTokens)
        }
        val fallback = buildModel(MODEL_FAST_LITE, ThinkingLevel.MINIMAL, systemInstruction, maxOutputTokens = maxTokens)

        val history: List<Content> = historyMessages
            .takeLast(if (lowLatencyVoice) 8 else 14)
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
                        onDelta?.invoke(delta)
                        onChunk(sb.toString())
                    }
                }
                sb.toString() to "Gemini Live ($MODEL_FAST_LITE)"
            }
        } else {
            runWithFailover(primary, fallback) { model, usedModelId ->
                val chat = model.startChat(history = history)
                val sb = StringBuilder()
                chat.sendMessageStream(inputContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                        onDelta?.invoke(delta)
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

    private suspend fun streamViaCustomGeminiKey(
        apiKey: String,
        systemInstruction: String,
        historyMessages: List<MessageEntity>,
        userPrompt: String,
        attachedImage: Bitmap?,
        lowLatencyVoice: Boolean,
        onDelta: ((String) -> Unit)?,
        onChunk: (String) -> Unit
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val contentsArray = JSONArray()
        historyMessages
            .takeLast(if (lowLatencyVoice) 8 else 14)
            .filter { it.role == "user" || it.role == "assistant" }
            .forEach { msg ->
                val role = if (msg.role == "user") "user" else "model"
                val parts = JSONArray().put(JSONObject().put("text", msg.content))
                contentsArray.put(JSONObject().put("role", role).put("parts", parts))
            }

        val userParts = JSONArray()
        if (attachedImage != null) {
            val out = ByteArrayOutputStream()
            attachedImage.compress(Bitmap.CompressFormat.JPEG, 82, out)
            val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
            userParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject().put("mimeType", "image/jpeg").put("data", b64)
                )
            )
        }
        userParts.put(JSONObject().put("text", userPrompt))
        contentsArray.put(JSONObject().put("role", "user").put("parts", userParts))

        val payload = JSONObject().apply {
            if (systemInstruction.isNotBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
                )
            }
            put("contents", contentsArray)
            put(
                "generationConfig",
                JSONObject().apply {
                    put("temperature", if (lowLatencyVoice) 0.75 else 0.7)
                    if (lowLatencyVoice) put("maxOutputTokens", 360)
                }
            )
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$REST_FAST_MODEL:streamGenerateContent?alt=sse"
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey)
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()

        val sb = StringBuilder()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Gemini API HTTP ${response.code}")
            }
            val reader = response.body?.charStream()?.buffered()
                ?: throw IllegalStateException("Empty Gemini stream body")
            var line: String?
            while (reader.readLine().also { line = it } != null) {
                currentCoroutineContext().ensureActive()
                val trimmed = line?.trim().orEmpty()
                if (!trimmed.startsWith("data:")) continue
                val data = trimmed.removePrefix("data:").trim()
                if (data.isEmpty() || data == "[DONE]") continue
                val obj = runCatching { JSONObject(data) }.getOrNull() ?: continue
                val candidates = obj.optJSONArray("candidates") ?: continue
                if (candidates.length() == 0) continue
                val parts = candidates.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts") ?: continue
                for (i in 0 until parts.length()) {
                    val delta = parts.optJSONObject(i)?.optString("text").orEmpty()
                    if (delta.isNotEmpty()) {
                        sb.append(delta)
                        onDelta?.invoke(delta)
                        onChunk(sb.toString())
                    }
                }
            }
        }

        if (sb.isBlank()) {
            throw IllegalStateException("Custom Gemini key returned empty reply.")
        }
        sb.toString() to "Gemini API ($REST_FAST_MODEL)"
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
            val jsonText = withTimeout(10_000L) {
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
        val customKey = securityManager.geminiApiKey.value.trim()
        if (customKey.isNotEmpty()) {
            val customResult = testCustomGeminiKey(customKey)
            if (customResult.status == ProviderConnectionStatus.READY) {
                return customResult
            }
            // Also check if keyless Firebase AI Logic is healthy
            val firebaseCheck = testFirebaseAiLogic()
            return if (firebaseCheck.status == ProviderConnectionStatus.READY) {
                ProviderHealth(
                    status = ProviderConnectionStatus.ERROR,
                    detail = "Saved Gemini key error (${customResult.detail}). Built-in Firebase AI Logic fallback is still active."
                )
            } else {
                customResult
            }
        }
        return testFirebaseAiLogic()
    }

    private suspend fun testCustomGeminiKey(apiKey: String): ProviderHealth = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().put(
                "contents",
                JSONArray().put(
                    JSONObject().put("role", "user").put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", "Reply with OK"))
                    )
                )
            )
            val request = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$REST_FAST_MODEL:generateContent")
                .addHeader("x-goog-api-key", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toString().toRequestBody("application/json".toMediaType()))
                .build()

            httpClient.newCall(request).execute().use { resp ->
                if (resp.isSuccessful) {
                    ProviderHealth(
                        status = ProviderConnectionStatus.READY,
                        detail = "Your Gemini API key is verified & online ($REST_FAST_MODEL)"
                    )
                } else {
                    ProviderHealth(
                        status = ProviderConnectionStatus.ERROR,
                        detail = "HTTP ${resp.code} — please check your Gemini API key"
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ProviderHealth(
                status = ProviderConnectionStatus.ERROR,
                detail = e.localizedMessage ?: "Network error testing Gemini key"
            )
        }
    }

    private suspend fun testFirebaseAiLogic(): ProviderHealth {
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
                    detail = "Built-in Gemini AI Ready (no key needed — or add your own key below)"
                )
            } else {
                ProviderHealth(
                    status = ProviderConnectionStatus.ERROR,
                    detail = "Received empty response from Gemini"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gemini connection test failed", e)
            ProviderHealth(
                status = ProviderConnectionStatus.ERROR,
                detail = e.localizedMessage ?: "Gemini connection failed"
            )
        }
    }
}
