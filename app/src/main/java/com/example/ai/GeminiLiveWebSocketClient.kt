package com.example.ai

import android.util.Base64
import android.util.Log
import com.example.core.DiagnosticCategory
import com.example.core.DiagnosticsLogger
import com.example.core.VoicePreset
import com.example.voice.VoiceLatencyTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Persistent bidirectional WebSocket client for the official Gemini Multimodal Live API
 * (`BidiGenerateContent` v1beta).
 *
 * - Keeps a single warm WebSocket open across continuous multi-turn Hindi/English voice chats
 * - Streams 16kHz PCM16 mic chunks continuously via `realtimeInput.mediaChunks`
 * - Receives 24kHz PCM16 native voice audio chunks immediately for zero-buffer playback
 * - Supports server-side VAD, natural Barge-In (`interrupted: true`), live input/output
 *   transcriptions, and optional live screen JPEG frames
 * - Gracefully fails over across official Gemini Live audio models and notifies caller if
 *   the API key/tier requires fallback to the fast streaming REST pipeline
 */
class GeminiLiveWebSocketClient {

    companion object {
        private const val TAG = "GeminiLiveWS"
        private const val WS_ENDPOINT_BASE =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

        private val LIVE_AUDIO_MODELS = listOf(
            "models/gemini-2.5-flash-native-audio-preview-12-2025",
            "models/gemini-2.5-flash-native-audio-preview-09-2025",
            "models/gemini-live-2.5-flash-preview",
            "models/gemini-2.0-flash-live-001"
        )

        private val SUPPORTED_PREBUILT_VOICES = setOf(
            "Aoede", "Kore", "Leda", "Zephyr", "Puck", "Charon", "Fenrir", "Orus"
        )
    }

