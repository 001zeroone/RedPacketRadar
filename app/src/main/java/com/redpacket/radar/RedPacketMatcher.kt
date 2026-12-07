package com.redpacket.radar

import java.util.concurrent.ConcurrentHashMap

/**
 * 红包文本识别：包含规则 + 排除规则 + 群名过滤。
 * 只做文本判断，不依赖任何具体聊天应用的接口。
 */
object RedPacketMatcher {

    data class Hit(
        val packageName: String,
        val title: String,
        val text: String,
        val keyword: String
    )

    data class Rule(val source: String, val regex: Regex)

    private val cache = ConcurrentHashMap<String, List<Rule>>()

    fun match(packageName: String, title: String, text: String, cfg: AlertConfig): Hit? {
        val body = buildString {
            if (title.isNotBlank()) append(title).append('\n')
            append(text)
        }.trim()
        if (body.isEmpty()) return null
        if (!passGroupFilter(body, cfg.groupFilter)) return null
        if (rules(cfg.excludeRules).any { it.regex.containsMatchIn(body) }) return null
        val hit = rules(cfg.includeRules).firstOrNull { it.regex.containsMatchIn(body) } ?: return null
        return Hit(packageName, title.trim(), text.trim(), hit.source)
    }

    /** 群名过滤：留空表示所有群/好友都提醒 */
    private fun passGroupFilter(body: String, filter: String): Boolean {
        if (filter.isBlank()) return true
        val names = filter.split(',', '，', ';', '；', '|', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (names.isEmpty()) return true
        return names.any { body.contains(it, ignoreCase = true) }
    }

    private fun rules(raw: String): List<Rule> = cache.computeIfAbsent(raw) { text ->
        text.split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { line ->
                val regex = try {
                    Regex(line, RegexOption.IGNORE_CASE)
                } catch (e: Exception) {
                    // 用户写坏的正则退化为纯文本匹配，避免整条规则失效
                    Regex(Regex.escape(line), RegexOption.IGNORE_CASE)
                }
                Rule(line, regex)
            }
    }
}
