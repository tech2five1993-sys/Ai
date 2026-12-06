package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.GlowStatusChip
import com.example.ui.components.YasminGlowCard
import com.example.ui.theme.AmethystSurfaceHigh
import com.example.ui.theme.DimIndigoOutline
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.NeumorphicOnAccentWhite
import com.example.ui.theme.StarlightWhite
import com.example.viewmodel.YasminViewModel

/**
 * Settings -> Skills Manager:
 * - Import real Skills directly from any GitHub URL (blob or raw markdown/JSON)
 * - Add custom Skills with Trigger phrases & Instructions
 * - Run any Skill live or delete it (100% persisted in Room DB & injected into YASMIN's AI Brain)
 */
@Composable
fun SkillsManagerSubPanel(
    viewModel: YasminViewModel,
    onSkillExecuted: () -> Unit = {}
) {
    val context = LocalContext.current
    val skills by viewModel.savedSkills.collectAsStateWithLifecycle()
    val importStatus by viewModel.skillImportStatus.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImportingSkill.collectAsStateWithLifecycle()

    var githubUrl by remember { mutableStateOf("") }
    var skillTitle by remember { mutableStateOf("") }
    var skillTriggers by remember { mutableStateOf("") }
    var skillInstructions by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. Import Skill from GitHub URL
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CloudDownload, contentDescription = null, tint = ElectricViolet)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Import Skill from GitHub",
                    style = MaterialTheme.typography.titleMedium,
                    color = StarlightWhite,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Koi bhi GitHub skill file (.md, .txt, .json) ka link paste karein — YASMIN use turant download karke active skill bana legi.",
                style = MaterialTheme.typography.bodySmall,
                color = MistLavender
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = githubUrl,
                onValueChange = { githubUrl = it },
                label = { Text("GitHub Skill URL (github.com/.../blob/...)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("github_skill_url_input")
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    if (githubUrl.isBlank()) {
                        Toast.makeText(context, "Pehle GitHub URL paste karein.", Toast.LENGTH_SHORT).show()
                    } else {
                        viewModel.importSkillFromGitHub(githubUrl)
                    }
                },
                enabled = !isImporting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricViolet,
                    contentColor = NeumorphicOnAccentWhite
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("import_github_skill_btn")
            ) {
                if (isImporting) {
                    CircularProgressIndicator(
                        color = NeumorphicOnAccentWhite,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Importing from GitHub...")
                } else {
                    Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Import & Connect GitHub Skill")
                }
            }
            if (!importStatus.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = importStatus.orEmpty(),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (importStatus?.startsWith("Import failed") == true) NeonRoseError else EmeraldOnline
                )
            }
        }

        // 2. Add Custom Skill Manually
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = ElectricViolet)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Create Custom Skill",
                    style = MaterialTheme.typography.titleMedium,
                    color = StarlightWhite,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = skillTitle,
                onValueChange = { skillTitle = it },
                label = { Text("Skill Name (e.g. Morning Briefing, Coding Helper)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("custom_skill_title_input")
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = skillTriggers,
                onValueChange = { skillTriggers = it },
                label = { Text("Trigger Keywords (comma-separated)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("custom_skill_triggers_input")
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = skillInstructions,
                onValueChange = { skillInstructions = it },
                label = { Text("Skill Instructions (YASMIN ko kya aur kaise karna hai)") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth().testTag("custom_skill_instructions_input")
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    if (skillTitle.isBlank() || skillInstructions.isBlank()) {
                        Toast.makeText(context, "Skill Name aur Instructions dono bhariye.", Toast.LENGTH_SHORT).show()
                    } else {
                        viewModel.addCustomSkill(skillTitle, skillTriggers, skillInstructions)
                        skillTitle = ""
                        skillTriggers = ""
                        skillInstructions = ""
                        Toast.makeText(context, "Skill saved & connected to YASMIN!", Toast.LENGTH_SHORT).show()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricViolet,
                    contentColor = NeumorphicOnAccentWhite
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("save_custom_skill_btn")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save & Activate Skill")
            }
        }

        // 3. Active Saved Skills List
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Active Skills (${skills.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = StarlightWhite,
                    fontWeight = FontWeight.Bold
                )
                GlowStatusChip(text = "Auto-Connected", color = EmeraldOnline)
            }
            Spacer(Modifier.height(10.dp))
            if (skills.isEmpty()) {
                Text(
                    text = "Abhi koi skill add nahi hai. Upar se GitHub link import karein ya apni nayi skill banayein.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MistLavender
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    skills.forEach { skill ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            color = AmethystSurfaceHigh,
                            border = BorderStroke(1.dp, DimIndigoOutline)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = skill.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = StarlightWhite,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (skill.keywords.isNotBlank()) {
                                        Text(
                                            text = "Triggers: ${skill.keywords}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ElectricViolet
                                        )
                                    }
                                    Text(
                                        text = skill.content.take(140),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MistLavender
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        viewModel.runSkillNow(skill)
                                        onSkillExecuted()
                                    },
                                    modifier = Modifier.testTag("run_skill_${skill.id}")
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = "Run skill", tint = EmeraldOnline)
                                }
                                IconButton(
                                    onClick = { viewModel.deleteMemory(skill.id) },
                                    modifier = Modifier.testTag("delete_skill_${skill.id}")
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete skill", tint = NeonRoseError)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
