package com.zoya.ai.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject

/**
 * Zoya's "hands and eyes" on the device.
 * Once the user enables this in Settings > Accessibility, it can read what's
 * on screen and perform taps/typing/scrolling on Zoya's behalf.
 */
class ZoyaAccessibilityService : AccessibilityService() {

    companion object {
        var instance: ZoyaAccessibilityService? = null
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Reserved for future event-driven automation.
    }

    override fun onInterrupt() {
        instance = null
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
    }

    fun goBack() = try { performGlobalAction(GLOBAL_ACTION_BACK) } catch (e: Exception) { false }
    fun goHome() = try { performGlobalAction(GLOBAL_ACTION_HOME) } catch (e: Exception) { false }
    fun openRecents() = try { performGlobalAction(GLOBAL_ACTION_RECENTS) } catch (e: Exception) { false }

    /** Finds the first element whose visible text/description contains [query] and taps it. */
    fun tapByText(query: String): Boolean {
        return try {
            val root = rootInActiveWindow ?: return false
            val target = findNodeByText(root, query.lowercase(), 0) ?: return false
            performTapOnNode(target)
        } catch (e: Exception) {
            false
        }
    }

    private fun findNodeByText(node: AccessibilityNodeInfo, query: String, depth: Int): AccessibilityNodeInfo? {
        if (depth > 60) return null
        val text = node.text?.toString()?.lowercase() ?: ""
        val desc = node.contentDescription?.toString()?.lowercase() ?: ""
        if (text.contains(query) || desc.contains(query)) {
            return if (node.isClickable) node else (findClickableParent(node) ?: node)
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findNodeByText(child, query, depth + 1)?.let { return it }
        }
        return null
    }

    private fun findClickableParent(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        return try {
            var current = node.parent
            var depth = 0
            while (current != null && depth < 6) {
                if (current.isClickable) return current
                current = current.parent
                depth++
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    private fun performTapOnNode(node: AccessibilityNodeInfo): Boolean {
        return try {
            if (node.actionList.any { it.id == AccessibilityNodeInfo.ACTION_CLICK }) {
                node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            } else {
                val rect = Rect()
                node.getBoundsInScreen(rect)
                tapAtCoordinates(rect.centerX().toFloat(), rect.centerY().toFloat())
            }
        } catch (e: Exception) {
            false
        }
    }

    /**
     * Taps WhatsApp's Send button. Tries the stable resource-id first (works across
     * WhatsApp versions/languages), falls back to a text search if that fails.
     */
    fun tapWhatsAppSendButton(): Boolean {
        return try {
            val root = rootInActiveWindow ?: return false
            val byId = root.findAccessibilityNodeInfosByViewId("com.whatsapp:id/send")
            if (byId.isNotEmpty()) {
                performTapOnNode(byId[0])
            } else {
                tapByText("send")
            }
        } catch (e: Exception) {
            false
        }
    }

    /** Taps at raw x/y screen coordinates via a gesture. */
    fun tapAtCoordinates(x: Float, y: Float): Boolean {
        return try {
            val path = Path().apply { moveTo(x, y) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, 80))
                .build()
            dispatchGesture(gesture, null, null)
        } catch (e: Exception) {
            false
        }
    }

    /** Types [text] into the currently focused editable field. */
    fun typeText(text: String): Boolean {
        return try {
            val root = rootInActiveWindow ?: return false
            val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
            val args = Bundle()
            args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
            focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } catch (e: Exception) {
            false
        }
    }

    /** Scrolls the first scrollable container found, forward ("down") or backward ("up"). */
    fun scroll(direction: String): Boolean {
        return try {
            val root = rootInActiveWindow ?: return false
            val scrollable = findScrollable(root, 0) ?: return false
            val action = if (direction == "up" || direction == "backward")
                AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            else
                AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
            scrollable.performAction(action)
        } catch (e: Exception) {
            false
        }
    }

    private fun findScrollable(node: AccessibilityNodeInfo, depth: Int): AccessibilityNodeInfo? {
        if (depth > 60) return null
        if (node.isScrollable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            findScrollable(child, depth + 1)?.let { return it }
        }
        return null
    }

    /** Returns a simplified JSON list of visible text/labels so Zoya can "read" the screen without a screenshot. */
    fun dumpScreenText(): String {
        return try {
            val root = rootInActiveWindow ?: return "[]"
            val items = JSONArray()
            collectText(root, items, 0)
            items.toString()
        } catch (e: Exception) {
            "[]"
        }
    }

    private fun collectText(node: AccessibilityNodeInfo, items: JSONArray, depth: Int) {
        if (depth > 40 || items.length() > 300) return
        val text = node.text?.toString()?.trim()
        val desc = node.contentDescription?.toString()?.trim()
        val label = if (!text.isNullOrEmpty()) text else desc
        if (!label.isNullOrEmpty()) {
            items.put(JSONObject().apply {
                put("text", label)
                put("clickable", node.isClickable)
            })
        }
        for (i in 0 until node.childCount) {
            node.getChild(i)?.let { collectText(it, items, depth + 1) }
        }
    }
}
