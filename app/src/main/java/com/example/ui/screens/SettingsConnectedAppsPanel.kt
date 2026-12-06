package com.example.ui.screens

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.components.YasminGlowCard
import com.example.ui.theme.AmberPending
import com.example.ui.theme.AmethystSurfaceHigh
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.MistLavender
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel

/**
 * Settings -> Connected Apps & Device Control Hub:
 * 1. WhatsApp & WhatsApp Business (Read & Send/Reply)
 * 2. Facebook Messenger / Instagram / Telegram (Notifications Read & Reply)
 * 3. Phone Calls & Contacts (Voice Call + Contact lookup)
 * 4. YouTube (Voice Song & Video Playback)
 * 5. All Installed Apps & System Notifications (Search, Connect, Launch)
 */
@Composable
fun ConnectedAppsSubPanel(viewModel: YasminViewModel) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val perms by viewModel.permissionStatus.collectAsStateWithLifecycle()
    val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var showCallPermDialog by remember { mutableStateOf(false) }

    val callContactsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        viewModel.refreshPermissions()
        val granted = results.values.any { it }
        Toast.makeText(
            context,
            if (granted) "Phone & Contacts permission active!" else "Permission denied — dialer fallback active",
            Toast.LENGTH_SHORT
        ).show()
    }

    LaunchedEffect(Unit) {
        viewModel.refreshPermissions()
        if (installedApps.isEmpty()) {
            viewModel.loadInstalledApps()
        }
    }

    val connectedPkgs = remember(settings.connectedCustomPackagesCsv) {
        settings.connectedCustomPackagesCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    }

    val filteredApps = remember(installedApps, searchQuery) {
        if (searchQuery.isBlank()) installedApps.take(25)
        else installedApps.filter {
            it.label.contains(searchQuery, ignoreCase = true) ||
                it.packageName.contains(searchQuery, ignoreCase = true)
        }.take(30)
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // 1. WhatsApp & WhatsApp Business
        ConnectedAppCard(
            title = "WhatsApp & WhatsApp Business",
            subtitle = "Incoming messages padhna aur voice se message bhejna / reply karna",
            icon = Icons.AutoMirrored.Filled.Chat,
            checked = settings.connectWhatsApp,
            statusLabel = if (perms.notificationAccessEnabled) "Notification Access Ready" else "Enable Notification Access",
            statusColor = if (perms.notificationAccessEnabled) EmeraldOnline else AmberPending,
            onToggle = { enabled -> viewModel.updateSettings { it.copy(connectWhatsApp = enabled) } },
            actionButtonLabel = "Notification & Accessibility Setup",
            onActionClick = { viewModel.openNotificationSettings() },
            secondaryButtonLabel = "Accessibility",
            onSecondaryClick = { viewModel.openAccessibilitySettings() },
            testTag = "connect_whatsapp_toggle"
        )

        // 2. Messenger / Instagram / Telegram
        ConnectedAppCard(
            title = "Messenger, Instagram & Telegram",
            subtitle = "Social notifications padhna aur direct voice se reply bhejna",
            icon = Icons.Filled.Forum,
            checked = settings.connectSocialApps,
            statusLabel = if (perms.notificationAccessEnabled) "Connected" else "Permission Needed",
            statusColor = if (perms.notificationAccessEnabled) EmeraldOnline else AmberPending,
            onToggle = { enabled -> viewModel.updateSettings { it.copy(connectSocialApps = enabled) } },
            actionButtonLabel = "Enable Notification Listener",
            onActionClick = { viewModel.openNotificationSettings() },
            testTag = "connect_social_toggle"
        )

        // 3. Phone Calls & Contacts
        ConnectedAppCard(
            title = "Phone Calls & Contacts",
            subtitle = "Voice se kisi ko bhi call lagana ('Papa ko call lagao') aur contacts dhundhna",
            icon = Icons.Filled.Call,
            checked = settings.connectPhoneCalls,
            statusLabel = if (perms.callPhoneGranted && perms.readContactsGranted) "Call + Contacts Ready" else "Grant Call & Contacts",
            statusColor = if (perms.callPhoneGranted && perms.readContactsGranted) EmeraldOnline else AmberPending,
            onToggle = { enabled -> viewModel.updateSettings { it.copy(connectPhoneCalls = enabled) } },
            actionButtonLabel = "Allow Call & Contacts",
            onActionClick = { showCallPermDialog = true },
            testTag = "connect_phone_toggle"
        )

        // 4. YouTube Voice Control
        ConnectedAppCard(
            title = "YouTube Video & Music",
            subtitle = "Boliye 'YouTube par Kesariya gana chalao' — direct search & play",
            icon = Icons.Filled.PlayCircle,
            checked = settings.connectYouTube,
            statusLabel = "Voice Ready",
            statusColor = EmeraldOnline,
            onToggle = { enabled -> viewModel.updateSettings { it.copy(connectYouTube = enabled) } },
            actionButtonLabel = "Test YouTube Launch",
            onActionClick = { viewModel.quickLaunchApp("YouTube") },
            testTag = "connect_youtube_toggle"
        )

        // 5. All Installed Apps & System Notifications
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Apps, contentDescription = null, tint = TelemetryCyan, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            "All Installed Apps (${installedApps.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = StarlightWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Kisi bhi app ko connect karein ya voice se 'Open <app>' bolein",
                            style = MaterialTheme.typography.labelSmall,
                            color = MistLavender
                        )
                    }
                }
                IconButton(onClick = { viewModel.loadInstalledApps() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Refresh installed apps", tint = PlasmaOrchid)
                }
            }

            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Search installed apps...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("search_installed_apps_input")
            )

            Spacer(Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                filteredApps.forEach { app ->
                    val isConnected = connectedPkgs.contains(app.packageName)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(AmethystSurfaceHigh.copy(alpha = 0.65f))
                            .clickable { viewModel.launchAppByPackage(app.packageName, app.label) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                app.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = StarlightWhite,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                app.packageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MistLavender
                            )
                        }
                        TextButton(onClick = { viewModel.launchAppByPackage(app.packageName, app.label) }) {
                            Text("Open", color = TelemetryCyan)
                        }
                        Switch(
                            checked = isConnected,
                            onCheckedChange = { viewModel.toggleConnectedCustomApp(app.packageName) }
                        )
                    }
                }
                if (filteredApps.isEmpty()) {
                    Text(
                        "Koi matching app nahi mila.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MistLavender
                    )
                }
            }
        }

        // Voice Commands Quick Cheat Sheet
        YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.NotificationsActive, contentDescription = null, tint = PlasmaOrchid, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Voice Commands Examples", style = MaterialTheme.typography.titleSmall, color = StarlightWhite, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "• \"WhatsApp par Rahul ko Hello bhejo\"\n• \"Papa ko call lagao\"\n• \"YouTube par Kesariya gana chalao\"\n• \"Notification padho\" / \"WhatsApp messages padho\"\n• \"Instagram kholo\" / \"Open Chrome\"",
                style = MaterialTheme.typography.bodySmall,
                color = MistLavender
            )
        }
    }

    if (showCallPermDialog) {
        AlertDialog(
            onDismissRequest = { showCallPermDialog = false },
            title = { Text("Phone Calls & Contacts Permission") },
            text = {
                Text("Yasmin ko voice command se call lagane aur aapke contacts ka naam dhundhne ke liye CALL_PHONE aur READ_CONTACTS permission chahiye. Aapka data sirf phone mein local rehta hai.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCallPermDialog = false
                        callContactsLauncher.launch(
                            arrayOf(
                                Manifest.permission.CALL_PHONE,
                                Manifest.permission.READ_CONTACTS
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                ) { Text("Allow Permissions") }
            },
            dismissButton = {
                TextButton(onClick = { showCallPermDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ConnectedAppCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    statusLabel: String,
    statusColor: Color,
    onToggle: (Boolean) -> Unit,
    actionButtonLabel: String,
    onActionClick: () -> Unit,
    secondaryButtonLabel: String? = null,
    onSecondaryClick: (() -> Unit)? = null,
    testTag: String
) {
    YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = PlasmaOrchid, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = StarlightWhite, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MistLavender)
            }
            Switch(
                checked = checked,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag(testTag)
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = statusColor.copy(alpha = 0.18f),
                shape = RoundedCornerShape(999.dp)
            ) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = statusColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onActionClick,
                modifier = Modifier.weight(1f)
            ) {
                Text(actionButtonLabel, style = MaterialTheme.typography.labelMedium)
            }
            if (secondaryButtonLabel != null && onSecondaryClick != null) {
                OutlinedButton(onClick = onSecondaryClick) {
                    Text(secondaryButtonLabel, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}
