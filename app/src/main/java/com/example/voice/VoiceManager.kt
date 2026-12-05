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
import kotlin.math.sin

data class VoiceUiSnapshot(
    val isListening: Boolean = false,
    val isSpeaking: Boolean = false,
    val isWakeWordWaiting: Boolean = false,
    val audioLevel: Float = 0f,
    val partialTranscript: String = "",
    val lastFinalTranscript: String = "",
    val activeVoiceEngine: String = "Android TTS",
    val statusText: String = "Tap the orb to speak",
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
                                activeVoiceEngine = "Android TTS",
                                statusText = "Speaking..."
                            )
                            avatarManager.setState(AvatarState.SPEAKING, "Speaking")
                            startSimulatedTtsLipSync()
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        mainHandler.post { handleSpeechFinished() }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        mainHandler.post { handleSpeechFinished() }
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
                val amp = ((sin(phase * 13.0) * 0.35 + sin(phase * 21.0) * 0.2 + 0.5).coerceIn(0.08, 0.92)).toFloat()
                _state.value = _state.value.copy(audioLevel = amp)
                avatarManager.updateLipSync(amp)
                phase += 0.06
                delay(60)
            }
            avatarManager.updateLipSync(0f)
        }
    }

    private fun handleSpeechFinished() {
        androidTtsLipJob?.cancel()
        _state.value = _state.value.copy(
            isSpeaking = false,
            audioLevel = 0f,
            statusText = if (activeSettings.continuousVoiceMode) "Listening again..." else "Tap the orb to speak"
        )
        avatarManager.updateLipSync(0f)
        avatarManager.setState(AvatarState.IDLE, "Standing by")

        if (activeSettings.continuousVoiceMode && onFinalUtteranceCallback != null) {
            mainHandler.postDelayed({
                if (!_state.value.isListening && !_state.value.isSpeaking) {
                    startListening(activeSettings, wakeWordOnly = false, onResult = onFinalUtteranceCallback!!)
                }
            }, 450)
        }
    }

    fun startListening(
        settings: YasminSettings,
        wakeWordOnly: Boolean = false,
        onResult: (String) -> Unit
    ) {
        activeSettings = settings
        onFinalUtteranceCallback = onResult

        // Barge-in interruption: stop any active speech output immediately.
        stopSpeaking()

        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _state.value = _state.value.copy(
                    isListening = false,
                    lastError = "Android Speech Recognition service is not available on this device.",
                    statusText = "Speech recognition unavailable"
                )
                avatarManager.setState(AvatarState.ERROR, "Mic service unavailable")
                return@post
            }

            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _state.value = _state.value.copy(
                            isListening = true,
                            isWakeWordWaiting = wakeWordOnly,
                            partialTranscript = "",
                            lastError = null,
                            statusText = if (wakeWordOnly) "Waiting for wake word \"${settings.wakeWord}\"..." else "Listening (${settings.language.label})..."
                        )
                        avatarManager.setState(AvatarState.LISTENING, "Listening...")
                    }

                    override fun onBeginningOfSpeech() {
                        _state.value = _state.value.copy(statusText = "Hearing your voice...")
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _state.value = _state.value.copy(audioLevel = normalized)
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _state.value = _state.value.copy(
                            isListening = false,
                            audioLevel = 0f,
                            statusText = "Processing speech..."
                        )
                        avatarManager.setState(AvatarState.PROCESSING, "Processing...")
                    }

                    override fun onError(error: Int) {
                        val msg = mapSpeechError(error)
                        _state.value = _state.value.copy(
                            isListening = false,
                            audioLevel = 0f,
                            lastError = if (wakeWordOnly && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) null else msg,
                            statusText = if (wakeWordOnly) "Listening for \"${settings.wakeWord}\"..." else msg
                        )
                        avatarManager.setState(
                            if (wakeWordOnly) AvatarState.IDLE else AvatarState.CONFUSED,
                            if (wakeWordOnly) "Waiting" else "Didn't catch that"
                        )
                        if (wakeWordOnly && _state.value.isWakeWordWaiting) {
                            mainHandler.postDelayed({
                                if (_state.value.isWakeWordWaiting) {
                                    startListening(settings, wakeWordOnly = true, onResult = onResult)
                                }
                            }, 700)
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
                                    // Prompt full command immediately after wake word
                                    startListening(settings, wakeWordOnly = false, onResult = onResult)
                                }
                            } else if (_state.value.isWakeWordWaiting) {
                                mainHandler.postDelayed({
                                    if (_state.value.isWakeWordWaiting) {
                                        startListening(settings, wakeWordOnly = true, onResult = onResult)
                                    }
                                }, 500)
                            }
                            return
                        }

                        _state.value = _state.value.copy(
                            lastFinalTranscript = spoken,
                            statusText = "Heard: $spoken"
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
            }
            runCatching { speechRecognizer?.startListening(intent) }
                .onFailure { e ->
                    Log.e(TAG, "Failed to start SpeechRecognizer", e)
                    _state.value = _state.value.copy(
                        isListening = false,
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
                audioLevel = 0f,
                statusText = "Tap the orb to speak"
            )
            runCatching {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            }
            avatarManager.setState(AvatarState.IDLE, "Standing by")
        }
    }

    fun speak(text: String, settings: YasminSettings) {
        activeSettings = settings
        val cleanText = text
            .replace(Regex("```[\\s\\S]*?```"), "Code block omitted.")
            .replace(Regex("[*#_`~>]"), "")
            .trim()
        if (cleanText.isBlank()) return

        stopSpeaking()

        if (settings.elevenLabsEnabled) {
            scope.launch {
                _state.value = _state.value.copy(
                    isSpeaking = true,
                    activeVoiceEngine = "ElevenLabs (${settings.elevenLabsVoiceName})",
                    statusText = "Synthesizing ElevenLabs voice..."
                )
                avatarManager.setState(AvatarState.SPEAKING, "Speaking (ElevenLabs)")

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
                    speakWithAndroidTts(cleanText, settings)
                }
            }
        } else {
            speakWithAndroidTts(cleanText, settings)
        }
    }

    private fun speakWithAndroidTts(text: String, settings: YasminSettings) {
        if (!ttsReady || tts == null) {
            _state.value = _state.value.copy(
                isSpeaking = false,
                lastError = "Android Text-to-Speech engine is still initializing."
            )
            avatarManager.setState(AvatarState.IDLE, "Standing by")
            return
        }
        val locale = when (settings.language) {
            YasminLanguage.HINDI -> Locale("hi", "IN")
            YasminLanguage.ENGLISH -> Locale.US
            YasminLanguage.HINGLISH, YasminLanguage.AUTO -> Locale("en", "IN")
        }
        tts?.language = locale
        tts?.setSpeechRate(settings.speechSpeed.coerceIn(0.6f, 1.8f))
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, settings.voiceVolume.coerceIn(0.1f, 1.0f))
        }
        tts?.speak(text.take(1800), TextToSpeech.QUEUE_FLUSH, params, UUID.randomUUID().toString())
    }

    fun stopSpeaking() {
        androidTtsLipJob?.cancel()
        elevenLabsManager.stopPlayback()
        runCatching { tts?.stop() }
        _state.value = _state.value.copy(
            isSpeaking = false,
            audioLevel = 0f
        )
        avatarManager.updateLipSync(0f)
        if (!_state.value.isListening) {
            avatarManager.setState(AvatarState.IDLE, "Standing by")
        }
    }

    fun shutdown() {
        stopListening()
        stopSpeaking()
        runCatching { speechRecognizer?.destroy() }
        runCatching { tts?.shutdown() }
    }

    private fun mapSpeechError(code: Int): String = when (code) {
        SpeechRecognizer.ERROR_AUDIO -> "Audio recording error"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Microphone permission required"
        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Network error during speech recognition"
        SpeechRecognizer.ERROR_NO_MATCH -> "No speech matched — try speaking closer to the mic"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer busy"
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected"
        else -> "Speech recognition error ($code)"
    }
}
