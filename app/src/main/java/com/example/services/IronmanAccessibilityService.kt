package com.example.services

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

data class ScreenUiElement(
    val text: String,
    val contentDescription: String,
    val className: String,
    val isClickable: Boolean,
    val isEditable: Boolean,
    val bounds: Rect,
    val viewIdResourceName: String = "",
    val hintText: String = "",
    val isScrollable: Boolean = false,
    val isCheckable: Boolean = false,
    val isChecked: Boolean = false,
    val isPassword: Boolean = false,
    val isFocused: Boolean = false
) {
    /**
     * Human-readable label suitable for UI chips and AI grounding,
     * never exposing plaintext content of password fields.
     */
    fun displayLabel(): String {
        val rawText = if (isPassword && text.isNotBlank()) "••••••" else text
        return rawText
            .ifBlank { hintText }
            .ifBlank { contentDescription }
            .ifBlank { viewIdResourceName.substringAfterLast('/') }
            .ifBlank { className }
    }
}

/**
 * User-authorized Android AccessibilityService enabling safe screen node reading,
 * button clicking, smart form filling, scrolling, and global navigation actions
 * (OpenUltron + Freefall pattern).
 */
class IronmanAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile
        var instance: IronmanAccessibilityService? = null
            private set

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _activePackage = MutableStateFlow("")
        val activePackage: StateFlow<String> = _activePackage.asStateFlow()

        private val _latestElements = MutableStateFlow<List<ScreenUiElement>>(emptyList())
        val latestElements: StateFlow<List<ScreenUiElement>> = _latestElements.asStateFlow()

        private val _lastEventTimestamp = MutableStateFlow(0L)
        val lastEventTimestamp: StateFlow<Long> = _lastEventTimestamp.asStateFlow()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isConnected.value = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.packageName?.toString()?.let {
            if (it.isNotBlank()) _activePackage.value = it
        }
        _lastEventTimestamp.value = System.currentTimeMillis()
    }

    override fun onInterrupt() {
        // Respect OS interruption
    }

    override fun onDestroy() {
        super.onDestroy()
        instance = null
        _isConnected.value = false
    }

    private fun extractHint(node: AccessibilityNodeInfo): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            node.hintText?.toString().orEmpty().trim()
        } else {
            ""
        }
    }

    private fun toScreenUiElement(node: AccessibilityNodeInfo): ScreenUiElement? {
        val rect = Rect()
        node.getBoundsInScreen(rect)
        if (rect.isEmpty) return null
        val label = node.text?.toString().orEmpty().trim()
        val desc = node.contentDescription?.toString().orEmpty().trim()
        val hint = extractHint(node)
        val viewId = node.viewIdResourceName.orEmpty().trim()
        if (label.isEmpty() && desc.isEmpty() && hint.isEmpty() && !node.isClickable && !node.isEditable && !node.isScrollable) {
            return null
        }
        return ScreenUiElement(
            text = if (node.isPassword && label.isNotEmpty()) "••••••" else label,
            contentDescription = desc,
            className = node.className?.toString()?.substringAfterLast('.').orEmpty(),
            isClickable = node.isClickable,
            isEditable = node.isEditable,
            bounds = rect,
            viewIdResourceName = viewId,
            hintText = hint,
            isScrollable = node.isScrollable,
            isCheckable = node.isCheckable,
            isChecked = node.isChecked,
            isPassword = node.isPassword,
            isFocused = node.isFocused
        )
    }

    fun captureVisibleElements(maxNodes: Int = 80): List<ScreenUiElement> {
        val root = rootInActiveWindow ?: return emptyList()
        val results = mutableListOf<ScreenUiElement>()
        fun traverse(node: AccessibilityNodeInfo?) {
            if (node == null || results.size >= maxNodes) return
            toScreenUiElement(node)?.let { results.add(it) }
            for (i in 0 until node.childCount) {
                traverse(node.getChild(i))
            }
        }
        traverse(root)
        _latestElements.value = results
        return results
    }

    fun formatScreenSummary(): String {
        val elements = captureVisibleElements()
        if (elements.isEmpty()) return "No readable UI nodes found on current screen."
        val pkg = _activePackage.value.ifBlank { "active app" }
        return buildString {
            appendLine("Active app: $pkg (${elements.size} UI elements)")
            elements.take(40).forEachIndexed { idx, el ->
                val label = el.displayLabel()
                val role = buildList {
                    if (el.isClickable) add("clickable")
                    if (el.isEditable) add(if (el.isPassword) "password-input" else "input")
                    if (el.isScrollable) add("scrollable")
                    if (el.isCheckable) add(if (el.isChecked) "checked" else "unchecked")
                    if (el.isFocused) add("focused")
                }.joinToString(",")
                val idTag = el.viewIdResourceName.substringAfterLast('/').takeIf { it.isNotBlank() }
                    ?.let { " id=$it" }.orEmpty()
                appendLine("${idx + 1}. [$label]${if (role.isNotBlank()) " ($role)" else ""}$idTag")
            }
        }
    }

    private fun clickNodeOrAncestor(node: AccessibilityNodeInfo): Boolean {
        var current: AccessibilityNodeInfo? = node
        var depth = 0
        while (current != null && depth < 6) {
            if (current.isClickable && current.isEnabled) {
                return current.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            }
            current = current.parent
            depth++
        }
        return false
    }

    fun clickByText(query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return false
        val root = rootInActiveWindow ?: return false

        // Fast native lookup first
        val matches = root.findAccessibilityNodeInfosByText(needle)
        for (node in matches) {
            if (clickNodeOrAncestor(node)) return true
        }

        // Fallback DFS matching contentDescription, hintText, and viewIdResourceName
        var found: AccessibilityNodeInfo? = null
        fun search(node: AccessibilityNodeInfo?) {
            if (node == null || found != null) return
            val candidates = listOf(
                node.text?.toString().orEmpty(),
                node.contentDescription?.toString().orEmpty(),
                extractHint(node),
                node.viewIdResourceName.orEmpty().substringAfterLast('/')
            )
            if (candidates.any { it.contains(needle, ignoreCase = true) }) {
                found = node
                return
            }
            for (i in 0 until node.childCount) {
                search(node.getChild(i))
            }
        }
        search(root)
        return found?.let { clickNodeOrAncestor(it) } ?: false
    }

    fun clickByViewId(viewId: String): Boolean {
        val needle = viewId.trim()
        if (needle.isEmpty()) return false
        val root = rootInActiveWindow ?: return false
        val matches = root.findAccessibilityNodeInfosByViewId(needle)
        for (node in matches) {
            if (clickNodeOrAncestor(node)) return true
        }
        // Suffix match fallback when caller omits package prefix
        var found: AccessibilityNodeInfo? = null
        fun search(node: AccessibilityNodeInfo?) {
            if (node == null || found != null) return
            val id = node.viewIdResourceName.orEmpty()
            if (id.isNotEmpty() && id.endsWith(needle, ignoreCase = true)) {
                found = node
                return
            }
            for (i in 0 until node.childCount) {
                search(node.getChild(i))
            }
        }
        search(root)
        return found?.let { clickNodeOrAncestor(it) } ?: false
    }

    fun tapAtCoordinates(x: Float, y: Float): Boolean {
        if (x < 0f || y < 0f) return false
        val path = Path().apply { moveTo(x, y) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 90))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    private fun setNodeText(node: AccessibilityNodeInfo, value: String): Boolean {
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        }
        return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun setTextOnFocused(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        return setNodeText(focused, text)
    }

    /**
     * Locates an editable input matching `fieldQuery` (by viewId, hint, contentDescription,
     * existing text, or immediately preceding label) and fills it using ACTION_SET_TEXT.
     * Returns Pair(success, isPasswordField).
     */
    fun fillFieldByQuery(fieldQuery: String, value: String): Pair<Boolean, Boolean> {
        val root = rootInActiveWindow ?: return false to false
        val needle = fieldQuery.trim()
        if (needle.isEmpty()) {
            val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false to false
            return setNodeText(focused, value) to focused.isPassword
        }

        val orderedNodes = mutableListOf<AccessibilityNodeInfo>()
        fun collect(node: AccessibilityNodeInfo?) {
            if (node == null || orderedNodes.size >= 160) return
            orderedNodes.add(node)
            for (i in 0 until node.childCount) {
                collect(node.getChild(i))
            }
        }
        collect(root)

        // Pass 1: direct match on editable node metadata
        for (node in orderedNodes) {
            if (!node.isEditable) continue
            val candidates = listOf(
                node.viewIdResourceName.orEmpty().substringAfterLast('/'),
                extractHint(node),
                node.contentDescription?.toString().orEmpty(),
                node.text?.toString().orEmpty()
            )
            if (candidates.any { it.isNotBlank() && it.contains(needle, ignoreCase = true) }) {
                return setNodeText(node, value) to node.isPassword
            }
        }

        // Pass 2: preceding sibling/label text right before an editable field
        for (idx in orderedNodes.indices) {
            val node = orderedNodes[idx]
            val labelText = node.text?.toString().orEmpty()
                .ifBlank { node.contentDescription?.toString().orEmpty() }
            if (labelText.contains(needle, ignoreCase = true)) {
                for (next in (idx + 1) until minOf(idx + 5, orderedNodes.size)) {
                    val candidate = orderedNodes[next]
                    if (candidate.isEditable) {
                        return setNodeText(candidate, value) to candidate.isPassword
                    }
                }
            }
        }

        return false to false
    }

    fun performScroll(down: Boolean): Boolean {
        // First try native Accessibility scroll action on a scrollable container
        val root = rootInActiveWindow
        if (root != null) {
            val action = if (down) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            var scrolled = false
            fun tryScrollNode(node: AccessibilityNodeInfo?) {
                if (node == null || scrolled) return
                if (node.isScrollable) {
                    if (node.performAction(action)) {
                        scrolled = true
                        return
                    }
                }
                for (i in 0 until node.childCount) {
                    tryScrollNode(node.getChild(i))
                }
            }
            tryScrollNode(root)
            if (scrolled) return true
        }

        // Gesture swipe fallback
        val metrics = resources.displayMetrics
        val x = metrics.widthPixels * 0.5f
        val startY = metrics.heightPixels * if (down) 0.72f else 0.30f
        val endY = metrics.heightPixels * if (down) 0.28f else 0.74f
        val path = Path().apply {
            moveTo(x, startY)
            lineTo(x, endY)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 260))
            .build()
        return dispatchGesture(gesture, null, null)
    }

    fun pressBackGlobal(): Boolean = performGlobalAction(GLOBAL_ACTION_BACK)
    fun pressHomeGlobal(): Boolean = performGlobalAction(GLOBAL_ACTION_HOME)
    fun openRecentsGlobal(): Boolean = performGlobalAction(GLOBAL_ACTION_RECENTS)
    fun openNotificationsGlobal(): Boolean = performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)
    fun openQuickSettingsGlobal(): Boolean = performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
}
