package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.GlowStatusChip
import com.example.ui.components.YasminGlowCard
import com.example.ui.theme.AmberPending
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.NeumorphicOnAccentWhite
import com.example.ui.theme.StarlightWhite
import com.example.viewmodel.YasminViewModel

/**
 * Dedicated Connectors Folder:
 * - Google Services Connector (Drive, Gmail, Calendar, Maps + API Key)
 * - Telegram Bot Connector (Encrypted Bot Token + Chat ID + Live Test & Send)
 * - GitHub Connector (Encrypted PAT + Username + Live API Test)
 * - Custom Webhook / n8n / Make Connector (URL + Live POST Test)
 * - Battery & Charging Voice Announcer Controls & Live Test
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConnectorsHubSubPanel(
    viewModel: YasminViewModel,
    onOpenConnectedApps: () -> Unit = {}
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val savedTelegramToken by viewModel.telegramBotToken.collectAsStateWithLifecycle()
    val savedGitHubToken by viewModel.githubToken.collectAsStateWithLifecycle()
    val savedGoogleKey by viewModel.googleConnectorKey.collectAsStateWithLifecycle()
    val statusMsg by viewModel.connectorStatusMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.isConnectorBusy.collectAsStateWithLifecycle()
    val battery by viewModel.batterySnapshot.collectAsStateWithLifecycle()

    var googleKeyInput by remember { mutableStateOf(savedGoogleKey) }
    var telegramTokenInput by remember { mutableStateOf(savedTelegramToken) }
    var telegramChatIdInput by remember { mutableStateOf(settings.connectorTelegramChatId) }
    var githubUserInput by remember { mutableStateOf(settings.connectorGitHubUsername) }
    var githubTokenInput by remember { mutableStateOf(savedGitHubToken) }
    var webhookNameInput by remember { mutableStateOf(settings.connectorWebhookName) }
    var webhookUrlInput by remember { mutableStateOf(settings.connectorWebhookUrl) }

    LaunchedEffect(savedTelegramToken, savedGitHubToken, savedGoogleKey, settings.connectorTelegramChatId, settings.connectorGitHubUsername, settings.connectorWebhookUrl) {
        if (telegramTokenInput.isBlank() && savedTelegramToken.isNotBlank()) telegramTokenInput = savedTelegramToken
        if (githubTokenInput.isBlank() && savedGitHubToken.isNotBlank()) githubTokenInput = savedGitHubToken
        if (googleKeyInput.isBlank() && savedGoogleKey.isNotBlank()) googleKeyInput = savedGoogleKey
        telegramChatIdInput = settings.connectorTelegramChatId
        githubUserInput = settings.connectorGitHubUsername
        webhookNameInput = settings.connectorWebhookName
        webhookUrlInput = settings.connectorWebhookUrl
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (!statusMsg.isNullOrBlank()) {
            YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = ElectricViolet)
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(
                        text = statusMsg.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (statusMsg?.contains("fail", true) == true || statusMsg?.contains("error", true) == true) {
                            NeonRoseError
                        } else {
                            EmeraldOnline
                        },
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // 1. Google Connector
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Public, contentDescription = null, tint = ElectricViolet)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Google Connector", style = MaterialTheme.typography.titleMedium, color = StarlightWhite, fontWeight = FontWeight.Bold)
                        Text("Google Search, Gmail, Drive, Calendar & Maps", style = MaterialTheme.typography.bodySmall, color = MistLavender)
                    }
                }
                Switch(
                    checked = settings.connectorGoogleEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.updateSettings { it.copy(connectorGoogleEnabled = enabled) }
                    }
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = googleKeyInput,
                onValueChange = { googleKeyInput = it },
                label = { Text("Optional Google Cloud / Search API Key") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("connector_google_key_input")
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = {
                        viewModel.saveGoogleConnectorKey(googleKeyInput)
                        Toast.makeText(context, "Google Connector saved!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = NeumorphicOnAccentWhite)
                ) { Text("Save Key") }
                OutlinedButton(onClick = { viewModel.openExternalUrl("https://mail.google.com") }) { Text("Gmail") }
                OutlinedButton(onClick = { viewModel.openExternalUrl("https://drive.google.com") }) { Text("Drive") }
                OutlinedButton(onClick = { viewModel.openExternalUrl("https://calendar.google.com") }) { Text("Calendar") }
            }
        }

        // 2. Telegram Bot Connector
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Send, contentDescription = null, tint = ElectricViolet)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Telegram Connector", style = MaterialTheme.typography.titleMedium, color = StarlightWhite, fontWeight = FontWeight.Bold)
                        Text("Bot Token & Chat ID se direct Telegram messages bhejein", style = MaterialTheme.typography.bodySmall, color = MistLavender)
                    }
                }
                Switch(
                    checked = settings.connectorTelegramEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.updateSettings { it.copy(connectorTelegramEnabled = enabled) }
                    }
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = telegramTokenInput,
                onValueChange = { telegramTokenInput = it },
                label = { Text("Telegram Bot Token (@BotFather)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("connector_telegram_token_input")
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = telegramChatIdInput,
                onValueChange = { telegramChatIdInput = it },
                label = { Text("Telegram Chat ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("connector_telegram_chat_input")
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = {
                        viewModel.saveTelegramBotToken(telegramTokenInput)
                        viewModel.updateSettings { it.copy(connectorTelegramChatId = telegramChatIdInput) }
                        Toast.makeText(context, "Telegram settings saved!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = NeumorphicOnAccentWhite),
                    modifier = Modifier.testTag("connector_telegram_save_btn")
                ) { Text("Save") }
                OutlinedButton(
                    onClick = {
                        viewModel.saveTelegramBotToken(telegramTokenInput)
                        viewModel.testTelegramConnector()
                    },
                    enabled = !isBusy
                ) { Text("Test Bot") }
                OutlinedButton(
                    onClick = {
                        viewModel.saveTelegramBotToken(telegramTokenInput)
                        viewModel.updateSettings { it.copy(connectorTelegramChatId = telegramChatIdInput) }
                        viewModel.sendTelegramTestMessage(telegramChatIdInput, "Hello from YASMIN AI!")
                    },
                    enabled = !isBusy
                ) { Text("Send Test") }
            }
        }

        // 3. GitHub Connector
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Code, contentDescription = null, tint = ElectricViolet)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("GitHub Connector", style = MaterialTheme.typography.titleMedium, color = StarlightWhite, fontWeight = FontWeight.Bold)
                        Text("Private repos & GitHub Skills direct import", style = MaterialTheme.typography.bodySmall, color = MistLavender)
                    }
                }
                Switch(
                    checked = settings.connectorGitHubEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.updateSettings { it.copy(connectorGitHubEnabled = enabled) }
                    }
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = githubUserInput,
                onValueChange = { githubUserInput = it },
                label = { Text("GitHub Username") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("connector_github_user_input")
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = githubTokenInput,
                onValueChange = { githubTokenInput = it },
                label = { Text("GitHub Personal Access Token (optional for private repos)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("connector_github_token_input")
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        viewModel.saveGitHubToken(githubTokenInput)
                        viewModel.updateSettings { it.copy(connectorGitHubUsername = githubUserInput) }
                        Toast.makeText(context, "GitHub Connector saved!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = NeumorphicOnAccentWhite),
                    modifier = Modifier.testTag("connector_github_save_btn")
                ) { Text("Save") }
                OutlinedButton(
                    onClick = {
                        viewModel.saveGitHubToken(githubTokenInput)
                        viewModel.updateSettings { it.copy(connectorGitHubUsername = githubUserInput) }
                        viewModel.testGitHubConnector()
                    },
                    enabled = !isBusy
                ) { Text("Test Connection") }
            }
        }

        // 4. Custom Webhook / n8n / Make Connector
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Hub, contentDescription = null, tint = ElectricViolet)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Custom Webhook Connector", style = MaterialTheme.typography.titleMedium, color = StarlightWhite, fontWeight = FontWeight.Bold)
                        Text("n8n, Make, Zapier ya custom server API connect karein", style = MaterialTheme.typography.bodySmall, color = MistLavender)
                    }
                }
                Switch(
                    checked = settings.connectorWebhookEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.updateSettings { it.copy(connectorWebhookEnabled = enabled) }
                    }
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = webhookNameInput,
                onValueChange = { webhookNameInput = it },
                label = { Text("Connector Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = webhookUrlInput,
                onValueChange = { webhookUrlInput = it },
                label = { Text("Webhook URL (https://...)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("connector_webhook_url_input")
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = {
                        viewModel.updateSettings {
                            it.copy(
                                connectorWebhookName = webhookNameInput,
                                connectorWebhookUrl = webhookUrlInput
                            )
                        }
                        Toast.makeText(context, "Webhook saved!", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet, contentColor = NeumorphicOnAccentWhite)
                ) { Text("Save") }
                OutlinedButton(
                    onClick = {
                        viewModel.updateSettings {
                            it.copy(
                                connectorWebhookName = webhookNameInput,
                                connectorWebhookUrl = webhookUrlInput
                            )
                        }
                        viewModel.triggerCustomWebhook("test_ping", "Test event from YASMIN AI")
                    },
                    enabled = !isBusy
                ) { Text("Test Trigger") }
                OutlinedButton(onClick = onOpenConnectedApps) { Text("Android Apps Hub") }
            }
        }

        // 5. Battery & Charging Voice Announcer Card
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.BatteryChargingFull, contentDescription = null, tint = EmeraldOnline)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("Battery & Charging Voice Alerts", style = MaterialTheme.typography.titleMedium, color = StarlightWhite, fontWeight = FontWeight.Bold)
                        Text(battery.statusText, style = MaterialTheme.typography.bodySmall, color = MistLavender)
                    }
                }
                Switch(
                    checked = settings.batteryVoiceAlertsEnabled,
                    onCheckedChange = { enabled ->
                        viewModel.updateSettings { it.copy(batteryVoiceAlertsEnabled = enabled) }
                    },
                    modifier = Modifier.testTag("battery_alerts_switch")
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Auto bol kar batayegi: Charging lagne par, nikalne par, 20% aur 10% low battery par, aur 100% full hone par.",
                style = MaterialTheme.typography.bodySmall,
                color = MistLavender
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = { viewModel.announceBatteryNow() },
                    label = { Text("Speak Now") }
                )
                FilterChip(
                    selected = false,
                    onClick = { viewModel.testBatteryAnnouncement("plugged") },
                    label = { Text("Test Charging") }
                )
                FilterChip(
                    selected = false,
                    onClick = { viewModel.testBatteryAnnouncement("unplugged") },
                    label = { Text("Test Unplugged") }
                )
                FilterChip(
                    selected = false,
                    onClick = { viewModel.testBatteryAnnouncement("low20") },
                    label = { Text("Test 20%") }
                )
                FilterChip(
                    selected = false,
                    onClick = { viewModel.testBatteryAnnouncement("low10") },
                    label = { Text("Test 10%") }
                )
                FilterChip(
                    selected = false,
                    onClick = { viewModel.testBatteryAnnouncement("full") },
                    label = { Text("Test 100%") }
                )
            }
            if (battery.lastAnnouncement.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                GlowStatusChip(
                    text = "Last: ${battery.lastAnnouncement}",
                    color = if (battery.isCharging) EmeraldOnline else AmberPending
                )
            }
        }
    }
}
