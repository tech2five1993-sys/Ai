package com.example.core

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

enum class DiagnosticSeverity(val label: String) {
    SUCCESS("OK"),
    INFO("INFO"),
    WARNING("WARN"),
    ERROR("ERROR")
}

enum class DiagnosticCategory(val label: String) {
    VOICE("Voice"),
    GEMINI("Gemini AI"),
    GROQ("Groq"),
    TTS("Speaker/TTS"),
    AVATAR("3D Avatar"),
    SYSTEM("System")
}

data class DiagnosticEntry(
    val id: Long,
    val timestamp: Long,
    val severity: DiagnosticSeverity,
    val category: DiagnosticCategory,
    val title: String,
    val detail: String,
    val hindiFixHint: String = ""
)

data class SystemHealthReport(
    val lastCheckedAt: Long = 0L,
    val isChecking: Boolean = false,
    val internetConnected: Boolean = true,
    val micPermissionGranted: Boolean = false,
    val geminiReady: Boolean = false,
    val geminiSummary: String = "Tap 'Run Full Self-Check' to test Gemini 3.8 Live",
    val ttsReady: Boolean = false,
    val avatarWebGlReady: Boolean = false,
    val keystoreReady: Boolean = false,
    val directAudioMicReady: Boolean = true
)

/**
 * Centralized real-time diagnostic & error log recorder for YASMIN AI.
 * Captures Voice, Gemini 3.8 Live, Groq, TTS, 3D Avatar, and System events with
 * plain Hindi fix guidance so users can inspect any issue inside Settings.
 */
object DiagnosticsLogger {
    private const val TAG = "YasminDiagnostics"
    private const val MAX_ENTRIES = 120
    private val idCounter = AtomicLong(1L)

    private val _entries = MutableStateFlow<List<DiagnosticEntry>>(emptyList())
    val entries: StateFlow<List<DiagnosticEntry>> = _entries.asStateFlow()

    private val _health = MutableStateFlow(SystemHealthReport())
    val health: StateFlow<SystemHealthReport> = _health.asStateFlow()

    fun log(
        severity: DiagnosticSeverity,
        category: DiagnosticCategory,
        title: String,
        detail: String,
        hindiFixHint: String = ""
    ) {
        val entry = DiagnosticEntry(
            id = idCounter.getAndIncrement(),
            timestamp = System.currentTimeMillis(),
            severity = severity,
            category = category,
            title = title,
            detail = detail,
            hindiFixHint = hindiFixHint
        )
        val updated = (listOf(entry) + _entries.value).take(MAX_ENTRIES)
        _entries.value = updated

        when (severity) {
            DiagnosticSeverity.ERROR -> Log.e(TAG, "[${category.label}] $title: $detail")
            DiagnosticSeverity.WARNING -> Log.w(TAG, "[${category.label}] $title: $detail")
            else -> Log.d(TAG, "[${category.label}] $title: $detail")
        }
    }

    fun logError(category: DiagnosticCategory, title: String, detail: String, hindiFixHint: String = "") =
        log(DiagnosticSeverity.ERROR, category, title, detail, hindiFixHint)

    fun logWarning(category: DiagnosticCategory, title: String, detail: String, hindiFixHint: String = "") =
        log(DiagnosticSeverity.WARNING, category, title, detail, hindiFixHint)

    fun logSuccess(category: DiagnosticCategory, title: String, detail: String = "") =
        log(DiagnosticSeverity.SUCCESS, category, title, detail)

    fun logInfo(category: DiagnosticCategory, title: String, detail: String = "") =
        log(DiagnosticSeverity.INFO, category, title, detail)

    fun updateHealth(transform: (SystemHealthReport) -> SystemHealthReport) {
        _health.value = transform(_health.value)
    }

    fun clear() {
        _entries.value = emptyList()
    }

    fun exportTextReport(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
        val h = _health.value
        return buildString {
            appendLine("=== YASMIN AI DIAGNOSTIC REPORT ===")
            appendLine("Generated: ${fmt.format(Date())}")
            appendLine("Internet: ${if (h.internetConnected) "Online" else "Offline"}")
            appendLine("Microphone Permission: ${if (h.micPermissionGranted) "Granted" else "Missing"}")
            appendLine("Gemini 3.8 Live AI: ${if (h.geminiReady) "Ready" else "Issue"} (${h.geminiSummary})")
            appendLine("Android TTS Speaker: ${if (h.ttsReady) "Ready" else "Not Ready"}")
            appendLine("3D Avatar WebGL: ${if (h.avatarWebGlReady) "Ready" else "Fallback/Idle"}")
            appendLine("Keystore Vault: ${if (h.keystoreReady) "Active" else "Unavailable"}")
            appendLine()
            appendLine("--- Recent Logs (${_entries.value.size}) ---")
            _entries.value.forEach { e ->
                appendLine("[${fmt.format(Date(e.timestamp))}] [${e.severity.label}] [${e.category.label}] ${e.title}")
                if (e.detail.isNotBlank()) appendLine("  Detail: ${e.detail}")
                if (e.hindiFixHint.isNotBlank()) appendLine("  Fix: ${e.hindiFixHint}")
            }
        }
    }
}
