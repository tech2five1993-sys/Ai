package com.example.automation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.core.PlannedAction

data class SystemPermissionStatus(
    val micGranted: Boolean,
    val accessibilityEnabled: Boolean,
    val notificationAccessEnabled: Boolean,
    val voiceKeyboardEnabled: Boolean
)

class AutomationManager(private val context: Context) {

    private val appPackageMap = mapOf(
        "whatsapp" to "com.whatsapp",
        "instagram" to "com.instagram.android",
        "youtube" to "com.google.android.youtube",
        "gmail" to "com.google.android.gm",
        "chrome" to "com.android.chrome",
        "google maps" to "com.google.android.apps.maps",
        "maps" to "com.google.android.apps.maps"
    )

    fun getPermissionStatus(): SystemPermissionStatus {
        val mic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        val accessibility = YasminAccessibilityService.isRunning.value

        val enabledNotifPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
        val notifEnabled = enabledNotifPackages.contains(context.packageName)

        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val keyboardEnabled = imm?.enabledInputMethodList?.any {
            it.packageName == context.packageName
        } == true

        return SystemPermissionStatus(
            micGranted = mic,
            accessibilityEnabled = accessibility,
            notificationAccessEnabled = notifEnabled,
            voiceKeyboardEnabled = keyboardEnabled
        )
    }

    /**
     * Executes only user-confirmed actions using legitimate Android APIs and returns
     * the real outcome (never claims success if an app or permission is missing).
     */
    fun executeConfirmedAction(action: PlannedAction): String {
        return when (action.actionType.uppercase()) {
            "OPEN_APP" -> openAppOrIntent(action.target)
            "OPEN_SETTINGS" -> launchActivitySafe(Intent(Settings.ACTION_SETTINGS), "Android Settings")
            "OPEN_CAMERA" -> launchActivitySafe(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Camera")
            "OPEN_DIALER" -> {
                val uri = if (action.target.any { it.isDigit() }) {
                    Uri.parse("tel:${action.target.filter { it.isDigit() || it == '+' }}")
                } else {
                    Uri.parse("tel:")
                }
                launchActivitySafe(Intent(Intent.ACTION_DIAL, uri), "Phone Dialer")
            }
            "READ_NOTIFICATIONS" -> readNotifications()
            "READ_SCREEN" -> readScreenViaAccessibility()
            "NAVIGATE_BACK" -> {
                val svc = YasminAccessibilityService.getInstance()
                if (svc == null) {
                    "Yasmin Accessibility Service is not enabled yet. Enable it in Settings → Phone Control."
                } else if (svc.navigateBack()) {
                    "Executed Back navigation via Yasmin Accessibility Service."
                } else {
                    "Back navigation could not be performed on the current screen."
                }
            }
            "SCROLL_DOWN" -> {
                val svc = YasminAccessibilityService.getInstance()
                if (svc == null) {
                    "Yasmin Accessibility Service is not enabled yet. Enable it in Settings → Phone Control."
                } else if (svc.scrollForward()) {
                    "Scrolled forward on the active screen."
                } else {
                    "No scrollable container detected on the current screen."
                }
            }
            else -> "Action type '${action.actionType}' is not supported."
        }
    }

    fun openAppOrIntent(targetName: String): String {
        val key = targetName.trim().lowercase()
        when (key) {
            "settings" -> return launchActivitySafe(Intent(Settings.ACTION_SETTINGS), "Settings")
            "camera" -> return launchActivitySafe(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Camera")
            "phone", "dialer" -> return launchActivitySafe(Intent(Intent.ACTION_DIAL), "Phone Dialer")
            "messages", "sms" -> return launchActivitySafe(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
                "Messages"
            )
            "gallery", "photos" -> return launchActivitySafe(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY),
                "Gallery"
            )
            "file manager", "files" -> return launchActivitySafe(
                Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),
                "File Manager"
            )
        }

        val pkg = appPackageMap[key]
        if (pkg != null) {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
            if (launchIntent != null) {
                return launchActivitySafe(launchIntent, targetName)
            }
            return "$targetName ($pkg) is not installed on this device."
        }
        return "App '$targetName' is not mapped for direct launch."
    }

    private fun readNotifications(): String {
        val enabled = NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName)
        if (!enabled) {
            return "Notification Access permission is not enabled yet. Open Settings → Phone Control to grant access."
        }
        val items = YasminNotificationListener.recentNotifications.value
        if (items.isEmpty()) {
            return "No recent active notifications found right now."
        }
        return buildString {
            appendLine("Recent notifications (${items.size}):")
            items.take(6).forEach { n ->
                appendLine("• ${n.title}: ${n.text}")
            }
        }.trim()
    }

    private fun readScreenViaAccessibility(): String {
        val svc = YasminAccessibilityService.getInstance()
            ?: return "Yasmin Accessibility Service is disabled. Enable it in Settings → Phone Control."
        val lines = svc.readVisibleScreenText()
        if (lines.isEmpty()) return "No accessible text found on the active window."
        return "Visible screen labels:\n" + lines.joinToString("\n") { "• $it" }
    }

    private fun launchActivitySafe(intent: Intent, label: String): String {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            "Launched $label successfully."
        } catch (e: Exception) {
            "Could not open $label on this device (${e.localizedMessage ?: "No handler app found"})."
        }
    }

    fun openAccessibilitySettings() {
        launchActivitySafe(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), "Accessibility Settings")
    }

    fun openNotificationListenerSettings() {
        launchActivitySafe(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS), "Notification Access")
    }

    fun openInputMethodSettings() {
        launchActivitySafe(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS), "Keyboard Settings")
    }

    fun showInputMethodPicker() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showInputMethodPicker()
    }
}
