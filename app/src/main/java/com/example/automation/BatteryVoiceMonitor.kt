package com.example.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.util.Log
import com.example.core.DiagnosticCategory
import com.example.core.DiagnosticsLogger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BatterySnapshot(
    val percent: Int = -1,
    val isCharging: Boolean = false,
    val statusText: String = "Checking battery...",
    val lastAnnouncement: String = ""
)

/**
 * Monitors real Android battery & charger broadcasts and announces:
 * - Charger connected ("Charging lag gaya hai...")
 * - Charger disconnected ("Charging nikal gaya hai...")
 * - 100% Full ("Battery 100 percent full ho gayi hai...")
 * - 20% Low ("Battery low hai, 20 percent bachi hai...")
 * - 10% Critical ("Battery bahut kam hai, 10 percent bachi hai...")
 */
class BatteryVoiceMonitor(
    private val context: Context,
    private val isEnabledProvider: () -> Boolean,
    private val onSpeakAnnouncement: (String) -> Unit
) {
    companion object {
        private const val TAG = "BatteryVoiceMonitor"
    }

    private val _snapshot = MutableStateFlow(BatterySnapshot())
    val snapshot: StateFlow<BatterySnapshot> = _snapshot.asStateFlow()

    private var registered = false
    private var lastChargingState: Boolean? = null
    private var announced20Low = false
    private var announced10Critical = false
    private var announced100Full = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            val action = intent?.action ?: return
            when (action) {
                Intent.ACTION_POWER_CONNECTED -> {
                    val pct = readCurrentPercent(ctx ?: context)
                    lastChargingState = true
                    announced20Low = false
                    announced10Critical = false
                    updateSnapshot(pct, true)
                    announce("Charging lag gaya hai. Abhi battery ${if (pct >= 0) "$pct percent" else ""} hai.")
                }

                Intent.ACTION_POWER_DISCONNECTED -> {
                    val pct = readCurrentPercent(ctx ?: context)
                    lastChargingState = false
                    announced100Full = false
                    updateSnapshot(pct, false)
                    announce("Charging nikal gaya hai. Abhi battery ${if (pct >= 0) "$pct percent bachi" else ""} hai.")
                }

                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    val pct = if (level >= 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else -1
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                    val charging = plugged != 0 ||
                        status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL

                    updateSnapshot(pct, charging)

                    if (lastChargingState == null) {
                        lastChargingState = charging
                        if (pct >= 100 && charging) announced100Full = true
                        if (pct in 11..20 && !charging) announced20Low = true
                        if (pct in 0..10 && !charging) announced10Critical = true
                        return
                    }

                    // Reset flags once battery climbs back up
                    if (pct > 22) announced20Low = false
                    if (pct > 12) announced10Critical = false
                    if (pct < 98) announced100Full = false

                    // 100% Full alert while charging
                    if (charging && pct >= 100 && !announced100Full) {
                        announced100Full = true
                        announce("Battery 100 percent full ho gayi hai. Charger nikal lijiye.")
                    }

                    // 10% Critical Low alert (not charging)
                    if (!charging && pct in 1..10 && !announced10Critical) {
                        announced10Critical = true
                        announced20Low = true
                        announce("Battery bahut kam hai, sirf $pct percent bachi hai. Jaldi charger lagaiye.")
                    } else if (!charging && pct in 11..20 && !announced20Low) {
                        // 20% Low alert (not charging)
                        announced20Low = true
                        announce("Battery low hai, sirf $pct percent bachi hai. Charger laga lijiye.")
                    }
                }
            }
        }
    }

    fun start() {
        if (registered) return
        runCatching {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
                addAction(Intent.ACTION_BATTERY_CHANGED)
            }
            val sticky = context.registerReceiver(receiver, filter)
            registered = true
            if (sticky != null) {
                val level = sticky.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = sticky.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                val pct = if (level >= 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else -1
                val plugged = sticky.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
                val charging = plugged != 0
                lastChargingState = charging
                updateSnapshot(pct, charging)
            }
        }.onFailure { err ->
            Log.e(TAG, "Failed to register BatteryVoiceMonitor", err)
        }
    }

    fun stop() {
        if (!registered) return
        runCatching { context.unregisterReceiver(receiver) }
        registered = false
    }

    fun announceCurrentBatteryNow(): String {
        val snap = _snapshot.value
        val pct = if (snap.percent >= 0) snap.percent else readCurrentPercent(context)
        val msg = when {
            pct >= 100 && snap.isCharging -> "Battery 100 percent full ho gayi hai, charger nikal lijiye."
            snap.isCharging -> "Phone abhi charging par hai, battery $pct percent ho gayi hai."
            pct in 1..10 -> "Battery bahut kam hai, sirf $pct percent bachi hai. Jaldi charger lagaiye."
            pct in 11..20 -> "Battery low hai, sirf $pct percent bachi hai. Charger laga lijiye."
            pct >= 0 -> "Abhi phone ki battery $pct percent bachi hai."
            else -> "Battery status check ho raha hai."
        }
        announce(msg, forceSpeak = true)
        return msg
    }

    fun testChargingAnnouncement(sampleEvent: String) {
        val msg = when (sampleEvent) {
            "plugged" -> "Charging lag gaya hai. Abhi battery ${_snapshot.value.percent.coerceAtLeast(50)} percent hai."
            "unplugged" -> "Charging nikal gaya hai. Abhi battery ${_snapshot.value.percent.coerceAtLeast(50)} percent bachi hai."
            "full" -> "Battery 100 percent full ho gayi hai. Charger nikal lijiye."
            "low20" -> "Battery low hai, sirf 20 percent bachi hai. Charger laga lijiye."
            "low10" -> "Battery bahut kam hai, sirf 10 percent bachi hai. Jaldi charger lagaiye."
            else -> announceCurrentBatteryNow()
        }
        announce(msg, forceSpeak = true)
    }

    private fun readCurrentPercent(ctx: Context): Int {
        return runCatching {
            val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            if (pct in 0..100) pct else _snapshot.value.percent
        }.getOrDefault(_snapshot.value.percent)
    }

    private fun updateSnapshot(percent: Int, isCharging: Boolean) {
        val label = when {
            percent < 0 -> "Battery status ready"
            isCharging && percent >= 100 -> "100% · Fully Charged"
            isCharging -> "$percent% · Charging"
            percent <= 10 -> "$percent% · Critical Low"
            percent <= 20 -> "$percent% · Low Battery"
            else -> "$percent% · Discharging"
        }
        _snapshot.value = _snapshot.value.copy(
            percent = percent,
            isCharging = isCharging,
            statusText = label
        )
    }

    private fun announce(message: String, forceSpeak: Boolean = false) {
        _snapshot.value = _snapshot.value.copy(lastAnnouncement = message)
        DiagnosticsLogger.logInfo(DiagnosticCategory.SYSTEM, "Battery Voice Alert", message)
        if (forceSpeak || isEnabledProvider()) {
            onSpeakAnnouncement(message)
        }
    }
}
