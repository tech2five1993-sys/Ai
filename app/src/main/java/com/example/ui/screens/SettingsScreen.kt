package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.ScreenShare
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.core.AvatarState
import com.example.core.DiagnosticSeverity
import com.example.core.DiagnosticsLogger
import com.example.core.YasminDestination
import com.example.ui.components.AnimatedOrbStyleCanvas
import com.example.ui.components.StartupPermissionsDialog
import com.example.ui.components.YasminGlowCard
import com.example.ui.theme.AmberPending
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeonRoseError
import com.example.ui.theme.NeumorphicCanvasBottom
import com.example.ui.theme.NeumorphicCanvasTop
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PlasmaOrchid
import com.example.ui.theme.StarlightWhite
import com.example.ui.theme.TelemetryCyan
import com.example.viewmodel.YasminViewModel

private enum class SettingsRoute(val title: String) {
    HUB("Settings"),
    PERSONAL_PROFILE("Personal Folder"),
    CONNECTIONS("Connections"),
    SKILLS("Skills Manager"),
    CONNECTORS("Connectors & Battery"),
    DIAGNOSTICS("Problem Diagnostics & Logs"),
    VOICE_LANGUAGE("Voice & Audio"),
    VOICE_SECURITY("Voice Security"),
    CONNECTED_APPS("Connected Apps"),
    SCREEN_SHARE("Screen Share & Tasks"),
    PERSONALITY("Personality"),
    CHATS_MEMORY("Chats & memory"),
    LOOK_FEEL("Look & feel"),
    HOME_CHARACTER("Home Character"),
    ORB_STUDIO("Orb style"),
    VOICE_KEYBOARD("Voice keyboard"),
    BROADCAST_ROOMS("Broadcast & Voice Rooms"),
    PHONE_CONTROL("Phone control"),
    PRIVACY_ABOUT("Privacy & about")
}

/**
 * Settings Hub styled with Premium Soft Neumorphic surfaces & full Personal Folder,
 * Skills Manager (GitHub + Custom), Connectors Folder (Google, Telegram, GitHub, Webhooks, Battery Alerts),
 * and Permissions Manager.
 */
