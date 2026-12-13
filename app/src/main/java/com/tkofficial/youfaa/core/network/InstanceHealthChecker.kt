package com.tkofficial.youfaa.core.network

import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.AppError
import com.tkofficial.youfaa.core.model.InstanceHealthStatus
import com.tkofficial.youfaa.core.model.ProviderInstance
import com.tkofficial.youfaa.core.network.service.InvidiousApiService
import com.tkofficial.youfaa.core.network.service.PipedApiService

class InstanceHealthChecker(
    private val pipedApiService: PipedApiService,
    private val invidiousApiService: InvidiousApiService,
    private val timeProviderMs: () -> Long = System::currentTimeMillis,
    private val cacheTtlMs: Long = 5 * 60 * 1000L,
) {
    fun isCacheValid(instance: ProviderInstance): Boolean {
        val checkedAt = instance.lastCheckedEpochMs ?: return false
        return (timeProviderMs() - checkedAt) < cacheTtlMs &&
            instance.healthStatus != InstanceHealthStatus.UNKNOWN
    }

    suspend fun probe(
        instance: ProviderInstance,
        forceRefresh: Boolean = false,
    ): ProviderInstance {
        if (!forceRefresh && isCacheValid(instance)) {
            return instance
        }
        val start = timeProviderMs()
        val result = when (instance.provider) {
            ApiProviderType.PIPED -> pipedApiService.getTrending(instance.baseUrl, "US")
            ApiProviderType.INVIDIOUS -> invidiousApiService.getStats(instance.baseUrl)
        }
        val elapsed = (timeProviderMs() - start).coerceAtLeast(1L)
        val checkedAt = timeProviderMs()

        return when (result) {
            is ApiResult.Success -> instance.copy(
                healthStatus = if (elapsed > 4500L) InstanceHealthStatus.DEGRADED else InstanceHealthStatus.HEALTHY,
                latencyMs = elapsed,
                lastCheckedEpochMs = checkedAt,
                lastErrorMessage = null,
            )

            is ApiResult.Failure -> {
                val status = when (result.error) {
                    is AppError.RateLimited -> InstanceHealthStatus.RATE_LIMITED
                    AppError.Timeout -> InstanceHealthStatus.DEGRADED
                    else -> InstanceHealthStatus.UNREACHABLE
                }
                instance.copy(
                    healthStatus = status,
                    latencyMs = elapsed,
                    lastCheckedEpochMs = checkedAt,
                    lastErrorMessage = result.error.safeMessage,
                )
            }
        }
    }
}
