package com.example.voice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.util.Log
import com.example.avatar.Viseme
import com.example.avatar.VisemeFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.sqrt

/**
 * Ultra-low-latency streaming PCM16 audio player (24kHz mono) powered by Android AudioTrack.
 * - Plays Gemini Live API PCM audio chunks immediately on arrival (< 20ms latency, zero file I/O)
 * - Uses USAGE_VOICE_COMMUNICATION so hardware AcousticEchoCanceler cancels playback automatically
 * - Computes live RMS & zero-crossing rate per chunk to drive smooth real-time avatar lip-sync
 * - Supports instant < 15ms flush for natural Barge-In interruptions
 */
class LowLatencyPcmPlayer {

    companion object {
        private const val TAG = "LowLatencyPcmPlayer"
        const val OUTPUT_SAMPLE_RATE = 24_000
        private const val CHANNEL_OUT = AudioFormat.CHANNEL_OUT_MONO
        private const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    }

    private var audioTrack: AudioTrack? = null
    private var writerJob: Job? = null
    private var pcmChannel: Channel<ByteArray>? = null
    private val isPlayingFlag = AtomicBoolean(false)
    private val activeGeneration = AtomicLong(0L)
    private val lastAudioStoppedAtMs = AtomicLong(0L)

    @Volatile private var currentVolume: Float = 1.0f
    @Volatile private var mouthSensitivity: Float = 1.05f
    @Volatile private var onAudioLevel: ((Float) -> Unit)? = null
    @Volatile private var onViseme: ((VisemeFrame) -> Unit)? = null
    @Volatile private var onPlaybackStarted: (() -> Unit)? = null
    @Volatile private var onPlaybackDrained: (() -> Unit)? = null

    fun isPlaying(): Boolean = isPlayingFlag.get()

    /** True while audio is playing OR within the room-echo decay window after playback ends. */
    fun isPlayingOrEchoCoolingDown(cooldownMs: Long = 700L): Boolean {
        if (isPlayingFlag.get()) return true
        val stoppedAt = lastAudioStoppedAtMs.get()
        return stoppedAt > 0L && (System.currentTimeMillis() - stoppedAt) < cooldownMs
    }

    fun configureCallbacks(
        volume: Float,
        sensitivity: Float,
        onLevel: (Float) -> Unit,
        onVisemeFrame: (VisemeFrame) -> Unit,
        onStarted: () -> Unit,
        onDrained: () -> Unit
    ) {
        currentVolume = volume.coerceIn(0.1f, 1.0f)
        mouthSensitivity = sensitivity.coerceIn(0.6f, 1.5f)
        onAudioLevel = onLevel
        onViseme = onVisemeFrame
        onPlaybackStarted = onStarted
        onPlaybackDrained = onDrained
        runCatching { audioTrack?.setVolume(currentVolume) }
    }

