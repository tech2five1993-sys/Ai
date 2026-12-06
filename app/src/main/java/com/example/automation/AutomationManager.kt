package com.example.automation

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.telecom.TelecomManager
import android.telephony.SmsManager
import android.view.inputmethod.InputMethodManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.core.PlannedAction
import com.example.core.YasminSettings
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

data class SystemPermissionStatus(
    val micGranted: Boolean = false,
    val cameraGranted: Boolean = false,
    val callPhoneGranted: Boolean = false,
    val answerCallsGranted: Boolean = false,
    val readContactsGranted: Boolean = false,
    val smsGranted: Boolean = false,
    val locationGranted: Boolean = false,
    val bluetoothGranted: Boolean = false,
    val notificationsGranted: Boolean = true,
    val accessibilityEnabled: Boolean = false,
    val notificationAccessEnabled: Boolean = false,
    val voiceKeyboardEnabled: Boolean = false
) {
    fun missingRuntimePermissions(): List<String> = buildList {
        if (!micGranted) add(Manifest.permission.RECORD_AUDIO)
        if (!cameraGranted) add(Manifest.permission.CAMERA)
        if (!callPhoneGranted) add(Manifest.permission.CALL_PHONE)
        if (!answerCallsGranted) {
            add(Manifest.permission.READ_PHONE_STATE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                add(Manifest.permission.ANSWER_PHONE_CALLS)
            }
        }
        if (!readContactsGranted) add(Manifest.permission.READ_CONTACTS)
        if (!smsGranted) {
            add(Manifest.permission.SEND_SMS)
            add(Manifest.permission.READ_SMS)
        }
        if (!locationGranted) {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
        if (!bluetoothGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_CONNECT)
            add(Manifest.permission.BLUETOOTH_SCAN)
        }
        if (!notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val missingRuntimeCount: Int
        get() = listOf(
            micGranted,
            cameraGranted,
            callPhoneGranted,
            answerCallsGranted,
            readContactsGranted,
            smsGranted,
            locationGranted,
            bluetoothGranted,
            notificationsGranted
        ).count { !it }
}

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

    private fun isGranted(perm: String): Boolean =
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED

    fun getPermissionStatus(): SystemPermissionStatus {
        val mic = isGranted(Manifest.permission.RECORD_AUDIO)
        val camera = isGranted(Manifest.permission.CAMERA)
        val callPhone = isGranted(Manifest.permission.CALL_PHONE)
        val answerCalls = isGranted(Manifest.permission.READ_PHONE_STATE) &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || isGranted(Manifest.permission.ANSWER_PHONE_CALLS))
        val readContacts = isGranted(Manifest.permission.READ_CONTACTS)
        val sms = isGranted(Manifest.permission.SEND_SMS) && isGranted(Manifest.permission.READ_SMS)
        val location = isGranted(Manifest.permission.ACCESS_FINE_LOCATION) ||
            isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)
        val bluetooth = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            isGranted(Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            true
        }
        val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            isGranted(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            true
        }

        val accessibility = YasminAccessibilityService.isRunning.value
        val enabledNotifPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
        val notifEnabled = enabledNotifPackages.contains(context.packageName)

        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val keyboardEnabled = imm?.enabledInputMethodList?.any {
            it.packageName == context.packageName
        } == true

        return SystemPermissionStatus(
            micGranted = mic,
            cameraGranted = camera,
            callPhoneGranted = callPhone,
            answerCallsGranted = answerCalls,
            readContactsGranted = readContacts,
            smsGranted = sms,
            locationGranted = location,
            bluetoothGranted = bluetooth,
            notificationsGranted = notifications,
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
     * Executes confirmed/direct actions across Torch, Volume, Time, Battery, Apps, Calls, SMS,
     * WhatsApp (with Accessibility auto-send), YouTube (with Accessibility auto-play), Location & Bluetooth.
     */
    fun executeConfirmedAction(action: PlannedAction, settings: YasminSettings = YasminSettings()): String {
        return when (action.actionType.uppercase()) {
            "SET_TORCH" -> {
                val turnOn = action.target.lowercase() !in setOf("off", "false", "0", "band", "bujhao", "close")
                setTorchMode(turnOn)
            }
            "SET_VOLUME" -> handleVolumeAction(action.target.ifBlank { action.parameter })
            "GET_TIME" -> getCurrentTimeAndDate()
            "GET_BATTERY" -> getAccurateBatteryStatus()
            "OPEN_APP" -> openAppOrIntent(action.target)
            "OPEN_URL" -> openWebUrl(action.target.ifBlank { action.parameter })
            "OPEN_SETTINGS" -> launchActivitySafe(Intent(Settings.ACTION_SETTINGS), "Android Settings")
            "OPEN_BLUETOOTH" -> launchActivitySafe(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Bluetooth Settings")
            "OPEN_CAMERA" -> launchActivitySafe(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Camera")
            "OPEN_DIALER" -> openDialer(action.target)
            "MAKE_CALL" -> {
                if (!settings.connectPhoneCalls) {
                    "Phone Calls integration is turned OFF. Enable it in Settings -> Connected Apps."
                } else {
                    placePhoneCall(action.target)
                }
            }
            "ANSWER_CALL" -> answerIncomingCall()
            "END_CALL" -> endActiveCall()
            "SEND_SMS" -> sendSmsMessage(action.target, action.parameter)
            "GET_LOCATION" -> readLastKnownLocation()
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

    /**
     * Controls rear flashlight directly via CameraManager.setTorchMode (requires NO camera runtime permission).
     */
    fun setTorchMode(on: Boolean): String {
        return runCatching {
            val cm = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
                ?: return "CameraManager is device par available nahi hai."
            val backFlashId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val isBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                hasFlash && isBack
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return "Is device par flashlight available nahi hai."

            cm.setTorchMode(backFlashId, on)
            if (on) "Torch ON kar di." else "Torch OFF kar di."
        }.getOrElse { e ->
            "Torch control fail hua: ${e.localizedMessage ?: "Camera busy ho sakta hai"}"
        }
    }

    /**
     * Sets BOTH STREAM_MUSIC and STREAM_VOICE_CALL volume cleanly (0..100%, up, down, mute, max).
     */
    fun handleVolumeAction(spec: String): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return "AudioManager unavailable."
        val lower = spec.trim().lowercase()
        val maxMusic = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curMusicPct = ((am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f) / maxMusic).toInt()

        val targetPct = when {
            lower == "mute" || lower == "silent" || lower == "zero" -> 0
            lower == "max" || lower == "full" -> 100
            lower == "up" || lower == "increase" || lower == "badhao" -> (curMusicPct + 20).coerceAtMost(100)
            lower == "down" || lower == "decrease" || lower == "kam" -> (curMusicPct - 20).coerceAtLeast(0)
            else -> Regex("(\\d{1,3})").find(lower)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 100)
                ?: curMusicPct
        }

        val musicIdx = ((targetPct / 100f) * maxMusic).toInt().coerceIn(0, maxMusic)
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, musicIdx, AudioManager.FLAG_SHOW_UI) }

        val maxVoice = am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL).coerceAtLeast(1)
        val voiceIdx = ((targetPct / 100f) * maxVoice).toInt().coerceIn(if (targetPct > 0) 1 else 0, maxVoice)
        runCatching { am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, voiceIdx, 0) }

        return "Volume $targetPct% par set kar diya."
    }

    fun getCurrentTimeAndDate(): String {
        val formatter = SimpleDateFormat("EEEE, d MMMM yyyy, h:mm a", Locale.ENGLISH)
        return "Abhi ka time: ${formatter.format(Date())}"
    }

    /**
     * Reads true battery percent and charging source directly from sticky ACTION_BATTERY_CHANGED intent
     * (handles AC, USB, and Wireless charging accurately even when BatteryManager.isCharging is false).
     */
    fun getAccurateBatteryStatus(): String {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return "Battery status abhi read nahi ho pa raha."
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val pct = if (level >= 0) (level * 100) / scale else -1
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)

        val isFull = status == BatteryManager.BATTERY_STATUS_FULL || pct >= 100
        val isCharging = plugged != 0 || status == BatteryManager.BATTERY_STATUS_CHARGING || isFull
        val source = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC charger"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless charger"
            else -> "charger"
        }

        return when {
            isFull && plugged != 0 -> "Battery $pct% poori charge hai ($source laga hua hai)."
            isCharging -> "Battery $pct% hai aur $source se charge ho rahi hai."
            else -> "Battery $pct% hai aur abhi charging par nahi hai."
        }
    }

    @SuppressLint("MissingPermission")
    fun answerIncomingCall(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return "Auto call answer requires Android 8.0 or higher."
        }
        if (!isGranted(Manifest.permission.ANSWER_PHONE_CALLS)) {
            return "Call Answer permission missing — Settings -> Permissions Manager mein allow karein."
        }
        return runCatching {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                ?: return "Telecom service unavailable."
            @Suppress("DEPRECATION")
            tm.acceptRingingCall()
            "Incoming call picked up!"
        }.getOrElse { "Could not answer call: ${it.localizedMessage}" }
    }

    @SuppressLint("MissingPermission")
    fun endActiveCall(): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return "Ending calls via API requires Android 9.0 or higher."
        }
        if (!isGranted(Manifest.permission.ANSWER_PHONE_CALLS)) {
            return "Call Manage permission missing — Settings -> Permissions Manager mein allow karein."
        }
        return runCatching {
            val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
                ?: return "Telecom service unavailable."
            @Suppress("DEPRECATION")
            val ended = tm.endCall()
            if (ended) "Call ended successfully." else "No active call to end."
        }.getOrElse { "Could not end call: ${it.localizedMessage}" }
    }

    fun sendSmsMessage(contactOrNumber: String, message: String): String {
        val text = message.trim()
        val digitsOnly = contactOrNumber.filter { it.isDigit() || it == '+' }
        val resolvedNumber = if (digitsOnly.length >= 6) {
            digitsOnly
        } else {
            lookupContactPhoneNumber(contactOrNumber)
        }
        if (resolvedNumber.isNullOrBlank()) {
            return launchActivitySafe(
                Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body", text),
                "SMS Composer"
            )
        }
        if (isGranted(Manifest.permission.SEND_SMS) && text.isNotBlank()) {
            return runCatching {
                val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(SmsManager::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    SmsManager.getDefault()
                }
                smsManager?.sendTextMessage(resolvedNumber, null, text, null, null)
                "SMS sent to $contactOrNumber ($resolvedNumber)."
            }.getOrElse {
                launchActivitySafe(
                    Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$resolvedNumber")).putExtra("sms_body", text),
                    "SMS Composer ($resolvedNumber)"
                )
            }
        }
        return launchActivitySafe(
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$resolvedNumber")).putExtra("sms_body", text),
            "SMS Composer ($resolvedNumber)"
        )
    }

    @SuppressLint("MissingPermission")
    fun readLastKnownLocation(): String {
        if (!isGranted(Manifest.permission.ACCESS_FINE_LOCATION) && !isGranted(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            return "Location permission missing — Settings -> Permissions Manager mein allow karein."
        }
        return runCatching {
            val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return "Location service unavailable."
            val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            val loc = providers.firstNotNullOfOrNull { p ->
                runCatching { lm.getLastKnownLocation(p) }.getOrNull()
            }
            if (loc != null) {
                "Location: %.5f, %.5f".format(loc.latitude, loc.longitude)
            } else {
                "GPS location abhi available nahi hai — Location ON karein."
            }
        }.getOrElse { "Could not read location: ${it.localizedMessage}" }
    }

    fun openWebUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return "Link empty hai."
        val normalized = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return launchActivitySafe(Intent(Intent.ACTION_VIEW, Uri.parse(normalized)), normalized)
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
            val hasContacts = isGranted(Manifest.permission.READ_CONTACTS)
            return if (!hasContacts) {
                openDialer("")
                "Contacts permission missing — Permissions Manager mein allow karein."
            } else {
                "Contact '$trimmed' phonebook mein nahi mila."
            }
        }

        val hasCallPerm = isGranted(Manifest.permission.CALL_PHONE)
        val uri = Uri.parse("tel:$resolvedNumber")
        return if (hasCallPerm) {
            launchActivitySafe(Intent(Intent.ACTION_CALL, uri), "Calling $trimmed ($resolvedNumber)")
        } else {
            launchActivitySafe(Intent(Intent.ACTION_DIAL, uri), "Dialing $trimmed ($resolvedNumber)")
        }
    }

    private data class ResolvedContact(
        val displayName: String,
        val normalizedDigits: String,
        val isWhatsApp: Boolean
    )

    private sealed class ContactLookupResult {
        data class Single(val contact: ResolvedContact) : ContactLookupResult()
        data class Multiple(val candidates: List<ResolvedContact>) : ContactLookupResult()
        data class NotFound(val closestNames: List<String>) : ContactLookupResult()
        data object PermissionMissing : ContactLookupResult()
    }

    fun sendWhatsAppMessage(contactOrNumber: String, message: String): String {
        val text = message.trim()
        val digitsOnly = contactOrNumber.filter { it.isDigit() }
        val waPackage = when {
            isPackageInstalled("com.whatsapp") -> "com.whatsapp"
            isPackageInstalled("com.whatsapp.w4b") -> "com.whatsapp.w4b"
            else -> null
        }

        val resolvedName: String
        val rawDigits: String

        if (digitsOnly.length >= 8) {
            resolvedName = contactOrNumber.trim()
            rawDigits = digitsOnly
        } else {
            when (val lookup = resolveSmartContact(contactOrNumber)) {
                ContactLookupResult.PermissionMissing -> {
                    return "Contacts permission missing — Settings -> Permissions Manager mein allow karein."
                }
                is ContactLookupResult.Multiple -> {
                    val names = lookup.candidates.take(4).joinToString(", ") { it.displayName }
                    return "Ek se zyada contacts mile ($names) — kisko bhejna hai poora naam batayein."
                }
                is ContactLookupResult.NotFound -> {
                    val hint = if (lookup.closestNames.isNotEmpty()) {
                        " Milte-julte contacts: ${lookup.closestNames.joinToString(", ")}"
                    } else ""
                    return "Contact nahi mila: '$contactOrNumber'.$hint"
                }
                is ContactLookupResult.Single -> {
                    resolvedName = lookup.contact.displayName
                    rawDigits = lookup.contact.normalizedDigits
                }
            }
        }

        val formattedPhone = if (rawDigits.length == 10) "91$rawDigits" else rawDigits
        val last4 = formattedPhone.takeLast(4)
        val encodedMsg = URLEncoder.encode(text, "UTF-8")
        val url = "https://wa.me/$formattedPhone?text=$encodedMsg"
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            if (waPackage != null) setPackage(waPackage)
        }

        val accessibilityOn = YasminAccessibilityService.isRunning.value
        if (accessibilityOn && text.isNotBlank()) {
            YasminAccessibilityService.armWhatsAppAutoSend(resolvedName, timeoutMs = 10_000L)
        }

        val launchRes = launchActivitySafe(intent, "WhatsApp ($resolvedName)")
        if (!launchRes.startsWith("Launched")) return launchRes

        return if (accessibilityOn && text.isNotBlank()) {
            "WhatsApp khol diya ($resolvedName, ...$last4) aur message auto-send ho raha hai."
        } else {
            "WhatsApp chat khol di ($resolvedName, ...$last4). Auto-send ke liye Settings -> Phone Control mein Accessibility ON karein, abhi Send khud dabao."
        }
    }

    fun playOnYouTube(query: String): String {
        val cleanQuery = query.trim().ifBlank { "trending Hindi songs" }
        val ytInstalled = isPackageInstalled("com.google.android.youtube")
        val accessibilityOn = YasminAccessibilityService.isRunning.value
        if (ytInstalled) {
            if (accessibilityOn) {
                YasminAccessibilityService.armYouTubeAutoPlay(cleanQuery, timeoutMs = 15_000L)
            }
            val searchIntent = Intent(Intent.ACTION_SEARCH).apply {
                setPackage("com.google.android.youtube")
                putExtra("query", cleanQuery)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            val result = launchActivitySafe(searchIntent, "YouTube '$cleanQuery'")
            if (result.startsWith("Launched")) {
                return if (accessibilityOn) {
                    "YouTube par '$cleanQuery' chala rahi hoon (pehle asli video par auto-click active hai)."
                } else {
                    "YouTube search khol di '$cleanQuery' ke liye — auto-play ke liye Accessibility ON karein ya video tap karein."
                }
            }
        }
        val webUrl = "https://www.youtube.com/results?search_query=${URLEncoder.encode(cleanQuery, "UTF-8")}"
        return launchActivitySafe(Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)), "YouTube '$cleanQuery'")
    }

    /**
     * Deduplicated smart contact lookup:
     * - Normalizes numbers to last 10 digits so duplicate SIM/Google/WhatsApp entries count as ONE person
     * - Prefers WhatsApp account or Mobile number
     * - Exact full-name match wins immediately (never falsely triggers "multiple contacts")
     * - Returns top 3 closest names if not found
     */
    private fun resolveSmartContact(nameQuery: String): ContactLookupResult {
        val query = nameQuery.trim()
        if (query.isBlank()) return ContactLookupResult.NotFound(emptyList())
        if (!isGranted(Manifest.permission.READ_CONTACTS)) return ContactLookupResult.PermissionMissing

        val queryLower = query.lowercase()
        val allEntries = mutableListOf<ResolvedContact>()
        runCatching {
            val projection = arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.TYPE,
                ContactsContract.RawContacts.ACCOUNT_TYPE
            )
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val name = cursor.getString(0)?.trim().orEmpty()
                    val numRaw = cursor.getString(1)?.trim().orEmpty()
                    val acct = cursor.getString(3)?.lowercase().orEmpty()
                    val digits = numRaw.filter { it.isDigit() }
                    if (name.isBlank() || digits.length < 7) continue
                    allEntries.add(
                        ResolvedContact(
                            displayName = name,
                            normalizedDigits = digits,
                            isWhatsApp = acct.contains("whatsapp")
                        )
                    )
                }
            }
        }

        if (allEntries.isEmpty()) return ContactLookupResult.NotFound(emptyList())

        // Group by person (case-insensitive name) & deduplicate identical last-10-digit numbers
        val uniqueByPerson = allEntries
            .groupBy { it.displayName.lowercase() }
            .map { (_, group) ->
                group.distinctBy { it.normalizedDigits.takeLast(10) }
                    .sortedByDescending { it.isWhatsApp }
                    .first()
            }

        // 1. Exact full-name match wins immediately!
        uniqueByPerson.firstOrNull { it.displayName.equals(query, ignoreCase = true) }?.let {
            return ContactLookupResult.Single(it)
        }

        // 2. StartsWith or word match
        val containsMatches = uniqueByPerson
            .filter { it.displayName.lowercase().contains(queryLower) }
            .distinctBy { it.normalizedDigits.takeLast(10) }

        if (containsMatches.size == 1) return ContactLookupResult.Single(containsMatches.first())
        if (containsMatches.size > 1) return ContactLookupResult.Multiple(containsMatches)

        // 3. Fuzzy edit-distance fallback
        val ranked = uniqueByPerson
            .map { c -> c to levenshteinDistance(queryLower, c.displayName.lowercase()) }
            .sortedBy { it.second }
        val best = ranked.firstOrNull()
        if (best != null && best.second <= (queryLower.length / 3).coerceAtLeast(1)) {
            return ContactLookupResult.Single(best.first)
        }
        return ContactLookupResult.NotFound(ranked.take(3).map { it.first.displayName })
    }

    private fun lookupContactPhoneNumber(nameQuery: String): String? {
        return when (val res = resolveSmartContact(nameQuery)) {
            is ContactLookupResult.Single -> res.contact.normalizedDigits
            is ContactLookupResult.Multiple -> res.candidates.firstOrNull()?.normalizedDigits
            else -> null
        }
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
        val cleaned = targetName
            .replace(Regex("(?i)\\b(app|application|mera|my|the|please)\\b"), "")
            .trim()
        val key = cleaned.lowercase()
        when (key) {
            "settings", "setting" -> return launchActivitySafe(Intent(Settings.ACTION_SETTINGS), "Settings")
            "bluetooth" -> return launchActivitySafe(Intent(Settings.ACTION_BLUETOOTH_SETTINGS), "Bluetooth")
            "wifi", "wi-fi" -> return launchActivitySafe(Intent(Settings.ACTION_WIFI_SETTINGS), "Wi-Fi Settings")
            "camera", "camra" -> return launchActivitySafe(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA), "Camera")
            "phone", "dialer", "call" -> return launchActivitySafe(Intent(Intent.ACTION_DIAL), "Phone Dialer")
            "messages", "message", "sms" -> return launchActivitySafe(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING),
                "Messages"
            )
            "gallery", "photos", "photo" -> return launchActivitySafe(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY),
                "Gallery"
            )
            "calculator", "calc" -> return launchActivitySafe(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR),
                "Calculator"
            )
            "contacts", "contact" -> return launchActivitySafe(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CONTACTS),
                "Contacts"
            )
            "file manager", "files" -> return launchActivitySafe(
                Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE),
                "File Manager"
            )
        }

        val knownPkg = knownPackages[key]
        if (knownPkg != null && isPackageInstalled(knownPkg)) {
            return openAppByPackage(knownPkg, cleaned.ifBlank { targetName })
        }

        val installed = getInstalledLauncherApps()
        // 1. Exact label match
        installed.firstOrNull { it.label.equals(cleaned, ignoreCase = true) }?.let {
            return openAppByPackage(it.packageName, it.label)
        }
        // 2. Substring match (either direction)
        installed.firstOrNull {
            val lbl = it.label.lowercase()
            lbl.contains(key) || (lbl.length >= 3 && key.contains(lbl)) || it.packageName.lowercase().contains(key)
        }?.let {
            return openAppByPackage(it.packageName, it.label)
        }
        // 3. Fuzzy Levenshtein match (tolerates voice spelling mistakes like "watsapp", "utube", "insta")
        val ranked = installed
            .map { app -> app to levenshteinDistance(key, app.label.lowercase()) }
            .sortedBy { it.second }
        val best = ranked.firstOrNull()
        val maxAllowedDist = when {
            key.length <= 4 -> 1
            key.length <= 8 -> 2
            else -> 3
        }
        if (best != null && best.second <= maxAllowedDist) {
            return openAppByPackage(best.first.packageName, best.first.label)
        }

        val suggestions = ranked.take(3).joinToString(", ") { it.first.label }
        return if (suggestions.isNotBlank()) {
            "App nahi mili: '$targetName'. Milte-julte apps: $suggestions"
        } else {
            "App nahi mili: '$targetName'."
        }
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            System.arraycopy(curr, 0, prev, 0, prev.size)
        }
        return prev[b.length]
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

        if (items.isEmpty()) return "Abhi koi nayi notification nahi aayi hai."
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

    fun openAppDetailsSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null)
        )
        launchActivitySafe(intent, "App Permissions Settings")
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
