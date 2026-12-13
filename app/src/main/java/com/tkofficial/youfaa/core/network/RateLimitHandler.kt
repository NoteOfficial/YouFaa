package com.tkofficial.youfaa.core.network

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min
import kotlin.random.Random

class RateLimitHandler(
    private val timeProviderMs: () -> Long = System::currentTimeMillis,
) {
    private val cooldownUntilEpochMs = ConcurrentHashMap<String, Long>()

    fun recordRateLimit(instanceUrl: String, retryAfterSeconds: Long?) {
        val waitMs = ((retryAfterSeconds ?: 15L).coerceIn(2L, 300L)) * 1000L
        cooldownUntilEpochMs[instanceUrl] = timeProviderMs() + waitMs
    }

    fun isCoolingDown(instanceUrl: String): Boolean {
        val until = cooldownUntilEpochMs[instanceUrl] ?: return false
        if (timeProviderMs() >= until) {
            cooldownUntilEpochMs.remove(instanceUrl)
            return false
        }
        return true
    }

    fun remainingCooldownSeconds(instanceUrl: String): Long {
        val until = cooldownUntilEpochMs[instanceUrl] ?: return 0L
        return ((until - timeProviderMs()) / 1000L).coerceAtLeast(0L)
    }

    fun clear() {
        cooldownUntilEpochMs.clear()
    }

    fun computeBackoffMs(attempt: Int, baseDelayMs: Long = 350L, maxDelayMs: Long = 3500L): Long {
        val exp = baseDelayMs * (1L shl attempt.coerceIn(0, 5))
        val capped = min(exp, maxDelayMs)
        val jitter = Random.nextLong(0L, (capped / 3L).coerceAtLeast(1L))
        return capped + jitter
    }
}
