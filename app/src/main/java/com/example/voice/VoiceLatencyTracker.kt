package com.example.voice

import android.util.Log
import com.example.core.DiagnosticCategory
import com.example.core.DiagnosticsLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong

data class VoiceLatencySnapshot(
    val transportMode: String = "Gemini Live WebSocket",
    val wsConnected: Boolean = false,
    val activeModel: String = "",
    val wsConnectMs: Long = 0L,
    val lastMicToAiMs: Long = 0L,
    val lastFirstByteMs: Long = 0L,
    val lastFirstAudioMs: Long = 0L,
    val lastTotalTurnMs: Long = 0L,
    val lastBargeInStopMs: Long = 0L,
    val averageFirstAudioMs: Long = 0L,
    val completedTurns: Int = 0
)

/**
 * High-precision latency profiler for YASMIN's real-time voice pipeline.
 * Tracks WebSocket handshake, speech-end-to-send, AI first-byte, audio first-playback,
 * and barge-in stop timings so bottlenecks are immediately visible in Diagnostics.
 */
object VoiceLatencyTracker {
    private const val TAG = "YasminLatency"

    private val _snapshot = MutableStateFlow(VoiceLatencySnapshot())
    val snapshot: StateFlow<VoiceLatencySnapshot> = _snapshot.asStateFlow()

    private val wsStartAtMs = AtomicLong(0L)
    private val turnStartAtMs = AtomicLong(0L)
    private val firstByteAtMs = AtomicLong(0L)
    private val firstAudioAtMs = AtomicLong(0L)
    private var cumulativeFirstAudioMs = 0L
    private var measuredTurns = 0

    fun markWsConnectStart() {
        wsStartAtMs.set(System.currentTimeMillis())
    }

    fun markWsConnected(modelName: String) {
        val started = wsStartAtMs.get()
        val elapsed = if (started > 0L) (System.currentTimeMillis() - started).coerceAtLeast(1L) else 0L
        _snapshot.value = _snapshot.value.copy(
            transportMode = "Gemini Live WebSocket",
            wsConnected = true,
            activeModel = modelName,
            wsConnectMs = elapsed
        )
        Log.i(TAG, "WS connected in ${elapsed}ms ($modelName)")
        DiagnosticsLogger.logSuccess(
            DiagnosticCategory.GEMINI,
            "Gemini Live WebSocket Connected (${elapsed}ms)",
            "Persistent bidirectional audio active on $modelName"
        )
    }

    fun markWsDisconnected(reason: String = "") {
        _snapshot.value = _snapshot.value.copy(wsConnected = false)
        if (reason.isNotBlank()) {
            Log.i(TAG, "WS disconnected: $reason")
        }
    }

    fun markTurnStarted(transport: String, micToSendMs: Long = 0L) {
        val now = System.currentTimeMillis()
        turnStartAtMs.set(now)
        firstByteAtMs.set(0L)
        firstAudioAtMs.set(0L)
        _snapshot.value = _snapshot.value.copy(
            transportMode = transport,
            lastMicToAiMs = micToSendMs.coerceAtLeast(0L)
        )
    }

    fun markFirstAiByte() {
        val start = turnStartAtMs.get()
        if (start <= 0L) return
        if (!firstByteAtMs.compareAndSet(0L, System.currentTimeMillis())) return
        val firstByteLatency = (firstByteAtMs.get() - start).coerceAtLeast(1L)
        _snapshot.value = _snapshot.value.copy(lastFirstByteMs = firstByteLatency)
        Log.i(TAG, "First AI byte latency: ${firstByteLatency}ms (${_snapshot.value.transportMode})")
    }

    fun markFirstAudioPlayed() {
        val start = turnStartAtMs.get()
        if (start <= 0L) return
        if (!firstAudioAtMs.compareAndSet(0L, System.currentTimeMillis())) return
        val firstAudioLatency = (firstAudioAtMs.get() - start).coerceAtLeast(1L)
        synchronized(this) {
            cumulativeFirstAudioMs += firstAudioLatency
            measuredTurns += 1
            val avg = cumulativeFirstAudioMs / measuredTurns
            _snapshot.value = _snapshot.value.copy(
                lastFirstAudioMs = firstAudioLatency,
                averageFirstAudioMs = avg,
                completedTurns = measuredTurns
            )
        }
        Log.i(TAG, "First audio playback latency: ${firstAudioLatency}ms (avg=${_snapshot.value.averageFirstAudioMs}ms)")
    }

    fun markTurnCompleted() {
        val start = turnStartAtMs.getAndSet(0L)
        if (start <= 0L) return
        val total = (System.currentTimeMillis() - start).coerceAtLeast(1L)
        val snap = _snapshot.value.copy(lastTotalTurnMs = total)
        _snapshot.value = snap
        val detail = "${snap.transportMode} · First-Byte ${snap.lastFirstByteMs}ms · First-Audio ${snap.lastFirstAudioMs}ms · Total ${total}ms"
        Log.i(TAG, "Turn complete: $detail")
        DiagnosticsLogger.logInfo(DiagnosticCategory.VOICE, "Voice Latency Measured", detail)
    }

    fun markBargeInStopped(stopMs: Long) {
        val clamped = stopMs.coerceAtLeast(1L)
        _snapshot.value = _snapshot.value.copy(lastBargeInStopMs = clamped)
        Log.i(TAG, "Barge-in playback stop latency: ${clamped}ms")
        DiagnosticsLogger.logInfo(
            DiagnosticCategory.VOICE,
            "Natural Barge-In Triggered",
            "Playback interrupted & flushed in ${clamped}ms"
        )
    }

    fun reset() {
        synchronized(this) {
            cumulativeFirstAudioMs = 0L
            measuredTurns = 0
        }
        wsStartAtMs.set(0L)
        turnStartAtMs.set(0L)
        firstByteAtMs.set(0L)
        firstAudioAtMs.set(0L)
        _snapshot.value = VoiceLatencySnapshot()
    }
}
