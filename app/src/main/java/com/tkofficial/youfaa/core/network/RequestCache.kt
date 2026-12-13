package com.tkofficial.youfaa.core.network

import java.util.LinkedHashMap

class RequestCache(
    private val maxEntries: Int = 80,
    private val defaultTtlMs: Long = 5 * 60 * 1000L,
    private val timeProviderMs: () -> Long = System::currentTimeMillis,
) {
    private data class CacheEntry(
        val value: Any,
        val expiresAtMs: Long,
    )

    private val lock = Any()
    private val map = object : LinkedHashMap<String, CacheEntry>(maxEntries, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean {
            return size > maxEntries
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun <T : Any> get(key: String): T? = synchronized(lock) {
        val entry = map[key] ?: return null
        if (timeProviderMs() >= entry.expiresAtMs) {
            map.remove(key)
            return null
        }
        entry.value as? T
    }

    fun <T : Any> put(key: String, value: T, ttlMs: Long = defaultTtlMs) {
        if (ttlMs <= 0L) return
        synchronized(lock) {
            map[key] = CacheEntry(
                value = value,
                expiresAtMs = timeProviderMs() + ttlMs,
            )
        }
    }

    fun invalidatePrefix(prefix: String) {
        synchronized(lock) {
            val keys = map.keys.filter { it.startsWith(prefix) }
            keys.forEach { map.remove(it) }
        }
    }

    fun clear() {
        synchronized(lock) {
            map.clear()
        }
    }

    fun entryCount(): Int = synchronized(lock) { map.size }
}
