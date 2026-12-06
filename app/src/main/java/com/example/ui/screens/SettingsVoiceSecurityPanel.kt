package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.YasminGlowCard
import com.example.ui.theme.AmberPending
import com.example.ui.theme.AmethystSurfaceHigh
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.NeumorphicOnAccentWhite
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel

/**
 * Settings -> Voice Security:
 * - 5-Sample Owner Voice Lock enrollment (1/5 .. 5/5) + Reset/Re-record + Live Test
 * - Hardware NoiseSuppressor & AcousticEchoCanceler background noise filter
 */
@Composable
fun VoiceSecuritySubPanel(viewModel: YasminViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val enroll by viewModel.voiceEnrollment.collectAsStateWithLifecycle()

    val isEnrolled = settings.ownerVoiceprintJson.isNotBlank() && settings.enrolledVoiceSamplesCount >= 5
    val currentCount = if (isEnrolled && enroll.recordedCount == 0) 5 else enroll.recordedCount

    val micPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.recordNextVoiceSample()
        }
    }

    fun requestAndRecordSample() {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            viewModel.recordNextVoiceSample()
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // Master Toggles Card: Owner Voice Lock + Background Noise Filter
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Owner Voice Lock",
                        style = MaterialTheme.typography.titleMedium,
                        color = StarlightWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isEnrolled) "Sirf aapki awaaz match hone par hi Yasmin respond karegi"
                        else "Pehle niche 5 baar apni awaaz record karke Voiceprint save karein",
                        style = MaterialTheme.typography.bodySmall,
                        color = MistLavender
                    )
                }
                Switch(
                    checked = settings.voiceLockEnabled && isEnrolled,
                    enabled = isEnrolled,
                    onCheckedChange = { enabled ->
                        viewModel.updateSettings { it.copy(voiceLockEnabled = enabled) }
                    },
                    modifier = Modifier.testTag("toggle_owner_voice_lock")
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Background Noise Cancellation",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StarlightWhite,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Android NoiseSuppressor + Echo Canceler (pankha, TV aur shor ignore karega)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MistLavender
                    )
                }
                Switch(
                    checked = settings.noiseCancellationEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.updateSettings { it.copy(noiseCancellationEnabled = enabled) }
                    },
                    modifier = Modifier.testTag("toggle_noise_cancellation")
                )
            }

            if (isEnrolled) {
                Spacer(Modifier.height(10.dp))
                Text(
                    "Voice Match Strictness: ${(settings.voiceLockSensitivity * 100).toInt()}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = TelemetryCyan
                )
                Slider(
                    value = settings.voiceLockSensitivity,
                    onValueChange = { v -> viewModel.updateSettings { it.copy(voiceLockSensitivity = v) } },
                    valueRange = 0.58f..0.85f
                )
            }
        }

        // 5-Sample Owner Voice Enrollment Card
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (isEnrolled) Icons.Filled.VerifiedUser else Icons.Filled.GraphicEq,
                        contentDescription = null,
                        tint = if (isEnrolled) EmeraldOnline else PlasmaOrchid,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "5-Sample Voice Enrollment",
                        style = MaterialTheme.typography.titleMedium,
                        color = StarlightWhite,
                        fontWeight = FontWeight.Bold
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = (if (currentCount >= 5) EmeraldOnline else AmberPending).copy(alpha = 0.2f)
                ) {
                    Text(
                        text = "$currentCount / 5",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (currentCount >= 5) EmeraldOnline else AmberPending,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = "Niche mic button dabakar 5 baar saaf awaaz mein bolein: \"${settings.wakeWord}\"",
                style = MaterialTheme.typography.bodySmall,
                color = MistLavender
            )

            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (currentCount / 5f).coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
                color = if (currentCount >= 5) EmeraldOnline else ElectricViolet,
                trackColor = AmethystSurfaceHigh
            )

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                for (i in 1..5) {
                    val done = i <= currentCount
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(
                                    if (done) EmeraldOnline.copy(alpha = 0.22f)
                                    else AmethystSurfaceHigh
                                )
                                .border(
                                    1.dp,
                                    if (done) EmeraldOnline else GlowingBorderColor,
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (done) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = EmeraldOnline, modifier = Modifier.size(20.dp))
                            } else {
                                Text("$i", style = MaterialTheme.typography.labelMedium, color = MistLavender)
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text("#$i", style = MaterialTheme.typography.labelSmall, color = MistLavender)
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Big Animated Mic Capture Button
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val activeRingSize = (82 + (enroll.liveAmplitude * 18)).dp
                Box(
                    modifier = Modifier
                        .size(activeRingSize)
                        .clip(CircleShape)
                        .background(
                            if (enroll.isRecording) TelemetryCyan.copy(alpha = 0.25f)
                            else ElectricViolet.copy(alpha = 0.16f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    if (enroll.isRecording) listOf(TelemetryCyan, ElectricViolet)
                                    else listOf(ElectricViolet, Color(0xFF3962D6))
                                )
                            )
                            .border(2.dp, NeumorphicOnAccentWhite.copy(alpha = 0.7f), CircleShape)
                            .clickable(enabled = !enroll.isRecording && currentCount < 5) {
                                requestAndRecordSample()
                            }
                            .testTag("record_voice_sample_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = "Record sample",
                            tint = NeumorphicOnAccentWhite,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = enroll.statusMessage.ifBlank {
                    if (isEnrolled) "Owner Voiceprint saved! Ab sirf aapki awaaz par Voice Lock kaam karega."
                    else "Tap Mic to record sample ${currentCount + 1} of 5"
                },
                style = MaterialTheme.typography.bodySmall,
                color = when {
                    enroll.isError -> NeonRoseError
                    isEnrolled -> EmeraldOnline
                    enroll.isRecording -> TelemetryCyan
                    else -> StarlightWhite
                },
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isEnrolled) {
                    Button(
                        onClick = { viewModel.testOwnerVoiceMatch() },
                        enabled = !enroll.isRecording,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                        shape = RoundedCornerShape(999.dp),
                        modifier = Modifier.weight(1f).testTag("test_owner_voice_btn")
                    ) {
                        Text("Test My Voice")
                    }
                }
                OutlinedButton(
                    onClick = { viewModel.resetOwnerVoiceprint() },
                    enabled = !enroll.isRecording,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.weight(1f).testTag("reset_voiceprint_btn")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reset / Re-record")
                }
            }
        }
    }
}
