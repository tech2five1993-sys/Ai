package com.example.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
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
 * Direct hardware microphone audio recorder with adaptive Voice Activity Detection (VAD).
 * Encodes 16kHz mono PCM into a compact WAV payload sent directly to Gemini 3.8 Live Audio,
 * completely bypassing Android SpeechRecognizer Error 11 (ERROR_SERVER_DISCONNECTED) on Samsung/Android 14+.
 */
class LiveAudioRecorder(private val context: Context) {

    companion object {
        private const val SAMPLE_RATE = 16_000
        private const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
        private const val AUDIO_FORMAT = AudioFormat.ENCODING_PCM_16BIT
        private const val MAX_RECORD_MS = 14_000L
        private const val WAIT_FOR_SPEECH_MS = 6_500L
        private const val SILENCE_FINISH_MS = 1_050L
    }

    private var recordJob: Job? = null
    @Volatile private var manualFinishRequested = false
    @Volatile private var cancelled = false

    fun isRecording(): Boolean = recordJob?.isActive == true

    fun startCapture(
        scope: CoroutineScope,
        onReady: () -> Unit,
        onAmplitude: (Float) -> Unit,
        onSpeechStarted: () -> Unit,
        onAudioCaptured: (ByteArray) -> Unit,
        onNoSpeech: () -> Unit,
        onError: (String) -> Unit
    ) {
        cancel()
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
            try {
                val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, AUDIO_FORMAT)
                if (minBuf <= 0) {
                    throw IllegalStateException("AudioRecord buffer initialization failed ($minBuf)")
                }
                val bufferSize = (minBuf * 2).coerceAtLeast(4096)

                recorder = createBestRecorder(bufferSize)
                    ?: throw IllegalStateException("Could not initialize device microphone.")

                recorder.startRecording()
                if (recorder.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    throw IllegalStateException("Microphone is busy in another app.")
                }

                withContext(Dispatchers.Main) { onReady() }
                DiagnosticsLogger.logInfo(
                    DiagnosticCategory.VOICE,
                    "Direct Live Mic Active",
                    "Recording 16kHz WAV for Gemini 3.8 Live Audio (bypasses SpeechRecognizer Error 11)"
                )

                val pcmOut = ByteArrayOutputStream(SAMPLE_RATE * 2 * 4)
                val shortBuf = ShortArray(1024)
                val byteBuf = ByteArray(shortBuf.size * 2)

                val startedAt = System.currentTimeMillis()
                var speechDetected = false
                var lastVoiceAt = startedAt
                var noiseFloor = 500.0
                var calibrationFrames = 0

                while (isActive && !cancelled) {
                    val read = recorder.read(shortBuf, 0, shortBuf.size)
                    if (read <= 0) continue

                    // Compute RMS amplitude & convert to little-endian PCM16 bytes
                    var sumSq = 0.0
                    for (i in 0 until read) {
                        val s = shortBuf[i].toInt()
                        sumSq += s * s
                        byteBuf[i * 2] = (s and 0xFF).toByte()
                        byteBuf[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                    }
                    pcmOut.write(byteBuf, 0, read * 2)

                    val rms = sqrt(sumSq / read.coerceAtLeast(1))
                    val normalized = ((rms - 220.0) / 3800.0).coerceIn(0.0, 1.0).toFloat()
                    withContext(Dispatchers.Main) { onAmplitude(normalized) }

                    val now = System.currentTimeMillis()
                    if (calibrationFrames < 4) {
                        noiseFloor = (noiseFloor * 0.6) + (rms * 0.4)
                        calibrationFrames++
                    }

                    val voiceThreshold = (noiseFloor * 1.9).coerceIn(650.0, 2400.0)
                    if (rms > voiceThreshold) {
                        if (!speechDetected) {
                            speechDetected = true
                            withContext(Dispatchers.Main) { onSpeechStarted() }
                        }
                        lastVoiceAt = now
                    }

                    val elapsed = now - startedAt
                    if (manualFinishRequested) break
                    if (elapsed >= MAX_RECORD_MS) break
                    if (speechDetected && (now - lastVoiceAt) >= SILENCE_FINISH_MS) break
                    if (!speechDetected && elapsed >= WAIT_FOR_SPEECH_MS) break
                }

                if (cancelled) return@launch

                val rawPcm = pcmOut.toByteArray()
                // Require either VAD speech or manual tap-to-send with at least 0.35s audio
                val hasUsableAudio = rawPcm.size >= (SAMPLE_RATE * 2 * 0.35).toInt() && (speechDetected || manualFinishRequested)
                if (!hasUsableAudio) {
                    withContext(Dispatchers.Main) {
                        onAmplitude(0f)
                        onNoSpeech()
                    }
                    return@launch
                }

                val wavBytes = wrapPcmAsWav(rawPcm, SAMPLE_RATE, 1, 16)
                DiagnosticsLogger.logSuccess(
                    DiagnosticCategory.VOICE,
                    "Voice Captured",
                    "Captured ${wavBytes.size / 1024} KB WAV audio — sending to Gemini 3.8 Live"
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
                runCatching {
                    if (recorder?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                }
                runCatching { recorder?.release() }
            }
        }
    }

    /** Stops recording early and sends whatever was just spoken immediately. */
    fun finishAndSend() {
        manualFinishRequested = true
    }

    /** Aborts recording without sending audio. */
    fun cancel() {
        cancelled = true
        recordJob?.cancel()
        recordJob = null
    }

    private fun createBestRecorder(bufferSize: Int): AudioRecord? {
        val sources = listOf(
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

        // RIFF header
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        writeIntLE(header, 4, totalDataLen)
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()

        // fmt chunk
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        writeIntLE(header, 16, 16) // PCM chunk size
        writeShortLE(header, 20, 1) // AudioFormat = PCM
        writeShortLE(header, 22, channels)
        writeIntLE(header, 24, sampleRate)
        writeIntLE(header, 28, byteRate)
        writeShortLE(header, 32, blockAlign)
        writeShortLE(header, 34, bitsPerSample)

        // data chunk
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
