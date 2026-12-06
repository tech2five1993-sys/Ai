package com.example.automation

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

data class CapturedNotification(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val postedAt: Long,
    val canDirectReply: Boolean
)

private data class NotificationReplyHandle(
    val pendingIntent: PendingIntent,
    val remoteInput: RemoteInput
)

class YasminNotificationListener : NotificationListenerService() {

    companion object {
        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _recentNotifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
        val recentNotifications: StateFlow<List<CapturedNotification>> = _recentNotifications.asStateFlow()

        private val replyHandles = ConcurrentHashMap<String, NotificationReplyHandle>()

        fun replyToNotification(
            context: Context,
            targetQuery: String,
            replyMessage: String
        ): String {
            if (replyMessage.isBlank()) return "Reply message is empty."
            val list = _recentNotifications.value
            val queryLower = targetQuery.trim().lowercase()
            val match = list.firstOrNull { n ->
                n.canDirectReply && (
                    queryLower.isBlank() ||
                        n.title.lowercase().contains(queryLower) ||
                        n.appLabel.lowercase().contains(queryLower) ||
                        n.packageName.lowercase().contains(queryLower)
                    )
            } ?: return "No replyable notification found matching '${targetQuery.ifBlank { "recent messages" }}'."

            val handle = replyHandles[match.key]
                ?: return "Direct reply action expired for ${match.title}."

            return try {
                val fillInIntent = Intent()
                val bundle = Bundle().apply {
                    putCharSequence(handle.remoteInput.resultKey, replyMessage)
                }
                RemoteInput.addResultsToIntent(arrayOf(handle.remoteInput), fillInIntent, bundle)
                handle.pendingIntent.send(context, 0, fillInIntent)
                "Replied to ${match.title} (${match.appLabel}): \"$replyMessage\""
            } catch (e: Exception) {
                "Could not send reply to ${match.title}: ${e.localizedMessage ?: "Permission denied"}"
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
        refreshActiveNotifications()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        refreshActiveNotifications()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        refreshActiveNotifications()
    }

    private fun refreshActiveNotifications() {
        val freshHandles = mutableMapOf<String, NotificationReplyHandle>()
        val list = runCatching { activeNotifications }.getOrNull().orEmpty()
            .filterNot { it.isOngoing }
            .mapNotNull { sbn ->
                val notification = sbn.notification ?: return@mapNotNull null
                val extras = notification.extras ?: return@mapNotNull null
                val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
                val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
                if (title.isEmpty() && text.isEmpty()) return@mapNotNull null

                val replyAction = findReplyAction(notification)
                if (replyAction != null) {
                    freshHandles[sbn.key] = replyAction
                }

                CapturedNotification(
                    key = sbn.key,
                    packageName = sbn.packageName,
                    appLabel = friendlyAppLabel(sbn.packageName),
                    title = title,
                    text = text.take(200),
                    postedAt = sbn.postTime,
                    canDirectReply = replyAction != null
                )
            }
            .sortedByDescending { it.postedAt }
            .take(25)

        replyHandles.clear()
        replyHandles.putAll(freshHandles)
        _recentNotifications.value = list
    }

    private fun findReplyAction(notification: Notification): NotificationReplyHandle? {
        val actions = notification.actions ?: return null
        for (action in actions) {
            val inputs = action.remoteInputs ?: continue
            val firstInput = inputs.firstOrNull() ?: continue
            val pi = action.actionIntent ?: continue
            return NotificationReplyHandle(pendingIntent = pi, remoteInput = firstInput)
        }
        return null
    }

    private fun friendlyAppLabel(pkg: String): String = when (pkg) {
        "com.whatsapp" -> "WhatsApp"
        "com.whatsapp.w4b" -> "WhatsApp Business"
        "com.facebook.orca" -> "Messenger"
        "com.instagram.android" -> "Instagram"
        "org.telegram.messenger" -> "Telegram"
        "com.google.android.gm" -> "Gmail"
        else -> runCatching {
            val ai = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(pkg.substringAfterLast('.'))
    }
}