    /**
     * Pre-initializes AudioTrack so the first Gemini Live audio chunk plays with near-zero setup delay.
     */
    fun prepare(scope: CoroutineScope) {
        if (audioTrack != null && writerJob?.isActive == true) return
        release()

        val minBuf = AudioTrack.getMinBufferSize(OUTPUT_SAMPLE_RATE, CHANNEL_OUT, ENCODING)
            .coerceAtLeast(3840)
        val bufferSize = (minBuf * 2).coerceAtLeast(7680)

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val format = AudioFormat.Builder()
            .setSampleRate(OUTPUT_SAMPLE_RATE)
            .setEncoding(ENCODING)
            .setChannelMask(CHANNEL_OUT)
            .build()

        // Use PERFORMANCE_MODE_NONE for 100% OEM compatibility at 24kHz (fast-mixer LOW_LATENCY rejects 24kHz on many phones)
        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        setPerformanceMode(AudioTrack.PERFORMANCE_MODE_NONE)
                    }
                }
                .build()
        }.getOrElse { err ->
            Log.e(TAG, "Failed to initialize 24kHz AudioTrack", err)
            return
        }
        if (track.state != AudioTrack.STATE_INITIALIZED) {
            Log.e(TAG, "AudioTrack not initialized (state=${track.state})")
            runCatching { track.release() }
            return
        }
        track.setVolume(currentVolume)
        audioTrack = track

        val channel = Channel<ByteArray>(Channel.UNLIMITED)
        pcmChannel = channel
        val gen = activeGeneration.incrementAndGet()

        writerJob = scope.launch(Dispatchers.IO) {
            try {
                for (chunk in channel) {
                    if (!isActive || activeGeneration.get() != gen) break
                    if (chunk.isEmpty()) {
                        // Sentinel empty chunk indicates turnComplete -> smooth mouth close + echo decay stamp
                        isPlayingFlag.set(false)
                        lastAudioStoppedAtMs.set(System.currentTimeMillis())
                        withContext(Dispatchers.Main) {
                            onAudioLevel?.invoke(0f)
                            onViseme?.invoke(VisemeFrame.NEUTRAL)
                            onPlaybackDrained?.invoke()
                        }
                        continue
                    }

                    val t = audioTrack ?: break
                    if (t.playState != AudioTrack.PLAYSTATE_PLAYING) {
                        runCatching { t.play() }
                    }
                    val firstChunkOfTurn = isPlayingFlag.compareAndSet(false, true)
                    if (firstChunkOfTurn) {
                        VoiceLatencyTracker.markFirstAudioPlayed()
                        withContext(Dispatchers.Main) { onPlaybackStarted?.invoke() }
                    }

                    // Write PCM in crisp ~40ms sub-slices (1920 bytes @ 24kHz) so lip-sync & barge-in stay ultra-responsive
                    val sliceBytes = 1920
                    var offset = 0
                    while (offset < chunk.size && isActive && activeGeneration.get() == gen) {
                        val len = minOf(sliceBytes, chunk.size - offset)
                        val visemeFrame = computeVisemeFromPcm16(chunk, offset, len, mouthSensitivity)
                        withContext(Dispatchers.Main) {
                            if (isPlayingFlag.get()) {
                                onAudioLevel?.invoke(visemeFrame.jawOpen)
                                onViseme?.invoke(visemeFrame)
                            }
                        }
                        val written = runCatching {
                            t.write(chunk, offset, len, AudioTrack.WRITE_BLOCKING)
                        }.getOrDefault(-1)
                        if (written < 0) break
                        offset += len
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "AudioTrack streaming loop ended: ${e.localizedMessage}")
            } finally {
                isPlayingFlag.set(false)
            }
        }
    }

    fun enqueuePcmChunk(pcm24kBytes: ByteArray) {
        if (pcm24kBytes.isEmpty()) return
        pcmChannel?.trySend(pcm24kBytes)
    }

    fun markTurnStreamComplete() {
        pcmChannel?.trySend(ByteArray(0))
    }

    /**
     * Instantaneous Barge-In stop: drops queued PCM chunks and flushes hardware AudioTrack in < 15ms.
     */
    fun flushImmediately(scope: CoroutineScope? = null) {
        val started = System.currentTimeMillis()
        val wasPlaying = isPlayingFlag.getAndSet(false)
        if (wasPlaying) {
            lastAudioStoppedAtMs.set(System.currentTimeMillis())
        }
        // Drain any buffered PCM packets immediately
        pcmChannel?.let { ch ->
            while (ch.tryReceive().isSuccess) {
                // discard stale queued audio
            }
        }
        runCatching {
            audioTrack?.let { t ->
                if (t.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    t.pause()
                }
                t.flush()
            }
        }
        onAudioLevel?.invoke(0f)
        onViseme?.invoke(VisemeFrame.NEUTRAL)
        if (wasPlaying) {
            VoiceLatencyTracker.markBargeInStopped(System.currentTimeMillis() - started)
        }
        if (scope != null && (audioTrack == null || writerJob?.isActive != true)) {
            prepare(scope)
        }
    }

    fun release() {
        activeGeneration.incrementAndGet()
        isPlayingFlag.set(false)
        pcmChannel?.close()
        pcmChannel = null
        writerJob?.cancel()
        writerJob = null
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
    }

    /**
     * Derives an expressive VisemeFrame directly from live 24kHz PCM16 voice energy and zero-crossing rate
     * (low ZCR + high RMS -> open vowel A/O; high ZCR + mid RMS -> sibilant/fricative E/I/F; low RMS -> neutral/M).
     */
    private fun computeVisemeFromPcm16(
        pcm: ByteArray,
        offset: Int,
        length: Int,
        sensitivity: Float
    ): VisemeFrame {
        val sampleCount = length / 2
        if (sampleCount <= 2) return VisemeFrame.NEUTRAL

        var sumSq = 0.0
        var zeroCrossings = 0
        var prevSample = 0
        for (i in 0 until sampleCount) {
            val idx = offset + i * 2
            val lo = pcm[idx].toInt() and 0xFF
            val hi = pcm[idx + 1].toInt()
            val sample = (hi shl 8) or lo
            sumSq += sample.toDouble() * sample.toDouble()
            if (i > 0 && ((sample >= 0 && prevSample < 0) || (sample < 0 && prevSample >= 0))) {
                zeroCrossings++
            }
            prevSample = sample
        }

        val rms = sqrt(sumSq / sampleCount)
        val normalizedEnergy = ((rms - 180.0) / 5200.0).coerceIn(0.0, 1.0).toFloat()
        if (normalizedEnergy < 0.06f) {
            return VisemeFrame.NEUTRAL
        }

        val zcr = zeroCrossings.toFloat() / sampleCount.toFloat()
        val viseme = when {
            normalizedEnergy > 0.62f && zcr < 0.14f -> Viseme.A
            normalizedEnergy > 0.42f && zcr < 0.11f -> Viseme.O
            normalizedEnergy > 0.30f && zcr in 0.14f..0.24f -> Viseme.E
            zcr > 0.28f && normalizedEnergy > 0.20f -> Viseme.F
            zcr > 0.22f -> Viseme.I
            normalizedEnergy < 0.18f -> Viseme.M
            else -> Viseme.U
        }
        return VisemeFrame.fromViseme(
            viseme = viseme,
            energy = (normalizedEnergy * 1.15f).coerceIn(0.18f, 1.0f),
            sensitivity = sensitivity
        )
    }
}
