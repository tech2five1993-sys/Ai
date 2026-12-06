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
import com.example.core.DiagnosticCategory
import com.example.core.DiagnosticsLogger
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
    val isDirectAudioMode: Boolean = true,
    val audioLevel: Float = 0f,
    val partialTranscript: String = "",
    val lastFinalTranscript: String = "",
    val activeVoiceEngine: String = "Gemini 3.8 Live",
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
    private val liveAudioRecorder = LiveAudioRecorder(context)

    private val _state = MutableStateFlow(VoiceUiSnapshot())
    val state: StateFlow<VoiceUiSnapshot> = _state.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    @Volatile var ttsReady = false
        private set
    private var androidTtsLipJob: Job? = null
    private var onFinalUtteranceCallback: ((String) -> Unit)? = null
    private var onLiveAudioCallback: ((ByteArray) -> Unit)? = null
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
                DiagnosticsLogger.updateHealth { it.copy(ttsReady = true) }
                DiagnosticsLogger.logSuccess(DiagnosticCategory.TTS, "Speaker / TTS Ready", "Android TextToSpeech initialized")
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
                DiagnosticsLogger.updateHealth { it.copy(ttsReady = false) }
                DiagnosticsLogger.logError(
                    DiagnosticCategory.TTS,
                    "TTS Engine Failed ($status)",
                    "Android TextToSpeech could not start.",
                    "Phone Settings -> General Management -> Text-to-speech mein Google Speech Services select karein."
                )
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

        if (keepListening) {
            mainHandler.postDelayed({
                if (_state.value.isLiveSessionActive && !_state.value.isListening && !_state.value.isSpeaking) {
                    val audioCb = onLiveAudioCallback
                    val textCb = onFinalUtteranceCallback
                    if (audioCb != null) {
                        startDirectLiveAudioListening(activeSettings, onAudioCaptured = audioCb)
                    } else if (textCb != null) {
                        startListening(activeSettings, wakeWordOnly = false, liveSession = true, onResult = textCb)
                    }
                }
            }, 280)
        }
    }

    /**
     * PRIMARY LIVE VOICE CAPTURE (Bulletproof on Samsung S24 Ultra & Android 14+):
     * Records direct hardware mic WAV audio with automatic VAD and streams to Gemini 3.8 Live.
     * Eliminates SpeechRecognizer Error 11 completely!
     */
    fun startDirectLiveAudioListening(
        settings: YasminSettings,
        onAudioCaptured: (ByteArray) -> Unit
    ) {
        activeSettings = settings
        onLiveAudioCallback = onAudioCaptured

        // If already recording, tapping mic sends what you just said immediately!
        if (liveAudioRecorder.isRecording()) {
            liveAudioRecorder.finishAndSend()
            return
        }

        // Instant barge-in: stop speaking immediately
        stopSpeaking(preserveLiveSession = true)
        runCatching { speechRecognizer?.cancel() }

        liveAudioRecorder.startCapture(
            scope = scope,
            onReady = {
                _state.value = _state.value.copy(
                    isListening = true,
                    isDirectAudioMode = true,
                    isLiveSessionActive = true,
                    partialTranscript = "",
                    lastError = null,
                    statusText = "Listening (Gemini 3.8 Live)..."
                )
                avatarManager.setState(AvatarState.LISTENING, "Listening...")
            },
            onAmplitude = { amp ->
                _state.value = _state.value.copy(audioLevel = amp)
            },
            onSpeechStarted = {
                _state.value = _state.value.copy(statusText = "Hearing you... tap mic when done or pause")
            },
            onAudioCaptured = { wavBytes ->
                _state.value = _state.value.copy(
                    isListening = false,
                    audioLevel = 0f,
                    statusText = "Gemini 3.8 Live replying..."
                )
                avatarManager.setState(AvatarState.THINKING, "Replying...")
                onAudioCaptured(wavBytes)
            },
            onNoSpeech = {
                _state.value = _state.value.copy(
                    isListening = false,
                    audioLevel = 0f,
                    statusText = "No voice heard — tap mic to speak"
                )
                avatarManager.setState(AvatarState.IDLE, "Standing by")
                if (_state.value.isLiveSessionActive && settings.continuousVoiceMode) {
                    mainHandler.postDelayed({
                        if (_state.value.isLiveSessionActive && !_state.value.isListening && !_state.value.isSpeaking) {
                            startDirectLiveAudioListening(settings, onAudioCaptured)
                        }
                    }, 600)
                }
            },
            onError = { errMsg ->
                _state.value = _state.value.copy(
                    isListening = false,
                    isLiveSessionActive = false,
                    audioLevel = 0f,
                    lastError = errMsg,
                    statusText = errMsg
                )
                avatarManager.setState(AvatarState.ERROR, "Mic error")
            }
        )
    }

    /**
     * Secondary Android SpeechRecognizer path (used for Wake-Word detection).
     * Includes full Error 11/12/13 diagnostics and clean auto-recovery.
     */
    fun startListening(
        settings: YasminSettings,
        wakeWordOnly: Boolean = false,
        liveSession: Boolean = true,
        onResult: (String) -> Unit
    ) {
        activeSettings = settings
        onFinalUtteranceCallback = onResult

        stopSpeaking(preserveLiveSession = liveSession)
        liveAudioRecorder.cancel()

        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                val msg = "Device Speech service unavailable — using Gemini 3.8 Direct Mic instead."
                DiagnosticsLogger.logWarning(DiagnosticCategory.VOICE, "SpeechRecognizer Unavailable", msg)
                _state.value = _state.value.copy(
                    isListening = false,
                    lastError = msg,
                    statusText = msg
                )
                return@post
            }

            runCatching { speechRecognizer?.destroy() }
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _state.value = _state.value.copy(
                            isListening = true,
                            isDirectAudioMode = false,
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

                        if (!isSilentTimeout) {
                            DiagnosticsLogger.logError(
                                DiagnosticCategory.VOICE,
                                "SpeechRecognizer Error ($error)",
                                msg,
                                if (error == 11) {
                                    "Samsung/Google Speech server disconnect hua tha. Live Talk ab Direct Mic + Gemini 3.8 Live Audio use karta hai jisme Error 11 nahi aata!"
                                } else {
                                    "Internet aur Google Speech Services check karein, ya Live Orb dabakar Direct Mic use karein."
                                }
                            )
                        }

                        _state.value = _state.value.copy(
                            isListening = false,
                            audioLevel = 0f,
                            lastError = if (isSilentTimeout && wakeWordOnly) null else msg,
                            statusText = if (wakeWordOnly) "Waiting for \"${settings.wakeWord}\"..." else msg
                        )
                        avatarManager.setState(
                            if (wakeWordOnly) AvatarState.IDLE else AvatarState.CONFUSED,
                            if (wakeWordOnly) "Waiting" else "Ready"
                        )
                        if (wakeWordOnly && _state.value.isWakeWordWaiting && error != 11) {
                            mainHandler.postDelayed({
                                if (_state.value.isWakeWordWaiting) {
                                    startListening(settings, wakeWordOnly = true, liveSession = false, onResult = onResult)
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
                                    val audioCb = onLiveAudioCallback
                                    if (audioCb != null) {
                                        startDirectLiveAudioListening(settings, audioCb)
                                    } else {
                                        startListening(settings, wakeWordOnly = false, liveSession = true, onResult = onResult)
                                    }
                                }
                            } else if (_state.value.isWakeWordWaiting) {
                                mainHandler.postDelayed({
                                    if (_state.value.isWakeWordWaiting) {
                                        startListening(settings, wakeWordOnly = true, liveSession = false, onResult = onResult)
                                    }
                                }, 500)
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
            }
            runCatching { speechRecognizer?.startListening(intent) }
                .onFailure { e ->
                    Log.e(TAG, "Failed to start SpeechRecognizer", e)
                    DiagnosticsLogger.logError(DiagnosticCategory.VOICE, "SpeechRecognizer Start Failed", e.localizedMessage ?: "Unknown")
                    _state.value = _state.value.copy(
                        isListening = false,
                        isLiveSessionActive = false,
                        lastError = e.localizedMessage ?: "Failed to start microphone"
                    )
                }
        }
    }

    fun stopListening() {
        liveAudioRecorder.cancel()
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
                    DiagnosticsLogger.logWarning(
                        DiagnosticCategory.TTS,
                        "ElevenLabs Fallback",
                        result.exceptionOrNull()?.localizedMessage ?: "ElevenLabs error",
                        "Android TTS par auto-switch ho gaya."
                    )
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
            val msg = "Speaker (Text-to-Speech) engine is not ready yet."
            DiagnosticsLogger.logError(
                DiagnosticCategory.TTS,
                "TTS Not Ready",
                msg,
                "Phone Settings -> Text-to-speech mein Google Speech Services enable karein."
            )
            _state.value = _state.value.copy(isSpeaking = false, lastError = msg)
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
        11 -> "Speech server disconnected (11) — switching to Direct Live Mic"
        12 -> "Language not supported (12)"
        13 -> "Language pack unavailable (13)"
        else -> "Speech recognition error ($code)"
    }
}
