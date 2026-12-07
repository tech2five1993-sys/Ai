package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import android.util.Log
import com.example.core.DiagnosticCategory
import com.example.core.DiagnosticsLogger
import com.example.core.PlannedAction
import com.example.core.ProviderConnectionStatus
import com.example.core.ProviderHealth
import com.example.core.SecurityManager
import com.example.data.MessageEntity
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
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
import okhttp3.ConnectionPool
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import com.example.voice.VoiceLatencyTracker
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

class GeminiManager(
    private val context: Context,
    private val securityManager: SecurityManager
) {

    companion object {
        private const val TAG = "GeminiManager"
        const val MODEL_LIVE_3_8 = "gemini-3.8-flash"
        const val MODEL_PRIMARY = "gemini-4-hydrogen"
        const val MODEL_FAST_LITE = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val REST_CANDIDATE_MODELS = listOf(
            MODEL_LIVE_3_8,
            "gemini-2.5-flash",
            MODEL_FAST_LITE,
            MODEL_PRIMARY
        )

        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests",
            "deadline exceeded"
        )
    }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .connectionPool(ConnectionPool(6, 5, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .build()

    /** Pre-warms TLS/HTTP2 socket to generativelanguage.googleapis.com to save ~250ms on first turn. */
    suspend fun prewarmConnection() = withContext(Dispatchers.IO) {
        val key = securityManager.geminiApiKey.value.trim()
        if (key.isEmpty()) return@withContext
        runCatching {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$MODEL_LIVE_3_8")
                .addHeader("x-goog-api-key", key)
                .head()
                .build()
            httpClient.newCall(req).execute().close()
        }
    }

    fun isFirebaseAvailable(): Boolean {
        return try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                runCatching { FirebaseApp.initializeApp(context) }
            }
            FirebaseApp.getApps(context).isNotEmpty()
        } catch (_: Exception) {
            false
        }
    }

    private fun buildModel(
        modelName: String,
        thinkingLevel: ThinkingLevel,
        systemInstructionText: String? = null,
        responseSchema: Schema? = null,
        maxOutputTokens: Int? = null
    ): GenerativeModel {
        if (!isFirebaseAvailable()) {
            throw IllegalStateException("Built-in Firebase is not configured in this APK. Please save your Gemini API key in Settings -> Connections.")
        }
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
            modelName = MODEL_LIVE_3_8,
            thinkingLevel = ThinkingLevel.LOW,
            maxOutputTokens = 128
        )
    }

    private val pingFallbackModel by lazy {
        buildModel(
            modelName = MODEL_FAST_LITE,
            thinkingLevel = ThinkingLevel.MINIMAL,
            maxOutputTokens = 64
        )
    }

    private val taskPlanSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "needsAction" to Schema.boolean(description = "True if the user asks to control torch/flashlight, set volume, check time/battery/location, open an app, send WhatsApp/SMS, reply to notification, make/answer/end a call, play YouTube, read notifications, or control the phone."),
                "actionType" to Schema.enumeration(
                    values = listOf(
                        "NONE",
                        "SET_TORCH",
                        "SET_VOLUME",
                        "GET_TIME",
                        "GET_BATTERY",
                        "OPEN_APP",
                        "OPEN_SETTINGS",
                        "OPEN_BLUETOOTH",
                        "OPEN_CAMERA",
                        "OPEN_DIALER",
                        "MAKE_CALL",
                        "ANSWER_CALL",
                        "END_CALL",
                        "SEND_SMS",
                        "SEND_WHATSAPP",
                        "REPLY_NOTIFICATION",
                        "PLAY_YOUTUBE",
                        "READ_NOTIFICATIONS",
                        "GET_LOCATION",
                        "READ_SCREEN",
                        "NAVIGATE_BACK",
                        "SCROLL_DOWN"
                    ),
                    description = "The Android action type to execute."
                ),
                "target" to Schema.string(description = "Target app name, contact name/number, 'on'/'off' for torch, volume percentage/'up'/'down'/'mute', or YouTube song/video query."),
                "parameter" to Schema.string(description = "Message body for SEND_WHATSAPP / SEND_SMS / REPLY_NOTIFICATION or optional app filter for READ_NOTIFICATIONS."),
                "summary" to Schema.string(description = "Short human-readable summary of the planned action.")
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
        primaryName: String,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, primaryName) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary $primaryName timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
            DiagnosticsLogger.logWarning(
                DiagnosticCategory.GEMINI,
                "$primaryName Timeout",
                "Switching automatically to $MODEL_FAST_LITE",
                "Network slow hai, YASMIN fast backup model use kar rahi hai."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary $primaryName hit transient error; failing over", e)
            DiagnosticsLogger.logWarning(
                DiagnosticCategory.GEMINI,
                "$primaryName Busy",
                e.localizedMessage ?: "Transient error",
                "Fast backup model ($MODEL_FAST_LITE) par switch ho raha hai."
            )
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, MODEL_FAST_LITE) }
    }

    /**
     * Live Multimodal Audio Conversation powered by Gemini 3.8 Live (`gemini-3.8-flash`).
     * Takes direct WAV audio from the phone microphone and streams YASMIN's reply immediately.
     */
    suspend fun streamAudioLiveReply(
        wavAudioBytes: ByteArray,
        systemInstruction: String,
        historyMessages: List<MessageEntity>,
        attachedScreenBitmap: Bitmap? = null,
        onDelta: ((String) -> Unit)? = null,
        onChunk: (String) -> Unit
    ): Pair<String, String> {
        val startedAt = System.currentTimeMillis()
        val customKey = securityManager.geminiApiKey.value.trim()
        val audioDirective = """
            Listen carefully to the PRIMARY close-microphone speaker's voice audio${if (attachedScreenBitmap != null) " and look closely at the user's live shared Android screen image" else ""}.
            CRITICAL NOISE & BACKGROUND FILTER: If the audio contains ONLY silence, fan/room noise, TV/media sound, distant background people talking to someone else, speaker echo, clicks, or faint unintelligible chatter NOT clearly directed at YASMIN, reply with ONLY this exact token and nothing else: [[SILENT]]
            Otherwise, listen to the complete sentence and reply immediately, warmly, and naturally in 1 to 2 clear spoken sentences.
            If the user asks you to remember a task or routine for later (e.g. 'yaad rakhna... baad mein kar dena'), append ONE tag at the end:
            [[REMEMBER_TASK:Short Task Title|Exact task instructions to execute later]]
            If the user asks to control the phone, check live device info, or open any app right now, append ONE tag at the end:
            [[ACTION:ACTION_TYPE|TARGET|PARAMETER]]
            Allowed ACTION_TYPE values:
            - SET_TORCH (TARGET: on or off)
            - SET_VOLUME (TARGET: 0-100, up, down, mute, or max)
            - GET_TIME (never guess time/date — always emit [[ACTION:GET_TIME||]])
            - GET_BATTERY (never guess battery — always emit [[ACTION:GET_BATTERY||]])
            - OPEN_APP (TARGET: app name e.g. WhatsApp, Instagram, YouTube, Chrome, Calculator, Camera)
            - OPEN_CAMERA, OPEN_SETTINGS, OPEN_BLUETOOTH, GET_LOCATION
            - MAKE_CALL (TARGET: contact name or phone number), ANSWER_CALL, END_CALL
            - SEND_WHATSAPP (TARGET: contact name or phone number, PARAMETER: message text)
            - SEND_SMS (TARGET: contact name or phone number, PARAMETER: message text)
            - REPLY_NOTIFICATION (TARGET: app name, PARAMETER: reply message)
            - PLAY_YOUTUBE (TARGET: song or video query)
            - READ_NOTIFICATIONS (TARGET: app filter or All)
            For normal conversation, do NOT append any tag.
        """.trimIndent()

        if (customKey.isNotEmpty()) {
            try {
                val res = streamViaCustomGeminiKey(
                    apiKey = customKey,
                    systemInstruction = systemInstruction,
                    historyMessages = historyMessages,
                    userPrompt = audioDirective,
                    attachedImage = attachedScreenBitmap,
                    attachedWavAudio = wavAudioBytes,
                    lowLatencyVoice = true,
                    onDelta = onDelta,
                    onChunk = onChunk
                )
                DiagnosticsLogger.logSuccess(
                    DiagnosticCategory.GEMINI,
                    "Gemini 3.8 Live Audio Reply",
                    "${res.second} replied in ${System.currentTimeMillis() - startedAt}ms"
                )
                return res
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isFirebaseAvailable()) {
                    logGeminiFailure("Gemini API Audio Error", e)
                    throw e
                }
                DiagnosticsLogger.logWarning(
                    DiagnosticCategory.GEMINI,
                    "Custom Gemini Key Audio Failed",
                    e.localizedMessage ?: "Unknown REST error",
                    "Built-in Firebase AI Logic ($MODEL_LIVE_3_8) par auto-fallback ho raha hai."
                )
            }
        }

        if (!isFirebaseAvailable()) {
            val err = IllegalStateException("Please save your free Gemini API key in Settings -> Connections to talk live.")
            logGeminiFailure("Gemini API Key Required", err)
            throw err
        }

        // Firebase AI Logic: Gemini 3.8 Flash (LOW thinking) -> automatic failover to 3.5 Flash-Lite (MINIMAL)
        val primary = buildModel(MODEL_LIVE_3_8, ThinkingLevel.LOW, systemInstruction, maxOutputTokens = 420)
        val fallback = buildModel(MODEL_FAST_LITE, ThinkingLevel.MINIMAL, systemInstruction, maxOutputTokens = 420)

        val history = buildHistory(historyMessages, limit = 8)
        val inputContent = content("user") {
            if (attachedScreenBitmap != null) {
                image(attachedScreenBitmap)
            }
            inlineData(wavAudioBytes, "audio/wav")
            text(audioDirective)
        }

        return try {
            val result = runWithFailover(primary, MODEL_LIVE_3_8, fallback) { model, usedId ->
                val chat = model.startChat(history = history)
                val sb = StringBuilder()
                chat.sendMessageStream(inputContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        VoiceLatencyTracker.markFirstAiByte()
                        sb.append(delta)
                        onDelta?.invoke(delta)
                        onChunk(sb.toString())
                    }
                }
                sb.toString() to "Gemini Live ($usedId)"
            }
            if (result.first.isBlank()) throw IllegalStateException("Gemini 3.8 Live returned empty response.")
            DiagnosticsLogger.logSuccess(
                DiagnosticCategory.GEMINI,
                "Gemini 3.8 Live Audio Reply",
                "${result.second} replied in ${System.currentTimeMillis() - startedAt}ms"
            )
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logGeminiFailure("Gemini 3.8 Live Audio Error", e)
            throw e
        }
    }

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
        val startedAt = System.currentTimeMillis()
        val customKey = securityManager.geminiApiKey.value.trim()
        if (customKey.isNotEmpty()) {
            try {
                val res = streamViaCustomGeminiKey(
                    apiKey = customKey,
                    systemInstruction = systemInstruction,
                    historyMessages = historyMessages,
                    userPrompt = userPrompt,
                    attachedImage = attachedImage,
                    attachedWavAudio = null,
                    lowLatencyVoice = lowLatencyVoice,
                    onDelta = onDelta,
                    onChunk = onChunk
                )
                DiagnosticsLogger.logSuccess(
                    DiagnosticCategory.GEMINI,
                    "Gemini Reply OK",
                    "${res.second} (${System.currentTimeMillis() - startedAt}ms)"
                )
                return res
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isFirebaseAvailable()) {
                    logGeminiFailure("Gemini API Chat Error", e)
                    throw e
                }
                Log.w(TAG, "Custom Gemini API key stream failed; falling back to Firebase AI Logic", e)
                DiagnosticsLogger.logWarning(
                    DiagnosticCategory.GEMINI,
                    "Personal Gemini Key Fallback",
                    e.localizedMessage ?: "Custom key error",
                    "Built-in Gemini AI par automatic switch ho raha hai. Settings -> Connections mein apna key check karein."
                )
            }
        }

        if (!isFirebaseAvailable()) {
            val err = IllegalStateException("Please save your free Gemini API key in Settings -> Connections.")
            logGeminiFailure("Gemini API Key Required", err)
            throw err
        }

        val primaryName = when {
            lowLatencyVoice -> MODEL_LIVE_3_8
            preferredModel == MODEL_LIVE_3_8 -> MODEL_LIVE_3_8
            preferredModel == MODEL_FAST_LITE -> MODEL_FAST_LITE
            else -> MODEL_PRIMARY
        }
        val primaryThinking = if (primaryName == MODEL_FAST_LITE) ThinkingLevel.MINIMAL else ThinkingLevel.LOW
        val maxTokens = if (lowLatencyVoice) 420 else null

        val primary = buildModel(primaryName, primaryThinking, systemInstruction, maxOutputTokens = maxTokens)
        val fallback = buildModel(MODEL_FAST_LITE, ThinkingLevel.MINIMAL, systemInstruction, maxOutputTokens = maxTokens)

        val history = buildHistory(historyMessages, limit = if (lowLatencyVoice) 8 else 14)
        val inputContent = content("user") {
            if (attachedImage != null) {
                image(attachedImage)
            }
            text(userPrompt)
        }

        return try {
            val result = if (primaryName == MODEL_FAST_LITE) {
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
                    sb.toString() to "Gemini ($MODEL_FAST_LITE)"
                }
            } else {
                runWithFailover(primary, primaryName, fallback) { model, usedModelId ->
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
            if (result.first.isBlank()) throw IllegalStateException("Gemini returned an empty response.")
            DiagnosticsLogger.logSuccess(
                DiagnosticCategory.GEMINI,
                "Gemini Reply OK",
                "${result.second} (${System.currentTimeMillis() - startedAt}ms)"
            )
            result
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logGeminiFailure("Gemini Connection Error", e)
            throw e
        }
    }

    private fun buildHistory(historyMessages: List<MessageEntity>, limit: Int): List<Content> =
        historyMessages
            .takeLast(limit)
            .filter { it.role == "user" || it.role == "assistant" }
            .map { msg ->
                val role = if (msg.role == "user") "user" else "model"
                content(role) { text(msg.content) }
            }

    private suspend fun streamViaCustomGeminiKey(
        apiKey: String,
        systemInstruction: String,
        historyMessages: List<MessageEntity>,
        userPrompt: String,
        attachedImage: Bitmap?,
        attachedWavAudio: ByteArray?,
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
        if (attachedWavAudio != null) {
            val b64Audio = Base64.encodeToString(attachedWavAudio, Base64.NO_WRAP)
            userParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject().put("mimeType", "audio/wav").put("data", b64Audio)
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
                    if (lowLatencyVoice) put("maxOutputTokens", 420)
                }
            )
        }

        var lastException: Exception? = null
        for (modelId in REST_CANDIDATE_MODELS) {
            try {
                val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:streamGenerateContent?alt=sse"
                val request = Request.Builder()
                    .url(url)
                    .addHeader("x-goog-api-key", apiKey)
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                val sb = StringBuilder()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val errSnippet = response.body?.string().orEmpty().take(180)
                        val ex = IllegalStateException("Gemini API ($modelId) HTTP ${response.code}: $errSnippet")
                        if (response.code == 404 || response.code == 429 || response.code == 503) {
                            lastException = ex
                            return@use
                        }
                        throw ex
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
                                VoiceLatencyTracker.markFirstAiByte()
                                sb.append(delta)
                                onDelta?.invoke(delta)
                                onChunk(sb.toString())
                            }
                        }
                    }
                }
                if (sb.isNotBlank()) {
                    return@withContext sb.toString() to "Gemini API ($modelId)"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastException = e
                // If invalid API key (400/401/403), stop retrying other models
                val msg = e.message.orEmpty()
                if (msg.contains("HTTP 400") || msg.contains("HTTP 401") || msg.contains("HTTP 403")) {
                    throw e
                }
            }
        }
        throw lastException ?: IllegalStateException("Custom Gemini key failed across supported models.")
    }

    suspend fun planActionIfNeeded(userPrompt: String): PlannedAction? {
        if (!isFirebaseAvailable()) return null
        val plannerPrompt = """
            Analyze if this Android assistant user request explicitly asks to control the phone or open an app right now.
            User request: "$userPrompt"
            If it's a normal conversation or question, set needsAction=false and actionType="NONE".
        """.trimIndent()

        return try {
            val primary = buildModel(
                modelName = MODEL_FAST_LITE,
                thinkingLevel = ThinkingLevel.MINIMAL,
                responseSchema = taskPlanSchema,
                maxOutputTokens = 1024
            )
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
            val parameter = obj.optString("parameter", "").trim()
            val summary = obj.optString("summary", "Execute $actionType on $target").trim()
            PlannedAction(
                id = UUID.randomUUID().toString(),
                actionType = actionType,
                target = target,
                parameter = parameter,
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
        val customKey = securityManager.geminiApiKey.value.trim()
        if (customKey.isNotEmpty()) {
            val res = runCatching {
                streamViaCustomGeminiKey(
                    apiKey = customKey,
                    systemInstruction = "",
                    historyMessages = emptyList(),
                    userPrompt = prompt,
                    attachedImage = null,
                    attachedWavAudio = null,
                    lowLatencyVoice = false,
                    onDelta = null,
                    onChunk = {}
                ).first.trim()
            }.getOrNull()
            if (!res.isNullOrBlank()) return res
        }
        if (!isFirebaseAvailable()) {
            throw IllegalStateException("Save a Gemini API key in Settings -> Connections to summarize chats.")
        }
        val primary = buildModel(MODEL_LIVE_3_8, ThinkingLevel.LOW, maxOutputTokens = 1024)
        val fallback = buildModel(MODEL_FAST_LITE, ThinkingLevel.MINIMAL, maxOutputTokens = 1024)
        val (summary, _) = runWithFailover(primary, MODEL_LIVE_3_8, fallback) { model, modelId ->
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
                DiagnosticsLogger.logSuccess(DiagnosticCategory.GEMINI, "Gemini API Key Verified", customResult.detail)
                return customResult
            }
            if (isFirebaseAvailable()) {
                val firebaseCheck = testFirebaseAiLogic()
                if (firebaseCheck.status == ProviderConnectionStatus.READY) {
                    val msg = "Saved Gemini key error (${customResult.detail}). Built-in Gemini 3.8 Live fallback is active."
                    DiagnosticsLogger.logWarning(DiagnosticCategory.GEMINI, "Personal Key Issue", msg, "Settings -> Connections mein naya Google AI Studio key paste karein.")
                    return ProviderHealth(ProviderConnectionStatus.READY, msg)
                }
            }
            DiagnosticsLogger.logError(DiagnosticCategory.GEMINI, "Gemini Key Test Failed", customResult.detail, "Apna internet check karein ya Settings -> Connections mein valid Gemini key save karein.")
            return customResult
        }
        return testFirebaseAiLogic()
    }

    private suspend fun testCustomGeminiKey(apiKey: String): ProviderHealth = withContext(Dispatchers.IO) {
        var lastErr = "Network error testing Gemini key"
        for (modelId in REST_CANDIDATE_MODELS) {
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
                    .url("https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent")
                    .addHeader("x-goog-api-key", apiKey)
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()

                httpClient.newCall(request).execute().use { resp ->
                    if (resp.isSuccessful) {
                        return@withContext ProviderHealth(
                            status = ProviderConnectionStatus.READY,
                            detail = "Your Gemini API key is verified & online ($modelId)"
                        )
                    } else {
                        lastErr = "HTTP ${resp.code} ($modelId)"
                        if (resp.code == 400 || resp.code == 401 || resp.code == 403) {
                            return@withContext ProviderHealth(
                                status = ProviderConnectionStatus.ERROR,
                                detail = "HTTP ${resp.code} — invalid or restricted Gemini API key"
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastErr = e.localizedMessage ?: lastErr
            }
        }
        ProviderHealth(status = ProviderConnectionStatus.ERROR, detail = lastErr)
    }

    private suspend fun testFirebaseAiLogic(): ProviderHealth {
        if (!isFirebaseAvailable()) {
            val msg = "Standalone APK mode — save your free Gemini API key in Settings -> Connections."
            DiagnosticsLogger.logWarning(
                DiagnosticCategory.GEMINI,
                "Built-in Firebase Skipped (Standalone APK)",
                msg,
                "GitHub Actions APK mein Settings -> Connections khol kar apna free Google AI Studio Gemini API Key paste karein."
            )
            return ProviderHealth(ProviderConnectionStatus.DISCONNECTED, msg)
        }
        return try {
            val (reply, usedModel) = runWithFailover(pingModel, MODEL_LIVE_3_8, pingFallbackModel) { model, id ->
                val sb = StringBuilder()
                model.generateContentStream("Reply with OK").collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString().trim() to id
            }
            if (reply.isNotEmpty()) {
                val detail = "Gemini 3.8 Live ready ($usedModel)"
                DiagnosticsLogger.logSuccess(DiagnosticCategory.GEMINI, "Gemini 3.8 Live Connected", detail)
                ProviderHealth(ProviderConnectionStatus.READY, detail)
            } else {
                ProviderHealth(ProviderConnectionStatus.ERROR, "Received empty response from Gemini")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logGeminiFailure("Built-in Gemini Test Failed", e)
            ProviderHealth(
                status = ProviderConnectionStatus.ERROR,
                detail = e.localizedMessage ?: "Gemini connection failed — add your Gemini API key in Connections"
            )
        }
    }

    private fun logGeminiFailure(title: String, e: Exception) {
        val raw = e.localizedMessage ?: e.javaClass.simpleName
        val hint = when {
            raw.contains("FirebaseApp", ignoreCase = true) || raw.contains("not configured", ignoreCase = true) ->
                "GitHub Actions APK mein Settings -> Connections ke andar apna free Google AI Studio Gemini API Key save karein — bina Firebase ke turant chalega!"
            raw.contains("403", ignoreCase = true) || raw.contains("app check", ignoreCase = true) ->
                "Agar aapne APK direct phone par install kiya hai to Settings -> Connections mein apna free Google AI Studio Gemini API key paste karein — turant connect ho jayega!"
            raw.contains("401", ignoreCase = true) || raw.contains("API_KEY_INVALID", ignoreCase = true) ->
                "Aapka saved Gemini API key galat hai. Google AI Studio se naya key copy karke Settings -> Connections mein save karein."
            raw.contains("Unable to resolve host", ignoreCase = true) || raw.contains("timeout", ignoreCase = true) ->
                "Internet connection slow ya band hai. Wi-Fi / Mobile Data check karein."
            else ->
                "Settings -> Connections mein 'Test Connection' dabakar check karein ya apna Gemini API key add karein."
        }
        DiagnosticsLogger.logError(DiagnosticCategory.GEMINI, title, raw, hint)
    }
}
