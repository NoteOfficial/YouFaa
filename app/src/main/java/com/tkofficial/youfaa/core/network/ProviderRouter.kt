package com.tkofficial.youfaa.core.network

import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.AppError
import com.tkofficial.youfaa.core.model.InstanceHealthStatus
import com.tkofficial.youfaa.core.model.ProviderInstance
import kotlinx.coroutines.delay

class ProviderRouter(
    private val instanceRepository: ApiInstanceRepository,
    private val rateLimitHandler: RateLimitHandler,
    private val networkStatusMonitor: NetworkStatusMonitor,
    private val timeProviderMs: () -> Long = System::currentTimeMillis,
) {
    suspend fun <T> execute(
        preferredProvider: ApiProviderType,
        manualInstanceUrl: String?,
        autoFailover: Boolean,
        requiredProvider: ApiProviderType? = null,
        pinnedInstanceUrl: String? = null,
        endpointName: String,
        call: suspend (ProviderInstance) -> ApiResult<T>,
    ): ApiResult<T> {
        if (!networkStatusMonitor.isOnline()) {
            return ApiResult.Failure(AppError.NoNetwork)
        }

        val candidates = buildCandidates(
            preferredProvider = preferredProvider,
            manualInstanceUrl = manualInstanceUrl,
            autoFailover = autoFailover,
            requiredProvider = requiredProvider,
            pinnedInstanceUrl = pinnedInstanceUrl,
        )

        if (candidates.isEmpty()) {
            return ApiResult.Failure(AppError.ProviderUnavailable())
        }

        val activeList = candidates.filterNot { rateLimitHandler.isCoolingDown(it.baseUrl) }
        val pool = if (activeList.isNotEmpty()) activeList else candidates.take(1)

        var lastError: AppError = AppError.ProviderUnavailable()
        val maxAttempts = if (autoFailover) pool.size.coerceAtMost(10) else 1

        for (index in 0 until maxAttempts) {
            val instance = pool[index]
            if (rateLimitHandler.isCoolingDown(instance.baseUrl) && activeList.isNotEmpty()) {
                continue
            }

            val startMs = timeProviderMs()
            val result = call(instance)
            val latencyMs = (timeProviderMs() - startMs).coerceAtLeast(1L)

            when (result) {
                is ApiResult.Success -> {
                    instanceRepository.updateInstanceHealth(
                        baseUrl = instance.baseUrl,
                        status = if (latencyMs > 4500L) InstanceHealthStatus.DEGRADED else InstanceHealthStatus.HEALTHY,
                        latencyMs = latencyMs,
                        errorMessage = null,
                    )
                    instanceRepository.markActive(instance)
                    return result
                }

                is ApiResult.Failure -> {
                    lastError = result.error
                    when (val err = result.error) {
                        is AppError.RateLimited -> {
                            rateLimitHandler.recordRateLimit(instance.baseUrl, err.retryAfterSeconds)
                            instanceRepository.updateInstanceHealth(
                                baseUrl = instance.baseUrl,
                                status = InstanceHealthStatus.RATE_LIMITED,
                                latencyMs = latencyMs,
                                errorMessage = err.safeMessage,
                            )
                        }
                        AppError.Timeout -> {
                            instanceRepository.updateInstanceHealth(
                                baseUrl = instance.baseUrl,
                                status = InstanceHealthStatus.DEGRADED,
                                latencyMs = latencyMs,
                                errorMessage = err.safeMessage,
                            )
                        }
                        is AppError.ProviderUnavailable -> {
                            instanceRepository.updateInstanceHealth(
                                baseUrl = instance.baseUrl,
                                status = InstanceHealthStatus.UNREACHABLE,
                                latencyMs = latencyMs,
                                errorMessage = err.safeMessage,
                            )
                        }
                        AppError.ContentNotFound,
                        is AppError.InvalidRequest,
                        is AppError.RestrictedContent -> {
                            // Do not blindly retry deterministic non-transient content/input errors.
                            return result
                        }
                        is AppError.UnsupportedEndpoint -> {
                            // Try another candidate only if failover is enabled and we didn't pin a single provider/instance.
                            if (!autoFailover || pinnedInstanceUrl != null) {
                                return result
                            }
                        }
                        is AppError.AuthRequired -> {
                            instanceRepository.updateInstanceHealth(
                                baseUrl = instance.baseUrl,
                                status = InstanceHealthStatus.UNREACHABLE,
                                latencyMs = latencyMs,
                                errorMessage = err.safeMessage,
                            )
                            if (!autoFailover || pinnedInstanceUrl != null || !manualInstanceUrl.isNullOrBlank()) {
                                return result
                            }
                        }
                        is AppError.InvalidResponse -> {
                            instanceRepository.updateInstanceHealth(
                                baseUrl = instance.baseUrl,
                                status = InstanceHealthStatus.DEGRADED,
                                latencyMs = latencyMs,
                                errorMessage = err.safeMessage,
                            )
                        }
                        AppError.NoNetwork -> return result
                    }

                    if (index + 1 < maxAttempts) {
                        delay(rateLimitHandler.computeBackoffMs(index))
                    }
                }
            }
        }

        return ApiResult.Failure(lastError)
    }

    private fun buildCandidates(
        preferredProvider: ApiProviderType,
        manualInstanceUrl: String?,
        autoFailover: Boolean,
        requiredProvider: ApiProviderType?,
        pinnedInstanceUrl: String?,
    ): List<ProviderInstance> {
        if (!pinnedInstanceUrl.isNullOrBlank()) {
            val normalized = UrlValidator.normalizeHttpsBaseUrl(pinnedInstanceUrl)
            if (normalized != null) {
                val match = instanceRepository.instances.value.firstOrNull { it.baseUrl == normalized }
                return listOf(
                    match ?: ProviderInstance(
                        name = normalized.removePrefix("https://"),
                        baseUrl = normalized,
                        provider = requiredProvider ?: preferredProvider,
                    ),
                )
            }
        }

        val ordered = instanceRepository.getOrderedCandidates(
            preferredProvider = requiredProvider ?: preferredProvider,
            manualInstanceUrl = if (requiredProvider != null && manualInstanceUrl != null) null else manualInstanceUrl,
            autoFailover = autoFailover,
        )

        return if (requiredProvider != null) {
            ordered.filter { it.provider == requiredProvider }
        } else {
            ordered
        }
    }
}
