package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.automation.SystemPermissionStatus
import com.example.ui.theme.AmberPending
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.AmethystSurfaceHigh
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.EmeraldOnline
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.MistLavender
import com.example.ui.theme.NeumorphicOnAccentWhite
import com.example.ui.theme.StarlightWhite

private data class PermissionChecklistItem(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val granted: Boolean
)

/**
 * Shown on app startup (and from Settings -> Permissions Manager) whenever any required
 * permission is pending so the user can review and grant everything cleanly in one tap.
 */
@Composable
fun StartupPermissionsDialog(
    status: SystemPermissionStatus,
    onRefreshPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    val requestMultipleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshPermissions()
    }

    val items = listOf(
        PermissionChecklistItem("Microphone", "Live voice talk & commands", Icons.Filled.Mic, status.micGranted),
        PermissionChecklistItem("Camera", "Vision & photo capture", Icons.Filled.CameraAlt, status.cameraGranted),
        PermissionChecklistItem("Phone Call", "Direct voice calling", Icons.Filled.Call, status.callPhoneGranted),
        PermissionChecklistItem("Call Answer & Manage", "Call uthana aur sambhalna", Icons.Filled.PhoneInTalk, status.answerCallsGranted),
        PermissionChecklistItem("Contacts List", "Naam se call & message", Icons.Filled.Contacts, status.readContactsGranted),
        PermissionChecklistItem("SMS", "SMS bhejna & padhna", Icons.Filled.Sms, status.smsGranted),
        PermissionChecklistItem("Location", "Live location & maps help", Icons.Filled.LocationOn, status.locationGranted),
        PermissionChecklistItem("Bluetooth", "Bluetooth devices & audio", Icons.Filled.Bluetooth, status.bluetoothGranted),
        PermissionChecklistItem("Notifications", "Voice & battery alerts", Icons.Filled.Notifications, status.notificationsGranted),
        PermissionChecklistItem("Gallery (Photo Picker)", "Zero-permission secure picker", Icons.Filled.PhotoLibrary, true),
        PermissionChecklistItem("Files (System Picker)", "Zero-permission document picker", Icons.Filled.FolderOpen, true)
    )

    val missingList = status.missingRuntimePermissions()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 660.dp)
                .neumorphicSurface(cornerRadius = 28.dp, elevation = 12.dp)
                .border(1.2.dp, GlowingBorderColor, RoundedCornerShape(28.dp)),
            shape = RoundedCornerShape(28.dp),
            color = AmethystSurface
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(DeepRoyalContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Security,
                            contentDescription = null,
                            tint = ElectricViolet,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Permissions Setup",
                            style = MaterialTheme.typography.titleLarge,
                            color = StarlightWhite,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (missingList.isEmpty()) {
                                "Sabhi runtime permissions allow ho chuki hain!"
                            } else {
                                "${status.missingRuntimeCount} permission(s) allow karna baki hai"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (missingList.isEmpty()) EmeraldOnline else AmberPending
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(AmethystSurfaceHigh)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(DeepRoyalContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = ElectricViolet,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = StarlightWhite,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MistLavender
                                )
                            }
                            if (item.granted) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = "Allowed",
                                    tint = EmeraldOnline,
                                    modifier = Modifier.size(20.dp)
                                )
                            } else {
                                GlowStatusChip(text = "Pending", color = AmberPending)
                            }
                        }
                    }

                    // Special system permissions quick links
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenAccessibilitySettings,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (status.accessibilityEnabled) "Accessibility ON" else "Accessibility",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        OutlinedButton(
                            onClick = onOpenNotificationListenerSettings,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (status.notificationAccessEnabled) "Notif Access ON" else "Notif Access",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                if (missingList.isNotEmpty()) {
                    Button(
                        onClick = { requestMultipleLauncher.launch(missingList.toTypedArray()) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricViolet,
                            contentColor = NeumorphicOnAccentWhite
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("startup_allow_all_permissions_btn")
                    ) {
                        Text("Sabhi Pending Permissions Allow Karein (${status.missingRuntimeCount})", fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(6.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onOpenAppSettings) {
                        Text("App Settings", color = ElectricViolet)
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("startup_permissions_done_btn")
                    ) {
                        Text(if (missingList.isEmpty()) "Done" else "Later", color = MistLavender)
                    }
                }
            }
        }
    }
}