    interface Listener {
        fun onSessionReady(modelName: String)
        fun onAudioChunkReceived(pcm24kBytes: ByteArray)
        fun onInputTranscriptDelta(text: String)
        fun onOutputTranscriptDelta(text: String)
        fun onModelInterrupted()
        fun onTurnComplete(fullUserTranscript: String, fullAssistantTranscript: String)
        fun onFallbackRequired(reason: String)
        fun onClosed(reason: String)
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS) // Required for persistent WebSockets
        .writeTimeout(10, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .connectionPool(ConnectionPool(4, 5, TimeUnit.MINUTES))
        .build()

    private var webSocket: WebSocket? = null
    private var listener: Listener? = null
    private var scope: CoroutineScope? = null
    private var reconnectJob: Job? = null

    private val isSetupComplete = AtomicBoolean(false)
    private val isConnecting = AtomicBoolean(false)
    private val manualClose = AtomicBoolean(false)
    private val modelCandidateIndex = AtomicInteger(0)
    private val reconnectAttempts = AtomicInteger(0)

    @Volatile private var cachedWorkingModel: String? = null
    @Volatile private var lastApiKey: String = ""
    @Volatile private var lastSystemInstruction: String = ""
    @Volatile private var lastVoiceName: String = "Kore"

    private val userTranscriptBuffer = StringBuilder()
    private val assistantTranscriptBuffer = StringBuilder()

    fun isReady(): Boolean = webSocket != null && isSetupComplete.get()

    fun resolveLiveVoiceName(preset: VoicePreset): String {
        val candidate = preset.displayName.trim()
        return when {
            candidate in SUPPORTED_PREBUILT_VOICES -> candidate
            preset.gender == com.example.core.VoiceGender.MALE -> "Puck"
            else -> "Aoede"
        }
    }

    /**
     * Connects (or reuses an already open persistent WebSocket) for ultra-fast bidirectional voice.
     */
    fun connectOrReuse(
        apiKey: String,
        systemInstruction: String,
        voicePreset: VoicePreset,
        coroutineScope: CoroutineScope,
        sessionListener: Listener
    ) {
        val cleanKey = apiKey.trim()
        val voiceName = resolveLiveVoiceName(voicePreset)
        listener = sessionListener
        scope = coroutineScope

        if (cleanKey.isEmpty()) {
            sessionListener.onFallbackRequired("No custom Gemini API key saved for Live WebSocket")
            return
        }

        // Reuse existing warm persistent connection if credentials & voice match!
        if (isReady() && lastApiKey == cleanKey && lastVoiceName == voiceName) {
            val activeModel = cachedWorkingModel ?: LIVE_AUDIO_MODELS.first()
            sessionListener.onSessionReady(activeModel)
            return
        }

        lastApiKey = cleanKey
        lastSystemInstruction = systemInstruction
        lastVoiceName = voiceName
        manualClose.set(false)
        reconnectAttempts.set(0)
        modelCandidateIndex.set(
            cachedWorkingModel?.let { LIVE_AUDIO_MODELS.indexOf(it).takeIf { i -> i >= 0 } } ?: 0
        )
        openSocketInternal()
    }

    private fun openSocketInternal() {
        if (manualClose.get()) return
        if (!isConnecting.compareAndSet(false, true)) return

        reconnectJob?.cancel()
        runCatching { webSocket?.close(1000, "Switching connection") }
        webSocket = null
        isSetupComplete.set(false)
        userTranscriptBuffer.setLength(0)
        assistantTranscriptBuffer.setLength(0)

        val idx = modelCandidateIndex.get().coerceIn(0, LIVE_AUDIO_MODELS.lastIndex)
        val modelId = LIVE_AUDIO_MODELS[idx]
        VoiceLatencyTracker.markWsConnectStart()

        val request = Request.Builder()
            .url("$WS_ENDPOINT_BASE?key=$lastApiKey")
            .build()

        Log.i(TAG, "Opening persistent Gemini Live WebSocket with $modelId (voice=$lastVoiceName)")
        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                isConnecting.set(false)
                val setupJson = buildSetupMessage(
                    modelId = modelId,
                    systemInstruction = lastSystemInstruction,
                    voiceName = lastVoiceName
                )
                ws.send(setupJson)
            }

            override fun onMessage(ws: WebSocket, text: String) {
                handleIncomingMessage(text, modelId)
            }

            override fun onMessage(ws: WebSocket, bytes: okio.ByteString) {
                handleIncomingMessage(bytes.utf8(), modelId)
            }

            override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                ws.close(code, reason)
            }

            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                val wasSetup = isSetupComplete.getAndSet(false)
                isConnecting.set(false)
                VoiceLatencyTracker.markWsDisconnected("Closed ($code): $reason")
                if (manualClose.get()) {
                    listener?.onClosed(reason)
                    return
                }
                handleConnectionDrop(wasSetup, "WebSocket closed ($code): $reason")
            }

            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                val wasSetup = isSetupComplete.getAndSet(false)
                isConnecting.set(false)
                val errDetail = buildString {
                    append(t.localizedMessage ?: t.javaClass.simpleName)
                    if (response != null) append(" (HTTP ${response.code})")
                }
                VoiceLatencyTracker.markWsDisconnected("Failed: $errDetail")
                if (manualClose.get()) return
                handleConnectionDrop(wasSetup, errDetail)
            }
        })
    }

    private fun handleConnectionDrop(wasSetupPreviously: Boolean, reason: String) {
        Log.w(TAG, "Gemini Live WS dropped (wasSetup=$wasSetupPreviously): $reason")

        // Auth failure -> fail immediately to fallback without retrying invalid key
        if (reason.contains("401") || reason.contains("403") || reason.contains("API_KEY_INVALID", true)) {
            DiagnosticsLogger.logWarning(
                DiagnosticCategory.GEMINI,
                "Gemini Live WS Key Notice",
                reason,
                "Streaming REST mode par auto-switch ho raha hai."
            )
            listener?.onFallbackRequired(reason)
            return
        }

        // If setup hadn't completed yet, immediately try the next official Live audio model ID
        if (!wasSetupPreviously) {
            val nextIdx = modelCandidateIndex.incrementAndGet()
            if (nextIdx < LIVE_AUDIO_MODELS.size) {
                Log.i(TAG, "Trying next Gemini Live model: ${LIVE_AUDIO_MODELS[nextIdx]}")
                openSocketInternal()
                return
            }
            DiagnosticsLogger.logWarning(
                DiagnosticCategory.GEMINI,
                "Live WebSocket Fallback",
                reason,
                "Ultra-fast streaming Gemini 3.8 audio mode automatically active hai."
            )
            listener?.onFallbackRequired(reason)
            return
        }

        // Connection had been healthy -> auto-reconnect smoothly with short backoff
        val attempt = reconnectAttempts.incrementAndGet()
        if (attempt <= 3) {
            val backoffMs = (400L * attempt).coerceAtMost(2000L)
            reconnectJob?.cancel()
            reconnectJob = scope?.launch(Dispatchers.IO) {
                delay(backoffMs)
                if (!manualClose.get()) {
                    openSocketInternal()
                }
            }
        } else {
            listener?.onFallbackRequired("Persistent WebSocket lost after retries: $reason")
        }
    }

    private fun handleIncomingMessage(rawJson: String, modelId: String) {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return

        // 1. Setup acknowledged -> session is live!
        if (root.has("setupComplete")) {
            isSetupComplete.set(true)
            cachedWorkingModel = modelId
            reconnectAttempts.set(0)
            VoiceLatencyTracker.markWsConnected(modelId)
            listener?.onSessionReady(modelId)
            return
        }

        val serverContent = root.optJSONObject("serverContent") ?: return

        // 2. Natural Barge-In interruption detected by Gemini Live server!
        if (serverContent.optBoolean("interrupted", false)) {
            assistantTranscriptBuffer.setLength(0)
            listener?.onModelInterrupted()
            return
        }

        // 3. Live User Input Transcription
        serverContent.optJSONObject("inputTranscription")?.optString("text")?.let { userDelta ->
            if (userDelta.isNotEmpty()) {
                userTranscriptBuffer.append(userDelta)
                listener?.onInputTranscriptDelta(userTranscriptBuffer.toString().trim())
            }
        }

        // 4. Live Assistant Output Transcription
        serverContent.optJSONObject("outputTranscription")?.optString("text")?.let { outDelta ->
            if (outDelta.isNotEmpty()) {
                VoiceLatencyTracker.markFirstAiByte()
                assistantTranscriptBuffer.append(outDelta)
                listener?.onOutputTranscriptDelta(assistantTranscriptBuffer.toString().trim())
            }
        }

        // 5. Real-Time 24kHz PCM Audio Chunks from modelTurn
        val modelTurn = serverContent.optJSONObject("modelTurn")
        val parts = modelTurn?.optJSONArray("parts")
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val inlineData = part.optJSONObject("inlineData")
                if (inlineData != null) {
                    val mime = inlineData.optString("mimeType", "")
                    val b64 = inlineData.optString("data", "")
                    if (b64.isNotEmpty() && (mime.startsWith("audio/") || mime.isEmpty())) {
                        VoiceLatencyTracker.markFirstAiByte()
                        val pcm = runCatching { Base64.decode(b64, Base64.DEFAULT) }.getOrNull()
                        if (pcm != null && pcm.isNotEmpty()) {
                            listener?.onAudioChunkReceived(pcm)
                        }
                    }
                }
                val textPart = part.optString("text", "")
                if (textPart.isNotEmpty()) {
                    VoiceLatencyTracker.markFirstAiByte()
                    assistantTranscriptBuffer.append(textPart)
                    listener?.onOutputTranscriptDelta(assistantTranscriptBuffer.toString().trim())
                }
            }
        }

        // 6. End of AI Turn
        if (serverContent.optBoolean("turnComplete", false)) {
            val finalUser = userTranscriptBuffer.toString().trim()
            val finalAssistant = assistantTranscriptBuffer.toString().trim()
            userTranscriptBuffer.setLength(0)
            assistantTranscriptBuffer.setLength(0)
            VoiceLatencyTracker.markTurnCompleted()
            listener?.onTurnComplete(finalUser, finalAssistant)
        }
    }

    /**
     * Streams a real-time 16kHz 16-bit mono PCM audio chunk to Gemini Live API immediately.
     */
    fun sendAudioChunk(pcm16kBytes: ByteArray): Boolean {
        val ws = webSocket ?: return false
        if (!isSetupComplete.get() || pcm16kBytes.isEmpty()) return false
        val b64 = Base64.encodeToString(pcm16kBytes, Base64.NO_WRAP)
        val payload = JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "mediaChunks",
                JSONArray().put(
                    JSONObject()
                        .put("mimeType", "audio/pcm;rate=16000")
                        .put("data", b64)
                )
            )
        )
        return ws.send(payload.toString())
    }

    /**
     * Streams an optional live shared-screen JPEG frame into the persistent Gemini Live session.
     */
    fun sendScreenFrameJpeg(jpegBytes: ByteArray): Boolean {
        val ws = webSocket ?: return false
        if (!isSetupComplete.get() || jpegBytes.isEmpty()) return false
        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val payload = JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "mediaChunks",
                JSONArray().put(
                    JSONObject()
                        .put("mimeType", "image/jpeg")
                        .put("data", b64)
                )
            )
        )
        return ws.send(payload.toString())
    }

    /**
     * Sends a lightweight text turn (e.g. tool result feedback or quick interruption prompt) over the warm WS.
     */
    fun sendClientTextTurn(text: String): Boolean {
        val ws = webSocket ?: return false
        if (!isSetupComplete.get() || text.isBlank()) return false
        val payload = JSONObject().put(
            "clientContent",
            JSONObject()
                .put(
                    "turns",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", text)))
                    )
                )
                .put("turnComplete", true)
        )
        return ws.send(payload.toString())
    }

    fun close() {
        manualClose.set(true)
        isSetupComplete.set(false)
        isConnecting.set(false)
        reconnectJob?.cancel()
        reconnectJob = null
        runCatching { webSocket?.close(1000, "Session ended") }
        webSocket = null
        VoiceLatencyTracker.markWsDisconnected()
    }

    private fun buildSetupMessage(
        modelId: String,
        systemInstruction: String,
        voiceName: String
    ): String {
        val setup = JSONObject().apply {
            put("model", modelId)
            put(
                "generationConfig",
                JSONObject().apply {
                    put("responseModalities", JSONArray().put("AUDIO"))
                    put(
                        "speechConfig",
                        JSONObject().put(
                            "voiceConfig",
                            JSONObject().put(
                                "prebuiltVoiceConfig",
                                JSONObject().put("voiceName", voiceName)
                            )
                        )
                    )
                }
            )
            if (systemInstruction.isNotBlank()) {
                put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemInstruction))
                    )
                )
            }
            put("inputAudioTranscription", JSONObject())
            put("outputAudioTranscription", JSONObject())
        }
        return JSONObject().put("setup", setup).toString()
    }
}
