package com.example.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import androidx.core.content.ContextCompat
import com.example.core.DiagnosticCategory
import com.example.core.DiagnosticsLogger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.sqrt

/**
 * Direct hardware microphone audio recorder with:
 * - Hardware NoiseSuppressor & AcousticEchoCanceler (ignores fan/TV/background noise)
 * - Ultra-fast adaptive Voice Activity Detection (650ms silence cutoff -> instant reply!)
 * - Optional Owner Voice Lock speaker verification before forwarding audio to AI
 * - Short-sample PCM16 recording mode for 5-sample Owner Voice Enrollment
 * - Live Barge-In interrupt monitor while Yasmin is speaking
 */
class LiveAudioRecorder(private val context: Context) {

    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val MAX_RECORD_MS = 22_000L
        private const val WAIT_FOR_SPEECH_MS = 7_500L
        private const val SILENCE_FINISH_MS = 1_050L
        private const val MIN_SPEECH_HOLD_MS = 650L
        private const val FRAME_SAMPLES = 640 // 40ms @ 16kHz
        private const val PRE_ROLL_FRAMES = 8 // 320ms look-back so first syllable is never clipped

        /**
         * Spectral zero-crossing-rate check for human speech.
         * Accepts natural Hindi/English vowels & consonants (0.008..0.38) while rejecting pure DC hum and harsh static hiss.
         */
        fun isHumanSpeechZcr(zeroCrossings: Int, sampleCount: Int): Boolean {
            if (sampleCount <= 0) return false
            val zcr = zeroCrossings.toFloat() / sampleCount.toFloat()
            return zcr in 0.008f..0.38f
        }
    }

    private var recordJob: Job? = null
    private var streamJob: Job? = null
    private var bargeInJob: Job? = null
    @Volatile private var manualFinishRequested = false
    @Volatile private var cancelled = false

    fun isRecording(): Boolean = recordJob?.isActive == true
    fun isStreaming(): Boolean = streamJob?.isActive == true

    /**
     * Continuous real-time 16kHz PCM16 microphone streamer for persistent Gemini Live WebSocket.
     * - Streams crisp 80ms PCM packets (2560 bytes) immediately without waiting for recording to finish
     * - Hardware AcousticEchoCanceler + NoiseSuppressor enable full-duplex natural Barge-In
     * - Detects user speech start/end and triggers immediate local barge-in when user interrupts YASMIN
     */
    fun startRealtimePcmStream(
        scope: CoroutineScope,
        noiseCancellationEnabled: Boolean = true,
        isAssistantSpeakingProvider: () -> Boolean,
        allowVoiceBargeInProvider: () -> Boolean = { false },
        onReady: () -> Unit,
        onAmplitude: (Float) -> Unit,
        onUserSpeechStarted: () -> Unit,
        onUserSpeechEnded: () -> Unit,
        onBargeInDetected: () -> Unit,
        onPcmChunk: (ByteArray) -> Unit,
        onError: (String) -> Unit
    ) {
        cancel()
        stopBargeInMonitor()
        cancelled = false

        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            onError("Microphone permission is required.")
            return
        }

        streamJob = scope.launch(Dispatchers.IO) {
            var recorder: AudioRecord? = null
            var noiseSuppressor: NoiseSuppressor? = null
            var echoCanceler: AcousticEchoCanceler? = null
            try {
                val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
                if (minBuf <= 0) {
                    throw IllegalStateException("AudioRecord stream init failed ($minBuf)")
                }
                val bufferSize = (minBuf * 2).coerceAtLeast(FRAME_SAMPLES * 4)
                recorder = createBestRecorder(bufferSize)
                    ?: throw IllegalStateException("Microphone is currently unavailable.")

                val sessionId = recorder.audioSessionId
                if (noiseCancellationEnabled) {
                    if (NoiseSuppressor.isAvailable()) {
                        noiseSuppressor = runCatching {
                            NoiseSuppressor.create(sessionId)?.apply { enabled = true }
                        }.getOrNull()
                    }
                    if (AcousticEchoCanceler.isAvailable()) {
                        echoCanceler = runCatching {
                            AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
                        }.getOrNull()
                    }
                }

                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    throw IllegalStateException("Microphone is busy in another app.")
                }

                withContext(Dispatchers.Main) { onReady() }

                val shortBuf = ShortArray(FRAME_SAMPLES) // 40ms
                val preRollQueue = ArrayDeque<ByteArray>(PRE_ROLL_FRAMES + 1)
                val packetOut = ByteArrayOutputStream(FRAME_SAMPLES * 4)
                var framesInPacket = 0
                var noiseFloor = 180.0
                var userSpeaking = false
                var speechStartedAt = 0L
                var lastVoiceAt = System.currentTimeMillis()
                var consecutiveVoice = 0
                var bargeInStreak = 0
                val startedAt = System.currentTimeMillis()

                while (isActive && !cancelled) {
                    val read = recorder.read(shortBuf, 0, shortBuf.size)
                    if (read <= 0) continue

                    val now = System.currentTimeMillis()
                    var sumSq = 0.0
                    var zeroCrossings = 0
                    var prevSample = 0
                    for (i in 0 until read) {
                        val si = shortBuf[i].toInt()
                        sumSq += si * si
                        if (i > 0 && ((si >= 0 && prevSample < 0) || (si < 0 && prevSample >= 0))) {
                            zeroCrossings++
                        }
                        prevSample = si
                    }
                    val rms = sqrt(sumSq / read.coerceAtLeast(1))
                    val speechLikeSpectrum = isHumanSpeechZcr(zeroCrossings, read)

                    // 200ms ambient noise floor calibration
                    if (now - startedAt < 200L) {
                        noiseFloor = (noiseFloor * 0.65) + (rms * 0.35)
                        continue
                    }

                    val assistantTalkingOrCooling = isAssistantSpeakingProvider()

                    // ECHO-PROOF HALF-DUPLEX GATE:
                    // While YASMIN is speaking (or within 650ms post-speech room-echo decay):
                    // - On phone loudspeaker (allowVoiceBargeIn == false): discard ALL mic frames so
                    //   YASMIN can NEVER hear her own voice or reply to herself!
                    // - On wired/Bluetooth headset (allowVoiceBargeIn == true): allow clean voice barge-in!
                    if (assistantTalkingOrCooling) {
                        if (userSpeaking) {
                            userSpeaking = false
                            consecutiveVoice = 0
                            packetOut.reset()
                            framesInPacket = 0
                        }
                        preRollQueue.clear()

                        val headsetBargeInAllowed = allowVoiceBargeInProvider()
                        val bargeInThreshold = (noiseFloor * 2.4).coerceIn(550.0, 2200.0)
                        if (headsetBargeInAllowed && rms > bargeInThreshold && speechLikeSpectrum) {
                            bargeInStreak++
                            if (bargeInStreak >= 3) {
                                bargeInStreak = 0
                                userSpeaking = true
                                speechStartedAt = now
                                lastVoiceAt = now
                                withContext(Dispatchers.Main) { onBargeInDetected() }
                            }
                        } else {
                            bargeInStreak = 0
                        }
                        continue
                    }

                    bargeInStreak = 0

                    // Encode current 40ms frame into little-endian PCM16 bytes
                    val frameBytes = ByteArray(read * 2)
                    for (i in 0 until read) {
                        val si = shortBuf[i].toInt()
                        frameBytes[i * 2] = (si and 0xFF).toByte()
                        frameBytes[i * 2 + 1] = ((si shr 8) and 0xFF).toByte()
                    }

                    // Realistic adaptive near-field threshold: reliably picks up normal conversational speech (260+ RMS)
                    // while staying well above ambient room/fan hum (~1.9x noiseFloor).
                    val voiceThreshold = (noiseFloor * 1.9).coerceIn(260.0, 1400.0)
                    val continueThreshold = (voiceThreshold * 0.60).coerceAtLeast(160.0)
                    val isNearFieldVoice = (speechLikeSpectrum &&
                        (if (userSpeaking) rms > continueThreshold else rms > voiceThreshold)) ||
                        rms > (voiceThreshold * 1.45)

                    val normalized = if (isNearFieldVoice || userSpeaking) {
                        ((rms - 120.0) / 2400.0).coerceIn(0.0, 1.0).toFloat()
                    } else {
                        ((rms - 120.0) / 3600.0).coerceIn(0.0, 0.25).toFloat()
                    }
                    withContext(Dispatchers.Main) { onAmplitude(normalized) }

                    if (isNearFieldVoice) {
                        consecutiveVoice++
                        lastVoiceAt = now
                        if (!userSpeaking && consecutiveVoice >= 2) {
                            // Open near-field gate after 80ms of clear speech and flush 320ms pre-roll
                            userSpeaking = true
                            speechStartedAt = now
                            withContext(Dispatchers.Main) { onUserSpeechStarted() }
                            while (preRollQueue.isNotEmpty()) {
                                val preFrame = preRollQueue.removeFirst()
                                packetOut.write(preFrame)
                                framesInPacket++
                                if (framesInPacket >= 2) {
                                    val chunk = packetOut.toByteArray()
                                    packetOut.reset()
                                    framesInPacket = 0
                                    onPcmChunk(chunk)
                                }
                            }
                        }
                    } else {
                        consecutiveVoice = 0
                        if (!userSpeaking) {
                            // Slowly track ambient noise floor without letting spikes permanently raise it
                            val clampedRms = rms.coerceAtMost(noiseFloor * 2.2 + 200.0)
                            noiseFloor = (noiseFloor * 0.94) + (clampedRms * 0.06)
                            if (preRollQueue.size >= PRE_ROLL_FRAMES) {
                                preRollQueue.removeFirst()
                            }
                            preRollQueue.addLast(frameBytes)
                        } else {
                            // Hold speech open through natural Hindi/English pauses up to 1050ms!
                            val speechDuration = now - speechStartedAt
                            val silenceElapsed = now - lastVoiceAt
                            if (speechDuration >= MIN_SPEECH_HOLD_MS && silenceElapsed >= SILENCE_FINISH_MS) {
                                // Flush any remaining buffered frame before closing turn
                                if (packetOut.size() > 0) {
                                    val tailChunk = packetOut.toByteArray()
                                    packetOut.reset()
                                    framesInPacket = 0
                                    onPcmChunk(tailChunk)
                                }
                                userSpeaking = false
                                preRollQueue.clear()
                                withContext(Dispatchers.Main) { onUserSpeechEnded() }
                                continue
                            }
                        }
                    }

                    // Stream ONLY while near-field user speech gate is open (never stream idle room chatter!)
                    if (userSpeaking) {
                        packetOut.write(frameBytes)
                        framesInPacket++
                        if (framesInPacket >= 2) {
                            val chunk = packetOut.toByteArray()
                            packetOut.reset()
                            framesInPacket = 0
                            onPcmChunk(chunk)
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val err = e.localizedMessage ?: "Real-time mic stream failed"
                DiagnosticsLogger.logError(DiagnosticCategory.VOICE, "Realtime Mic Stream Error", err)
                withContext(Dispatchers.Main) {
                    onAmplitude(0f)
                    onError(err)
                }
            } finally {
                runCatching { noiseSuppressor?.release() }
                runCatching { echoCanceler?.release() }
                runCatching {
                    if (recorder?.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
                }
                runCatching { recorder?.release() }
            }
        }
    }

    fun startCapture(
        scope: CoroutineScope,
        noiseCancellationEnabled: Boolean = true,
        ownerVoiceprint: OwnerVoiceprint? = null,
        voiceLockSensitivity: Float = 0.72f,
        onReady: () -> Unit,
        onAmplitude: (Float) -> Unit,
        onSpeechStarted: () -> Unit,
        onVoiceRejected: (String) -> Unit = {},
        onAudioCaptured: (ByteArray) -> Unit,
        onNoSpeech: () -> Unit,
        onError: (String) -> Unit
    ) {
        cancel()
        stopBargeInMonitor()
        manualFinishRequested = false
        cancelled = false

        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            val msg = "Microphone permission is required."
            DiagnosticsLogger.logError(
                DiagnosticCategory.VOICE,
                "Mic Permission Missing",
                msg,
                "Mic allow karne ke liye popup par 'Allow' dabaiye ya Phone Settings -> Apps -> Yasmin AI -> Permissions mein Microphone on karein."
            )
            onError(msg)
            return
        }

        recordJob = scope.launch(Dispatchers.IO) {
            var recorder: AudioRecord? = null
            var noiseSuppressor: NoiseSuppressor? = null
            var echoCanceler: AcousticEchoCanceler? = null
            try {
                val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
                if (minBuf <= 0) {
                    throw IllegalStateException("AudioRecord buffer initialization failed ($minBuf)")
                }
                val bufferSize = (minBuf * 2).coerceAtLeast(FRAME_SAMPLES * 4)

                recorder = createBestRecorder(bufferSize)
                    ?: throw IllegalStateException("Could not initialize device microphone.")

                val sessionId = recorder.audioSessionId
                if (noiseCancellationEnabled) {
                    if (NoiseSuppressor.isAvailable()) {
                        noiseSuppressor = runCatching {
                            NoiseSuppressor.create(sessionId)?.apply { enabled = true }
                        }.getOrNull()
                    }
                    if (AcousticEchoCanceler.isAvailable()) {
                        echoCanceler = runCatching {
                            AcousticEchoCanceler.create(sessionId)?.apply { enabled = true }
                        }.getOrNull()
                    }
                }

                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    throw IllegalStateException("Microphone is busy in another app.")
                }

                withContext(Dispatchers.Main) { onReady() }

                val pcmOut = ByteArrayOutputStream(SAMPLE_RATE * 2 * 4)
                val pcmSamples = ArrayList<Short>(SAMPLE_RATE * 4)
                val shortBuf = ShortArray(FRAME_SAMPLES) // 40ms frames
                val byteBuf = ByteArray(shortBuf.size * 2)

                val startedAt = System.currentTimeMillis()
                var speechDetected = false
                var speechStartedAt = startedAt
                var lastVoiceAt = startedAt
                var noiseFloor = 180.0
                var calibrationFrames = 0
                var consecutiveVoiceFrames = 0
                var totalVoicedFrames = 0
                val preRollQueue = ArrayDeque<ShortArray>(PRE_ROLL_FRAMES + 1)

                while (isActive && !cancelled) {
                    val read = recorder.read(shortBuf, 0, shortBuf.size)
                    if (read <= 0) continue

                    val now = System.currentTimeMillis()
                    val elapsed = now - startedAt

                    var sumSq = 0.0
                    var zeroCrossings = 0
                    var prevSample = 0
                    for (i in 0 until read) {
                        val si = shortBuf[i].toInt()
                        sumSq += si * si
                        if (i > 0 && ((si >= 0 && prevSample < 0) || (si < 0 && prevSample >= 0))) {
                            zeroCrossings++
                        }
                        prevSample = si
                    }
                    val rms = sqrt(sumSq / read.coerceAtLeast(1))
                    val speechLikeSpectrum = isHumanSpeechZcr(zeroCrossings, read)

                    // 200ms warm-up & ambient room noise floor calibration
                    if (elapsed < 200L) {
                        noiseFloor = (noiseFloor * 0.65) + (rms * 0.35)
                        calibrationFrames++
                        continue
                    }

                    val voiceThreshold = (noiseFloor * 1.9).coerceIn(260.0, 1400.0)
                    val continueThreshold = (voiceThreshold * 0.60).coerceAtLeast(160.0)
                    val isNearFieldVoice = (speechLikeSpectrum &&
                        (if (speechDetected) rms > continueThreshold else rms > voiceThreshold)) ||
                        rms > (voiceThreshold * 1.45)

                    val normalized = if (isNearFieldVoice || speechDetected) {
                        ((rms - 120.0) / 2400.0).coerceIn(0.0, 1.0).toFloat()
                    } else {
                        ((rms - 120.0) / 3600.0).coerceIn(0.0, 0.25).toFloat()
                    }
                    withContext(Dispatchers.Main) { onAmplitude(normalized) }

                    if (isNearFieldVoice) {
                        consecutiveVoiceFrames++
                        totalVoicedFrames++
                        lastVoiceAt = now
                        // Require 2 consecutive 40ms frames (~80ms) of clear speech so normal voices trigger instantly
                        if (!speechDetected && consecutiveVoiceFrames >= 2) {
                            speechDetected = true
                            speechStartedAt = now
                            withContext(Dispatchers.Main) { onSpeechStarted() }
                            // Flush 320ms pre-roll into recording so the very first word is never clipped
                            while (preRollQueue.isNotEmpty()) {
                                val pre = preRollQueue.removeFirst()
                                for (i in pre.indices) {
                                    val s = pre[i]
                                    pcmSamples.add(s)
                                    val si = s.toInt()
                                    byteBuf[i * 2] = (si and 0xFF).toByte()
                                    byteBuf[i * 2 + 1] = ((si shr 8) and 0xFF).toByte()
                                }
                                pcmOut.write(byteBuf, 0, pre.size * 2)
                            }
                        }
                    } else {
                        consecutiveVoiceFrames = 0
                        if (!speechDetected) {
                            val clampedRms = rms.coerceAtMost(noiseFloor * 2.2 + 200.0)
                            noiseFloor = (noiseFloor * 0.94) + (clampedRms * 0.06)
                            if (preRollQueue.size >= PRE_ROLL_FRAMES) {
                                preRollQueue.removeFirst()
                            }
                            preRollQueue.addLast(shortBuf.copyOf(read))
                        }
                    }

                    // Record ONLY once speech is detected (keeps audio crisp & trims room silence)
                    if (speechDetected) {
                        for (i in 0 until read) {
                            val s = shortBuf[i]
                            pcmSamples.add(s)
                            val si = s.toInt()
                            byteBuf[i * 2] = (si and 0xFF).toByte()
                            byteBuf[i * 2 + 1] = ((si shr 8) and 0xFF).toByte()
                        }
                        pcmOut.write(byteBuf, 0, read * 2)
                    }

                    if (manualFinishRequested) break
                    if (elapsed >= MAX_RECORD_MS) break
                    if (speechDetected && (now - speechStartedAt) >= MIN_SPEECH_HOLD_MS && (now - lastVoiceAt) >= SILENCE_FINISH_MS) break
                    if (!speechDetected && elapsed >= WAIT_FOR_SPEECH_MS) break
                }

                if (cancelled) return@launch

                val rawPcm = pcmOut.toByteArray()
                val hasUsableAudio = rawPcm.size >= (SAMPLE_RATE * 2 * 0.28).toInt() &&
                    ((speechDetected && totalVoicedFrames >= 3) || (manualFinishRequested && totalVoicedFrames >= 2))
                if (!hasUsableAudio) {
                    withContext(Dispatchers.Main) {
                        onAmplitude(0f)
                        onNoSpeech()
                    }
                    return@launch
                }

                // Owner Voice Lock verification (blocks non-owner voices when enabled)
                if (ownerVoiceprint != null && !manualFinishRequested) {
                    val sampleArray = ShortArray(pcmSamples.size) { pcmSamples[it] }
                    val match = VoiceprintAnalyzer.verifySpeaker(sampleArray, ownerVoiceprint, voiceLockSensitivity)
                    if (!match.isOwner) {
                        DiagnosticsLogger.logWarning(
                            DiagnosticCategory.VOICE,
                            "Owner Voice Lock Blocked",
                            match.detail,
                            "Sirf registered owner ki awaaz accept hoti hai. Settings -> Voice Security mein sensitivity adjust ya voice re-record kar sakte hain."
                        )
                        withContext(Dispatchers.Main) {
                            onAmplitude(0f)
                            onVoiceRejected(match.detail)
                        }
                        return@launch
                    } else {
                        DiagnosticsLogger.logInfo(DiagnosticCategory.VOICE, "Owner Voice Matched", match.detail)
                    }
                }

                val wavBytes = wrapPcmAsWav(rawPcm, SAMPLE_RATE, 1, 16)
                val silenceWaitMs = (System.currentTimeMillis() - lastVoiceAt).coerceAtLeast(0L)
                VoiceLatencyTracker.markTurnStarted("Gemini 3.8 Fast Stream", micToSendMs = silenceWaitMs)
                DiagnosticsLogger.logSuccess(
                    DiagnosticCategory.VOICE,
                    "Voice Captured (${silenceWaitMs}ms cutoff)",
                    "Captured ${wavBytes.size / 1024} KB WAV (NC=${noiseSuppressor != null}, AEC=${echoCanceler != null})"
                )
                withContext(Dispatchers.Main) {
                    onAmplitude(0f)
                    onAudioCaptured(wavBytes)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val err = e.localizedMessage ?: "Microphone capture failed"
                DiagnosticsLogger.logError(
                    DiagnosticCategory.VOICE,
                    "Direct Mic Capture Error",
                    err,
                    "Check karein ki koi dusra app (jaise recorder/call) mic use to nahi kar raha."
                )
                withContext(Dispatchers.Main) {
                    onAmplitude(0f)
                    onError(err)
                }
            } finally {
                runCatching { noiseSuppressor?.release() }
                runCatching { echoCanceler?.release() }
                runCatching {
                    if (recorder?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                }
                runCatching { recorder?.release() }
            }
        }
    }

    /**
     * Records a short ~2.2s hardware noise-cancelled PCM16 sample for 5-Sample Owner Voice Enrollment or Testing.
     */
    fun captureEnrollmentSample(
        scope: CoroutineScope,
        durationMs: Long = 2_400L,
        onAmplitude: (Float) -> Unit,
        onCaptured: (ShortArray) -> Unit,
        onError: (String) -> Unit
    ) {
        cancel()
        stopBargeInMonitor()
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) {
            onError("Microphone permission required to record voice sample.")
            return
        }

        recordJob = scope.launch(Dispatchers.IO) {
            var recorder: AudioRecord? = null
            var ns: NoiseSuppressor? = null
            var aec: AcousticEchoCanceler? = null
            try {
                val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
                val bufferSize = (minBuf * 2).coerceAtLeast(4096)
                recorder = createBestRecorder(bufferSize)
                    ?: throw IllegalStateException("Microphone unavailable.")
                if (NoiseSuppressor.isAvailable()) {
                    ns = runCatching { NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true } }.getOrNull()
                }
                if (AcousticEchoCanceler.isAvailable()) {
                    aec = runCatching { AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true } }.getOrNull()
                }

                recorder.startRecording()
                val collected = ArrayList<Short>(SAMPLE_RATE * 3)
                val buf = ShortArray(1024)
                val startedAt = System.currentTimeMillis()
                var speechSeen = false
                var lastVoiceAt = startedAt

                while (isActive && System.currentTimeMillis() - startedAt < durationMs) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read <= 0) continue
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val s = buf[i]
                        collected.add(s)
                        val si = s.toInt()
                        sumSq += si * si
                    }
                    val rms = sqrt(sumSq / read)
                    if (rms > 650.0) {
                        speechSeen = true
                        lastVoiceAt = System.currentTimeMillis()
                    }
                    val amp = ((rms - 200.0) / 3600.0).coerceIn(0.0, 1.0).toFloat()
                    withContext(Dispatchers.Main) { onAmplitude(amp) }
                    if (speechSeen && System.currentTimeMillis() - lastVoiceAt > 650L && collected.size > SAMPLE_RATE / 2) {
                        break
                    }
                }

                val samples = ShortArray(collected.size) { collected[it] }
                withContext(Dispatchers.Main) {
                    onAmplitude(0f)
                    if (samples.size < 4000 || !speechSeen) {
                        onError("Awaaz clear nahi aayi — thoda paas se aur saaf bolein.")
                    } else {
                        onCaptured(samples)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    onAmplitude(0f)
                    onError(e.localizedMessage ?: "Voice sample recording failed.")
                }
            } finally {
                runCatching { ns?.release() }
                runCatching { aec?.release() }
                runCatching {
                    if (recorder?.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
                }
                runCatching { recorder?.release() }
            }
        }
    }

    /**
     * Lightweight AcousticEchoCanceler-backed Barge-In detector:
     * Runs while Yasmin is speaking in Live Mode; if the user speaks loudly over her (~200ms),
     * triggers [onBargeIn] immediately so she stops talking and listens right away!
     */
    fun startBargeInMonitor(
        scope: CoroutineScope,
        onBargeIn: () -> Unit
    ) {
        stopBargeInMonitor()
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return

        bargeInJob = scope.launch(Dispatchers.IO) {
            var recorder: AudioRecord? = null
            var ns: NoiseSuppressor? = null
            var aec: AcousticEchoCanceler? = null
            try {
                val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
                if (minBuf <= 0) return@launch
                val bufferSize = (minBuf * 2).coerceAtLeast(4096)
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    SAMPLE_RATE,
                    CHANNEL_CONFIG,
                    AUDIO_FORMAT,
                    bufferSize
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    recorder.release()
                    return@launch
                }
                if (AcousticEchoCanceler.isAvailable()) {
                    aec = runCatching { AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true } }.getOrNull()
                }
                if (NoiseSuppressor.isAvailable()) {
                    ns = runCatching { NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true } }.getOrNull()
                }
                recorder.startRecording()

                val buf = ShortArray(1024)
                var loudStreak = 0
                val startedAt = System.currentTimeMillis()
                while (isActive) {
                    val read = recorder.read(buf, 0, buf.size)
                    if (read <= 0) continue
                    // Ignore initial 450ms of speaker burst
                    if (System.currentTimeMillis() - startedAt < 450L) continue
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val si = buf[i].toInt()
                        sumSq += si * si
                    }
                    val rms = sqrt(sumSq / read)
                    // High threshold ensures speaker bleed doesn't self-trigger; clear human voice interrupts immediately
                    if (rms > 3100.0) {
                        loudStreak++
                        if (loudStreak >= 3) {
                            withContext(Dispatchers.Main) { onBargeIn() }
                            break
                        }
                    } else {
                        loudStreak = 0
                    }
                }
            } catch (_: Exception) {
                // Non-fatal; manual tap barge-in always works
            } finally {
                runCatching { ns?.release() }
                runCatching { aec?.release() }
                runCatching {
                    if (recorder?.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop()
                }
                runCatching { recorder?.release() }
            }
        }
    }

    fun stopBargeInMonitor() {
        bargeInJob?.cancel()
        bargeInJob = null
    }

    fun finishAndSend() {
        manualFinishRequested = true
    }

    fun cancel() {
        cancelled = true
        recordJob?.cancel()
        recordJob = null
        streamJob?.cancel()
        streamJob = null
    }

    private fun createBestRecorder(bufferSize: Int): AudioRecord? {
        // Prioritize MIC first for full natural gain without triggering Android's muffled phone-call routing
        val sources = listOf(
            MediaRecorder.AudioSource.MIC,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.VOICE_COMMUNICATION
        )
        for (src in sources) {
            try {
                val rec = AudioRecord(src, SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT, bufferSize)
                if (rec.state == AudioRecord.STATE_INITIALIZED) return rec
                rec.release()
            } catch (_: SecurityException) {
                return null
            } catch (_: Exception) {
                // try next source
            }
        }
        return null
    }

    private fun wrapPcmAsWav(pcmData: ByteArray, sampleRate: Int, channels: Int, bitsPerSample: Int): ByteArray {
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val blockAlign = channels * bitsPerSample / 8
        val totalDataLen = pcmData.size + 36
        val header = ByteArray(44)

        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        writeIntLE(header, 4, totalDataLen)
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()

        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        writeIntLE(header, 16, 16)
        writeShortLE(header, 20, 1)
        writeShortLE(header, 22, channels)
        writeIntLE(header, 24, sampleRate)
        writeIntLE(header, 28, byteRate)
        writeShortLE(header, 32, blockAlign)
        writeShortLE(header, 34, bitsPerSample)

        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        writeIntLE(header, 40, pcmData.size)

        return header + pcmData
    }

    private fun writeIntLE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value shr 8) and 0xFF).toByte()
        buf[offset + 2] = ((value shr 16) and 0xFF).toByte()
        buf[offset + 3] = ((value shr 24) and 0xFF).toByte()
    }

    private fun writeShortLE(buf: ByteArray, offset: Int, value: Int) {
        buf[offset] = (value and 0xFF).toByte()
        buf[offset + 1] = ((value shr 8) and 0xFF).toByte()
    }
}
