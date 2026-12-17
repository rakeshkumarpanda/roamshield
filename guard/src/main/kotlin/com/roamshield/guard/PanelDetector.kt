package com.roamshield.guard

import android.view.accessibility.AccessibilityNodeInfo

/**
 * Recognises the System UI panels the lock screen guard closes. It looks for System UI view ids
 * first, which do not depend on the phone's language, then for the English labels of the
 * power menu and the connectivity tiles.
 */
internal object PanelDetector {
    private const val MAX_NODES = 400

    // Only ids that exist while the panel is pulled down. Containers such as qs_frame and
    // quick_settings_container stay in the lock screen's view tree even when it is closed.
    private val quickSettingsIds = setOf(
        "quick_qs_panel", "quick_settings_panel", "qs_footer_actions", "qs_pager",
        "tile_page", "tile_label", "brightness_slider",
    )
    private val quickSettingsLabels = setOf(
        "internet", "wi-fi", "wifi", "bluetooth", "airplane mode", "aeroplane mode",
        "mobile data", "hotspot", "location", "do not disturb", "battery saver",
    )
    private val powerMenuIdPrefixes = listOf("global_actions", "power_menu")
    private val powerMenuLabels = setOf("power off", "restart", "emergency")

    /** Returns what showed Quick Settings is open, or null when it is closed. */
    fun quickSettings(root: AccessibilityNodeInfo): String? {
        val labels = mutableListOf<String>()
        var match: String? = null
        walk(root) { node ->
            val id = node.viewIdResourceName?.substringAfter(":id/")
            if (id != null && id in quickSettingsIds && isShown(node)) {
                match = "id $id"
                return@walk true
            }
            val label = labelOf(node)
            if (label != null && quickSettingsLabels.any { label.startsWith(it) } && isShown(node)) labels += label
            if (labels.size >= 2) match = "tiles ${labels.joinToString()}"
            match != null
        }
        return match
    }

    /** Returns what showed the power menu is open, or null when it is closed. */
    fun powerMenu(root: AccessibilityNodeInfo): String? {
        val labels = mutableListOf<String>()
        var match: String? = null
        walk(root) { node ->
            val id = node.viewIdResourceName?.substringAfter(":id/")
            if (id != null && powerMenuIdPrefixes.any { id.startsWith(it) } && isShown(node)) {
                match = "id $id"
                return@walk true
            }
            val label = labelOf(node)
            if (label != null && label in powerMenuLabels && isShown(node)) labels += label
            if (labels.size >= 2) match = "buttons ${labels.joinToString()}"
            match != null
        }
        return match
    }

    private val bounds = android.graphics.Rect()

    /** Visible and at least 8 by 8 pixels on screen. Collapsed panels report zero-size bounds. */
    private fun isShown(node: AccessibilityNodeInfo): Boolean {
        if (!node.isVisibleToUser) return false
        node.getBoundsInScreen(bounds)
        return bounds.width() >= 8 && bounds.height() >= 8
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
