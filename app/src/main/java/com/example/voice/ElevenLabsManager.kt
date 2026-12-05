package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import com.example.core.ProviderConnectionStatus
import com.example.core.ProviderHealth
import com.example.core.SecurityManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.math.sin

data class ElevenLabsVoicePreset(
    val id: String,
    val name: String,
    val style: String
)

class ElevenLabsManager(
    private val context: Context,
    private val securityManager: SecurityManager
) {
    companion object {
        private const val TAG = "ElevenLabsManager"
        private const val BASE_URL = "https://api.elevenlabs.io/v1"
        val VOICE_PRESETS = listOf(
            ElevenLabsVoicePreset("EXAVITQu4vr4xnSDxMaL", "Sarah (Natural Female)", "Warm, expressive"),
            ElevenLabsVoicePreset("21m00Tcm4TlvDq8ikWAM", "Rachel (Calm Female)", "Clear, conversational"),
            ElevenLabsVoicePreset("9BWtsMINqrJLrRacOk9x", "Aria (Dynamic Female)", "Energetic, modern"),
            ElevenLabsVoicePreset("XB0fDUnXU5powFXDhCwa", "Charlotte (Soft Female)", "Gentle companion"),
            ElevenLabsVoicePreset("pFZP5JQG7iQjIQuC4Bku", "Lily (Crisp Female)", "Storyteller clarity")
        )
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .build()

    private var mediaPlayer: MediaPlayer? = null
    private var lipSyncJob: Job? = null

    fun stopPlayback() {
        lipSyncJob?.cancel()
        lipSyncJob = null
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    suspend fun speak(
        text: String,
        voiceId: String,
        speed: Float,
        volume: Float,
        scope: CoroutineScope,
        onLipSync: (Float) -> Unit,
        onComplete: () -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val apiKey = securityManager.elevenLabsKey.value
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("ElevenLabs API key not set"))
        }

        val cleanText = text.replace(Regex("[*#`_]"), "").take(1500)
        if (cleanText.isBlank()) {
            withContext(Dispatchers.Main) { onComplete() }
            return@withContext Result.success(Unit)
        }

        val payload = JSONObject().apply {
            put("text", cleanText)
            put("model_id", "eleven_multilingual_v2")
            put(
                "voice_settings",
                JSONObject().apply {
                    put("stability", 0.5)
                    put("similarity_boost", 0.78)
                    put("speed", speed.coerceIn(0.7f, 1.2f).toDouble())
                }
            )
        }

        val request = Request.Builder()
            .url("$BASE_URL/text-to-speech/$voiceId/stream")
            .addHeader("xi-api-key", apiKey)
            .addHeader("Accept", "audio/mpeg")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return@withContext try {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty().take(200)
                    return@withContext Result.failure(IllegalStateException("ElevenLabs HTTP ${resp.code}: $err"))
                }
                val bytes = resp.body?.bytes()
                    ?: return@withContext Result.failure(IllegalStateException("Empty ElevenLabs audio stream"))

                val tempFile = File(context.cacheDir, "yasmin_elevenlabs_tts.mp3")
                tempFile.writeBytes(bytes)

                withContext(Dispatchers.Main) {
                    stopPlayback()
                    val player = MediaPlayer().apply {
                        setAudioAttributes(
                            AudioAttributes.Builder()
                                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                                .build()
                        )
                        setDataSource(tempFile.absolutePath)
                        setVolume(volume.coerceIn(0.1f, 1f), volume.coerceIn(0.1f, 1f))
                        setOnCompletionListener {
                            lipSyncJob?.cancel()
                            onLipSync(0f)
                            onComplete()
                        }
                        setOnErrorListener { _, _, _ ->
                            lipSyncJob?.cancel()
                            onLipSync(0f)
                            onComplete()
                            true
                        }
                        prepare()
                        start()
                    }
                    mediaPlayer = player
                    lipSyncJob = scope.launch {
                        var t = 0.0
                        while (isActive && mediaPlayer?.isPlaying == true) {
                            val amp = ((sin(t * 14.0) * 0.35 + sin(t * 23.0) * 0.25 + 0.55)
                                .coerceIn(0.1, 0.95)).toFloat()
                            onLipSync(amp)
                            t += 0.06
                            delay(60)
                        }
                        onLipSync(0f)
                    }
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Log.e(TAG, "ElevenLabs TTS failed", e)
            Result.failure(e)
        }
    }

    suspend fun testConnection(): ProviderHealth = withContext(Dispatchers.IO) {
        val apiKey = securityManager.elevenLabsKey.value
        if (apiKey.isBlank()) {
            return@withContext ProviderHealth(
                status = ProviderConnectionStatus.DISCONNECTED,
                detail = "No ElevenLabs API key saved (using Android TTS fallback)"
            )
        }
        val req = Request.Builder()
            .url("$BASE_URL/user")
            .addHeader("xi-api-key", apiKey)
            .get()
            .build()
        return@withContext try {
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    ProviderHealth(
                        status = ProviderConnectionStatus.READY,
                        detail = "ElevenLabs voice API verified"
                    )
                } else {
                    ProviderHealth(
                        status = ProviderConnectionStatus.ERROR,
                        detail = "Validation failed (HTTP ${resp.code})"
                    )
                }
            }
        } catch (e: Exception) {
            ProviderHealth(
                status = ProviderConnectionStatus.ERROR,
                detail = e.localizedMessage ?: "ElevenLabs connection failed"
            )
        }
    }
}