@Composable
fun SettingsScreen(
    viewModel: YasminViewModel,
    onNavigateRoot: (YasminDestination) -> Unit,
    openDiagnosticsTrigger: Int = 0
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val perms by viewModel.permissionStatus.collectAsStateWithLifecycle()
    val memoryCount by viewModel.memoryCount.collectAsStateWithLifecycle()
    val skills by viewModel.savedSkills.collectAsStateWithLifecycle()
    val battery by viewModel.batterySnapshot.collectAsStateWithLifecycle()
    val isScreenSharing by viewModel.isScreenSharing.collectAsStateWithLifecycle()
    val savedScreenTasks by viewModel.savedScreenTasks.collectAsStateWithLifecycle()
    val diagnosticLogs by DiagnosticsLogger.entries.collectAsStateWithLifecycle()
    val errorCount = remember(diagnosticLogs) {
        diagnosticLogs.count { it.severity == DiagnosticSeverity.ERROR }
    }

    var currentRoute by rememberSaveable { mutableStateOf(SettingsRoute.HUB) }
    var showUserNameDialog by remember { mutableStateOf(false) }
    var showPermissionsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refreshPermissions()
    }

    LaunchedEffect(openDiagnosticsTrigger) {
        if (openDiagnosticsTrigger > 0) {
            currentRoute = SettingsRoute.DIAGNOSTICS
        }
    }

    BackHandler(enabled = currentRoute != SettingsRoute.HUB) {
        currentRoute = when (currentRoute) {
            SettingsRoute.PERSONALITY -> SettingsRoute.VOICE_LANGUAGE
            SettingsRoute.ORB_STUDIO, SettingsRoute.HOME_CHARACTER -> SettingsRoute.LOOK_FEEL
            else -> SettingsRoute.HUB
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(NeumorphicCanvasTop, ObsidianVoid, NeumorphicCanvasBottom))
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .padding(bottom = 148.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (currentRoute == SettingsRoute.HUB) {
                // Hero Identity Header
                YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AnimatedOrbStyleCanvas(
                            style = settings.orbStyle,
                            state = AvatarState.HAPPY,
                            reduceMotion = settings.reduceMotion,
                            size = 64.dp
                        )
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text(
                                text = "${settings.assistantName.uppercase()} AI",
                                style = MaterialTheme.typography.headlineSmall,
                                color = StarlightWhite,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Gemini 3.8 Live · Personal AI Assistant",
                                style = MaterialTheme.typography.bodySmall,
                                color = ElectricViolet
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} · ${battery.statusText}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MistLavender
                            )
                        }
                    }
                }

                // SECTION: YOU & PERSONAL FOLDER
                SettingsSectionHeader("YOU & PERSONAL")
                YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                    SettingsActionTile(
                        title = "Personal Folder",
                        subtitle = "${settings.userName} · ${settings.userGender.label} · Mobile, Music & Social Links",
                        icon = Icons.Filled.FolderShared,
                        badgeText = "Profile",
                        badgeColor = ElectricViolet,
                        onClick = { currentRoute = SettingsRoute.PERSONAL_PROFILE },
                        testTag = "settings_personal_folder"
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsActionTile(
                        title = "Permissions Manager",
                        subtitle = "Camera, Call, Contacts, SMS, Location, Bluetooth & Files",
                        icon = Icons.Filled.VerifiedUser,
                        badgeText = if (perms.missingRuntimeCount == 0) "All Allowed" else "${perms.missingRuntimeCount} Pending",
                        badgeColor = if (perms.missingRuntimeCount == 0) EmeraldOnline else AmberPending,
                        onClick = { showPermissionsDialog = true },
                        testTag = "settings_permissions_manager"
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsActionTile(
                        title = "Your name (Quick edit)",
                        subtitle = settings.userName,
                        icon = Icons.Filled.Person,
                        onClick = { showUserNameDialog = true },
                        testTag = "settings_your_name"
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsActionTile(
                        title = "Privacy controls",
                        subtitle = "Keystore encryption, diagnostics & local wipe",
                        icon = Icons.Filled.Security,
                        onClick = { currentRoute = SettingsRoute.PRIVACY_ABOUT },
                        testTag = "settings_privacy_controls"
                    )
                }

                // SECTION: AI SETTINGS
                SettingsSectionHeader("AI SETTINGS")
                YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                    SettingsActionTile(
                        title = "Connections",
                        subtitle = "Gemini 3.8 Live key, Groq multi-keys & ElevenLabs",
                        icon = Icons.Filled.Key,
                        badgeText = "Ready",
                        badgeColor = EmeraldOnline,
                        onClick = { currentRoute = SettingsRoute.CONNECTIONS },
                        testTag = "settings_connections"
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsActionTile(
                        title = "Skills Manager",
                        subtitle = "GitHub se skill import karein ya custom skill banayein",
                        icon = Icons.Filled.AutoAwesome,
                        badgeText = "${skills.size} Active",
                        badgeColor = ElectricViolet,
                        onClick = { currentRoute = SettingsRoute.SKILLS },
                        testTag = "settings_skills_manager"
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsActionTile(
                        title = "Problem Diagnostics & Logs",
                        subtitle = "Live errors, API health check & Hindi solutions",
                        icon = Icons.Filled.BugReport,
                        badgeText = if (errorCount > 0) "$errorCount Error${if (errorCount > 1) "s" else ""}" else "Healthy",
                        badgeColor = if (errorCount > 0) NeonRoseError else EmeraldOnline,
                        onClick = { currentRoute = SettingsRoute.DIAGNOSTICS },
                        testTag = "settings_diagnostics"
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsActionTile(
                        title = "Voice & Audio",
                        subtitle = "${if (settings.elevenLabsEnabled) settings.elevenLabsVoiceName else settings.selectedVoice.displayName} · Male/Female · Speed & Pitch",
                        icon = Icons.Filled.RecordVoiceOver,
                        onClick = { currentRoute = SettingsRoute.VOICE_LANGUAGE },
                        testTag = "settings_voice_language"
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsActionTile(
                        title = "Voice Security",
                        subtitle = if (settings.voiceLockEnabled) "Owner Voice Lock Active · Noise Filter ON" else "5-Sample Owner Voice Lock & Noise Filter",
                        icon = Icons.Filled.Fingerprint,
                        badgeText = if (settings.enrolledVoiceSamplesCount >= 5) "5/5 Saved" else "Setup",
                        badgeColor = if (settings.enrolledVoiceSamplesCount >= 5) EmeraldOnline else AmberPending,
                        onClick = { currentRoute = SettingsRoute.VOICE_SECURITY },
                        testTag = "settings_voice_security"
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsActionTile(
                        title = "Chats & memory",
                        subtitle = "$memoryCount permanent memories · JSON export",
                        icon = Icons.Filled.Psychology,
                        onClick = { currentRoute = SettingsRoute.CHATS_MEMORY },
                        testTag = "settings_chats_memory"
                    )
                }

                // SECTION: APP SETTINGS & CONNECTORS
                SettingsSectionHeader("CONNECTORS & APP SETTINGS")
                YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                    SettingsActionTile(
                        title = "Connectors Folder",
                        subtitle = "Google, Telegram Bot, GitHub, Webhooks & Battery Voice Alerts",
                        icon = Icons.Filled.Hub,
                        badgeText = if (settings.batteryVoiceAlertsEnabled) "Alerts ON" else "Hub",
                        badgeColor = EmeraldOnline,
                        onClick = { currentRoute = SettingsRoute.CONNECTORS },
                        testTag = "settings_connectors_folder"
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsActionTile(
                        title = "Connected Apps",
                        subtitle = "WhatsApp, Messenger, Instagram, Calls, YouTube & All Apps",
                        icon = Icons.Filled.Apps,
                        badgeText = "Hub",
                        badgeColor = TelemetryCyan,
                        onClick = { currentRoute = SettingsRoute.CONNECTED_APPS },
                        testTag = "settings_connected_apps"
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsActionTile(
                        title = "Screen Share & Tasks",
                        subtitle = if (isScreenSharing) "Live Screen Sharing ON · ${savedScreenTasks.size} saved task(s)" else "Screen dekh kar kaam karein & tasks yaad rakhein",
                        icon = Icons.Filled.ScreenShare,
                        badgeText = if (isScreenSharing) "LIVE" else "${savedScreenTasks.size} Saved",
                        badgeColor = if (isScreenSharing) EmeraldOnline else TelemetryCyan,
                        onClick = { currentRoute = SettingsRoute.SCREEN_SHARE },
                        testTag = "settings_screen_share"
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsActionTile(
                        title = "Look & feel",
                        subtitle = "${settings.homeVisualMode.label} · ${settings.homeCharacter.label}",
                        icon = Icons.Filled.Palette,
                        onClick = { currentRoute = SettingsRoute.LOOK_FEEL },
                        testTag = "settings_look_feel"
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsActionTile(
                        title = "Voice keyboard",
                        subtitle = "System-wide Hindi, English & Hinglish typing",
                        icon = Icons.Filled.Keyboard,
                        badgeText = if (perms.voiceKeyboardEnabled) "Ready" else "Turn on",
                        badgeColor = if (perms.voiceKeyboardEnabled) EmeraldOnline else AmberPending,
                        onClick = { currentRoute = SettingsRoute.VOICE_KEYBOARD },
                        testTag = "settings_voice_keyboard"
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsActionTile(
                        title = "Broadcast & Voice Rooms",
                        subtitle = "Live RTC voice rooms & room codes",
                        icon = Icons.Filled.Podcasts,
                        onClick = { currentRoute = SettingsRoute.BROADCAST_ROOMS },
                        testTag = "settings_broadcast_rooms"
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingsActionTile(
                        title = "Phone control",
                        subtitle = "Accessibility, notifications & app launcher",
                        icon = Icons.Filled.PhoneAndroid,
                        onClick = { currentRoute = SettingsRoute.PHONE_CONTROL },
                        testTag = "settings_phone_control"
                    )
                }

                // SECTION: ABOUT
                SettingsSectionHeader("ABOUT")
                YasminGlowCard(modifier = Modifier.fillMaxWidth()) {
                    SettingsActionTile(
                        title = "Privacy & about",
                        subtitle = "Diagnostics, Hindi guide & security info",
                        icon = Icons.Filled.Info,
                        onClick = { currentRoute = SettingsRoute.PRIVACY_ABOUT },
                        testTag = "settings_privacy_about"
                    )
                }
            } else {
                // Sub-screen Top Navigation Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            currentRoute = when (currentRoute) {
                                SettingsRoute.PERSONALITY -> SettingsRoute.VOICE_LANGUAGE
                                SettingsRoute.ORB_STUDIO, SettingsRoute.HOME_CHARACTER -> SettingsRoute.LOOK_FEEL
                                else -> SettingsRoute.HUB
                            }
                        },
                        modifier = Modifier.testTag("settings_sub_back_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = StarlightWhite)
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = currentRoute.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = StarlightWhite,
                        fontWeight = FontWeight.Bold
                    )
                }

                when (currentRoute) {
                    SettingsRoute.PERSONAL_PROFILE -> PersonalProfileSubPanel(viewModel)
                    SettingsRoute.CONNECTIONS -> ConnectionsSubPanel(viewModel)
                    SettingsRoute.SKILLS -> SkillsManagerSubPanel(
                        viewModel = viewModel,
                        onSkillExecuted = { onNavigateRoot(YasminDestination.CHAT) }
                    )
                    SettingsRoute.CONNECTORS -> ConnectorsHubSubPanel(
                        viewModel = viewModel,
                        onOpenConnectedApps = { currentRoute = SettingsRoute.CONNECTED_APPS }
                    )
                    SettingsRoute.DIAGNOSTICS -> DiagnosticsSubPanel(viewModel)
                    SettingsRoute.VOICE_LANGUAGE -> VoiceAndLanguageSubPanel(
                        viewModel = viewModel,
                        onOpenPersonalityScreen = { currentRoute = SettingsRoute.PERSONALITY }
                    )
                    SettingsRoute.VOICE_SECURITY -> VoiceSecuritySubPanel(viewModel)
                    SettingsRoute.CONNECTED_APPS -> ConnectedAppsSubPanel(viewModel)
                    SettingsRoute.SCREEN_SHARE -> ScreenShareSubPanel(viewModel)
                    SettingsRoute.PERSONALITY -> PersonalityPickerSubPanel(viewModel)
                    SettingsRoute.CHATS_MEMORY -> PermanentMemoryPanel(viewModel)
                    SettingsRoute.LOOK_FEEL -> LookAndFeelSubPanel(
                        viewModel = viewModel,
                        onOpenOrbStudio = { currentRoute = SettingsRoute.ORB_STUDIO },
                        onOpenCharacterStudio = { currentRoute = SettingsRoute.HOME_CHARACTER },
                        onOpen3DForge = { onNavigateRoot(YasminDestination.FORGE) }
                    )
                    SettingsRoute.HOME_CHARACTER -> CharacterSelectionSubPanel(viewModel)
                    SettingsRoute.ORB_STUDIO -> OrbStyleStudioSubPanel(viewModel)
                    SettingsRoute.VOICE_KEYBOARD,
                    SettingsRoute.BROADCAST_ROOMS,
                    SettingsRoute.PHONE_CONTROL -> ControlsAndRoomsPanel(viewModel)
                    SettingsRoute.PRIVACY_ABOUT -> AboutScreen(viewModel = viewModel)
                    SettingsRoute.HUB -> Unit
                }
            }
        }
    }

    if (showUserNameDialog) {
        var nameDraft by remember(settings.userName) { mutableStateOf(settings.userName) }
        AlertDialog(
            onDismissRequest = { showUserNameDialog = false },
            title = { Text("Your name") },
            text = {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { nameDraft = it },
                    label = { Text("What should YASMIN call you?") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("user_name_input")
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateSettings { it.copy(userName = nameDraft) }
                    showUserNameDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showUserNameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showPermissionsDialog) {
        StartupPermissionsDialog(
            status = perms,
            onRefreshPermissions = { viewModel.refreshPermissions() },
            onOpenAppSettings = { viewModel.openAppDetailsSettings() },
            onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings() },
            onOpenNotificationListenerSettings = { viewModel.openNotificationSettings() },
            onDismiss = { showPermissionsDialog = false }
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = ElectricViolet,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 6.dp, top = 4.dp)
    )
}
