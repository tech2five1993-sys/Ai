package com.example.ai

import android.util.Log
import com.example.core.ProviderConnectionStatus
import com.example.core.ProviderHealth
import com.example.core.SecurityManager
import com.example.data.MessageEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

class GroqManager(
    private val securityManager: SecurityManager
) {
    companion object {
        private const val TAG = "GroqManager"
        private const val BASE_URL = "https://api.groq.com/openai/v1"
        val SUPPORTED_MODELS = listOf(
            "llama-3.3-70b-versatile",
            "llama-3.1-8b-instant",
            "mixtral-8x7b-32768",
            "gemma2-9b-it"
        )
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    private val _activeKeyIndex = MutableStateFlow(0)
    val activeKeyIndex: StateFlow<Int> = _activeKeyIndex.asStateFlow()

    suspend fun streamChatReply(
        model: String,
        systemInstruction: String,
        historyMessages: List<MessageEntity>,
        userPrompt: String,
        onChunk: (accumulatedText: String) -> Unit
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val keys = securityManager.groqKeys.value
        if (keys.isEmpty()) {
            throw IllegalStateException("No Groq API key configured.")
        }

        val startIndex = _activeKeyIndex.value.coerceIn(0, keys.lastIndex)
        var lastError: Exception? = null

        for (attempt in keys.indices) {
            val keyIdx = (startIndex + attempt) % keys.size
            val apiKey = keys[keyIdx]
            try {
                val reply = executeStreamingCall(
                    apiKey = apiKey,
                    model = model,
                    systemInstruction = systemInstruction,
                    historyMessages = historyMessages,
                    userPrompt = userPrompt,
                    onChunk = onChunk
                )
                _activeKeyIndex.value = keyIdx
                return@withContext reply to "Groq ($model · Key #${keyIdx + 1})"
            } catch (e: GroqRotatableException) {
                Log.w(TAG, "Groq key #${keyIdx + 1} rotated due to HTTP ${e.statusCode}: ${e.message}")
                lastError = e
                _activeKeyIndex.value = (keyIdx + 1) % keys.size
            } catch (e: Exception) {
                Log.e(TAG, "Groq request failed on key #${keyIdx + 1}", e)
                lastError = e
                break
            }
        }

        throw lastError ?: IllegalStateException("All configured Groq keys failed.")
    }

    private fun executeStreamingCall(
        apiKey: String,
        model: String,
        systemInstruction: String,
        historyMessages: List<MessageEntity>,
        userPrompt: String,
        onChunk: (String) -> Unit
    ): String {
        val messagesJson = JSONArray()
        if (systemInstruction.isNotBlank()) {
            messagesJson.put(JSONObject().put("role", "system").put("content", systemInstruction))
        }
        historyMessages.takeLast(12)
            .filter { it.role == "user" || it.role == "assistant" }
            .forEach { msg ->
                messagesJson.put(JSONObject().put("role", msg.role).put("content", msg.content))
            }
        messagesJson.put(JSONObject().put("role", "user").put("content", userPrompt))

        val payload = JSONObject().apply {
            put("model", model)
            put("messages", messagesJson)
            put("stream", true)
            put("temperature", 0.7)
        }

        val request = Request.Builder()
            .url("$BASE_URL/chat/completions")
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val code = response.code
            if (!response.isSuccessful) {
                val errBody = response.body?.string().orEmpty().take(240)
                if (code == 429 || code == 401 || code == 403 || code == 503) {
                    throw GroqRotatableException(code, "HTTP $code: $errBody")
                }
                throw IllegalStateException("Groq HTTP $code: $errBody")
            }

            val body = response.body ?: throw IllegalStateException("Groq returned empty stream body.")
            val reader = BufferedReader(InputStreamReader(body.byteStream()))
            val accumulated = StringBuilder()

            var line = reader.readLine()
            while (line != null) {
                val trimmed = line.trim()
                if (trimmed.startsWith("data:")) {
                    val data = trimmed.removePrefix("data:").trim()
                    if (data == "[DONE]") break
                    if (data.isNotEmpty()) {
                        runCatching {
                            val json = JSONObject(data)
                            val choices = json.optJSONArray("choices")
                            val delta = choices?.optJSONObject(0)
                                ?.optJSONObject("delta")
                                ?.optString("content", "")
                                .orEmpty()
                            if (delta.isNotEmpty()) {
                                accumulated.append(delta)
                                onChunk(accumulated.toString())
                            }
                        }
                    }
                }
                line = reader.readLine()
            }

            val finalReply = accumulated.toString()
            if (finalReply.isBlank()) {
                throw IllegalStateException("Groq stream completed with empty content.")
            }
            return finalReply
        }
    }

    suspend fun testConnection(): ProviderHealth = withContext(Dispatchers.IO) {
        val keys = securityManager.groqKeys.value
        if (keys.isEmpty()) {
            return@withContext ProviderHealth(
                status = ProviderConnectionStatus.DISCONNECTED,
                detail = "No Groq API key saved"
            )
        }

        var workingCount = 0
        var lastErr = ""
        keys.forEachIndexed { idx, apiKey ->
            val req = Request.Builder()
                .url("$BASE_URL/models")
                .addHeader("Authorization", "Bearer $apiKey")
                .get()
                .build()
            try {
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        workingCount++
                    } else {
                        lastErr = "Key #${idx + 1} rejected (HTTP ${resp.code})"
                    }
                }
            } catch (e: Exception) {
                lastErr = e.localizedMessage ?: "Network error"
            }
        }

        return@withContext if (workingCount > 0) {
            ProviderHealth(
                status = ProviderConnectionStatus.READY,
                detail = "$workingCount/${keys.size} key(s) verified · Key #${_activeKeyIndex.value + 1} active"
            )
        } else {
            ProviderHealth(
                status = ProviderConnectionStatus.ERROR,
                detail = lastErr.ifBlank { "All Groq keys failed validation" }
            )
        }
    }

    private class GroqRotatableException(val statusCode: Int, message: String) : Exception(message)
}
