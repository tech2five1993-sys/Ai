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
        private const val MAX_RECORD_MS = 14_000L
        private const val WAIT_FOR_SPEECH_MS = 5_500L
        private const val SILENCE_FINISH_MS = 650L
    }

    private var recordJob: Job? = null
    private var bargeInJob: Job? = null
    @Volatile private var manualFinishRequested = false
    @Volatile private var cancelled = false

    fun isRecording(): Boolean = recordJob?.isActive == true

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
                val bufferSize = (minBuf * 2).coerceAtLeast(4096)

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
                val shortBuf = ShortArray(1024)
                val byteBuf = ByteArray(shortBuf.size * 2)

                val startedAt = System.currentTimeMillis()
                var speechDetected = false
                var lastVoiceAt = startedAt
                var noiseFloor = 560.0
                var calibrationFrames = 0
                var consecutiveVoiceFrames = 0
                var totalVoicedFrames = 0

                while (isActive && !cancelled) {
                    val read = recorder.read(shortBuf, 0, shortBuf.size)
                    if (read <= 0) continue

                    val now = System.currentTimeMillis()
                    val elapsed = now - startedAt

                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val si = shortBuf[i].toInt()
                        sumSq += si * si
                    }
                    val rms = sqrt(sumSq / read.coerceAtLeast(1))

                    // Discard initial 280ms of mic warm-up / trailing speaker echo while calibrating ambient floor
                    if (elapsed < 280L) {
                        noiseFloor = (noiseFloor * 0.65) + (rms * 0.35)
                        calibrationFrames++
                        continue
                    }

                    for (i in 0 until read) {
                        val s = shortBuf[i]
                        pcmSamples.add(s)
                        val si = s.toInt()
                        byteBuf[i * 2] = (si and 0xFF).toByte()
                        byteBuf[i * 2 + 1] = ((si shr 8) and 0xFF).toByte()
                    }
                    pcmOut.write(byteBuf, 0, read * 2)

                    val normalized = ((rms - 280.0) / 3600.0).coerceIn(0.0, 1.0).toFloat()
                    withContext(Dispatchers.Main) { onAmplitude(normalized) }

                    if (calibrationFrames < 6 && !speechDetected) {
                        noiseFloor = (noiseFloor * 0.72) + (rms * 0.28)
                        calibrationFrames++
                    }

                    // Adaptive speech threshold that rejects room hiss/fan/speaker tail
                    val voiceThreshold = (noiseFloor * 2.15).coerceIn(850.0, 2800.0)
                    if (rms > voiceThreshold) {
                        consecutiveVoiceFrames++
                        totalVoicedFrames++
                        lastVoiceAt = now
                        // Require ~250ms (4 consecutive frames) of real human voice before locking speechDetected
                        if (!speechDetected && consecutiveVoiceFrames >= 4) {
                            speechDetected = true
                            withContext(Dispatchers.Main) { onSpeechStarted() }
                        }
                    } else {
                        consecutiveVoiceFrames = 0
                        if (!speechDetected) {
                            noiseFloor = (noiseFloor * 0.92) + (rms * 0.08)
                        }
                    }

                    if (manualFinishRequested) break
                    if (elapsed >= MAX_RECORD_MS) break
                    if (speechDetected && (now - lastVoiceAt) >= SILENCE_FINISH_MS) break
                    if (!speechDetected && elapsed >= WAIT_FOR_SPEECH_MS) break
                }

                if (cancelled) return@launch

                val rawPcm = pcmOut.toByteArray()
                val hasUsableAudio = rawPcm.size >= (SAMPLE_RATE * 2 * 0.35).toInt() &&
                    ((speechDetected && totalVoicedFrames >= 5) || (manualFinishRequested && totalVoicedFrames >= 2))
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
                DiagnosticsLogger.logSuccess(
                    DiagnosticCategory.VOICE,
                    "Voice Captured",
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
    }

    private fun createBestRecorder(bufferSize: Int): AudioRecord? {
        val sources = listOf(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            MediaRecorder.AudioSource.MIC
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
