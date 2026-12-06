package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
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

        fun getInstance(): YasminAccessibilityService? = activeInstance
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        activeInstance = this
        _isRunning.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        super.onDestroy()
        if (activeInstance === this) {
            activeInstance = null
        }
        _isRunning.value = false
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
