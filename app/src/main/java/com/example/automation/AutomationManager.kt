package com.example.automation

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.core.PlannedAction
import com.example.core.YasminSettings
import java.net.URLEncoder

data class SystemPermissionStatus(
    val micGranted: Boolean,
    val callPhoneGranted: Boolean,
    val readContactsGranted: Boolean,
    val accessibilityEnabled: Boolean,
    val notificationAccessEnabled: Boolean,
    val voiceKeyboardEnabled: Boolean
)

data class InstalledAppInfo(
    val packageName: String,
    val label: String
)

class AutomationManager(private val context: Context) {

    private val knownPackages = mapOf(
        "whatsapp" to "com.whatsapp",
        "whatsapp business" to "com.whatsapp.w4b",
        "messenger" to "com.facebook.orca",
        "facebook messenger" to "com.facebook.orca",
        "instagram" to "com.instagram.android",
        "telegram" to "org.telegram.messenger",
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

        val callPhone = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val readContacts = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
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
            callPhoneGranted = callPhone,
            readContactsGranted = readContacts,
            accessibilityEnabled = accessibility,
            notificationAccessEnabled = notifEnabled,
            voiceKeyboardEnabled = keyboardEnabled
        )
    }

    /**
     * Lists user-installed launcher apps cleanly via ACTION_MAIN + CATEGORY_LAUNCHER.
     */
    fun getInstalledLauncherApps(): List<InstalledAppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = runCatching { pm.queryIntentActivities(intent, 0) }.getOrNull().orEmpty()
        return activities
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty()
                if (label.isEmpty()) return@mapNotNull null
                InstalledAppInfo(packageName = pkg, label = label)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    /**
     * Executes confirmed actions across Connected Apps (WhatsApp, Messenger/Instagram/Telegram,
     * Phone Calls & Contacts, YouTube, Notifications, and All Installed Apps).
     */
    fun executeConfirmedAction(action: PlannedAction, settings: YasminSettings = YasminSettings()): String {
        return when (action.actionType.uppercase()) {
            "OPEN_APP" -> openAppOrIntent(action.target)
            "OPEN_SETTINGS" -> launchActivitySafe(Intent(Settings.ACTION_SETTINGS), "Android Settings")
            "OPEN_CAMERA" -> launchActivitySafe(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Camera")
            "OPEN_DIALER" -> openDialer(action.target)
            "MAKE_CALL" -> {
                if (!settings.connectPhoneCalls) {
                    "Phone Calls integration is turned OFF. Enable it in Settings -> Connected Apps."
                } else {
                    placePhoneCall(action.target)
                }
            }
            "SEND_WHATSAPP" -> {
                if (!settings.connectWhatsApp) {
                    "WhatsApp integration is turned OFF. Enable it in Settings -> Connected Apps."
                } else {
                    sendWhatsAppMessage(action.target, action.parameter)
                }
            }
            "REPLY_NOTIFICATION" -> {
                if (!settings.connectWhatsApp && !settings.connectSocialApps) {
                    "Messaging notifications integration is OFF in Settings -> Connected Apps."
                } else {
                    YasminNotificationListener.replyToNotification(
                        context = context,
                        targetQuery = action.target,
                        replyMessage = action.parameter.ifBlank { action.target }
                    )
                }
            }
            "PLAY_YOUTUBE" -> {
                if (!settings.connectYouTube) {
                    "YouTube integration is turned OFF. Enable it in Settings -> Connected Apps."
                } else {
                    playOnYouTube(action.target.ifBlank { action.parameter })
                }
            }
            "READ_NOTIFICATIONS" -> readNotifications(action.parameter.ifBlank { action.target })
            "READ_SCREEN" -> readScreenViaAccessibility()
            "NAVIGATE_BACK" -> {
                val svc = YasminAccessibilityService.getInstance()
                if (svc == null) {
                    "Yasmin Accessibility Service is not enabled yet. Enable it in Settings → Connected Apps."
                } else if (svc.navigateBack()) {
                    "Executed Back navigation via Yasmin Accessibility Service."
                } else {
                    "Back navigation could not be performed on the current screen."
                }
            }
            "SCROLL_DOWN" -> {
                val svc = YasminAccessibilityService.getInstance()
                if (svc == null) {
                    "Yasmin Accessibility Service is not enabled yet. Enable it in Settings → Connected Apps."
                } else if (svc.scrollForward()) {
                    "Scrolled forward on the active screen."
                } else {
                    "No scrollable container detected on the current screen."
                }
            }
            else -> "Action type '${action.actionType}' is not supported."
        }
    }

    @SuppressLint("MissingPermission")
    fun placePhoneCall(contactOrNumber: String): String {
        val trimmed = contactOrNumber.trim()
        val digitsOnly = trimmed.filter { it.isDigit() || it == '+' }
        val resolvedNumber = if (digitsOnly.length >= 6) {
            digitsOnly
        } else {
            lookupContactPhoneNumber(trimmed)
        }

        if (resolvedNumber.isNullOrBlank()) {
            val hasContacts = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CONTACTS
            ) == PackageManager.PERMISSION_GRANTED
            return if (!hasContacts) {
                openDialer("")
                "Contacts permission missing — Settings -> Connected Apps mein Phone & Contacts permission allow karein."
            } else {
                "Contact '$trimmed' phonebook mein nahi mila."
            }
        }

        val hasCallPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CALL_PHONE
        ) == PackageManager.PERMISSION_GRANTED

        val uri = Uri.parse("tel:$resolvedNumber")
        return if (hasCallPerm) {
            launchActivitySafe(Intent(Intent.ACTION_CALL, uri), "Calling $trimmed ($resolvedNumber)")
        } else {
            launchActivitySafe(Intent(Intent.ACTION_DIAL, uri), "Dialing $trimmed ($resolvedNumber) — allow Call Phone for auto-call")
        }
    }

    fun sendWhatsAppMessage(contactOrNumber: String, message: String): String {
        val text = message.trim()
        val digitsOnly = contactOrNumber.filter { it.isDigit() }
        val phoneNumber = if (digitsOnly.length >= 8) {
            digitsOnly
        } else {
            lookupContactPhoneNumber(contactOrNumber)?.filter { it.isDigit() }
        }

        val waPackage = when {
            isPackageInstalled("com.whatsapp") -> "com.whatsapp"
            isPackageInstalled("com.whatsapp.w4b") -> "com.whatsapp.w4b"
            else -> null
        }

        return if (!phoneNumber.isNullOrBlank()) {
            val encodedMsg = URLEncoder.encode(text, "UTF-8")
            val formattedPhone = if (phoneNumber.length == 10) "91$phoneNumber" else phoneNumber
            val url = "https://api.whatsapp.com/send?phone=$formattedPhone&text=$encodedMsg"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                if (waPackage != null) setPackage(waPackage)
            }
            launchActivitySafe(intent, "WhatsApp chat with $contactOrNumber")
        } else {
            // Open WhatsApp share picker with prefilled text if contact number wasn't found
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text.ifBlank { "Hi $contactOrNumber" })
                if (waPackage != null) setPackage(waPackage)
            }
            launchActivitySafe(sendIntent, "WhatsApp message composer")
        }
    }

    fun playOnYouTube(query: String): String {
        val cleanQuery = query.trim().ifBlank { "trending Hindi songs" }
        val ytInstalled = isPackageInstalled("com.google.android.youtube")
        if (ytInstalled) {
            val searchIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra("query", cleanQuery)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val result = launchActivitySafe(searchIntent, "YouTube search '$cleanQuery'")
            if (result.startsWith("Launched")) return result
        }
        val webUrl = "https://www.youtube.com/results?search_query=${URLEncoder.encode(cleanQuery, "UTF-8")}"
        return launchActivitySafe(Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)), "YouTube '$cleanQuery'")
    }

    private fun lookupContactPhoneNumber(nameQuery: String): String? {
        if (nameQuery.isBlank()) return null
        val hasContacts = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasContacts) return null

        return runCatching {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            )
            val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
            val args = arrayOf("%$nameQuery%")
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                selection,
                args,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    cursor.getString(1)?.trim()
                } else null
            }
        }.getOrNull()
    }

    private fun openDialer(target: String): String {
        val digits = target.filter { it.isDigit() || it == '+' }
        val uri = if (digits.isNotBlank()) Uri.parse("tel:$digits") else Uri.parse("tel:")
        return launchActivitySafe(Intent(Intent.ACTION_DIAL, uri), "Phone Dialer")
    }

    fun isPackageInstalled(pkg: String): Boolean {
        return runCatching {
            context.packageManager.getLaunchIntentForPackage(pkg) != null
        }.getOrDefault(false)
    }

    fun openAppByPackage(packageName: String, label: String = packageName): String {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
            ?: return "$label ($packageName) is not installed on this device."
        return launchActivitySafe(launchIntent, label)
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

        // 1. Check well-known packages
        val knownPkg = knownPackages[key]
        if (knownPkg != null) {
            return openAppByPackage(knownPkg, targetName)
        }

        // 2. Match ANY installed launcher app by display label or package name!
        val installed = getInstalledLauncherApps()
        val matched = installed.firstOrNull {
            it.label.equals(targetName.trim(), ignoreCase = true) ||
                it.label.lowercase().contains(key) ||
                it.packageName.equals(targetName.trim(), ignoreCase = true)
        }
        if (matched != null) {
            return openAppByPackage(matched.packageName, matched.label)
        }

        return "App '$targetName' device par install nahi mila."
    }

    private fun readNotifications(filterHint: String = ""): String {
        val enabled = NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName)
        if (!enabled) {
            return "Notification Access permission is not enabled yet. Open Settings → Connected Apps to grant access."
        }
        val filterLower = filterHint.trim().lowercase()
        val all = YasminNotificationListener.recentNotifications.value
        val items = if (filterLower.isNotBlank() && filterLower != "notifications" && filterLower != "all") {
            all.filter {
                it.appLabel.lowercase().contains(filterLower) ||
                    it.title.lowercase().contains(filterLower) ||
                    it.packageName.lowercase().contains(filterLower)
            }.ifEmpty { all }
        } else {
            all
        }

        if (items.isEmpty()) {
            return "Abhi koi nayi notification nahi aayi hai."
        }
        return buildString {
            appendLine("Recent notifications (${items.size}):")
            items.take(6).forEach { n ->
                appendLine("• [${n.appLabel}] ${n.title}: ${n.text}")
            }
        }.trim()
    }

    private fun readScreenViaAccessibility(): String {
        val svc = YasminAccessibilityService.getInstance()
            ?: return "Yasmin Accessibility Service is disabled. Enable it in Settings → Connected Apps."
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
