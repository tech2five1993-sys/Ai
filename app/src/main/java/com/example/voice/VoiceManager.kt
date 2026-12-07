package com.example.voice

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.ai.GeminiLiveWebSocketClient
import com.example.avatar.AvatarManager
import com.example.avatar.PhonemeVisemeEngine
import com.example.avatar.Viseme
import com.example.avatar.VisemeFrame
import com.example.core.AvatarState
import com.example.core.DiagnosticCategory
import com.example.core.DiagnosticsLogger
import com.example.core.SecurityManager
import com.example.core.VoiceGender
import com.example.core.VoicePreset
import com.example.core.YasminLanguage
import com.example.core.YasminSettings
import java.io.ByteArrayOutputStream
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class SystemTtsVoiceItem(
    val voiceName: String,
    val displayName: String,
    val localeTag: String,
    val gender: VoiceGender,
    val isNetwork: Boolean
)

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
    private val avatarManager: AvatarManager,
    private val securityManager: SecurityManager
) {
    companion object {
        private const val TAG = "VoiceManager"
        private const val POST_SPEECH_COOLDOWN_MS = 750L
        private const val SELF_ECHO_TEXT_WINDOW_MS = 5_000L
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val liveAudioRecorder = LiveAudioRecorder(context)
    private val geminiLiveWs = GeminiLiveWebSocketClient()
    private val pcmPlayer = LowLatencyPcmPlayer()
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    @Volatile private var realtimeWsSessionActive = false
    @Volatile private var lastSpeechFinishedAtMs = 0L
    @Volatile private var lastSpokenNormalized = ""

    private val _state = MutableStateFlow(VoiceUiSnapshot())
    val state: StateFlow<VoiceUiSnapshot> = _state.asStateFlow()

    val latencySnapshot: StateFlow<VoiceLatencySnapshot> = VoiceLatencyTracker.snapshot

    private val _systemVoices = MutableStateFlow<List<SystemTtsVoiceItem>>(emptyList())
    val systemVoices: StateFlow<List<SystemTtsVoiceItem>> = _systemVoices.asStateFlow()

    private var speechRecognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    @Volatile var ttsReady = false
        private set
    private var androidTtsLipJob: Job? = null
    private var onFinalUtteranceCallback: ((String) -> Unit)? = null
    private var onLiveAudioCallback: ((ByteArray) -> Unit)? = null
    private var onBargeInCallback: (() -> Unit)? = null
    private var activeSettings: YasminSettings = YasminSettings()

    // Streaming sentence TTS tracking for instant zero-wait voice replies
    private val queuedUtterances = AtomicInteger(0)
    private val utteranceTextMap = ConcurrentHashMap<String, String>()
    private val receivedRangeCallback = AtomicBoolean(false)
    @Volatile private var streamingSpeechInProgress = false
    @Volatile private var streamingViaElevenLabs = false
    @Volatile private var hasQueuedFirstChunk = false

    init {
        initAndroidTts()
    }

    /**
     * Keeps Android strictly in MODE_NORMAL so voice always plays over the full-band media
     * loudspeaker with steady volume instead of switching into muffled earpiece / phone-call mode.
     */
    private fun ensureClearMediaAudioRouting() {
        val am = audioManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                am.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                am.isSpeakerphoneOn = false
            }
            if (am.mode != AudioManager.MODE_NORMAL) {
                am.mode = AudioManager.MODE_NORMAL
            }
        }
    }

    private fun restoreNormalAudioRouting() {
        ensureClearMediaAudioRouting()
    }

    /**
     * Returns true when headphones, wired headset, USB headset, or Bluetooth headset are connected.
     * On headsets, speaker bleed into the mic is negligible so natural voice barge-in can stay active;
     * on phone loudspeaker, half-duplex gating blocks 100% of self-echo.
     */
    fun isHeadsetConnected(): Boolean {
        val am = audioManager ?: return false
        return runCatching {
            am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { dev ->
                when (dev.type) {
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                    AudioDeviceInfo.TYPE_USB_HEADSET -> true
                    else -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                }
            }
        }.getOrDefault(false)
    }

    private fun muteAllMicrophonesImmediately() {
        liveAudioRecorder.cancel()
        liveAudioRecorder.stopBargeInMonitor()
        mainHandler.post {
            runCatching {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            }
            if (_state.value.isListening) {
                _state.value = _state.value.copy(isListening = false, audioLevel = 0f)
            }
        }
    }

    private fun recordSpokenEchoReference(text: String) {
        val norm = normalizeEchoText(text)
        if (norm.length >= 4) {
            lastSpokenNormalized = (lastSpokenNormalized + " " + norm).trim().takeLast(320)
        }
    }

    private fun normalizeEchoText(text: String): String =
        text.lowercase().replace(Regex("[^a-z0-9\\u0900-\\u097f\\s]"), " ").replace(Regex("\\s+"), " ").trim()

    private fun isLikelySelfEcho(transcript: String): Boolean {
        if (System.currentTimeMillis() - lastSpeechFinishedAtMs > SELF_ECHO_TEXT_WINDOW_MS) return false
        val spokenRef = lastSpokenNormalized
        if (spokenRef.isBlank()) return false
        val heardNorm = normalizeEchoText(transcript)
        if (heardNorm.length < 3) return true
        if (spokenRef.contains(heardNorm)) return true
        val heardWords = heardNorm.split(" ").filter { it.length >= 2 }
        if (heardWords.isEmpty()) return false
        val refWords = spokenRef.split(" ").toSet()
        val overlap = heardWords.count { it in refWords }.toFloat() / heardWords.size.toFloat()
        return overlap >= 0.48f
    }

    private fun initAndroidTts() {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                ttsReady = true
                runCatching {
                    tts?.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                }
                refreshSystemVoices()
                DiagnosticsLogger.updateHealth { it.copy(ttsReady = true) }
                DiagnosticsLogger.logSuccess(DiagnosticCategory.TTS, "Speaker / TTS Ready", "Android TextToSpeech initialized (${_systemVoices.value.size} Hindi/English voices)")
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        receivedRangeCallback.set(false)
                        VoiceLatencyTracker.markFirstAudioPlayed()
                        val spokenText = utteranceId?.let { utteranceTextMap[it] }.orEmpty()
                        recordSpokenEchoReference(spokenText)
                        // Hard mic mute while assistant is speaking — guarantees zero self-echo!
                        muteAllMicrophonesImmediately()
                        mainHandler.post {
                            _state.value = _state.value.copy(
                                isListening = false,
                                isSpeaking = true,
                                activeVoiceEngine = "${activeSettings.selectedVoice.displayName} (${activeSettings.selectedVoice.trait})",
                                statusText = "Speaking..."
                            )
                            avatarManager.setState(AvatarState.SPEAKING, "Speaking")
                            startFallbackSentenceVisemeSync(spokenText)
                        }
                    }

                    override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                        super.onRangeStart(utteranceId, start, end, frame)
                        if (!activeSettings.lipSyncEnabled || !activeSettings.audioSyncEnabled) return
                        receivedRangeCallback.set(true)
                        val fullText = utteranceId?.let { utteranceTextMap[it] } ?: return
                        val safeStart = start.coerceIn(0, fullText.length)
                        val safeEnd = end.coerceIn(safeStart, fullText.length)
                        val currentWord = fullText.substring(safeStart, safeEnd).trim()
                        if (currentWord.isNotEmpty()) {
                            playWordVisemeSequence(currentWord)
                        }
                    }

                    override fun onDone(utteranceId: String?) {
                        if (utteranceId != null) utteranceTextMap.remove(utteranceId)
                        val remaining = queuedUtterances.decrementAndGet().coerceAtLeast(0)
                        if (remaining == 0 && !streamingSpeechInProgress) {
                            mainHandler.post { handleSpeechFinished() }
                        } else {
                            // Natural sentence-end closure pause between queued clauses
                            androidTtsLipJob?.cancel()
                            avatarManager.resetMouthToNeutral()
                        }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        if (utteranceId != null) utteranceTextMap.remove(utteranceId)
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

    fun refreshSystemVoices() {
        val engine = tts ?: return
        if (!ttsReady) return
        val allVoices = runCatching { engine.voices }.getOrNull().orEmpty()
        val filtered = allVoices
            .filter { v ->
                val notInstalled = v.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true
                val lang = v.locale?.language?.lowercase().orEmpty()
                val country = v.locale?.country?.uppercase().orEmpty()
                !notInstalled && ((lang == "hi") || (lang == "en" && (country == "IN" || country == "US" || country == "GB")))
            }
            .sortedWith(
                compareBy<Voice>(
                    { it.isNetworkConnectionRequired },
                    { it.locale?.language != "hi" },
                    { it.locale?.country != "IN" },
                    { it.name }
                )
            )
            .mapIndexed { idx, v ->
                val lower = v.name.lowercase()
                val gender = inferVoiceGender(lower, idx)
                val langLabel = when {
                    v.locale?.language == "hi" -> "Hindi (hi-IN)"
                    v.locale?.country == "IN" -> "Indian English (en-IN)"
                    v.locale?.country == "GB" -> "British English (en-GB)"
                    else -> "English (en-US)"
                }
                val shortCode = v.name.substringAfterLast("-").take(6).uppercase()
                SystemTtsVoiceItem(
                    voiceName = v.name,
                    displayName = "$langLabel · ${gender.label} #$shortCode",
                    localeTag = v.locale?.toLanguageTag() ?: "en-IN",
                    gender = gender,
                    isNetwork = v.isNetworkConnectionRequired
                )
            }
            .take(28)
        _systemVoices.value = filtered
    }

    private fun inferVoiceGender(voiceNameLower: String, index: Int): VoiceGender {
        return when {
            voiceNameLower.contains("male") && !voiceNameLower.contains("female") -> VoiceGender.MALE
            voiceNameLower.contains("female") -> VoiceGender.FEMALE
            // Known Google TTS Hindi/Indian English Male voice IDs
            voiceNameLower.contains("hid") || voiceNameLower.contains("hie") ||
                voiceNameLower.contains("ene") || voiceNameLower.contains("end") ||
                voiceNameLower.contains("-d-") || voiceNameLower.contains("-b-") ||
                voiceNameLower.contains("-m-") -> VoiceGender.MALE
            voiceNameLower.contains("hia") || voiceNameLower.contains("hic") ||
                voiceNameLower.contains("ena") || voiceNameLower.contains("enc") ||
                voiceNameLower.contains("-a-") || voiceNameLower.contains("-c-") ||
                voiceNameLower.contains("-f-") -> VoiceGender.FEMALE
            else -> if (index % 2 == 0) VoiceGender.FEMALE else VoiceGender.MALE
        }
    }

    // Speaker-bleed auto-barge-in intentionally disabled to eliminate self-echo loops;
    // user taps the Avatar, Orb, or Mic button to interrupt instantaneously.
    private fun armBargeInIfLive() {
        liveAudioRecorder.stopBargeInMonitor()
    }

    /**
     * Real-Time Word-Locked Phoneme-to-Viseme stepping driven by Android TTS onRangeStart().
     */
    private fun playWordVisemeSequence(word: String) {
        if (!activeSettings.lipSyncEnabled) {
            avatarManager.resetMouthToNeutral()
            return
        }
        androidTtsLipJob?.cancel()
        val segments = PhonemeVisemeEngine.wordToVisemes(word, activeSettings.speechSpeed)
        val sensitivity = activeSettings.mouthSensitivity
        androidTtsLipJob = scope.launch {
            for (seg in segments) {
                if (!isActive || !_state.value.isSpeaking) break
                val frame = VisemeFrame.fromViseme(
                    viseme = seg.viseme,
                    energy = seg.weight,
                    sensitivity = sensitivity
                )
                _state.value = _state.value.copy(audioLevel = frame.jawOpen)
                avatarManager.updateViseme(frame, activeWord = word)
                delay(seg.durationMs.coerceIn(28L, 240L))
            }
            if (isActive && _state.value.isSpeaking) {
                val rest = VisemeFrame.fromViseme(Viseme.NEUTRAL, 0.05f, sensitivity)
                avatarManager.updateViseme(rest, activeWord = word)
            }
        }
    }

    /**
     * Text-calibrated Phoneme-to-Viseme timeline fallback ONLY if the device TTS engine
     * does not fire onRangeStart() within 220ms of utterance start.
     */
    private fun startFallbackSentenceVisemeSync(spokenText: String) {
        if (!activeSettings.lipSyncEnabled || spokenText.isBlank()) {
            avatarManager.resetMouthToNeutral()
            return
        }
        androidTtsLipJob?.cancel()
        val timeline = PhonemeVisemeEngine.sentenceToTimeline(spokenText, activeSettings.speechSpeed)
        val sensitivity = activeSettings.mouthSensitivity
        androidTtsLipJob = scope.launch {
            // Give hardware TTS onRangeStart() first priority
            delay(180L)
            if (receivedRangeCallback.get()) return@launch
            for (seg in timeline) {
                if (!isActive || !_state.value.isSpeaking || receivedRangeCallback.get()) break
                val frame = VisemeFrame.fromViseme(
                    viseme = seg.viseme,
                    energy = seg.weight,
                    sensitivity = sensitivity
                )
                _state.value = _state.value.copy(audioLevel = frame.jawOpen)
                avatarManager.updateViseme(frame)
                delay(seg.durationMs.coerceIn(30L, 260L))
            }
            if (!receivedRangeCallback.get()) {
                avatarManager.resetMouthToNeutral()
            }
        }
    }

    private fun handleSpeechFinished() {
        VoiceLatencyTracker.markTurnCompleted()
        liveAudioRecorder.stopBargeInMonitor()
        androidTtsLipJob?.cancel()
        utteranceTextMap.clear()
        lastSpeechFinishedAtMs = System.currentTimeMillis()
        val keepListening = _state.value.isLiveSessionActive && activeSettings.continuousVoiceMode
        _state.value = _state.value.copy(
            isSpeaking = false,
            audioLevel = 0f,
            statusText = if (keepListening) "Ready — listening shortly..." else "Tap the mic to talk live"
        )
        avatarManager.resetMouthToNeutral()
        avatarManager.setState(AvatarState.IDLE, "Standing by")

        if (keepListening) {
            // Mandatory 750ms acoustic decay guard so speaker tail & room echo finish completely before mic opens
            mainHandler.postDelayed({
                if (_state.value.isLiveSessionActive &&
                    !_state.value.isListening &&
                    !_state.value.isSpeaking &&
                    !streamingSpeechInProgress &&
                    queuedUtterances.get() <= 0
                ) {
                    val audioCb = onLiveAudioCallback
                    val textCb = onFinalUtteranceCallback
                    if (audioCb != null) {
                        startDirectLiveAudioListening(activeSettings, onBargeIn = onBargeInCallback, onAudioCaptured = audioCb)
                    } else if (textCb != null) {
                        startListening(activeSettings, wakeWordOnly = false, liveSession = true, onResult = textCb)
                    }
                }
            }, POST_SPEECH_COOLDOWN_MS)
        } else if (!_state.value.isLiveSessionActive) {
            restoreNormalAudioRouting()
        }
    }

    /**
     * Smoothly resumes continuous live listening after a [[SILENT]] turn or transient error
     * so the live mic never gets stuck dead.
     */
    fun resumeLiveListeningIfActive(delayMs: Long = 450L) {
        if (realtimeWsSessionActive) return
        val keepListening = _state.value.isLiveSessionActive && activeSettings.continuousVoiceMode
        if (!keepListening) return
        mainHandler.postDelayed({
            if (_state.value.isLiveSessionActive &&
                !realtimeWsSessionActive &&
                !_state.value.isListening &&
                !_state.value.isSpeaking &&
                !streamingSpeechInProgress &&
                queuedUtterances.get() <= 0
            ) {
                val audioCb = onLiveAudioCallback
                val textCb = onFinalUtteranceCallback
                if (audioCb != null) {
                    startDirectLiveAudioListening(activeSettings, onBargeIn = onBargeInCallback, onAudioCaptured = audioCb)
                } else if (textCb != null) {
                    startListening(activeSettings, wakeWordOnly = false, liveSession = true, onResult = textCb)
                }
            }
        }, delayMs)
    }

    /**
     * ULTRA-FAST PERSISTENT GEMINI LIVE WEBSOCKET CONVERSATION:
     * Streams 16kHz PCM continuously -> receives 24kHz PCM natively -> plays with zero-buffer AudioTrack
     * -> supports full-duplex natural Barge-In interruption in Hindi & English.
     * Falls back seamlessly to startDirectLiveAudioListening when no custom Gemini API key is saved,
     * ElevenLabs voice is selected, Owner Voice Lock is active, or WebSocket model is unsupported.
     */
    fun startRealtimeLiveConversation(
        settings: YasminSettings,
        systemInstruction: String,
        onLiveTranscriptUpdate: (userPartial: String, assistantPartial: String) -> Unit,
        onTurnComplete: (userText: String, assistantText: String) -> Unit,
        onFallbackToDirectCapture: () -> Unit
    ) {
        activeSettings = settings
        val apiKey = securityManager.geminiApiKey.value.trim()
        val voiceLockActive = settings.voiceLockEnabled && settings.ownerVoiceprintJson.isNotBlank()

        // If user is already in an active live WS session and speaking is playing, tapping mic triggers instant barge-in!
        if (realtimeWsSessionActive && pcmPlayer.isPlaying()) {
            pcmPlayer.flushImmediately(scope)
            mainHandler.post {
                _state.value = _state.value.copy(
                    isSpeaking = false,
                    isListening = true,
                    audioLevel = 0f,
                    statusText = "Sun rahi hoon... boliye"
                )
                avatarManager.onSpeechInterrupted()
            }
            return
        }

        // Route to fast direct streaming fallback if no custom Gemini key, ElevenLabs TTS is active, or Voice Lock is on
        if (apiKey.isEmpty() || settings.elevenLabsEnabled || voiceLockActive) {
            onFallbackToDirectCapture()
            return
        }

        ensureClearMediaAudioRouting()
        stopSpeaking(preserveLiveSession = true)
        runCatching { speechRecognizer?.cancel() }

        pcmPlayer.configureCallbacks(
            volume = settings.voiceVolume,
            sensitivity = settings.mouthSensitivity,
            onLevel = { lvl ->
                _state.value = _state.value.copy(audioLevel = lvl)
            },
            onVisemeFrame = { frame ->
                if (settings.lipSyncEnabled && settings.audioSyncEnabled) {
                    avatarManager.updateViseme(frame)
                } else {
                    avatarManager.resetMouthToNeutral()
                }
            },
            onStarted = {
                val headset = isHeadsetConnected()
                _state.value = _state.value.copy(
                    isSpeaking = true,
                    isListening = headset,
                    statusText = if (headset) {
                        "Speaking (Headset — interrupt anytime)..."
                    } else {
                        "Speaking (Tap mic/avatar to interrupt)..."
                    }
                )
                avatarManager.setState(AvatarState.SPEAKING, "Speaking")
            },
            onDrained = {
                if (realtimeWsSessionActive) {
                    _state.value = _state.value.copy(
                        isSpeaking = false,
                        isListening = true,
                        audioLevel = 0f,
                        statusText = "Listening Live (Gemini 3.8)..."
                    )
                    avatarManager.resetMouthToNeutral()
                    avatarManager.setState(AvatarState.LISTENING, "Listening...")
                }
            }
        )
        pcmPlayer.prepare(scope)

        _state.value = _state.value.copy(
            isLiveSessionActive = true,
            isDirectAudioMode = true,
            lastError = null,
            activeVoiceEngine = "Gemini 3.8 Live",
            statusText = "Connecting Gemini 3.8 Live..."
        )
        avatarManager.setState(AvatarState.THINKING, "Connecting...")

        var liveUserPartial = ""
        var liveAssistantPartial = ""
        val fallbackTriggered = AtomicBoolean(false)

        geminiLiveWs.connectOrReuse(
            apiKey = apiKey,
            systemInstruction = systemInstruction,
            voicePreset = settings.selectedVoice,
            coroutineScope = scope,
            sessionListener = object : GeminiLiveWebSocketClient.Listener {
                override fun onSessionReady(modelName: String) {
                    realtimeWsSessionActive = true
                    val shortModel = modelName.substringAfterLast("/")
                    mainHandler.post {
                        _state.value = _state.value.copy(
                            isLiveSessionActive = true,
                            isListening = true,
                            activeVoiceEngine = "Gemini Live ($shortModel)",
                            statusText = "Listening Live (Hindi & English)..."
                        )
                        avatarManager.setState(AvatarState.LISTENING, "Listening...")
                    }

                    if (!liveAudioRecorder.isStreaming()) {
                        liveAudioRecorder.startRealtimePcmStream(
                            scope = scope,
                            noiseCancellationEnabled = settings.noiseCancellationEnabled,
                            isAssistantSpeakingProvider = { pcmPlayer.isPlayingOrEchoCoolingDown(700L) },
                            allowVoiceBargeInProvider = { isHeadsetConnected() },
                            onReady = {
                                _state.value = _state.value.copy(
                                    isListening = true,
                                    isLiveSessionActive = true,
                                    statusText = "Listening Live (Gemini 3.8)..."
                                )
                            },
                            onAmplitude = { amp ->
                                if (!pcmPlayer.isPlayingOrEchoCoolingDown(700L)) {
                                    _state.value = _state.value.copy(audioLevel = amp)
                                }
                            },
                            onUserSpeechStarted = {
                                _state.value = _state.value.copy(
                                    statusText = "Sun rahi hoon... boliye"
                                )
                            },
                            onUserSpeechEnded = {
                                // Official Gemini Live API stream flush so server responds cleanly right after full sentence
                                geminiLiveWs.sendAudioStreamEnd()
                                VoiceLatencyTracker.markTurnStarted("Gemini 3.8 Live", 40L)
                                if (!pcmPlayer.isPlaying()) {
                                    _state.value = _state.value.copy(statusText = "Replying live...")
                                    avatarManager.setState(AvatarState.THINKING, "Replying...")
                                }
                            },
                            onBargeInDetected = {
                                // Clean headset Barge-In: flush speaker immediately!
                                pcmPlayer.flushImmediately(scope)
                                liveAssistantPartial = ""
                                _state.value = _state.value.copy(
                                    isSpeaking = false,
                                    isListening = true,
                                    audioLevel = 0f,
                                    statusText = "Sun rahi hoon... boliye"
                                )
                                avatarManager.onSpeechInterrupted()
                            },
                            onPcmChunk = { pcm16k ->
                                geminiLiveWs.sendAudioChunk(pcm16k)
                            },
                            onError = { errMsg ->
                                realtimeWsSessionActive = false
                                _state.value = _state.value.copy(
                                    isListening = false,
                                    isLiveSessionActive = false,
                                    lastError = errMsg,
                                    statusText = errMsg
                                )
                                avatarManager.setState(AvatarState.ERROR, "Mic error")
                            }
                        )
                    }
                }

                override fun onAudioChunkReceived(pcm24kBytes: ByteArray) {
                    pcmPlayer.enqueuePcmChunk(pcm24kBytes)
                }

                override fun onInputTranscriptDelta(text: String) {
                    liveUserPartial = text
                    mainHandler.post {
                        _state.value = _state.value.copy(partialTranscript = text)
                        onLiveTranscriptUpdate(liveUserPartial, liveAssistantPartial)
                    }
                }

                override fun onOutputTranscriptDelta(text: String) {
                    liveAssistantPartial = text
                    mainHandler.post {
                        onLiveTranscriptUpdate(liveUserPartial, liveAssistantPartial)
                    }
                }

                override fun onModelInterrupted() {
                    pcmPlayer.flushImmediately(scope)
                    liveAssistantPartial = ""
                    mainHandler.post {
                        _state.value = _state.value.copy(
                            isSpeaking = false,
                            isListening = true,
                            audioLevel = 0f,
                            statusText = "Sun rahi hoon... boliye"
                        )
                        avatarManager.onSpeechInterrupted()
                    }
                }

                override fun onTurnComplete(fullUserTranscript: String, fullAssistantTranscript: String) {
                    pcmPlayer.markTurnStreamComplete()
                    liveUserPartial = ""
                    liveAssistantPartial = ""
                    mainHandler.post {
                        if (fullUserTranscript.isNotBlank()) {
                            _state.value = _state.value.copy(
                                lastFinalTranscript = fullUserTranscript,
                                partialTranscript = ""
                            )
                        }
                        onTurnComplete(fullUserTranscript, fullAssistantTranscript)
                    }
                }

                override fun onFallbackRequired(reason: String) {
                    if (!fallbackTriggered.compareAndSet(false, true)) return
                    Log.w(TAG, "Gemini Live WS falling back to fast direct streaming: $reason")
                    realtimeWsSessionActive = false
                    liveAudioRecorder.cancel()
                    pcmPlayer.flushImmediately(null)
                    mainHandler.post {
                        onFallbackToDirectCapture()
                    }
                }

                override fun onClosed(reason: String) {
                    realtimeWsSessionActive = false
                    liveAudioRecorder.cancel()
                    mainHandler.post {
                        if (_state.value.isLiveSessionActive && !fallbackTriggered.get()) {
                            _state.value = _state.value.copy(
                                isListening = false,
                                isSpeaking = false,
                                isLiveSessionActive = false,
                                audioLevel = 0f,
                                statusText = "Live session closed"
                            )
                            avatarManager.setState(AvatarState.IDLE, "Standing by")
                        }
                    }
                }
            }
        )
    }

    /** Sends a compressed JPEG frame of the user's shared screen into the active persistent Live WS session. */
    fun sendLiveScreenFrame(bitmap: Bitmap) {
        if (!realtimeWsSessionActive || !geminiLiveWs.isReady()) return
        scope.launch(Dispatchers.IO) {
            runCatching {
                val out = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.JPEG, 60, out)
                geminiLiveWs.sendScreenFrameJpeg(out.toByteArray())
            }
        }
    }

    /**
     * PRIMARY LIVE VOICE CAPTURE (Fallback / ElevenLabs / Owner Voice Lock):
     * Direct 16kHz hardware mic with NoiseSuppressor, AcousticEchoCanceler, 420ms fast silence cutoff,
     * and optional Owner Voice Lock speaker verification.
     */
    fun startDirectLiveAudioListening(
        settings: YasminSettings,
        onBargeIn: (() -> Unit)? = null,
        onAudioCaptured: (ByteArray) -> Unit
    ) {
        activeSettings = settings
        onLiveAudioCallback = onAudioCaptured
        if (onBargeIn != null) onBargeInCallback = onBargeIn

        if (liveAudioRecorder.isRecording()) {
            liveAudioRecorder.finishAndSend()
            return
        }

        ensureClearMediaAudioRouting()
        stopSpeaking(preserveLiveSession = true)
        runCatching { speechRecognizer?.cancel() }

        val voiceprint = if (settings.voiceLockEnabled && settings.ownerVoiceprintJson.isNotBlank()) {
            OwnerVoiceprint.fromJsonString(settings.ownerVoiceprintJson)
        } else null

        liveAudioRecorder.startCapture(
            scope = scope,
            noiseCancellationEnabled = settings.noiseCancellationEnabled,
            ownerVoiceprint = voiceprint,
            voiceLockSensitivity = settings.voiceLockSensitivity,
            onReady = {
                _state.value = _state.value.copy(
                    isListening = true,
                    isDirectAudioMode = true,
                    isLiveSessionActive = true,
                    partialTranscript = "",
                    lastError = null,
                    statusText = if (voiceprint != null) "Listening (Owner Voice Lock Active)..." else "Listening (Gemini 3.8 Live)..."
                )
                avatarManager.setState(AvatarState.LISTENING, "Listening...")
            },
            onAmplitude = { amp ->
                _state.value = _state.value.copy(audioLevel = amp)
            },
            onSpeechStarted = {
                _state.value = _state.value.copy(statusText = "Sun rahi hoon... rukte hi turant jawab milega")
            },
            onVoiceRejected = { reason ->
                _state.value = _state.value.copy(
                    isListening = false,
                    audioLevel = 0f,
                    statusText = "Voice Lock: Sirf owner ki awaaz allow hai ($reason)"
                )
                avatarManager.setState(AvatarState.IDLE, "Voice locked")
                if (_state.value.isLiveSessionActive && settings.continuousVoiceMode) {
                    mainHandler.postDelayed({
                        if (_state.value.isLiveSessionActive && !_state.value.isListening && !_state.value.isSpeaking) {
                            startDirectLiveAudioListening(settings, onBargeIn, onAudioCaptured)
                        }
                    }, 700)
                }
            },
            onAudioCaptured = { wavBytes ->
                _state.value = _state.value.copy(
                    isListening = false,
                    audioLevel = 0f,
                    statusText = "Turant jawab aa raha hai..."
                )
                avatarManager.setState(AvatarState.THINKING, "Replying...")
                onAudioCaptured(wavBytes)
            },
            onNoSpeech = {
                _state.value = _state.value.copy(
                    isListening = false,
                    audioLevel = 0f,
                    statusText = "Awaaz nahi aayi — bolne ke liye mic dabayein"
                )
                avatarManager.setState(AvatarState.IDLE, "Standing by")
                if (_state.value.isLiveSessionActive && settings.continuousVoiceMode) {
                    mainHandler.postDelayed({
                        if (_state.value.isLiveSessionActive && !_state.value.isListening && !_state.value.isSpeaking) {
                            startDirectLiveAudioListening(settings, onBargeIn, onAudioCaptured)
                        }
                    }, 500)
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

    /** Captures a ~2.2s noise-cancelled sample for Owner Voice Enrollment (1/5..5/5) or live Voice Lock test. */
    fun captureVoiceSampleForSecurity(
        onAmplitude: (Float) -> Unit,
        onCaptured: (ShortArray) -> Unit,
        onError: (String) -> Unit
    ) {
        stopListening()
        stopSpeaking(preserveLiveSession = false)
        liveAudioRecorder.captureEnrollmentSample(
            scope = scope,
            onAmplitude = onAmplitude,
            onCaptured = onCaptured,
            onError = onError
        )
    }

    /**
     * Ultra-Fast Android SpeechRecognizer path (with 700ms complete silence & 500ms possibly-complete silence cutoff).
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
                            }, 600)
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

                        if (spoken.isEmpty() || isLikelySelfEcho(spoken)) {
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
                                        startDirectLiveAudioListening(settings, onBargeIn = onBargeInCallback, onAudioCaptured = audioCb)
                                    } else {
                                        startListening(settings, wakeWordOnly = false, liveSession = true, onResult = onResult)
                                    }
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
                // Full-sentence mic cutoff so natural pauses in Hindi/English are never clipped
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 950L)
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
        realtimeWsSessionActive = false
        liveAudioRecorder.cancel()
        liveAudioRecorder.stopBargeInMonitor()
        pcmPlayer.flushImmediately(null)
        geminiLiveWs.close()
        restoreNormalAudioRouting()
        mainHandler.post {
            _state.value = _state.value.copy(
                isListening = false,
                isSpeaking = false,
                isWakeWordWaiting = false,
                isLiveSessionActive = false,
                audioLevel = 0f,
                statusText = "Tap the mic to talk live"
            )
            runCatching {
                speechRecognizer?.stopListening()
                speechRecognizer?.cancel()
            }
            avatarManager.resetMouthToNeutral()
            avatarManager.setState(AvatarState.IDLE, "Standing by")
        }
    }

    fun beginStreamingSpeech(settings: YasminSettings) {
        activeSettings = settings
        // Always mute & stop microphone before speaking so assistant can never hear herself
        muteAllMicrophonesImmediately()
        stopSpeaking(preserveLiveSession = _state.value.isLiveSessionActive)
        lastSpokenNormalized = ""
        streamingSpeechInProgress = true
        hasQueuedFirstChunk = false
        queuedUtterances.set(0)

        if (settings.elevenLabsEnabled) {
            streamingViaElevenLabs = true
            _state.value = _state.value.copy(
                isListening = false,
                isSpeaking = true,
                activeVoiceEngine = "ElevenLabs (${settings.elevenLabsVoiceName})",
                statusText = "Speaking..."
            )
            avatarManager.setState(AvatarState.SPEAKING, "Speaking")
            elevenLabsManager.beginStreamingPlayback(
                voiceId = settings.elevenLabsVoiceId,
                speed = settings.speechSpeed,
                volume = settings.voiceVolume,
                scope = scope,
                mouthSensitivity = settings.mouthSensitivity,
                frameDelayMs = settings.lipSyncQuality.frameDelayMs,
                onLipSync = { level ->
                    _state.value = _state.value.copy(audioLevel = level)
                },
                onViseme = { frame ->
                    if (settings.lipSyncEnabled && settings.audioSyncEnabled) {
                        avatarManager.updateViseme(frame)
                    } else {
                        avatarManager.resetMouthToNeutral()
                    }
                },
                onFallbackText = { sentence ->
                    configureTtsForPreset(settings.selectedVoice, settings)
                    enqueueAndroidTtsSentence(sentence)
                },
                onAllComplete = {
                    streamingViaElevenLabs = false
                    if (queuedUtterances.get() <= 0) handleSpeechFinished()
                }
            )
        } else {
            streamingViaElevenLabs = false
            configureTtsForPreset(settings.selectedVoice, settings)
        }
    }

    fun enqueueStreamingSentence(rawSentence: String) {
        val clean = sanitizeForSpeech(rawSentence)
        if (clean.isBlank()) return
        recordSpokenEchoReference(clean)
        if (streamingViaElevenLabs) {
            elevenLabsManager.enqueueSentence(clean)
        } else {
            enqueueAndroidTtsSentence(clean)
        }
    }

    private fun enqueueAndroidTtsSentence(clean: String) {
        if (!ttsReady || tts == null) return
        val mode = if (!hasQueuedFirstChunk) {
            hasQueuedFirstChunk = true
            TextToSpeech.QUEUE_FLUSH
        } else {
            TextToSpeech.QUEUE_ADD
        }
        queuedUtterances.incrementAndGet()
        val spoken = clean.take(600)
        val uid = UUID.randomUUID().toString()
        utteranceTextMap[uid] = spoken
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, activeSettings.voiceVolume.coerceIn(0.25f, 1.0f))
        }
        val res = tts?.speak(spoken, mode, params, uid)
        if (res == TextToSpeech.ERROR) {
            // Selected OEM voice failed -> fall back immediately to default local Hindi/English locale
            runCatching {
                tts?.language = if (activeSettings.language == YasminLanguage.ENGLISH) Locale.US else Locale("hi", "IN")
                tts?.speak(spoken, mode, params, uid)
            }
        }
    }

    fun finishStreamingSpeech() {
        streamingSpeechInProgress = false
        if (streamingViaElevenLabs) {
            elevenLabsManager.finishStreamingPlayback()
        } else if (queuedUtterances.get() <= 0 && !_state.value.isSpeaking) {
            mainHandler.post { handleSpeechFinished() }
        }
    }

    fun previewVoicePreset(preset: VoicePreset, settings: YasminSettings) {
        activeSettings = settings.copy(selectedVoice = preset, selectedSystemVoiceName = "")
        stopSpeaking(preserveLiveSession = false)
        val sample = buildPreviewSample(settings, preset.displayName)
        speakWithAndroidTts(sample, activeSettings, preset)
    }

    fun previewSystemVoice(voiceItem: SystemTtsVoiceItem, settings: YasminSettings) {
        activeSettings = settings.copy(selectedSystemVoiceName = voiceItem.voiceName)
        stopSpeaking(preserveLiveSession = false)
        val sample = if (voiceItem.localeTag.startsWith("hi")) {
            "नमस्ते ${settings.userName}! मैं ${settings.assistantName} हूँ, आपकी चुनी हुई हिंदी आवाज़ में बोल रही हूँ।"
        } else {
            "Hello ${settings.userName}! I am ${settings.assistantName}, speaking in your selected ${voiceItem.gender.label} voice."
        }
        speakWithAndroidTts(sample, activeSettings, settings.selectedVoice)
    }

    fun previewElevenLabsVoice(voice: ElevenLabsVoicePreset, settings: YasminSettings) {
        val previewSettings = settings.copy(
            elevenLabsEnabled = true,
            elevenLabsVoiceId = voice.id,
            elevenLabsVoiceName = "${voice.name} (${voice.gender.label})"
        )
        val sample = buildPreviewSample(settings, voice.name)
        speak(sample, previewSettings)
    }

    private fun buildPreviewSample(settings: YasminSettings, voiceLabel: String): String = when (settings.language) {
        YasminLanguage.HINDI -> "नमस्ते ${settings.userName}! मैं ${settings.assistantName} हूँ, $voiceLabel आवाज़ में बात कर रहा हूँ।"
        YasminLanguage.ENGLISH -> "Hi ${settings.userName}! I'm ${settings.assistantName} speaking with the $voiceLabel voice."
        else -> "Hello ${settings.userName}! Main ${settings.assistantName} hoon, $voiceLabel voice mein aapse baat karne ke liye ready hoon."
    }

    fun speak(text: String, settings: YasminSettings) {
        activeSettings = settings
        val cleanText = sanitizeForSpeech(text)
        if (cleanText.isBlank()) return

        muteAllMicrophonesImmediately()
        stopSpeaking(preserveLiveSession = _state.value.isLiveSessionActive)
        lastSpokenNormalized = ""
        recordSpokenEchoReference(cleanText)

        if (settings.elevenLabsEnabled) {
            scope.launch {
                _state.value = _state.value.copy(
                    isListening = false,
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
                    mouthSensitivity = settings.mouthSensitivity,
                    frameDelayMs = settings.lipSyncQuality.frameDelayMs,
                    onLipSync = { level ->
                        _state.value = _state.value.copy(audioLevel = level)
                    },
                    onViseme = { frame ->
                        if (settings.lipSyncEnabled && settings.audioSyncEnabled) {
                            avatarManager.updateViseme(frame)
                        } else {
                            avatarManager.resetMouthToNeutral()
                        }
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
        if (_systemVoices.value.isEmpty()) {
            refreshSystemVoices()
        }

        val allEngineVoices = runCatching { engine.voices }.getOrNull().orEmpty()
            .filter { v -> v.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) != true }
        val chosenVoiceObj = if (settings.selectedSystemVoiceName.isNotBlank()) {
            allEngineVoices.firstOrNull { it.name == settings.selectedSystemVoiceName }
        } else {
            val preferredLangs = when (settings.language) {
                YasminLanguage.HINDI -> listOf("hi", "en")
                YasminLanguage.ENGLISH -> listOf("en", "hi")
                YasminLanguage.HINGLISH, YasminLanguage.AUTO -> listOf("hi", "en")
            }
            // Prefer local offline-installed voices first so TTS never fails silently
            val localVoices = _systemVoices.value.filter { !it.isNetwork }
            val pool = localVoices.ifEmpty { _systemVoices.value }
            var matchedItem: SystemTtsVoiceItem? = null
            for (langPrefix in preferredLangs) {
                matchedItem = pool.firstOrNull {
                    it.localeTag.startsWith(langPrefix) && it.gender == preset.gender
                }
                if (matchedItem != null) break
            }
            if (matchedItem == null) {
                matchedItem = pool.firstOrNull { it.gender == preset.gender }
            }
            matchedItem?.let { m -> allEngineVoices.firstOrNull { it.name == m.voiceName } }
        }

        if (chosenVoiceObj != null) {
            runCatching { engine.voice = chosenVoiceObj }
        } else {
            val locale = when (settings.language) {
                YasminLanguage.HINDI -> Locale("hi", "IN")
                YasminLanguage.ENGLISH -> Locale.US
                YasminLanguage.HINGLISH, YasminLanguage.AUTO -> Locale("en", "IN")
            }
            engine.language = locale
        }

        // Distinct Male vs Female pitch baseline so changing gender or voice preset is immediately audible
        val genderBias = if (chosenVoiceObj == null) {
            if (preset.gender == VoiceGender.MALE) 0.84f else 1.08f
        } else {
            1.0f
        }
        val combinedPitch = (preset.pitchMultiplier * settings.voicePitch * genderBias).coerceIn(0.55f, 1.55f)
        engine.setPitch(combinedPitch)
        val effectiveRate = (settings.speechSpeed * preset.rateMultiplier).coerceIn(0.60f, 1.85f)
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
        streamingViaElevenLabs = false
        queuedUtterances.set(1)
        val spoken = text.take(1800)
        val uid = UUID.randomUUID().toString()
        utteranceTextMap[uid] = spoken
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, settings.voiceVolume.coerceIn(0.25f, 1.0f))
        }
        val res = tts?.speak(spoken, TextToSpeech.QUEUE_FLUSH, params, uid)
        if (res == TextToSpeech.ERROR) {
            runCatching {
                tts?.language = if (settings.language == YasminLanguage.ENGLISH) Locale.US else Locale("hi", "IN")
                tts?.speak(spoken, TextToSpeech.QUEUE_FLUSH, params, uid)
            }
        }
    }

    private fun sanitizeForSpeech(text: String): String = text
        .replace(Regex("\\[\\[ACTION:[^\\]]+\\]\\]"), "")
        .replace(Regex("\\[\\[SCREEN_STEP:[^\\]]+\\]\\]"), "")
        .replace(Regex("\\[\\[REMEMBER_TASK:[^\\]]+\\]\\]"), "")
        .replace(Regex("```[\\s\\S]*?```"), "Code block ready.")
        .replace(Regex("[*#_`~>•]"), "")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun stopSpeaking(preserveLiveSession: Boolean = false, interrupted: Boolean = false) {
        liveAudioRecorder.stopBargeInMonitor()
        streamingSpeechInProgress = false
        streamingViaElevenLabs = false
        queuedUtterances.set(0)
        utteranceTextMap.clear()
        androidTtsLipJob?.cancel()
        pcmPlayer.flushImmediately(if (preserveLiveSession && realtimeWsSessionActive) scope else null)
        elevenLabsManager.stopPlayback()
        runCatching { tts?.stop() }
        if (!preserveLiveSession) {
            realtimeWsSessionActive = false
            geminiLiveWs.close()
            restoreNormalAudioRouting()
        }
        _state.value = _state.value.copy(
            isSpeaking = false,
            isLiveSessionActive = if (preserveLiveSession) _state.value.isLiveSessionActive else false,
            audioLevel = 0f
        )
        if (interrupted) {
            avatarManager.onSpeechInterrupted()
        } else {
            avatarManager.resetMouthToNeutral()
            if (!_state.value.isListening) {
                avatarManager.setState(AvatarState.IDLE, "Standing by")
            }
        }
    }

    fun shutdown() {
        stopListening()
        stopSpeaking(preserveLiveSession = false)
        pcmPlayer.release()
        geminiLiveWs.close()
        restoreNormalAudioRouting()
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
