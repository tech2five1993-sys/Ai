package com.example.voice

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.util.Log
import com.example.core.DiagnosticCategory
import com.example.core.DiagnosticsLogger
import com.example.core.ProviderConnectionStatus
import com.example.core.ProviderHealth
import com.example.core.SecurityManager
import com.example.core.VoiceGender
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.math.sin

data class ElevenLabsVoicePreset(
    val id: String,
    val name: String,
    val style: String,
    val gender: VoiceGender = VoiceGender.FEMALE,
    val accent: String = "Multilingual",
    val previewUrl: String? = null
)

class ElevenLabsManager(
    private val context: Context,
    private val securityManager: SecurityManager
) {
    companion object {
        private const val TAG = "ElevenLabsManager"
        private const val BASE_URL = "https://api.elevenlabs.io/v1"
        val DEFAULT_VOICES = listOf(
            ElevenLabsVoicePreset("EXAVITQu4vr4xnSDxMaL", "Sarah", "Warm, expressive", VoiceGender.FEMALE, "Multilingual"),
            ElevenLabsVoicePreset("21m00Tcm4TlvDq8ikWAM", "Rachel", "Clear, conversational", VoiceGender.FEMALE, "Multilingual"),
            ElevenLabsVoicePreset("9BWtsMINqrJLrRacOk9x", "Aria", "Energetic, modern", VoiceGender.FEMALE, "Multilingual"),
            ElevenLabsVoicePreset("XB0fDUnXU5powFXDhCwa", "Charlotte", "Soft, gentle", VoiceGender.FEMALE, "Multilingual"),
            ElevenLabsVoicePreset("pFZP5JQG7iQjIQuC4Bku", "Lily", "Crisp storyteller", VoiceGender.FEMALE, "Multilingual"),
            ElevenLabsVoicePreset("pNInz6obpgDQGcFmaJgB", "Adam", "Deep, confident", VoiceGender.MALE, "Multilingual"),
            ElevenLabsVoicePreset("TxGEqnHWrfWFTfGW9XjX", "Josh", "Young, dynamic", VoiceGender.MALE, "Multilingual"),
            ElevenLabsVoicePreset("VR6AewLTigWG4xSOukaG", "Arnold", "Bold, resonant", VoiceGender.MALE, "Multilingual"),
            ElevenLabsVoicePreset("ErXwobaYiN019PkySvjV", "Antoni", "Smooth, warm", VoiceGender.MALE, "Multilingual"),
            ElevenLabsVoicePreset("onwK4e9ZLuTAKqWW03F9", "Daniel", "Calm, articulate", VoiceGender.MALE, "Multilingual")
        )
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .build()

    private val _availableVoices = MutableStateFlow<List<ElevenLabsVoicePreset>>(DEFAULT_VOICES)
    val availableVoices: StateFlow<List<ElevenLabsVoicePreset>> = _availableVoices.asStateFlow()

    private var mediaPlayer: MediaPlayer? = null
    private var lipSyncJob: Job? = null
    private var streamWorkerJob: Job? = null
    private val sentenceQueue = ConcurrentLinkedQueue<String>()
    @Volatile private var streamAcceptingMore = false

    fun stopPlayback() {
        streamAcceptingMore = false
        sentenceQueue.clear()
        streamWorkerJob?.cancel()
        streamWorkerJob = null
        lipSyncJob?.cancel()
        lipSyncJob = null
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
    }

    /**
     * Fetches ALL live voices (Male & Female) from GET https://api.elevenlabs.io/v1/voices
     * using the user's saved ElevenLabs API key.
     */
    suspend fun fetchVoices(): Result<List<ElevenLabsVoicePreset>> = withContext(Dispatchers.IO) {
        val apiKey = securityManager.elevenLabsKey.value.trim()
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Save your ElevenLabs API key in Settings -> Connections first."))
        }
        val req = Request.Builder()
            .url("$BASE_URL/voices")
            .addHeader("xi-api-key", apiKey)
            .get()
            .build()

        return@withContext try {
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val snippet = resp.body?.string().orEmpty().take(160)
                    return@withContext Result.failure(IllegalStateException("ElevenLabs HTTP ${resp.code}: $snippet"))
                }
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                val voicesArr = json.optJSONArray("voices") ?: return@withContext Result.success(DEFAULT_VOICES)
                val parsed = mutableListOf<ElevenLabsVoicePreset>()
                for (i in 0 until voicesArr.length()) {
                    val item = voicesArr.optJSONObject(i) ?: continue
                    val id = item.optString("voice_id").trim()
                    val name = item.optString("name").trim()
                    if (id.isEmpty() || name.isEmpty()) continue
                    val labels = item.optJSONObject("labels")
                    val genderStr = labels?.optString("gender", "")?.lowercase().orEmpty()
                    val gender = when {
                        genderStr.contains("female") -> VoiceGender.FEMALE
                        genderStr.contains("male") -> VoiceGender.MALE
                        else -> VoiceGender.FEMALE
                    }
                    val desc = labels?.optString("description", "")?.takeIf { it.isNotBlank() }
                        ?: labels?.optString("use_case", "")?.takeIf { it.isNotBlank() }
                        ?: item.optString("category", "Neural voice")
                    val accent = labels?.optString("accent", "")?.takeIf { it.isNotBlank() } ?: "Multilingual"
                    val previewUrl = item.optString("preview_url", "").takeIf { it.isNotBlank() }
                    parsed.add(
                        ElevenLabsVoicePreset(
                            id = id,
                            name = name,
                            style = desc.replaceFirstChar { it.uppercase() },
                            gender = gender,
                            accent = accent.replaceFirstChar { it.uppercase() },
                            previewUrl = previewUrl
                        )
                    )
                }
                if (parsed.isNotEmpty()) {
                    _availableVoices.value = parsed
                    DiagnosticsLogger.logSuccess(
                        DiagnosticCategory.TTS,
                        "ElevenLabs Voices Loaded",
                        "Fetched ${parsed.size} live voices (${parsed.count { it.gender == VoiceGender.FEMALE }} Female, ${parsed.count { it.gender == VoiceGender.MALE }} Male)"
                    )
                }
                Result.success(_availableVoices.value)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed fetching ElevenLabs voices", e)
            Result.failure(e)
        }
    }

    /**
     * Sentence-by-sentence streaming playback so ElevenLabs begins speaking sentence #1
     * immediately while Gemini/Groq continues streaming sentence #2.
     */
    fun beginStreamingPlayback(
        voiceId: String,
        speed: Float,
        volume: Float,
        scope: CoroutineScope,
        onLipSync: (Float) -> Unit,
        onFallbackText: (String) -> Unit,
        onAllComplete: () -> Unit
    ) {
        stopPlayback()
        streamAcceptingMore = true
        streamWorkerJob = scope.launch(Dispatchers.IO) {
            var playedAny = false
            try {
                while (isActive) {
                    val sentence = sentenceQueue.poll()
                    if (sentence != null) {
                        val ok = synthesizeAndPlayBlocking(
                            text = sentence,
                            voiceId = voiceId,
                            speed = speed,
                            volume = volume,
                            scope = scope,
                            onLipSync = onLipSync
                        )
                        if (ok) {
                            playedAny = true
                        } else {
                            withContext(Dispatchers.Main) { onFallbackText(sentence) }
                        }
                    } else if (!streamAcceptingMore) {
                        break
                    } else {
                        delay(45)
                    }
                }
            } finally {
                withContext(Dispatchers.Main) {
                    onLipSync(0f)
                    if (playedAny || !streamAcceptingMore) {
                        onAllComplete()
                    }
                }
            }
        }
    }

    fun enqueueSentence(sentence: String) {
        val clean = sentence.replace(Regex("[*#`_]"), "").trim()
        if (clean.isNotEmpty() && streamAcceptingMore) {
            sentenceQueue.offer(clean)
        }
    }

    fun finishStreamingPlayback() {
        streamAcceptingMore = false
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
        val apiKey = securityManager.elevenLabsKey.value.trim()
        if (apiKey.isBlank()) {
            return@withContext Result.failure(IllegalStateException("ElevenLabs API key not set"))
        }
        val cleanText = text.replace(Regex("[*#`_]"), "").take(1500).trim()
        if (cleanText.isBlank()) {
            withContext(Dispatchers.Main) { onComplete() }
            return@withContext Result.success(Unit)
        }
        val ok = synthesizeAndPlayBlocking(cleanText, voiceId, speed, volume, scope, onLipSync)
        if (ok) {
            withContext(Dispatchers.Main) { onComplete() }
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("ElevenLabs TTS playback failed"))
        }
    }

    private suspend fun synthesizeAndPlayBlocking(
        text: String,
        voiceId: String,
        speed: Float,
        volume: Float,
        scope: CoroutineScope,
        onLipSync: (Float) -> Unit
    ): Boolean {
        val apiKey = securityManager.elevenLabsKey.value.trim()
        if (apiKey.isBlank()) return false

        val payload = JSONObject().apply {
            put("text", text)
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
            .url("$BASE_URL/text-to-speech/$voiceId/stream?optimize_streaming_latency=3")
            .addHeader("xi-api-key", apiKey)
            .addHeader("Accept", "audio/mpeg")
            .addHeader("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        return try {
            val bytes = client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = resp.body?.string().orEmpty().take(160)
                    Log.w(TAG, "ElevenLabs HTTP ${resp.code}: $err")
                    return false
                }
                resp.body?.bytes() ?: return false
            }

            val tempFile = File(context.cacheDir, "yasmin_el_${System.nanoTime()}.mp3")
            tempFile.writeBytes(bytes)

            try {
                playMp3Blocking(tempFile, volume, scope, onLipSync)
            } finally {
                runCatching { tempFile.delete() }
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "ElevenLabs TTS failed", e)
            false
        }
    }

    private suspend fun playMp3Blocking(
        file: File,
        volume: Float,
        scope: CoroutineScope,
        onLipSync: (Float) -> Unit
    ) = suspendCancellableCoroutine<Unit> { cont ->
        scope.launch(Dispatchers.Main) {
            try {
                lipSyncJob?.cancel()
                runCatching {
                    mediaPlayer?.stop()
                    mediaPlayer?.release()
                }
                val player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .build()
                    )
                    setDataSource(file.absolutePath)
                    setVolume(volume.coerceIn(0.1f, 1f), volume.coerceIn(0.1f, 1f))
                    setOnCompletionListener {
                        lipSyncJob?.cancel()
                        onLipSync(0f)
                        if (cont.isActive) cont.resume(Unit)
                    }
                    setOnErrorListener { _, _, _ ->
                        lipSyncJob?.cancel()
                        onLipSync(0f)
                        if (cont.isActive) cont.resume(Unit)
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
                        delay(55)
                    }
                    onLipSync(0f)
                }
                cont.invokeOnCancellation {
                    lipSyncJob?.cancel()
                    runCatching {
                        player.stop()
                        player.release()
                    }
                }
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(Unit)
            }
        }
    }

    suspend fun testConnection(): ProviderHealth = withContext(Dispatchers.IO) {
        val apiKey = securityManager.elevenLabsKey.value.trim()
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
