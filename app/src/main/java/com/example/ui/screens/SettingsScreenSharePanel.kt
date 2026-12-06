package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.AddTask
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.StopScreenShare
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.ScreenTaskExecutor
import com.example.automation.ScreenShareService
import com.example.ui.components.GlowStatusChip
import com.example.ui.components.YasminGlowCard
import com.example.ui.theme.AmberPending
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel

/**
 * Settings -> Screen Share & Remembered Tasks Hub.
 * Lets the user share their screen live via Android MediaProjection, enable Accessibility
 * Screen Control, teach Yasmin screen tasks to remember permanently, and trigger them
 * anytime via voice or one-tap execution.
 */
@Composable
fun ScreenShareSubPanel(viewModel: YasminViewModel) {
    val context = LocalContext.current
    val isSharing by viewModel.isScreenSharing.collectAsStateWithLifecycle()
    val previewBitmap by viewModel.latestSharedScreen.collectAsStateWithLifecycle()
    val shareStatus by viewModel.screenShareStatus.collectAsStateWithLifecycle()
    val accActive by viewModel.accessibilityActive.collectAsStateWithLifecycle()
    val isRunningTask by viewModel.isRunningScreenTask.collectAsStateWithLifecycle()
    val taskStatus by viewModel.screenTaskStatus.collectAsStateWithLifecycle()
    val savedTasks by viewModel.savedScreenTasks.collectAsStateWithLifecycle()

    var quickCommand by remember { mutableStateOf("") }
    var newTaskTitle by remember { mutableStateOf("") }
    var newTaskInstructions by remember { mutableStateOf("") }

    val screenCaptureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            viewModel.startScreenShare(result.resultCode, result.data!!)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Live Screen Sharing Card
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Live Screen Sharing",
                        style = MaterialTheme.typography.titleMedium,
                        color = StarlightWhite,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        shareStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = MistLavender
                    )
                }
                GlowStatusChip(
                    text = if (isSharing) "LIVE" else "OFF",
                    color = if (isSharing) EmeraldOnline else AmberPending
                )
            }

            Spacer(Modifier.height(10.dp))

            if (isSharing && previewBitmap != null) {
                val imgBitmap = remember(previewBitmap) { previewBitmap?.asImageBitmap() }
                if (imgBitmap != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .border(1.dp, TelemetryCyan.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                    ) {
                        Image(
                            bitmap = imgBitmap,
                            contentDescription = "Live shared screen preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(180.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (isSharing) {
                            viewModel.stopScreenShare()
                        } else {
                            screenCaptureLauncher.launch(ScreenShareService.createCaptureIntent(context))
                        }
                    },
                    modifier = Modifier.weight(1f).testTag("screen_share_toggle_btn"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSharing) NeonRoseError else ElectricViolet
                    )
                ) {
                    Icon(
                        imageVector = if (isSharing) Icons.Filled.StopScreenShare else Icons.Filled.ScreenShare,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (isSharing) "Stop Sharing" else "Start Screen Share")
                }

                if (isSharing) {
                    OutlinedButton(
                        onClick = {
                            viewModel.runScreenTaskNow("Meri screen par abhi kya dikh raha hai? Short mein batao.")
                        },
                        enabled = !isRunningTask,
                        modifier = Modifier.testTag("screen_describe_btn")
                    ) {
                        Icon(Icons.Filled.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Dekho")
                    }
                }
            }
        }

        // 2. Accessibility Screen Control Card
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.AccessibilityNew, contentDescription = null, tint = TelemetryCyan)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            "Screen Tap & Control",
                            style = MaterialTheme.typography.titleSmall,
                            color = StarlightWhite,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            if (accActive) "Active — Yasmin screen par tap, type aur scroll kar sakti hai"
                            else "Screen par khud kaam karwane ke liye Accessibility ON karein",
                            style = MaterialTheme.typography.bodySmall,
                            color = MistLavender
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = { viewModel.openAccessibilitySettings() },
                    modifier = Modifier.testTag("screen_share_accessibility_btn")
                ) {
                    Text(if (accActive) "Active" else "Enable")
                }
            }
        }

        // 3. Instant Screen Task Runner Card
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Text(
                "Screen Dekh Kar Kaam Karwayein",
                style = MaterialTheme.typography.titleMedium,
                color = StarlightWhite,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Koi bhi kaam likhein ya Live Voice mein bolein — Yasmin screen dekh kar steps chalayegi.",
                style = MaterialTheme.typography.bodySmall,
                color = MistLavender
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = quickCommand,
                onValueChange = { quickCommand = it },
                label = { Text("Example: YouTube khol kar search par tap karo") },
                modifier = Modifier.fillMaxWidth().testTag("screen_quick_command_input")
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    if (quickCommand.isNotBlank()) {
                        viewModel.runScreenTaskNow(quickCommand.trim())
                    }
                },
                enabled = !isRunningTask && quickCommand.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("screen_run_command_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
            ) {
                if (isRunningTask) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = StarlightWhite)
                    Spacer(Modifier.width(8.dp))
                    Text("Screen par kaam chal raha hai...")
                } else {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Run on Shared Screen")
                }
            }
            if (!taskStatus.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = taskStatus.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = TelemetryCyan
                )
            }
        }

        // 4. Remembered Screen Tasks ("Yaad Rakhne Wale Kaam")
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AddTask, contentDescription = null, tint = EmeraldOnline)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Yaad Rakhne Wale Kaam (Saved Tasks)",
                    style = MaterialTheme.typography.titleMedium,
                    color = StarlightWhite,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                "Yahan ya voice mein ('Yaad rakhna...') bol kar koi bhi kaam save karein. Baad mein bolte hi Yasmin screen share se wahi kaam kar degi!",
                style = MaterialTheme.typography.bodySmall,
                color = MistLavender
            )
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = newTaskTitle,
                onValueChange = { newTaskTitle = it },
                label = { Text("Task Name / Voice Trigger (e.g., Subah Routine)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("screen_task_title_input")
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = newTaskInstructions,
                onValueChange = { newTaskInstructions = it },
                label = { Text("Kya kaam karna hai (e.g., WhatsApp khol kar unread check karo)") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth().testTag("screen_task_steps_input")
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    if (newTaskTitle.isNotBlank() && newTaskInstructions.isNotBlank()) {
                        viewModel.saveScreenTask(newTaskTitle.trim(), newTaskInstructions.trim())
                        newTaskTitle = ""
                        newTaskInstructions = ""
                    }
                },
                enabled = newTaskTitle.isNotBlank() && newTaskInstructions.isNotBlank(),
                modifier = Modifier.fillMaxWidth().testTag("screen_task_save_btn"),
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldOnline)
            ) {
                Text("Save Task in Permanent Memory", color = DeepRoyalContainer, fontWeight = FontWeight.Bold)
            }

            if (savedTasks.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                Text(
                    "Saved Tasks (${savedTasks.size})",
                    style = MaterialTheme.typography.labelMedium,
                    color = TelemetryCyan,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                savedTasks.forEach { task ->
                    val title = ScreenTaskExecutor.cleanTaskTitle(task)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(DeepRoyalContainer.copy(alpha = 0.65f))
                            .border(1.dp, GlowingBorderColor.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                color = StarlightWhite,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = task.content,
                                style = MaterialTheme.typography.bodySmall,
                                color = MistLavender
                            )
                        }
                        IconButton(
                            onClick = {
                                viewModel.runScreenTaskNow("Execute my saved task '$title': ${task.content}")
                            },
                            enabled = !isRunningTask,
                            modifier = Modifier.testTag("run_saved_task_${task.id}")
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Run saved task", tint = EmeraldOnline)
                        }
                        IconButton(
                            onClick = { viewModel.deleteMemory(task.id) },
                            modifier = Modifier.testTag("delete_saved_task_${task.id}")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete saved task", tint = NeonRoseError)
                        }
                    }
                }
            }
        }
    }
}
