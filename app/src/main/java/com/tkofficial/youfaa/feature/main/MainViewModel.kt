package com.tkofficial.youfaa.feature.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.AppLanguage
import com.tkofficial.youfaa.core.model.AppThemeId
import com.tkofficial.youfaa.core.model.PreferredVideoQuality
import com.tkofficial.youfaa.core.model.ProviderInstance
import com.tkofficial.youfaa.core.model.ThemeMode
import com.tkofficial.youfaa.core.model.UserPreferences
import com.tkofficial.youfaa.core.network.ApiInstanceRepository
import com.tkofficial.youfaa.core.network.UnifiedVideoRepository
import com.tkofficial.youfaa.core.network.UrlValidator
import com.tkofficial.youfaa.core.preferences.UserPreferencesRepository
import com.tkofficial.youfaa.core.ui.components.SoftToastMessage
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(
    private val preferencesRepository: UserPreferencesRepository,
    private val instanceRepository: ApiInstanceRepository? = null,
    private val videoRepository: UnifiedVideoRepository? = null,
) : ViewModel() {

    private val toastIdGenerator = AtomicLong(0L)

    val preferences: StateFlow<UserPreferences> = preferencesRepository.preferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = preferencesRepository.currentSnapshot(),
        )

    val instances: StateFlow<List<ProviderInstance>> =
        instanceRepository?.instances ?: MutableStateFlow(emptyList())

    val activeInstance: StateFlow<ProviderInstance?> =
        instanceRepository?.activeInstance ?: MutableStateFlow(null)

    val lastHealthCheckEpochMs: StateFlow<Long?> =
        instanceRepository?.lastHealthCheckEpochMs ?: MutableStateFlow(null)

    val lastDiscoveryError: StateFlow<String?> =
        instanceRepository?.lastDiscoveryError ?: MutableStateFlow(null)

    private val _isProbingInstances = MutableStateFlow(false)
    val isProbingInstances: StateFlow<Boolean> = _isProbingInstances.asStateFlow()

    private val _cacheEntryCount = MutableStateFlow(0)
    val cacheEntryCount: StateFlow<Int> = _cacheEntryCount.asStateFlow()

    private val _toastMessage = MutableStateFlow<SoftToastMessage?>(null)
    val toastMessage: StateFlow<SoftToastMessage?> = _toastMessage.asStateFlow()

    init {
        viewModelScope.launch {
            instanceRepository?.ensureDiscoveredIfNeeded()
        }
        refreshCacheCount()
    }

    fun setThemeId(themeId: AppThemeId) {
        viewModelScope.launch { preferencesRepository.setThemeId(themeId) }
    }

    fun setThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(themeMode) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { preferencesRepository.setLanguage(language) }
    }

    fun setReduceMotion(reduceMotion: Boolean) {
        viewModelScope.launch { preferencesRepository.setReduceMotion(reduceMotion) }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setHapticsEnabled(enabled) }
    }

    fun setPreferredProvider(provider: ApiProviderType) {
        viewModelScope.launch { preferencesRepository.setPreferredProvider(provider) }
    }

    fun setManualInstanceUrl(url: String?) {
        viewModelScope.launch { preferencesRepository.setManualInstanceUrl(url) }
    }

    fun setAutoFailover(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoFailover(enabled) }
    }

    fun setRegionCode(region: String) {
        viewModelScope.launch {
            preferencesRepository.setRegionCode(region)
            videoRepository?.clearCache()
            refreshCacheCount()
        }
    }

    fun setAutoplayNext(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoplayNext(enabled) }
    }

    fun setDataSaver(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDataSaver(enabled) }
    }

    fun setPreferredQuality(quality: PreferredVideoQuality) {
        viewModelScope.launch { preferencesRepository.setPreferredQuality(quality) }
    }

    fun applyCustomInstanceUrl(rawUrl: String): String? {
        val normalized = UrlValidator.normalizeHttpsBaseUrl(rawUrl) ?: return null
        viewModelScope.launch { preferencesRepository.setManualInstanceUrl(normalized) }
        return normalized
    }

    fun setBackgroundAudioEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBackgroundAudioEnabled(enabled) }
    }

    fun setAudioOnlyMode(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAudioOnlyMode(enabled) }
    }

    fun refreshAndProbeInstances() {
        val repo = instanceRepository ?: return
        if (_isProbingInstances.value) return
        viewModelScope.launch {
            _isProbingInstances.value = true
            repo.refreshDiscovery(forceProbe = true)
            repo.probeCandidates(preferredProvider = preferences.value.preferredProvider, forceRefresh = true)
            _isProbingInstances.value = false
        }
    }

    fun clearApiCache(confirmationMessage: String = "API cache cleared") {
        videoRepository?.clearCache()
        refreshCacheCount()
        showToast(confirmationMessage)
    }

    fun refreshCacheCount() {
        _cacheEntryCount.value = videoRepository?.cacheEntryCount() ?: 0
    }

    fun showToast(text: String, isError: Boolean = false) {
        _toastMessage.value = SoftToastMessage(
            id = toastIdGenerator.incrementAndGet(),
            text = text,
            isError = isError,
        )
    }

    fun dismissToast() {
        _toastMessage.value = null
    }

    class Factory(
        private val preferencesRepository: UserPreferencesRepository,
        private val instanceRepository: ApiInstanceRepository? = null,
        private val videoRepository: UnifiedVideoRepository? = null,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(preferencesRepository, instanceRepository, videoRepository) as T
        }
    }
}
