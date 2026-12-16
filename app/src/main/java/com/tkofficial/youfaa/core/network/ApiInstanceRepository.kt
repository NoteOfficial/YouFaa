package com.tkofficial.youfaa.core.network

import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.InstanceHealthStatus
import com.tkofficial.youfaa.core.model.ProviderInstance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class ApiInstanceRepository(
    private val discoveryRepository: InstanceDiscoveryRepository,
    private val healthChecker: InstanceHealthChecker,
    private val networkStatusMonitor: NetworkStatusMonitor,
    private val timeProviderMs: () -> Long = System::currentTimeMillis,
) {
    private val discoveryMutex = Mutex()
    private var hasDiscoveredOnce = false

    private val _instances = MutableStateFlow(
        (discoveryRepository.initialCandidates() + curatedBackupInstances()).distinctBy { it.baseUrl },
    )
    val instances: StateFlow<List<ProviderInstance>> = _instances.asStateFlow()

    private val _activeInstance = MutableStateFlow<ProviderInstance?>(
        discoveryRepository.initialCandidates().firstOrNull(),
    )
    val activeInstance: StateFlow<ProviderInstance?> = _activeInstance.asStateFlow()

    private val _lastDiscoveryError = MutableStateFlow<String?>(null)
    val lastDiscoveryError: StateFlow<String?> = _lastDiscoveryError.asStateFlow()

    private val _lastHealthCheckEpochMs = MutableStateFlow<Long?>(null)
    val lastHealthCheckEpochMs: StateFlow<Long?> = _lastHealthCheckEpochMs.asStateFlow()

    suspend fun ensureDiscoveredIfNeeded() {
        if (hasDiscoveredOnce || !networkStatusMonitor.isOnline()) return
        refreshDiscovery(forceProbe = false)
    }

    suspend fun refreshDiscovery(forceProbe: Boolean = true): Boolean = discoveryMutex.withLock {
        if (!networkStatusMonitor.isOnline()) {
            _lastDiscoveryError.value = "Offline"
            return false
        }

        val currentByUrl = _instances.value.associateBy { it.baseUrl }.toMutableMap()
        curatedBackupInstances().forEach { backup ->
            currentByUrl.putIfAbsent(backup.baseUrl, backup)
        }
        val errors = mutableListOf<String>()

        when (val pipedRes = discoveryRepository.fetchPipedInstances()) {
            is ApiResult.Success -> {
                pipedRes.data.forEach { discovered ->
                    val existing = currentByUrl[discovered.baseUrl]
                    currentByUrl[discovered.baseUrl] = existing?.copy(name = discovered.name, region = discovered.region)
                        ?: discovered
                }
            }
            is ApiResult.Failure -> errors.add("Piped list: ${pipedRes.error.safeMessage}")
        }

        when (val invRes = discoveryRepository.fetchInvidiousInstances()) {
            is ApiResult.Success -> {
                invRes.data.take(25).forEach { discovered ->
                    val existing = currentByUrl[discovered.baseUrl]
                    currentByUrl[discovered.baseUrl] = existing?.copy(
                        name = discovered.name,
                        region = discovered.region,
                        capabilities = discovered.capabilities,
                    ) ?: discovered
                }
            }
            is ApiResult.Failure -> errors.add("Invidious list: ${invRes.error.safeMessage}")
        }

        val merged = currentByUrl.values.toList()
        _instances.value = merged
        hasDiscoveredOnce = true
        _lastDiscoveryError.value = errors.takeIf { it.isNotEmpty() }?.joinToString(" · ")

        if (forceProbe) {
            probeCandidates()
        }
        return errors.isEmpty()
    }

    private fun curatedBackupInstances(): List<ProviderInstance> = listOf(
        ProviderInstance(
            name = "Piped YT",
            baseUrl = "https://api.piped.yt",
            provider = ApiProviderType.PIPED,
        ),
        ProviderInstance(
            name = "Ducks Party (Piped)",
            baseUrl = "https://pipedapi.ducks.party",
            provider = ApiProviderType.PIPED,
        ),
        ProviderInstance(
            name = "AdminForge (Piped)",
            baseUrl = "https://pipedapi.adminforge.de",
            provider = ApiProviderType.PIPED,
        ),
        ProviderInstance(
            name = "Kavin Rocks (Piped)",
            baseUrl = "https://pipedapi.kavin.rocks",
            provider = ApiProviderType.PIPED,
        ),
        ProviderInstance(
            name = "Nadeko (Invidious)",
            baseUrl = "https://inv.nadeko.net",
            provider = ApiProviderType.INVIDIOUS,
        ),
        ProviderInstance(
            name = "NerdVPN (Invidious)",
            baseUrl = "https://invidious.nerdvpn.de",
            provider = ApiProviderType.INVIDIOUS,
        ),
        ProviderInstance(
            name = "ChocolateMoo53 (Invidious)",
            baseUrl = "https://yt.chocolatemoo53.com",
            provider = ApiProviderType.INVIDIOUS,
        ),
        ProviderInstance(
            name = "Tiekoetter (Invidious)",
            baseUrl = "https://invidious.tiekoetter.com",
            provider = ApiProviderType.INVIDIOUS,
        ),
    )

    suspend fun probeCandidates(
        preferredProvider: ApiProviderType = ApiProviderType.PIPED,
        forceRefresh: Boolean = true,
    ) {
        if (!networkStatusMonitor.isOnline()) return
        val current = _instances.value
        val toProbe = current.filter { it.isDefaultCandidate || it.provider == preferredProvider }.take(6)
        val updatedMap = current.associateBy { it.baseUrl }.toMutableMap()

        toProbe.forEach { candidate ->
            val probed = healthChecker.probe(candidate, forceRefresh = forceRefresh)
            updatedMap[probed.baseUrl] = probed
        }

        _instances.value = updatedMap.values.toList()
        _lastHealthCheckEpochMs.value = timeProviderMs()
        val currentActive = _activeInstance.value
        if (currentActive != null && updatedMap.containsKey(currentActive.baseUrl)) {
            _activeInstance.value = updatedMap[currentActive.baseUrl]
        }
    }

    fun getOrderedCandidates(
        preferredProvider: ApiProviderType,
        manualInstanceUrl: String?,
        autoFailover: Boolean,
    ): List<ProviderInstance> {
        val all = _instances.value
        val manualNorm = UrlValidator.normalizeHttpsBaseUrl(manualInstanceUrl)
        if (manualNorm != null) {
            val manual = all.firstOrNull { it.baseUrl == manualNorm }
                ?: ProviderInstance(
                    name = manualNorm.removePrefix("https://"),
                    baseUrl = manualNorm,
                    provider = preferredProvider,
                )
            if (!autoFailover) return listOf(manual)
            return (listOf(manual) + sortCandidates(all.filter { it.baseUrl != manualNorm }, preferredProvider))
                .distinctBy { it.baseUrl }
        }
        return sortCandidates(all, preferredProvider)
    }

    fun markActive(instance: ProviderInstance) {
        _activeInstance.value = instance
    }

    fun updateInstanceHealth(
        baseUrl: String,
        status: InstanceHealthStatus,
        latencyMs: Long? = null,
        errorMessage: String? = null,
    ) {
        val now = timeProviderMs()
        _instances.update { list ->
            list.map { item ->
                if (item.baseUrl == baseUrl) {
                    item.copy(
                        healthStatus = status,
                        latencyMs = latencyMs ?: item.latencyMs,
                        lastCheckedEpochMs = now,
                        lastErrorMessage = errorMessage,
                    )
                } else {
                    item
                }
            }
        }
        _lastHealthCheckEpochMs.value = now
        if (_activeInstance.value?.baseUrl == baseUrl) {
            _activeInstance.value = _instances.value.firstOrNull { it.baseUrl == baseUrl }
        }
    }

    private fun sortCandidates(
        list: List<ProviderInstance>,
        preferredProvider: ApiProviderType,
    ): List<ProviderInstance> {
        return list.sortedWith(
            compareBy<ProviderInstance> { it.provider != preferredProvider }
                .thenBy {
                    when (it.healthStatus) {
                        InstanceHealthStatus.HEALTHY -> 0
                        InstanceHealthStatus.UNKNOWN -> 1
                        InstanceHealthStatus.DEGRADED -> 2
                        InstanceHealthStatus.RATE_LIMITED -> 3
                        InstanceHealthStatus.UNREACHABLE -> 4
                    }
                }
                .thenByDescending { it.isDefaultCandidate }
                .thenBy { it.latencyMs ?: Long.MAX_VALUE },
        )
    }
}
