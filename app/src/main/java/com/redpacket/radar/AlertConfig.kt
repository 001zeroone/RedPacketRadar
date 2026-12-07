package com.redpacket.radar

import android.content.Context

/**
 * 全部配置都保存在本机 SharedPreferences，不联网、不上传。
 */
data class AlertConfig(
    val enabled: Boolean = true,
    val useNotification: Boolean = true,
    val useScreenScan: Boolean = false,
    val sound: Boolean = true,
    val vibrate: Boolean = true,
    val overlay: Boolean = true,
    val cooldownSeconds: Int = 15,
    val includeRules: String = DEFAULT_INCLUDE,
    val excludeRules: String = DEFAULT_EXCLUDE,
    val groupFilter: String = "",
    val appWhitelist: Set<String> = emptySet()
) {

    companion object {
        private const val PREFS = "red_packet_radar"

        /** 一行一条，按“命中任意一条”判定，支持正则 */
        const val DEFAULT_INCLUDE = "红包\n拼手气"

        /** 一行一条，命中任意一条就视为“不是新红包” */
        const val DEFAULT_EXCLUDE = "领取了\n抢到\n已领取\n已被领完\n手慢了\n已过期\n已退款\n红包详情"

        fun load(ctx: Context): AlertConfig {
            val sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            return AlertConfig(
                enabled = sp.getBoolean("enabled", true),
                useNotification = sp.getBoolean("use_notification", true),
                useScreenScan = sp.getBoolean("use_screen_scan", false),
                sound = sp.getBoolean("sound", true),
                vibrate = sp.getBoolean("vibrate", true),
                overlay = sp.getBoolean("overlay", true),
                cooldownSeconds = sp.getInt("cooldown", 15),
                includeRules = sp.getString("include_rules", DEFAULT_INCLUDE) ?: DEFAULT_INCLUDE,
                excludeRules = sp.getString("exclude_rules", DEFAULT_EXCLUDE) ?: DEFAULT_EXCLUDE,
                groupFilter = sp.getString("group_filter", "") ?: "",
                appWhitelist = sp.getStringSet("app_whitelist", emptySet())?.toSet() ?: emptySet()
            )
        }

        fun save(ctx: Context, cfg: AlertConfig) {
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
                putBoolean("enabled", cfg.enabled)
                putBoolean("use_notification", cfg.useNotification)
                putBoolean("use_screen_scan", cfg.useScreenScan)
                putBoolean("sound", cfg.sound)
                putBoolean("vibrate", cfg.vibrate)
                putBoolean("overlay", cfg.overlay)
                putInt("cooldown", cfg.cooldownSeconds)
                putString("include_rules", cfg.includeRules)
                putString("exclude_rules", cfg.excludeRules)
                putString("group_filter", cfg.groupFilter)
                putStringSet("app_whitelist", cfg.appWhitelist)
                apply()
            }
        }
    }
}
