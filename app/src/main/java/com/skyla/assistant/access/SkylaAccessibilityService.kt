package com.skyla.assistant.access

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.skyla.assistant.actions.AppEntry
import com.skyla.assistant.actions.OrbitLayers
import com.skyla.assistant.ui.UnlockGate

class SkylaAccessibilityService : AccessibilityService() {

    data class WhatsAppDraft(val pkg: String, val recipient: String, val body: String, val at: Long)

    companion object {
        @Volatile var instance: SkylaAccessibilityService? = null
            private set
        @Volatile var pendingWhatsAppSend: WhatsAppDraft? = null
            set(value) {
                field = value
                instance?.watchContent(value != null)
            }

        fun isEnabled(context: Context): Boolean {
            if (instance != null) return true
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val me = ComponentName(context, SkylaAccessibilityService::class.java).flattenToString()
            return enabled.split(':').any { it.equals(me, true) }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        com.skyla.assistant.core.Prefs.appControlSeen = true
        com.skyla.assistant.core.Notifs.appControl(this, false)
    }

    override fun onDestroy() {
        pendingWhatsAppSend = null
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        val pkg = e.packageName?.toString() ?: return
        if (e.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            FocusGuard.seen(this, pkg)
            ScamWatch.remoteOpened(this, pkg)
        }
        val draft = pendingWhatsAppSend ?: return
        if (UnlockGate.needsUnlock(this) || System.currentTimeMillis() - draft.at !in 0L..20_000L) {
            pendingWhatsAppSend = null
            return
        }
        if (pkg == draft.pkg && trySendWhatsApp(draft)) pendingWhatsAppSend = null
    }

    private fun watchContent(on: Boolean) {
        try {
            val info = serviceInfo ?: return
            val wanted = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED or (if (on) AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED else 0)
            if (info.eventTypes != wanted) {
                info.eventTypes = wanted
                serviceInfo = info
            }
        } catch (_: Throwable) {
        }
    }

    override fun onInterrupt() {
        pendingWhatsAppSend = null
    }

    private fun walk(node: AccessibilityNodeInfo?, depth: Int = 0, visit: (AccessibilityNodeInfo) -> Unit) {
        if (node == null || depth > 40) return
        visit(node)
        for (i in 0 until node.childCount) walk(node.getChild(i), depth + 1, visit)
    }

    private fun labelOf(n: AccessibilityNodeInfo): String {
        val t = n.text?.toString() ?: ""
        val d = n.contentDescription?.toString() ?: ""
        return (if (t.isNotBlank()) t else d).trim()
    }

    private fun clickableAncestor(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var cur: AccessibilityNodeInfo? = node
        var hops = 0
        while (cur != null && hops < 8) {
            if (cur.isClickable && cur.isEnabled) return cur
            cur = cur.parent
            hops++
        }
        return null
    }

    fun global(action: Int): Boolean = performGlobalAction(action)

    private fun safeRoot(pkg: String): AccessibilityNodeInfo? {
        if (UnlockGate.needsUnlock(this)) return null
        val root = rootInActiveWindow ?: return null
        if (pkg.isBlank() || pkg == packageName || root.packageName?.toString() != pkg) return null
        val label = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) { return null }
        if (OrbitLayers.isBankingApp(AppEntry(label, pkg, ""))) return null
        // Scan the entire tree, including fields beyond the model's element limit.
        fun safe(node: AccessibilityNodeInfo, depth: Int): Boolean {
            if (depth > 40 || node.isPassword) return false
            if (node.isVisibleToUser && node.packageName?.toString()?.let { it != pkg } == true) return false
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                if (!safe(child, depth + 1)) return false
            }
            return true
        }
        return root.takeIf { safe(it, 0) }
    }

    private fun exactButton(pkg: String, label: String): UiElement? =
        describeScreen(pkg)?.singleOrNull { it.label.equals(label.trim(), true) && it.label.isNotBlank() }

    fun canClick(pkg: String, label: String) = exactButton(pkg, label) != null

    fun clickText(pkg: String, label: String): Boolean {
        val button = exactButton(pkg, label) ?: return false
        return tapElement(pkg, button)
    }


    fun scroll(dir: String, pkg: String = currentPackage()): Boolean {
        val activeRoot = safeRoot(pkg) ?: return false
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0
        run {
            walk(activeRoot) { n ->
                if (n.isScrollable && n.isVisibleToUser) {
                    val r = Rect()
                    n.getBoundsInScreen(r)
                    val a = r.width() * r.height()
                    if (a > bestArea) {
                        bestArea = a
                        best = n
                    }
                }
            }
        }
        val forward = dir == "down" || dir == "right"
        val node = best
        if (currentPackage() != pkg) return false
        return node?.performAction(if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD) == true
    }

    fun typeText(text: String): Boolean {
        val pkg = currentPackage()
        val root = safeRoot(pkg) ?: return false
        val t = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return false
        if (!t.isEditable || t.isPassword || !t.isVisibleToUser || t.packageName?.toString() != pkg) return false
        val existing = t.text?.toString()?.takeIf { !t.isShowingHintText } ?: ""
        val value = if (existing.isBlank()) text else "$existing $text"
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) }
        t.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        return t.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun readScreen(): String {
        val seen = LinkedHashSet<String>()
        val root = safeRoot(currentPackage()) ?: return ""
        walk(root) { n ->
            if (!n.isVisibleToUser) return@walk
            val t = n.text?.toString()?.trim().orEmpty()
            if (t.length in 2..300) seen.add(t)
        }
        val joined = seen.joinToString(". ")
        return if (joined.length > 700) joined.take(700).substringBeforeLast(". ") + "." else joined
    }

    fun currentPackage(): String = rootInActiveWindow?.packageName?.toString() ?: ""

    class UiElement(val id: Int, val node: AccessibilityNodeInfo, val line: String, val label: String, val editable: Boolean, val password: Boolean)

    fun describeScreen(pkg: String, max: Int = 70): List<UiElement>? {
        val root = safeRoot(pkg) ?: return null
        val out = mutableListOf<UiElement>()
        val dm = resources.displayMetrics
        walk(root) { n ->
            if (out.size >= max || !n.isVisibleToUser) return@walk
            val text = n.text?.toString()?.trim().orEmpty()
            val desc = n.contentDescription?.toString()?.trim().orEmpty()
            val hint = if (Build.VERSION.SDK_INT >= 26) n.hintText?.toString()?.trim().orEmpty() else ""
            val vid = n.viewIdResourceName?.substringAfter(":id/")?.take(30).orEmpty()
            val clickable = n.isClickable || n.isLongClickable
            val editable = n.isEditable
            val scrollable = n.isScrollable
            if (text.isEmpty() && desc.isEmpty() && hint.isEmpty() && !editable && !(clickable && vid.isNotEmpty()) && !scrollable) return@walk
            val r = Rect()
            n.getBoundsInScreen(r)
            if (r.width() <= 2 || r.height() <= 2) return@walk
            val role = when {
                editable -> "input"
                scrollable -> "list"
                n.isCheckable -> "toggle"
                clickable -> "button"
                else -> "text"
            }
            val label = listOf(text, desc, hint).filter { it.isNotEmpty() }.distinct().joinToString(" / ").take(70)
            val where = "${(r.centerX() * 100 / dm.widthPixels.coerceAtLeast(1))},${(r.centerY() * 100 / dm.heightPixels.coerceAtLeast(1))}"
            val flags = buildString {
                if (n.isPassword) append(" PASSWORD")
                if (n.isCheckable) append(if (n.isChecked) " on" else " off")
                if (n.isFocused) append(" focused")
            }
            val line = "[${out.size}] $role \"$label\"${if (vid.isNotEmpty()) " id=$vid" else ""} at $where$flags"
            out.add(UiElement(out.size, n, line, label, editable, n.isPassword))
        }
        return out
    }

    private fun checkedNode(pkg: String, e: UiElement): AccessibilityNodeInfo? {
        val live = describeScreen(pkg)?.getOrNull(e.id) ?: return null
        if (live.line != e.line || live.node != e.node || live.password ||
            !live.node.isEnabled || live.node.packageName?.toString() != pkg) return null
        return live.node
    }

    fun tapElement(pkg: String, e: UiElement): Boolean {
        val node = checkedNode(pkg, e) ?: return false
        val target = clickableAncestor(node) ?: return false
        if (target.isPassword || target.packageName?.toString() != pkg || currentPackage() != pkg) return false
        return target.performAction(AccessibilityNodeInfo.ACTION_CLICK)
    }

    fun typeInto(pkg: String, e: UiElement, text: String): Boolean {
        val target = checkedNode(pkg, e) ?: return false
        if (!target.isEditable || target.isPassword || currentPackage() != pkg) return false
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    /** Only click a single matching System UI control with a known current state. */
    fun toggleQuickTile(labels: List<String>, active: () -> Boolean, reached: () -> Boolean?): Boolean {
        val systemUi = "com.android.systemui"
        fun allowed() = active() && !UnlockGate.needsUnlock(this) && currentPackage() == systemUi
        if (!active() || UnlockGate.needsUnlock(this)) return false
        val beforeOpening = reached() ?: return false
        if (beforeOpening) return true
        if (!performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)) return false
        Thread.sleep(900)
        if (!allowed()) return false
        try {
            val root = rootInActiveWindow ?: return false
            val candidates = mutableSetOf<AccessibilityNodeInfo>()
            walk(root) { node ->
                if (!node.isVisibleToUser || node.packageName?.toString() != systemUi) return@walk
                val label = labelOf(node).substringBefore(',').trim()
                if (labels.none { it.equals(label, ignoreCase = true) }) return@walk
                val target = clickableAncestor(node) ?: return@walk
                if (target.packageName?.toString() == systemUi) candidates.add(target)
            }
            val button = candidates.singleOrNull() ?: return false
            if (!allowed() || !button.refresh() || !button.isVisibleToUser || !button.isEnabled) return false
            val beforeClick = reached() ?: return false
            if (beforeClick) return true
            if (!allowed()) return false
            if (!button.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return false
            repeat(12) {
                Thread.sleep(150)
                if (!active()) return false
                if (reached() == true) return true
            }
            return false
        } finally {
            if (allowed()) {
                if (Build.VERSION.SDK_INT >= 31) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
                else performGlobalAction(GLOBAL_ACTION_BACK)
            }
        }
    }

    private fun trySendWhatsApp(draft: WhatsAppDraft): Boolean {
        val pkg = draft.pkg
        val root = safeRoot(pkg) ?: return false
        if (com.skyla.assistant.actions.Actions.dryRun) return false
        val header = root.findAccessibilityNodeInfosByViewId("$pkg:id/conversation_contact_name")
        if (header.none { it.isVisibleToUser && it.text?.toString().equals(draft.recipient, true) }) return false
        val fields = root.findAccessibilityNodeInfosByViewId("$pkg:id/entry")
        if (fields.none { it.isVisibleToUser && it.isEditable && !it.isPassword && it.text?.toString() == draft.body }) return false
        val ids = listOf("$pkg:id/send", "$pkg:id/send_btn")
        for (id in ids) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id)
            val n = nodes?.firstOrNull { it.isVisibleToUser && it.isEnabled }
            if (pendingWhatsAppSend !== draft || UnlockGate.needsUnlock(this) || currentPackage() != pkg) return false
            if (n != null && clickableAncestor(n)?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return true
        }
        return false
    }
}
