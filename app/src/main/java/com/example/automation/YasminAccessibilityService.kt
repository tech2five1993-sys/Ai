package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Optional, user-consented AccessibilityService enabling live screen reading,
 * button clicks by text or screen coordinates, text entry, swipes/scrolling, and navigation.
 * Strictly skips password fields and never bypasses authentication or banking flows.
 */
class YasminAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        private var activeInstance: YasminAccessibilityService? = null

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _lastAutomationStatus = MutableStateFlow<String?>(null)
        val lastAutomationStatus: StateFlow<String?> = _lastAutomationStatus.asStateFlow()

        // Strictly flag-gated auto-clickers: NEVER click anything unless armed by an explicit user command
        @Volatile private var waSendArmedUntilMs: Long = 0L
        @Volatile private var waTargetLabel: String = ""
        @Volatile private var ytPlayArmedUntilMs: Long = 0L
        @Volatile private var ytTargetQuery: String = ""

        fun getInstance(): YasminAccessibilityService? = activeInstance

        fun armWhatsAppAutoSend(contactLabel: String, timeoutMs: Long = 10_000L) {
            waTargetLabel = contactLabel
            waSendArmedUntilMs = System.currentTimeMillis() + timeoutMs
            activeInstance?.scheduleAutomationPoll()
        }

        fun armYouTubeAutoPlay(query: String, timeoutMs: Long = 15_000L) {
            ytTargetQuery = query
            ytPlayArmedUntilMs = System.currentTimeMillis() + timeoutMs
            activeInstance?.scheduleAutomationPoll()
        }
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val pollRunnable = object : Runnable {
        override fun run() {
            val now = System.currentTimeMillis()
            val waActive = now < waSendArmedUntilMs
            val ytActive = now < ytPlayArmedUntilMs
            if (!waActive && !ytActive) return

            if (waActive && tryClickWhatsAppSend()) {
                waSendArmedUntilMs = 0L
                _lastAutomationStatus.value = "$waTargetLabel ko WhatsApp message bhej diya."
            }
            if (ytActive && tryClickFirstRealYouTubeVideo()) {
                ytPlayArmedUntilMs = 0L
            }

            if (System.currentTimeMillis() < waSendArmedUntilMs || System.currentTimeMillis() < ytPlayArmedUntilMs) {
                mainHandler.postDelayed(this, 500L)
            }
        }
    }

    internal fun scheduleAutomationPoll() {
        mainHandler.removeCallbacks(pollRunnable)
        mainHandler.postDelayed(pollRunnable, 450L)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        _isRunning.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val now = System.currentTimeMillis()
        val pkg = event?.packageName?.toString().orEmpty()
        if (now < waSendArmedUntilMs && (pkg == "com.whatsapp" || pkg == "com.whatsapp.w4b" || pkg.isEmpty())) {
            if (tryClickWhatsAppSend()) {
                waSendArmedUntilMs = 0L
                _lastAutomationStatus.value = "$waTargetLabel ko WhatsApp message bhej diya."
            }
        }
        if (now < ytPlayArmedUntilMs && (pkg == "com.google.android.youtube" || pkg.isEmpty())) {
            if (tryClickFirstRealYouTubeVideo()) {
                ytPlayArmedUntilMs = 0L
            }
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        super.onDestroy()
        mainHandler.removeCallbacks(pollRunnable)
        if (activeInstance === this) {
            activeInstance = null
        }
        _isRunning.value = false
    }

    private fun tryClickWhatsAppSend(): Boolean {
        val root = rootInActiveWindow ?: return false
        val rootPkg = root.packageName?.toString().orEmpty()
        if (rootPkg != "com.whatsapp" && rootPkg != "com.whatsapp.w4b") return false

        val sendIds = listOf("com.whatsapp:id/send", "com.whatsapp.w4b:id/send")
        for (id in sendIds) {
            val matches = runCatching { root.findAccessibilityNodeInfosByViewId(id) }.getOrNull().orEmpty()
            for (node in matches) {
                if (node.isVisibleToUser && node.isEnabled && clickNodeOrBounds(node)) {
                    return true
                }
            }
        }
        // Fallback: contentDescription == "Send"
        val sendByDesc = findExactDescNode(root, "send")
        if (sendByDesc != null && sendByDesc.isVisibleToUser && sendByDesc.isEnabled) {
            return clickNodeOrBounds(sendByDesc)
        }
        return false
    }

    private fun findExactDescNode(node: AccessibilityNodeInfo?, targetLower: String): AccessibilityNodeInfo? {
        if (node == null || node.isPassword) return null
        val desc = node.contentDescription?.toString()?.trim()?.lowercase().orEmpty()
        if (desc == targetLower && node.isClickable) return node
        for (i in 0 until node.childCount) {
            val found = findExactDescNode(node.getChild(i), targetLower)
            if (found != null) return found
        }
        return null
    }

    private fun tryClickFirstRealYouTubeVideo(): Boolean {
        val root = rootInActiveWindow ?: return false
        val rootPkg = root.packageName?.toString().orEmpty()
        if (rootPkg != "com.google.android.youtube") return false

        val dm = resources.displayMetrics
        val minTopPx = (dm.heightPixels * 0.14f).toInt()
        val videoNode = findFirstNonAdYouTubeVideo(root, minTopPx) ?: return false
        val title = (videoNode.contentDescription ?: videoNode.text)?.toString()?.trim()?.take(70).orEmpty()
        val clicked = clickNodeOrBounds(videoNode)
        if (clicked) {
            _lastAutomationStatus.value = if (title.isNotBlank()) "Chala diya: $title" else "Chala diya: $ytTargetQuery"
        }
        return clicked
    }

    private fun findFirstNonAdYouTubeVideo(node: AccessibilityNodeInfo?, minTopPx: Int): AccessibilityNodeInfo? {
        if (node == null || !node.isVisibleToUser) return null
        val desc = node.contentDescription?.toString().orEmpty()
        val text = node.text?.toString().orEmpty()
        val combined = "$desc $text".trim()
        val lower = combined.lowercase()

        // Skip ads, sponsored cards, shorts shelf, search bar & action buttons
        val isAdOrShorts = lower.contains("sponsored") ||
            lower.contains("promoted") ||
            lower.contains("shorts") ||
            Regex("\\bad\\b").containsMatchIn(lower) ||
            lower.contains("visit advertiser") ||
            lower.contains("subscribe") ||
            lower.contains("search youtube")

        if (!isAdOrShorts && combined.length >= 18) {
            val looksLikeRealVideo = lower.contains("views") ||
                lower.contains("minute") ||
                lower.contains("second") ||
                lower.contains("hour") ||
                lower.contains("ago") ||
                lower.contains("play video")
            if (looksLikeRealVideo) {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                if (rect.top >= minTopPx && rect.width() >= 180 && rect.height() >= 80) {
                    return node
                }
            }
        }
        for (i in 0 until node.childCount) {
            val found = findFirstNonAdYouTubeVideo(node.getChild(i), minTopPx)
            if (found != null) return found
        }
        return null
    }

    fun readVisibleScreenText(maxLines: Int = 30): List<String> {
        val root = rootInActiveWindow ?: return emptyList()
        val collected = mutableListOf<String>()
        collectTextSafe(root, collected, maxLines)
        return collected
    }

    /**
     * Returns a compact summary of visible UI text elements with their normalized (0..1)
     * screen centers so Gemini Vision can tap exact items on the shared screen.
     */
    fun readVisibleScreenTreeSummary(maxItems: Int = 32): String {
        val root = rootInActiveWindow ?: return ""
        val dm = resources.displayMetrics
        val w = dm.widthPixels.coerceAtLeast(1).toFloat()
        val h = dm.heightPixels.coerceAtLeast(1).toFloat()
        val items = mutableListOf<String>()
        collectNodesWithCoords(root, items, maxItems, w, h)
        return items.joinToString("\n")
    }

    private fun collectNodesWithCoords(
        node: AccessibilityNodeInfo?,
        out: MutableList<String>,
        limit: Int,
        screenW: Float,
        screenH: Float
    ) {
        if (node == null || out.size >= limit) return
        if (node.isPassword) return

        val label = (node.text ?: node.contentDescription)?.toString()?.trim()
        if (!label.isNullOrEmpty() && node.isVisibleToUser) {
            val rect = Rect()
            node.getBoundsInScreen(rect)
            if (rect.width() > 0 && rect.height() > 0) {
                val cx = (rect.exactCenterX() / screenW).coerceIn(0f, 1f)
                val cy = (rect.exactCenterY() / screenH).coerceIn(0f, 1f)
                val tag = buildString {
                    append("\"${label.take(60)}\"")
                    if (node.isClickable) append(" [clickable]")
                    if (node.isEditable) append(" [input]")
                    append(" @(${"%.2f".format(cx)},${"%.2f".format(cy)})")
                }
                if (tag !in out) out.add(tag)
            }
        }
        for (i in 0 until node.childCount) {
            if (out.size >= limit) break
            collectNodesWithCoords(node.getChild(i), out, limit, screenW, screenH)
        }
    }

    private fun collectTextSafe(node: AccessibilityNodeInfo?, out: MutableList<String>, limit: Int) {
        if (node == null || out.size >= limit) return
        if (node.isPassword) return

        val label = (node.text ?: node.contentDescription)?.toString()?.trim()
        if (!label.isNullOrEmpty() && label !in out) {
            out.add(label.take(120))
        }
        for (i in 0 until node.childCount) {
            if (out.size >= limit) break
            collectTextSafe(node.getChild(i), out, limit)
        }
    }

    /**
     * Clicks a visible UI element matching [targetText] via ACTION_CLICK on clickable parent,
     * falling back to a real gesture tap at the node's screen bounds center.
     */
    fun clickNodeByText(targetText: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val needle = targetText.trim()
        if (needle.isEmpty()) return false

        val directNodes = root.findAccessibilityNodeInfosByText(needle).orEmpty()
        for (node in directNodes) {
            if (node.isPassword || !node.isVisibleToUser) continue
            if (clickNodeOrBounds(node)) return true
        }

        // Fallback: recursive case-insensitive search including contentDescription
        val match = findNodeByTextOrDesc(root, needle.lowercase())
        if (match != null && clickNodeOrBounds(match)) return true
        return false
    }

    private fun clickNodeOrBounds(node: AccessibilityNodeInfo): Boolean {
        var clickable: AccessibilityNodeInfo? = node
        while (clickable != null && !clickable.isClickable) {
            clickable = clickable.parent
        }
        if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            return true
        }
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.width() > 4 && rect.height() > 4) {
            return tapAtPixels(rect.exactCenterX(), rect.exactCenterY())
        }
        return false
    }

    private fun findNodeByTextOrDesc(node: AccessibilityNodeInfo?, needleLower: String): AccessibilityNodeInfo? {
        if (node == null || node.isPassword) return null
        val text = node.text?.toString()?.lowercase().orEmpty()
        val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
        if (node.isVisibleToUser && (text.contains(needleLower) || desc.contains(needleLower))) {
            return node
        }
        for (i in 0 until node.childCount) {
            val found = findNodeByTextOrDesc(node.getChild(i), needleLower)
            if (found != null) return found
        }
        return null
    }

    /** Dispatches a real tap gesture at normalized screen coordinates (xRatio, yRatio in 0.0..1.0). */
    fun tapAtNormalized(xRatio: Float, yRatio: Float): Boolean {
        val dm = resources.displayMetrics
        val x = (xRatio.coerceIn(0.02f, 0.98f) * dm.widthPixels)
        val y = (yRatio.coerceIn(0.02f, 0.98f) * dm.heightPixels)
        return tapAtPixels(x, y)
    }

    private fun tapAtPixels(x: Float, y: Float): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 65L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    /**
     * Types [text] into the currently focused editable field or an editable field matching [fieldHint].
     * Strictly skips password fields.
     */
    fun typeIntoField(text: String, fieldHint: String? = null): Boolean {
        val root = rootInActiveWindow ?: return false
        val targetNode = findEditableNode(root, fieldHint?.trim()?.lowercase())
            ?: root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: return false

        if (targetNode.isPassword) return false
        targetNode.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        targetNode.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return targetNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findEditableNode(node: AccessibilityNodeInfo?, hintLower: String?): AccessibilityNodeInfo? {
        if (node == null || node.isPassword) return null
        if (node.isEditable && node.isVisibleToUser) {
            if (hintLower.isNullOrBlank()) return node
            val text = node.text?.toString()?.lowercase().orEmpty()
            val desc = node.contentDescription?.toString()?.lowercase().orEmpty()
            val hint = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                node.hintText?.toString()?.lowercase().orEmpty()
            } else ""
            if (text.contains(hintLower) || desc.contains(hintLower) || hint.contains(hintLower)) {
                return node
            }
        }
        for (i in 0 until node.childCount) {
            val found = findEditableNode(node.getChild(i), hintLower)
            if (found != null) return found
        }
        return null
    }

    fun scrollForward(): Boolean {
        val root = rootInActiveWindow ?: return false
        return findAndScroll(root) || swipeScreen("DOWN")
    }

    fun swipeScreen(direction: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val path = Path()
        when (direction.uppercase()) {
            "UP" -> {
                path.moveTo(w * 0.5f, h * 0.30f)
                path.lineTo(w * 0.5f, h * 0.78f)
            }
            "LEFT" -> {
                path.moveTo(w * 0.80f, h * 0.5f)
                path.lineTo(w * 0.20f, h * 0.5f)
            }
            "RIGHT" -> {
                path.moveTo(w * 0.20f, h * 0.5f)
                path.lineTo(w * 0.80f, h * 0.5f)
            }
            else -> { // DOWN (scroll forward)
                path.moveTo(w * 0.5f, h * 0.78f)
                path.lineTo(w * 0.5f, h * 0.28f)
            }
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 280L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun findAndScroll(node: AccessibilityNodeInfo?): Boolean {
        if (node == null) return false
        if (node.isScrollable) {
            if (node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) return true
        }
        for (i in 0 until node.childCount) {
            if (findAndScroll(node.getChild(i))) return true
        }
        return false
    }

    fun navigateBack(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun navigateHome(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
}
