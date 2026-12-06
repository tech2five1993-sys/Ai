package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import com.example.avatar.AvatarManager
import com.example.core.AvatarState
import com.example.core.VoicePreset
import com.example.core.YasminLanguage
import com.example.core.YasminSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.sin

data class VoiceUiSnapshot(
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val isWakeWordWaiting: Boolean = false,
    val isLiveSessionActive: Boolean = false,
    val audioLevel: Float = 0f,
    val partialTranscript: String = "",
    val lastFinalTranscript: String = "",
    val activeVoiceEngine: String = "Gemini Fast Voice",
    val statusText: String = "Tap the mic to talk live",
    val lastError: String? = null
)

class VoiceManager(
    private val context: Context,
    private val elevenLabsManager: ElevenLabsManager,
    private val avatarManager: AvatarManager
) {
    companion object {
        private const val TAG = "VoiceManager"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(VoiceUiSnapshot())
    val state: StateFlow<VoiceUiSnapshot> = _state.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var androidTtsLipJob: Job? = null
    private var onFinalUtteranceCallback: ((String) -> Unit)? = null
    private var activeSettings: YasminSettings = YasminSettings()

    // Streaming sentence TTS tracking for instant zero-wait voice replies
    private val queuedUtterances = AtomicInteger(0)
    @Volatile private var streamingSpeechInProgress = false
    @Volatile private var hasQueuedFirstChunk = false

    init {
        initAndroidTts()
    }

    private fun initAndroidTts() {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        mainHandler.post {
                            _state.value = _state.value.copy(
                                isSpeaking = true,
                                activeVoiceEngine = "${activeSettings.selectedVoice.displayName} (${activeSettings.selectedVoice.trait})",
                                statusText = "Speaking..."
                            )
                            avatarManager.setState(AvatarState.SPEAKING, "Speaking")
                            startSimulatedTtsLipSync()
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        val remaining = queuedUtterances.decrementAndGet().coerceAtLeast(0)
                        if (remaining == 0 && !streamingSpeechInProgress) {
                            mainHandler.post { handleSpeechFinished() }
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        val remaining = queuedUtterances.decrementAndGet().coerceAtLeast(0)
                        if (remaining == 0 && !streamingSpeechInProgress) {
                            mainHandler.post { handleSpeechFinished() }
                        }
                    }
                })
            } else {
                Log.e(TAG, "Android TextToSpeech initialization failed: $status")
            }
        }
    }

    private fun startSimulatedTtsLipSync() {
        androidTtsLipJob?.cancel()
        androidTtsLipJob = scope.launch {
            var phase = 0.0
            while (isActive && _state.value.isSpeaking) {
                val amp = ((sin(phase * 14.5) * 0.36 + sin(phase * 23.0) * 0.24 + 0.48).coerceIn(0.10, 0.96)).toFloat()
                _state.value = _state.value.copy(audioLevel = amp)
                avatarManager.updateLipSync(amp)
                phase += 0.055
                delay(50)
            }
            avatarManager.updateLipSync(0f)
        }
    }

    private fun handleSpeechFinished() {
        androidTtsLipJob?.cancel()
        val keepListening = _state.value.isLiveSessionActive && activeSettings.continuousVoiceMode
        _state.value = _state.value.copy(
            isSpeaking = false,
            audioLevel = 0f,
            statusText = if (keepListening) "Listening..." else "Tap the mic to talk live"
        )
        avatarManager.updateLipSync(0f)
        avatarManager.setState(AvatarState.IDLE, "Standing by")

        if (keepListening && onFinalUtteranceCallback != null) {
            mainHandler.postDelayed({
                if (_state.value.isLiveSessionActive && !_state.value.isListening && !_state.value.isSpeaking) {
                    startListening(
                        settings = activeSettings,
                        wakeWordOnly = false,
                        liveSession = true,
                        onResult = onFinalUtteranceCallback!!
                    )
                }
            }, 260)
        }
    }

    fun startListening(
        settings: YasminSettings,
        wakeWordOnly: Boolean = false,
        liveSession: Boolean = true,
        onResult: (String) -> Unit
    ) {
        activeSettings = settings
        onFinalUtteranceCallback = onResult

        // Instant barge-in: stop speaking immediately when user starts talking
        stopSpeaking(preserveLiveSession = liveSession)

        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _state.value = _state.value.copy(
                    isListening = false,
                    isLiveSessionActive = false,
                    lastError = "Speech recognition service is not available on this device.",
                    statusText = "Speech recognition unavailable"
                )
                avatarManager.setState(AvatarState.ERROR, "Mic unavailable")
                return@post
            }

            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _state.value = _state.value.copy(
                            isListening = true,
                            isWakeWordWaiting = wakeWordOnly,
                            isLiveSessionActive = liveSession,
                            partialTranscript = "",
                            lastError = null,
                            statusText = if (wakeWordOnly) "Waiting for \"${settings.wakeWord}\"..." else "Listening..."
                        )
                        avatarManager.setState(AvatarState.LISTENING, "Listening...")
                    }

                    override fun onBeginningOfSpeech() {
                        _state.value = _state.value.copy(statusText = "Listening...")
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 11f).coerceIn(0f, 1f)
                        _state.value = _state.value.copy(audioLevel = normalized)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _state.value = _state.value.copy(
                            isListening = false,
                            audioLevel = 0f,
                            statusText = "Thinking..."
                        )
                        avatarManager.setState(AvatarState.THINKING, "Thinking...")
                    }

                    override fun onError(error: Int) {
                        val msg = mapSpeechError(error)
                        val isSilentTimeout = error == SpeechRecognizer.ERROR_NO_MATCH ||
                            error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                        _state.value = _state.value.copy(
                            isListening = false,
                            audioLevel = 0f,
                            lastError = if (isSilentTimeout && (wakeWordOnly || _state.value.isLiveSessionActive)) null else msg,
                            statusText = if (wakeWordOnly) "Waiting for \"${settings.wakeWord}\"..."
                            else if (_state.value.isLiveSessionActive && isSilentTimeout) "Listening..."
                            else msg
                        )
                        avatarManager.setState(
                            if (wakeWordOnly || _state.value.isLiveSessionActive) AvatarState.IDLE else AvatarState.CONFUSED,
                            if (wakeWordOnly) "Waiting" else "Ready"
                        )
                        if (wakeWordOnly && _state.value.isWakeWordWaiting) {
                            mainHandler.postDelayed({
                                if (_state.value.isWakeWordWaiting) {
                                    startListening(settings, wakeWordOnly = true, liveSession = false, onResult = onResult)
                                }
                            }, 650)
                        } else if (_state.value.isLiveSessionActive && settings.continuousVoiceMode && isSilentTimeout) {
                            mainHandler.postDelayed({
                                if (_state.value.isLiveSessionActive && !_state.value.isListening && !_state.value.isSpeaking) {
                                    startListening(settings, wakeWordOnly = false, liveSession = true, onResult = onResult)
                                }
                            }, 500)
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val spoken = matches?.firstOrNull()?.trim().orEmpty()
                        _state.value = _state.value.copy(
                            isListening = false,
                            audioLevel = 0f,
                            partialTranscript = ""
                        )

                        if (spoken.isEmpty()) {
                            avatarManager.setState(AvatarState.IDLE, "Standing by")
                            return
                        }

                        if (wakeWordOnly) {
                            val wake = settings.wakeWord.trim().lowercase()
                            if (spoken.lowercase().contains(wake)) {
                                val stripped = spoken.replace(Regex("(?i)\\b${Regex.escape(wake)}\\b"), "").trim()
                                _state.value = _state.value.copy(
                                    isWakeWordWaiting = false,
                                    lastFinalTranscript = spoken,
                                    statusText = "Wake word detected!"
                                )
                                if (stripped.isNotEmpty()) {
                                    onResult(stripped)
                                } else {
                                    startListening(settings, wakeWordOnly = false, liveSession = true, onResult = onResult)
                                }
                            } else if (_state.value.isWakeWordWaiting) {
                                mainHandler.postDelayed({
                                    if (_state.value.isWakeWordWaiting) {
                                        startListening(settings, wakeWordOnly = true, liveSession = false, onResult = onResult)
                                    }
                                }, 450)
                            }
                            return
                        }

                        _state.value = _state.value.copy(
                            lastFinalTranscript = spoken,
                            statusText = "Thinking..."
                        )
                        onResult(spoken)
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            .orEmpty()
                        if (partial.isNotBlank()) {
                            _state.value = _state.value.copy(partialTranscript = partial)
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, settings.language.speechLocale)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                // Snappier end-of-speech silence detection so responses trigger immediately
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 950L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 750L)
            }
            runCatching { speechRecognizer?.startListening(intent) }
                .onFailure { e ->
                    Log.e(TAG, "Failed to start SpeechRecognizer", e)
                    _state.value = _state.value.copy(
                        isListening = false,
                        isLiveSessionActive = false,
                        lastError = e.localizedMessage ?: "Failed to start microphone"
                    )
                }
        }
    }

    fun stopListening() {
        mainHandler.post {
            _state.value = _state.value.copy(
                isListening = false,
                isWakeWordWaiting = false,
                isLiveSessionActive = false,
                audioLevel = 0f,
                statusText = "Tap the mic to talk live"
            )
            runCatching {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            }
            avatarManager.setState(AvatarState.IDLE, "Standing by")
        }
    }

    /**
     * Begins an ultra-low-latency streaming speech session so sentences are spoken out loud
     * as soon as the first clause arrives from Gemini.
     */
    fun beginStreamingSpeech(settings: YasminSettings) {
        activeSettings = settings
        stopSpeaking(preserveLiveSession = _state.value.isLiveSessionActive)
        streamingSpeechInProgress = true
        hasQueuedFirstChunk = false
        queuedUtterances.set(0)
        configureTtsForPreset(settings.selectedVoice, settings)
    }

    fun enqueueStreamingSentence(rawSentence: String) {
        val clean = sanitizeForSpeech(rawSentence)
        if (clean.isBlank() || !ttsReady || tts == null) return
        val mode = if (!hasQueuedFirstChunk) {
            hasQueuedFirstChunk = true
            TextToSpeech.QUEUE_FLUSH
        } else {
            TextToSpeech.QUEUE_ADD
        }
        queuedUtterances.incrementAndGet()
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, activeSettings.voiceVolume.coerceIn(0.1f, 1.0f))
        }
        tts?.speak(clean.take(600), mode, params, UUID.randomUUID().toString())
    }

    fun finishStreamingSpeech() {
        streamingSpeechInProgress = false
        if (queuedUtterances.get() <= 0 && !_state.value.isSpeaking) {
            mainHandler.post { handleSpeechFinished() }
        }
    }

    fun previewVoicePreset(preset: VoicePreset, settings: YasminSettings) {
        activeSettings = settings.copy(selectedVoice = preset)
        stopSpeaking(preserveLiveSession = false)
        val sample = when (settings.language) {
            YasminLanguage.HINDI -> "नमस्ते ${settings.userName}! मैं ${settings.assistantName} हूँ, ${preset.displayName} आवाज़ में बोल रही हूँ।"
            YasminLanguage.ENGLISH -> "Hi ${settings.userName}! I'm ${settings.assistantName} speaking with the ${preset.displayName} voice."
            else -> "Hello ${settings.userName}! Main ${settings.assistantName} hoon, ${preset.displayName} voice mein aapse baat kar rahi hoon."
        }
        speakWithAndroidTts(sample, activeSettings, preset)
    }

    fun speak(text: String, settings: YasminSettings) {
        activeSettings = settings
        val cleanText = sanitizeForSpeech(text)
        if (cleanText.isBlank()) return

        stopSpeaking(preserveLiveSession = _state.value.isLiveSessionActive)

        if (settings.elevenLabsEnabled) {
            scope.launch {
                _state.value = _state.value.copy(
                    isSpeaking = true,
                    activeVoiceEngine = "ElevenLabs (${settings.elevenLabsVoiceName})",
                    statusText = "Speaking..."
                )
                avatarManager.setState(AvatarState.SPEAKING, "Speaking")

                val result = elevenLabsManager.speak(
                    text = cleanText,
                    voiceId = settings.elevenLabsVoiceId,
                    speed = settings.speechSpeed,
                    volume = settings.voiceVolume,
                    scope = scope,
                    onLipSync = { level ->
                        _state.value = _state.value.copy(audioLevel = level)
                        avatarManager.updateLipSync(level)
                    },
                    onComplete = { handleSpeechFinished() }
                )

                if (result.isFailure) {
                    Log.w(TAG, "ElevenLabs failed; falling back to Android TTS", result.exceptionOrNull())
                    speakWithAndroidTts(cleanText, settings, settings.selectedVoice)
                }
            }
        } else {
            speakWithAndroidTts(cleanText, settings, settings.selectedVoice)
        }
    }

    private fun configureTtsForPreset(preset: VoicePreset, settings: YasminSettings) {
        val engine = tts ?: return
        if (!ttsReady) return
        val locale = when (settings.language) {
            YasminLanguage.HINDI -> Locale("hi", "IN")
            YasminLanguage.ENGLISH -> Locale.US
            YasminLanguage.HINGLISH, YasminLanguage.AUTO -> Locale("en", "IN")
        }
        engine.language = locale
        engine.setPitch(preset.pitchMultiplier.coerceIn(0.75f, 1.35f))
        val effectiveRate = (settings.speechSpeed * preset.rateMultiplier).coerceIn(0.65f, 1.85f)
        engine.setSpeechRate(effectiveRate)
    }

    private fun speakWithAndroidTts(text: String, settings: YasminSettings, preset: VoicePreset) {
        if (!ttsReady || tts == null) {
            _state.value = _state.value.copy(
                isSpeaking = false,
                lastError = "Android Text-to-Speech engine is still initializing."
            )
            avatarManager.setState(AvatarState.IDLE, "Standing by")
            return
        }
        configureTtsForPreset(preset, settings)
        streamingSpeechInProgress = false
        queuedUtterances.set(1)
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, settings.voiceVolume.coerceIn(0.1f, 1.0f))
        }
        tts?.speak(text.take(1800), TextToSpeech.QUEUE_FLUSH, params, UUID.randomUUID().toString())
    }

    private fun sanitizeForSpeech(text: String): String = text
        .replace(Regex("```[\\s\\S]*?```"), "Code block ready.")
        .replace(Regex("[*#_`~>•]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun stopSpeaking(preserveLiveSession: Boolean = false) {
        streamingSpeechInProgress = false
        queuedUtterances.set(0)
        androidTtsLipJob?.cancel()
        elevenLabsManager.stopPlayback()
        runCatching { tts?.stop() }
        _state.value = _state.value.copy(
            isSpeaking = false,
            isLiveSessionActive = if (preserveLiveSession) _state.value.isLiveSessionActive else false,
            audioLevel = 0f
        )
        avatarManager.updateLipSync(0f)
        if (!_state.value.isListening) {
            avatarManager.setState(AvatarState.IDLE, "Standing by")
        }
    }

    fun shutdown() {
        stopListening()
        stopSpeaking(preserveLiveSession = false)
        runCatching { speechRecognizer?.destroy() }
        runCatching { tts?.shutdown() }
    }

    private fun mapSpeechError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition"
        SpeechRecognizer.ERROR_NO_MATCH -> "No speech matched — try speaking closer"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer busy"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
        else -> "Speech recognition error ($code)"
    }
}
