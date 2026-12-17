package com.roamshield.guard

import android.view.accessibility.AccessibilityNodeInfo

/**
 * Recognises the System UI panels the lock screen guard closes. It looks for System UI view ids
 * first, which do not depend on the phone's language, then for the English labels of the
 * power menu and the connectivity tiles.
 */
internal object PanelDetector {
    private const val MAX_NODES = 400

    private val quickSettingsIds = setOf(
        "quick_qs_panel", "quick_settings_panel", "qs_footer_actions", "qs_header",
        "quick_settings_container", "qs_container", "expanded_qs_scroll_view",
    )
    private val quickSettingsLabels = setOf(
        "internet", "wi-fi", "wifi", "bluetooth", "airplane mode", "aeroplane mode",
        "mobile data", "hotspot", "location", "do not disturb", "battery saver",
    )
    private val powerMenuIdPrefixes = listOf("global_actions", "power_menu")
    private val powerMenuLabels = setOf("power off", "restart", "emergency")

    fun isQuickSettings(root: AccessibilityNodeInfo): Boolean {
        var labels = 0
        return walk(root) { node ->
            val id = node.viewIdResourceName?.substringAfter(":id/")
            if (id != null && id in quickSettingsIds && node.isVisibleToUser) return@walk true
            val label = labelOf(node)
            if (label != null && quickSettingsLabels.any { label.startsWith(it) } && node.isVisibleToUser) labels++
            labels >= 2
        }
    }

    fun isPowerMenu(root: AccessibilityNodeInfo): Boolean {
        var labels = 0
        return walk(root) { node ->
            val id = node.viewIdResourceName?.substringAfter(":id/")
            if (id != null && powerMenuIdPrefixes.any { id.startsWith(it) } && node.isVisibleToUser) return@walk true
            val label = labelOf(node)
            if (label != null && label in powerMenuLabels && node.isVisibleToUser) labels++
            labels >= 2
        }
    }

    private fun labelOf(node: AccessibilityNodeInfo): String? =
        (node.text ?: node.contentDescription)?.toString()?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }

    /** Breadth-first walk over at most [MAX_NODES] nodes. Stops when [found] returns true. */
    private inline fun walk(root: AccessibilityNodeInfo, found: (AccessibilityNodeInfo) -> Boolean): Boolean {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var seen = 0
        while (queue.isNotEmpty() && seen < MAX_NODES) {
            val node = queue.removeFirst()
            seen++
            if (found(node)) return true
            for (i in 0 until node.childCount) node.getChild(i)?.let(queue::add)
        }
        return false
    }
}
