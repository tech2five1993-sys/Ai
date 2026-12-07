package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.DiagnosticCategory
import com.example.core.DiagnosticEntry
import com.example.core.DiagnosticSeverity
import com.example.core.DiagnosticsLogger
import com.example.ui.components.GlowStatusChip
import com.example.ui.components.YasminGlowCard
import com.example.ui.theme.AmberPending
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.AmethystSurfaceHigh
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class LogFilter(val label: String) {
    ALL("All"),
    ERRORS("Errors"),
    VOICE("Voice"),
    AI("AI"),
    SYSTEM("System")
}

/**
 * Settings -> Problem Diagnostics & Logs screen.
 * Shows live system health checks, exact error details, and simple Hindi fix instructions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsSubPanel(viewModel: YasminViewModel) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val entries by DiagnosticsLogger.entries.collectAsStateWithLifecycle()
    val health by DiagnosticsLogger.health.collectAsStateWithLifecycle()
    val latency by viewModel.voiceLatency.collectAsStateWithLifecycle()

    var selectedFilter by remember { mutableStateOf(LogFilter.ALL) }
    val timeFormatter = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LaunchedEffect(Unit) {
        if (health.lastCheckedAt == 0L) {
            viewModel.runFullSelfCheck()
        }
    }

    val filtered = remember(entries, selectedFilter) {
        entries.filter { e ->
            when (selectedFilter) {
                LogFilter.ALL -> true
                LogFilter.ERRORS -> e.severity == DiagnosticSeverity.ERROR || e.severity == DiagnosticSeverity.WARNING
                LogFilter.VOICE -> e.category == DiagnosticCategory.VOICE || e.category == DiagnosticCategory.TTS
                LogFilter.AI -> e.category == DiagnosticCategory.GEMINI || e.category == DiagnosticCategory.GROQ
                LogFilter.SYSTEM -> e.category == DiagnosticCategory.SYSTEM || e.category == DiagnosticCategory.AVATAR
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Real-Time Voice Latency Profiler Card
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Speed, contentDescription = null, tint = EmeraldOnline)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Real-Time Voice Latency Profiler",
                        style = MaterialTheme.typography.titleMedium,
                        color = StarlightWhite,
                        fontWeight = FontWeight.Bold
                    )
                }
                GlowStatusChip(
                    text = if (latency.wsConnected) "WS LIVE" else "READY",
                    color = if (latency.wsConnected) EmeraldOnline else TelemetryCyan
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Transport: ${latency.transportMode}${if (latency.activeModel.isNotBlank()) " · ${latency.activeModel.substringAfterLast("/")}" else ""}",
                style = MaterialTheme.typography.labelSmall,
                color = TelemetryCyan
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LatencyMetricChip(
                    label = "WS Connect",
                    value = if (latency.wsConnectMs > 0L) "${latency.wsConnectMs}ms" else "--",
                    modifier = Modifier.weight(1f)
                )
                LatencyMetricChip(
                    label = "First Byte",
                    value = if (latency.lastFirstByteMs > 0L) "${latency.lastFirstByteMs}ms" else "--",
                    modifier = Modifier.weight(1f)
                )
                LatencyMetricChip(
                    label = "First Audio",
                    value = if (latency.lastFirstAudioMs > 0L) "${latency.lastFirstAudioMs}ms" else "--",
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LatencyMetricChip(
                    label = "Avg Audio",
                    value = if (latency.averageFirstAudioMs > 0L) "${latency.averageFirstAudioMs}ms" else "--",
                    modifier = Modifier.weight(1f)
                )
                LatencyMetricChip(
                    label = "Barge-In Stop",
                    value = if (latency.lastBargeInStopMs > 0L) "${latency.lastBargeInStopMs}ms" else "--",
                    modifier = Modifier.weight(1f)
                )
                LatencyMetricChip(
                    label = "Turns",
                    value = "${latency.completedTurns}",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Health Checklist Card
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.BugReport, contentDescription = null, tint = TelemetryCyan)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Live System Health Check",
                        style = MaterialTheme.typography.titleMedium,
                        color = StarlightWhite,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (health.isChecking) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ElectricViolet)
                }
            }
            Spacer(Modifier.height(10.dp))

            HealthCheckRow("Internet Connection", health.internetConnected, if (health.internetConnected) "Online" else "Offline — Wi-Fi/Mobile data on karein")
            HealthCheckRow("Microphone Permission", health.micPermissionGranted, if (health.micPermissionGranted) "Granted (Direct Live Mic Ready)" else "Not granted yet")
            HealthCheckRow("Gemini 3.8 Live AI", health.geminiReady, health.geminiSummary)
            HealthCheckRow("Speaker / Android TTS", health.ttsReady, if (health.ttsReady) "Ready to speak" else "Initializing / check device TTS")
            HealthCheckRow("3D Talking Avatar", health.avatarWebGlReady, if (health.avatarWebGlReady) "Active" else "Opens on Home / Live Talk")
            HealthCheckRow("Encrypted Keystore Vault", health.keystoreReady, if (health.keystoreReady) "AES-256-GCM Active" else "Unavailable")

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { viewModel.runFullSelfCheck() },
                enabled = !health.isChecking,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("diagnostics_run_self_check")
            ) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (health.isChecking) "Checking all systems..." else "Run Full Self-Check", fontWeight = FontWeight.SemiBold)
            }
        }

        // Actions & Filter Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    clipboard.setText(AnnotatedString(DiagnosticsLogger.exportTextReport()))
                    Toast.makeText(context, "Diagnostic report copied!", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier.weight(1f).testTag("diagnostics_copy_report")
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Copy Report")
            }
            OutlinedButton(
                onClick = { DiagnosticsLogger.clear() },
                modifier = Modifier.weight(1f).testTag("diagnostics_clear_logs")
            ) {
                Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp), tint = NeonRoseError)
                Spacer(Modifier.width(6.dp))
                Text("Clear Logs", color = NeonRoseError)
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LogFilter.entries.forEach { f ->
                FilterChip(
                    selected = selectedFilter == f,
                    onClick = { selectedFilter = f },
                    label = { Text(f.label) }
                )
            }
        }

        // Event & Error Cards
        if (filtered.isEmpty()) {
            YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Koi error log nahi mila — sab theek chal raha hai!",
                    style = MaterialTheme.typography.titleSmall,
                    color = EmeraldOnline
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Jab bhi koi voice, API key, ya network issue aayega, uska exact reason aur Hindi solution yahan turant dikhega.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MistLavender
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                filtered.forEach { entry ->
                    DiagnosticLogCard(
                        entry = entry,
                        formattedTime = timeFormatter.format(Date(entry.timestamp))
                    )
                }
            }
        }
    }
}

@Composable
private fun HealthCheckRow(label: String, ok: Boolean, detail: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (ok) Icons.Filled.CheckCircle else Icons.Filled.Error,
            contentDescription = null,
            tint = if (ok) EmeraldOnline else AmberPending,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleSmall, color = StarlightWhite)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MistLavender)
        }
    }
}

@Composable
private fun DiagnosticLogCard(entry: DiagnosticEntry, formattedTime: String) {
    val accent = when (entry.severity) {
        DiagnosticSeverity.ERROR -> NeonRoseError
        DiagnosticSeverity.WARNING -> AmberPending
        DiagnosticSeverity.SUCCESS -> EmeraldOnline
        DiagnosticSeverity.INFO -> TelemetryCyan
    }
    val icon = when (entry.severity) {
        DiagnosticSeverity.ERROR -> Icons.Filled.Error
        DiagnosticSeverity.WARNING -> Icons.Filled.Warning
        DiagnosticSeverity.SUCCESS -> Icons.Filled.CheckCircle
        DiagnosticSeverity.INFO -> Icons.Filled.Info
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(18.dp)),
        shape = RoundedCornerShape(18.dp),
        color = AmethystSurface
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                    }
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = StarlightWhite,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                GlowStatusChip(text = entry.category.label, color = accent)
            }

            if (entry.detail.isNotBlank()) {
                Text(
                    text = entry.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MistLavender
                )
            }

            if (entry.hindiFixHint.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = AmethystSurfaceHigh
                ) {
                    Text(
                        text = "Solution: ${entry.hindiFixHint}",
                        style = MaterialTheme.typography.bodySmall,
                        color = PlasmaOrchid,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Text(
                text = formattedTime,
                style = MaterialTheme.typography.labelSmall,
                color = MistLavender.copy(alpha = 0.65f)
            )
        }
    }
}

@Composable
private fun LatencyMetricChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .border(1.dp, GlowingBorderColor.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp),
        color = AmethystSurfaceHigh
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                color = StarlightWhite,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MistLavender
            )
        }
    }
}

