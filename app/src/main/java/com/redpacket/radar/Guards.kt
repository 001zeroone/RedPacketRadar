package com.redpacket.radar

/**
 * 去重与限流：同一段文字短时间内只提醒一次，多群同时刷红包也不会把手机炸掉。
 */
object RecentGuard {

    private val seen = HashMap<String, Long>()

    @Synchronized
    fun firstTime(key: String, ttlMs: Long): Boolean {
        val now = System.currentTimeMillis()
        val iterator = seen.entries.iterator()
        while (iterator.hasNext()) {
            if (now - iterator.next().value > ttlMs) iterator.remove()
        }
        val last = seen[key]
        if (last != null && now - last < ttlMs) return false
        seen[key] = now
        return true
    }
}

object RateLimiter {

    private val times = ArrayList<Long>()

    @Synchronized
    fun allow(maxPerMinute: Int = 8): Boolean {
        val now = System.currentTimeMillis()
        val iterator = times.iterator()
        while (iterator.hasNext()) {
            if (now - iterator.next() > 60_000L) iterator.remove()
        }
        if (times.size >= maxPerMinute) return false
        times.add(now)
        return true
    }
}
