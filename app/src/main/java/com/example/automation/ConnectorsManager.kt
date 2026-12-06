package com.example.automation

import com.example.core.DiagnosticCategory
import com.example.core.DiagnosticsLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ConnectorTestResult(
    val success: Boolean,
    val message: String,
    val detail: String = ""
)

data class ImportedSkillDraft(
    val title: String,
    val triggerKeywords: String,
    val instructions: String,
    val sourceUrl: String
)

/**
 * Real network connectors engine for Telegram Bot API, GitHub API, Custom Webhooks,
 * and importing live AI Skills directly from GitHub URLs.
 */
class ConnectorsManager {

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    suspend fun testTelegramBot(botToken: String): ConnectorTestResult = withContext(Dispatchers.IO) {
        val token = botToken.trim()
        if (token.isEmpty()) {
            return@withContext ConnectorTestResult(false, "Pehle Telegram Bot Token enter aur save karein.")
        }
        return@withContext try {
            val req = Request.Builder()
                .url("https://api.telegram.org/bot$token/getMe")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    ConnectorTestResult(false, "Telegram error HTTP ${resp.code}", body.take(140))
                } else {
                    val json = JSONObject(body)
                    val ok = json.optBoolean("ok", false)
                    val result = json.optJSONObject("result")
                    val username = result?.optString("username").orEmpty()
                    val firstName = result?.optString("first_name").orEmpty()
                    if (ok) {
                        DiagnosticsLogger.logInfo(DiagnosticCategory.SYSTEM, "Telegram Connected", "@$username ($firstName)")
                        ConnectorTestResult(true, "Connected to @$username ($firstName)")
                    } else {
                        ConnectorTestResult(false, json.optString("description", "Invalid Telegram token"))
                    }
                }
            }
        } catch (e: Exception) {
            ConnectorTestResult(false, "Telegram connection failed: ${e.localizedMessage ?: "Network error"}")
        }
    }

    suspend fun sendTelegramMessage(
        botToken: String,
        chatId: String,
        text: String
    ): ConnectorTestResult = withContext(Dispatchers.IO) {
        val token = botToken.trim()
        val cid = chatId.trim()
        if (token.isEmpty() || cid.isEmpty()) {
            return@withContext ConnectorTestResult(false, "Telegram Bot Token aur Chat ID dono zaroori hain.")
        }
        return@withContext try {
            val payload = JSONObject()
                .put("chat_id", cid)
                .put("text", text.ifBlank { "Hello from YASMIN AI!" })
                .toString()
            val req = Request.Builder()
                .url("https://api.telegram.org/bot$token/sendMessage")
                .post(payload.toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    ConnectorTestResult(true, "Telegram message successfully bhej diya gaya!")
                } else {
                    ConnectorTestResult(false, "Telegram send failed (HTTP ${resp.code})", body.take(140))
                }
            }
        } catch (e: Exception) {
            ConnectorTestResult(false, "Telegram send error: ${e.localizedMessage ?: "Network error"}")
        }
    }

    suspend fun testGitHubConnection(token: String, fallbackUsername: String = ""): ConnectorTestResult =
        withContext(Dispatchers.IO) {
            val cleanToken = token.trim()
            val cleanUser = fallbackUsername.trim()
            if (cleanToken.isEmpty() && cleanUser.isEmpty()) {
                return@withContext ConnectorTestResult(false, "GitHub Personal Access Token ya Username enter karein.")
            }
            return@withContext try {
                val url = if (cleanToken.isNotEmpty()) {
                    "https://api.github.com/user"
                } else {
                    "https://api.github.com/users/$cleanUser"
                }
                val builder = Request.Builder()
                    .url(url)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "YasminAI-Android")
                if (cleanToken.isNotEmpty()) {
                    builder.header("Authorization", "Bearer $cleanToken")
                }
                client.newCall(builder.build()).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        ConnectorTestResult(false, "GitHub HTTP ${resp.code} — token ya username check karein.", body.take(120))
                    } else {
                        val json = JSONObject(body)
                        val login = json.optString("login", cleanUser)
                        val repos = json.optInt("public_repos", 0)
                        DiagnosticsLogger.logInfo(DiagnosticCategory.SYSTEM, "GitHub Connected", "@$login · $repos repos")
                        ConnectorTestResult(true, "GitHub connected: @$login ($repos public repos)")
                    }
                }
            } catch (e: Exception) {
                ConnectorTestResult(false, "GitHub connection failed: ${e.localizedMessage ?: "Network error"}")
            }
        }

    /**
     * Fetches a skill definition directly from a GitHub URL (supports normal github.com/blob links
     * as well as raw.githubusercontent.com URLs and JSON or Markdown skill files).
     */
    suspend fun importSkillFromGitHubUrl(
        inputUrl: String,
        githubToken: String = ""
    ): Result<ImportedSkillDraft> = withContext(Dispatchers.IO) {
        val trimmed = inputUrl.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("GitHub Skill URL empty hai."))
        }
        val normalizedRawUrl = normalizeGitHubRawUrl(trimmed)
        return@withContext try {
            val builder = Request.Builder()
                .url(normalizedRawUrl)
                .header("User-Agent", "YasminAI-SkillImporter")
            if (githubToken.isNotBlank()) {
                builder.header("Authorization", "Bearer ${githubToken.trim()}")
            }
            client.newCall(builder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty().trim()
                if (!resp.isSuccessful || body.isEmpty()) {
                    return@withContext Result.failure(
                        IllegalStateException("GitHub fetch failed (HTTP ${resp.code}). URL check karein.")
                    )
                }

                // Parse JSON skill if formatted as JSON, otherwise parse Markdown/PlainText skill
                val draft = if (body.startsWith("{")) {
                    val json = runCatching { JSONObject(body) }.getOrNull()
                    if (json != null) {
                        ImportedSkillDraft(
                            title = json.optString("name", json.optString("title", deriveNameFromUrl(trimmed))),
                            triggerKeywords = json.optString("triggers", json.optString("keywords", "")),
                            instructions = json.optString("instructions", json.optString("prompt", body)).take(2000),
                            sourceUrl = trimmed
                        )
                    } else {
                        parseMarkdownSkill(trimmed, body)
                    }
                } else {
                    parseMarkdownSkill(trimmed, body)
                }
                DiagnosticsLogger.logInfo(DiagnosticCategory.SYSTEM, "GitHub Skill Imported", draft.title)
                Result.success(draft)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun triggerCustomWebhook(
        webhookUrl: String,
        eventName: String,
        payloadText: String
    ): ConnectorTestResult = withContext(Dispatchers.IO) {
        val url = webhookUrl.trim()
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) {
            return@withContext ConnectorTestResult(false, "Valid https:// Webhook URL enter karein.")
        }
        return@withContext try {
            val payload = JSONObject()
                .put("source", "YASMIN_AI")
                .put("event", eventName.ifBlank { "manual_trigger" })
                .put("message", payloadText)
                .put("timestamp", System.currentTimeMillis())
                .toString()
            val req = Request.Builder()
                .url(url)
                .post(payload.toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    ConnectorTestResult(true, "Webhook triggered successfully (HTTP ${resp.code})")
                } else {
                    ConnectorTestResult(false, "Webhook returned HTTP ${resp.code}")
                }
            }
        } catch (e: Exception) {
            ConnectorTestResult(false, "Webhook failed: ${e.localizedMessage ?: "Network error"}")
        }
    }

    private fun normalizeGitHubRawUrl(url: String): String {
        val clean = if (url.startsWith("http://", true) || url.startsWith("https://", true)) {
            url
        } else {
            "https://$url"
        }
        if (clean.contains("github.com/") && clean.contains("/blob/")) {
            return clean
                .replace("https://github.com/", "https://raw.githubusercontent.com/")
                .replace("http://github.com/", "https://raw.githubusercontent.com/")
                .replace("/blob/", "/")
        }
        return clean
    }

    private fun deriveNameFromUrl(url: String): String {
        val segment = url.substringAfterLast('/').substringBefore('?').substringBeforeLast('.')
        return segment.replace('-', ' ').replace('_', ' ')
            .replaceFirstChar { it.uppercaseChar() }
            .ifBlank { "GitHub Skill" }
    }

    private fun parseMarkdownSkill(url: String, text: String): ImportedSkillDraft {
        val lines = text.lines()
        val heading = lines.firstOrNull { it.trim().startsWith("#") }
            ?.trim()?.trimStart('#')?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: deriveNameFromUrl(url)
        val triggerLine = lines.firstOrNull {
            it.lowercase().startsWith("trigger:") || it.lowercase().startsWith("keywords:")
        }?.substringAfter(":")?.trim().orEmpty()
        return ImportedSkillDraft(
            title = heading.take(64),
            triggerKeywords = triggerLine.ifBlank { heading.lowercase() },
            instructions = text.take(2000),
            sourceUrl = url
        )
    }
}
