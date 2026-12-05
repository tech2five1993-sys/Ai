package com.example.automation

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Optional, user-consented AccessibilityService enabling screen reading,
 * accessible button clicks, scrolling, and back navigation.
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

    fun readVisibleScreenText(maxLines: Int = 25): List<String> {
        val root = rootInActiveWindow ?: return emptyList()
        val collected = mutableListOf<String>()
        collectTextSafe(root, collected, maxLines)
        return collected
    }

    private fun collectTextSafe(node: AccessibilityNodeInfo?, out: MutableList<String>, limit: Int) {
        if (node == null || out.size >= limit) return
        // Security safeguard: never read password input fields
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

    fun clickNodeByText(targetText: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val nodes = root.findAccessibilityNodeInfosByText(targetText) ?: return false
        for (node in nodes) {
            if (node.isPassword) continue
            var clickable: AccessibilityNodeInfo? = node
            while (clickable != null && !clickable.isClickable) {
                clickable = clickable.parent
            }
            if (clickable != null && clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true
            }
        }
        return false
    }

    fun scrollForward(): Boolean {
        val root = rootInActiveWindow ?: return false
        return findAndScroll(root)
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
}
