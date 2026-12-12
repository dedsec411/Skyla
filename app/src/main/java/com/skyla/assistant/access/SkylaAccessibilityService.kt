package com.skyla.assistant.access

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.skyla.assistant.core.SkylaLog
import com.skyla.assistant.brain.Words

class SkylaAccessibilityService : AccessibilityService() {

    companion object {
        @Volatile var instance: SkylaAccessibilityService? = null
            private set
        @Volatile var pendingWhatsAppSend = 0L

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
    }

    override fun onDestroy() {
        instance = null
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        val pkg = e.packageName?.toString() ?: return
        if (pendingWhatsAppSend > 0 && System.currentTimeMillis() - pendingWhatsAppSend < 20_000 && pkg.startsWith("com.whatsapp")) {
            if (trySendWhatsApp(pkg)) pendingWhatsAppSend = 0
        }
    }

    override fun onInterrupt() {}

    private fun roots(): List<AccessibilityNodeInfo> {
        val list = mutableListOf<AccessibilityNodeInfo>()
        try {
            windows?.forEach { w -> w.root?.let { r -> if (r.packageName?.toString() != packageName) list.add(r) } }
        } catch (_: Throwable) {
        }
        if (list.isEmpty()) rootInActiveWindow?.let { list.add(it) }
        return list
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

    fun findBest(target: String): AccessibilityNodeInfo? {
        val q = target.lowercase().trim()
        val qs = Words.squash(q)
        var best: AccessibilityNodeInfo? = null
        var bestScore = 0f
        for (root in roots()) {
            walk(root) { n ->
                if (!n.isVisibleToUser) return@walk
                val label = labelOf(n).lowercase()
                if (label.isBlank() || label.length > 80) return@walk
                val ls = Words.squash(label)
                val s = when {
                    label == q || ls == qs -> 1f
                    label.startsWith(q) -> 0.9f
                    ls.contains(qs) && qs.length >= 3 -> 0.8f
                    qs.contains(ls) && ls.length >= 4 -> 0.7f
                    else -> Words.similarity(ls, qs) * 0.85f
                }
                if (s > bestScore) {
                    bestScore = s
                    best = n
                }
            }
        }
        return if (bestScore >= 0.6f) best else null
    }

    fun clickText(target: String): Boolean {
        val node = findBest(target) ?: return false
        val c = clickableAncestor(node)
        if (c != null && c.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val r = Rect()
        node.getBoundsInScreen(r)
        return tap(r.exactCenterX(), r.exactCenterY())
    }

    fun tap(x: Float, y: Float): Boolean {
        val p = Path().apply { moveTo(x, y) }
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 60)).build()
        return dispatchGesture(g, null, null)
    }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, ms: Long = 350): Boolean {
        val p = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val g = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, ms)).build()
        return dispatchGesture(g, null, null)
    }

    fun scroll(dir: String): Boolean {
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0
        for (root in roots()) {
            walk(root) { n ->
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
        if (node != null && node.performAction(if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) return true
        val dm = resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        return when (dir) {
            "up" -> swipe(w / 2, h * 0.3f, w / 2, h * 0.75f)
            "left" -> swipe(w * 0.2f, h / 2, w * 0.8f, h / 2)
            "right" -> swipe(w * 0.8f, h / 2, w * 0.2f, h / 2)
            else -> swipe(w / 2, h * 0.75f, w / 2, h * 0.3f)
        }
    }

    fun typeText(text: String): Boolean {
        var target: AccessibilityNodeInfo? = rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        if (target == null || !target.isEditable) {
            target = null
            for (root in roots()) {
                walk(root) { n -> if (target == null && n.isEditable && n.isVisibleToUser) target = n }
            }
        }
        val t = target ?: return false
        val existing = t.text?.toString()?.takeIf { !t.isShowingHintText } ?: ""
        val value = if (existing.isBlank()) text else "$existing $text"
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value) }
        t.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        return t.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun readScreen(): String {
        val seen = LinkedHashSet<String>()
        val root = rootInActiveWindow ?: return ""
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

    fun describeScreen(max: Int = 70): List<UiElement> {
        val root = rootInActiveWindow ?: return emptyList()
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

    fun tapElement(e: UiElement): Boolean {
        val target = if (e.node.isClickable) e.node else clickableAncestor(e.node)
        if (target != null && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val r = Rect()
        e.node.getBoundsInScreen(r)
        return tap(r.exactCenterX(), r.exactCenterY())
    }

    fun typeInto(e: UiElement?, text: String): Boolean {
        var target = e?.node
        if (target == null || !target.isEditable) {
            val root = rootInActiveWindow ?: return false
            target = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
        }
        if (target == null) return false
        target.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        val args = android.os.Bundle()
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        return target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    fun toggleQuickTile(labels: List<String>, reached: () -> Boolean?): Boolean {
        performGlobalAction(GLOBAL_ACTION_QUICK_SETTINGS)
        Thread.sleep(900)
        var done = false
        for (attempt in 0 until 3) {
            val node = labels.firstNotNullOfOrNull { findTile(it) }
            if (node == null) {
                SkylaLog.add("TILE", "no tile for ${labels.first()} (try ${attempt + 1})")
                val dm = resources.displayMetrics
                swipe(dm.widthPixels * 0.85f, dm.heightPixels * 0.35f, dm.widthPixels * 0.15f, dm.heightPixels * 0.35f, 250)
                Thread.sleep(700)
                continue
            }
            val r = Rect()
            node.getBoundsInScreen(r)
            val clicked = if (attempt == 0) (clickableAncestor(node)?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) else tap(r.exactCenterX(), r.exactCenterY())
            SkylaLog.add("TILE", "${labels.first()} at $r, ${if (attempt == 0) "click" else "tap"}=$clicked")
            var waited = 0
            while (waited < 1800) {
                Thread.sleep(150)
                waited += 150
                val st = reached()
                if (st == true || (st == null && clicked && waited >= 600)) {
                    done = true
                    break
                }
            }
            if (done) break
        }
        closeShade()
        SkylaLog.add("TILE", "${labels.first()} ${if (done) "switched" else "did not switch"}")
        return done
    }

    fun closeShade() {
        if (Build.VERSION.SDK_INT >= 31) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK)
            Thread.sleep(250)
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
        Thread.sleep(300)
    }

    fun flipSettingsSwitch(reached: () -> Boolean?): Boolean {
        var waited = 0
        while (waited < 4000) {
            val sw = findMainSwitch()
            if (sw != null) {
                val target = clickableAncestor(sw)
                val ok = target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true || run {
                    val r = Rect()
                    sw.getBoundsInScreen(r)
                    tap(r.exactCenterX(), r.exactCenterY())
                }
                SkylaLog.add("TILE", "settings switch click=$ok")
                var w = 0
                while (w < 2500) {
                    Thread.sleep(150)
                    w += 150
                    if (reached() == true) return true
                }
                return false
            }
            Thread.sleep(250)
            waited += 250
        }
        SkylaLog.add("TILE", "no switch on the settings page")
        return false
    }

    private fun findMainSwitch(): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestTop = Int.MAX_VALUE
        val root = rootInActiveWindow ?: return null
        walk(root) { n ->
            if (!n.isVisibleToUser || !n.isCheckable) return@walk
            val cls = n.className?.toString() ?: ""
            val id = n.viewIdResourceName ?: ""
            if (cls.contains("Switch") || id.contains("switch")) {
                val r = Rect()
                n.getBoundsInScreen(r)
                if (r.top < bestTop) {
                    bestTop = r.top
                    best = n
                }
            }
        }
        return best
    }

    private fun findTile(label: String): AccessibilityNodeInfo? {
        val q = label.lowercase()
        var best: AccessibilityNodeInfo? = null
        var bestScore = Long.MAX_VALUE
        for (root in roots()) {
            walk(root) { n ->
                if (!n.isVisibleToUser) return@walk
                val t = labelOf(n).lowercase()
                if (t.isBlank()) return@walk
                if (t == q || t.startsWith("$q,") || t.startsWith("$q ") || t.startsWith(q)) {
                    val r = Rect()
                    n.getBoundsInScreen(r)
                    val area = r.width().toLong() * r.height().toLong()
                    val score = if (n.isCheckable && n.isClickable) area else area * 1000
                    if (area > 0 && score < bestScore) {
                        bestScore = score
                        best = n
                    }
                }
            }
            if (best != null) break
        }
        return best
    }

    private fun trySendWhatsApp(pkg: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val ids = listOf("$pkg:id/send", "$pkg:id/send_btn", "com.whatsapp:id/send")
        for (id in ids) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id)
            val n = nodes?.firstOrNull { it.isVisibleToUser && it.isEnabled }
            if (n != null && (clickableAncestor(n)?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true)) return true
        }
        var sendNode: AccessibilityNodeInfo? = null
        walk(root) { n ->
            if (sendNode == null && (n.contentDescription?.toString()?.equals("Send", true) == true) && n.isVisibleToUser) sendNode = n
        }
        val s = sendNode ?: return false
        return clickableAncestor(s)?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }
}
