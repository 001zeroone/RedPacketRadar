package com.redpacket.radar

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * 方式二：读屏幕。适合关掉通知、或通知里不带红包文案的应用。
 * 只在聊天界面变化/滚动时扫描当前窗口文本，扫完即弃，不记录、不上传。
 */
class ScreenScannerService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val ev = event ?: return
        val pkg = ev.packageName?.toString() ?: return
        if (pkg == packageName) return

        val cfg = AlertConfig.load(this)
        if (!cfg.enabled || !cfg.useScreenScan) return
        if (cfg.appWhitelist.isNotEmpty() && pkg !in cfg.appWhitelist) return

        when (ev.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> Unit
            else -> return
        }

        val root = rootInActiveWindow ?: return
        val lines = ArrayList<String>()
        collect(root, lines, 0)

        val windowTitle = ev.text?.joinToString(" ").orEmpty()
        for (line in lines) {
            if (line.length < 2 || line.length > 200) continue
            val hit = RedPacketMatcher.match(pkg, windowTitle, line, cfg) ?: continue
            if (!RecentGuard.firstTime("scan|$pkg|$line", 10 * 60 * 1000L)) continue
            if (!RateLimiter.allow()) return
            Alerter.alert(this, hit)
            // 一次事件只提醒一条，避免刷屏
            break
        }
    }

    override fun onInterrupt() = Unit

    private fun collect(node: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (node == null || depth > 12 || out.size > 400) return
        val text = node.text?.toString()?.trim().orEmpty()
        val desc = node.contentDescription?.toString()?.trim().orEmpty()
        val line = if (text.isNotEmpty()) text else desc
        if (line.isNotEmpty()) out.add(line)
        for (i in 0 until node.childCount) {
            collect(node.getChild(i), out, depth + 1)
        }
    }
}
