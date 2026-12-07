package com.redpacket.radar

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat

/**
 * 方式一：读通知栏。只要聊天应用弹出“某群收到红包”的通知，就能立刻识别，不需要屏幕亮着。
 * 优点是后台也能用；缺点是被系统免打扰/通知折叠时可能拿不到。
 */
class NotificationMonitorService : NotificationListenerService() {

    override fun onListenerConnected() {
        connected = true
    }

    override fun onListenerDisconnected() {
        connected = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val notification = sbn?.notification ?: return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val cfg = AlertConfig.load(this)
        if (!cfg.enabled || !cfg.useNotification) return
        if (cfg.appWhitelist.isNotEmpty() && pkg !in cfg.appWhitelist) return
        // 群组汇总通知会和子通知重复，跳过
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

        val extras = notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = listOfNotNull(
            extras.getCharSequence(Notification.EXTRA_TEXT),
            extras.getCharSequence(Notification.EXTRA_BIG_TEXT),
            extras.getCharSequence(Notification.EXTRA_SUMMARY_TEXT),
            notification.tickerText
        ).joinToString(" ") { it.toString() }

        val hit = RedPacketMatcher.match(pkg, title, text, cfg) ?: return

        val dedupeKey = "notif|$pkg|$title|$text"
        if (!RecentGuard.firstTime(dedupeKey, cfg.cooldownSeconds * 1000L)) return
        if (!RateLimiter.allow()) return

        Alerter.alert(this, hit)
    }

    companion object {
        @Volatile
        var connected: Boolean = false
            private set

        /** 用户是否已在系统设置里勾选本应用的通知使用权 */
        fun isEnabled(ctx: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    }
}
