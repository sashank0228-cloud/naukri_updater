package com.example.naukriupdater

import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class NaukriAccessibilityService : AccessibilityService() {

    private enum class State { IDLE, FINDING_EDIT, EDIT_CLICKED, FINDING_SAVE, DONE }

    private var state = State.IDLE
    private var lastRunMs = 0L
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        private const val COOLDOWN_MS = 5 * 60 * 1000L  // 5 minutes between auto-runs
        private const val EDIT_TIMEOUT_MS = 5000L        // give up finding Edit after 5s
    }

    override fun onServiceConnected() {
        state = State.IDLE
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return
        if (!pkg.contains("naukri", ignoreCase = true)) return

        // Reset to IDLE after cooldown so the next session can run
        if (state == State.DONE && System.currentTimeMillis() - lastRunMs >= COOLDOWN_MS) {
            state = State.IDLE
        }

        val root = rootInActiveWindow ?: return
        when (state) {
            State.IDLE         -> tryClickEdit(root)
            State.FINDING_EDIT -> { /* waiting for timeout or event to find edit button */ }
            State.EDIT_CLICKED -> tryClickSave(root)
            State.FINDING_SAVE -> tryClickSave(root)
            State.DONE         -> { /* cooling down */ }
        }
    }

    private fun tryClickEdit(root: AccessibilityNodeInfo) {
        state = State.FINDING_EDIT

        val node = findFirstClickable(root, listOf("edit profile", "edit basic details", "edit"))
        if (node != null) {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            state = State.EDIT_CLICKED
        } else {
            // Auto-reset if we never find it so we don't get stuck
            handler.postDelayed({
                if (state == State.FINDING_EDIT) state = State.IDLE
            }, EDIT_TIMEOUT_MS)
        }
    }

    private fun tryClickSave(root: AccessibilityNodeInfo) {
        val node = findFirstClickable(root, listOf("save", "update", "done", "submit"))
        if (node != null) {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            lastRunMs = System.currentTimeMillis()
            state = State.DONE
        }
    }

    /** Searches by text labels first, then falls back to content-description matching. */
    private fun findFirstClickable(root: AccessibilityNodeInfo, labels: List<String>): AccessibilityNodeInfo? {
        for (label in labels) {
            val matches = root.findAccessibilityNodeInfosByText(label)
            val node = matches?.firstOrNull { it.isClickable && it.isEnabled }
            if (node != null) return node
        }
        return findByContentDesc(root, labels)
    }

    private fun findByContentDesc(root: AccessibilityNodeInfo, labels: List<String>): AccessibilityNodeInfo? {
        val cd = root.contentDescription?.toString()?.lowercase()
        if (cd != null && labels.any { cd.contains(it) } && root.isClickable && root.isEnabled) return root
        for (i in 0 until root.childCount) {
            val result = findByContentDesc(root.getChild(i) ?: continue, labels)
            if (result != null) return result
        }
        return null
    }

    override fun onInterrupt() {
        state = State.IDLE
    }
}
