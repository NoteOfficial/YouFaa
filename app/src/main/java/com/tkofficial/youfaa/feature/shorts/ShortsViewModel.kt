package com.tkofficial.youfaa.feature.shorts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tkofficial.youfaa.core.database.LocalLibraryRepository
import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.Channel
import com.tkofficial.youfaa.core.model.ChannelTabType
import com.tkofficial.youfaa.core.model.EmptyReason
import com.tkofficial.youfaa.core.model.UiState
import com.tkofficial.youfaa.core.model.UserPreferences
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.network.UnifiedVideoRepository
import com.tkofficial.youfaa.core.network.mapper.ApiErrorMapper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ShortsViewModel(
    private val videoRepository: UnifiedVideoRepository,
    private val localLibraryRepository: LocalLibraryRepository,
    private val preferencesProvider: () -> UserPreferences,
) : ViewModel() {

    private val _uiState = MutableStateFlow<UiState<List<Video>>>(UiState.Loading)
    val uiState: StateFlow<UiState<List<Video>>> = _uiState.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    init {
        loadShorts(forceRefresh = false)
    }

    fun refresh() {
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        loadShorts(forceRefresh = true)
    }

    fun retry() {
        _uiState.value = UiState.Loading
        loadShorts(forceRefresh = true)
    }

    private fun loadShorts(forceRefresh: Boolean) {
        viewModelScope.launch {
            val prefs = preferencesProvider()
            val discovered = mutableListOf<Video>()

            // 1. Query Invidious channel shorts for locally followed channels if available
            val savedChannels = localLibraryRepository.localSubscriptions.first().take(5)
            for (sub in savedChannels) {
                val res = videoRepository.getChannelVideosTab(
                    prefs = prefs,
                    channel = Channel(
                        id = sub.channelId,
                        name = sub.channelName,
                        provider = ApiProviderType.INVIDIOUS,
                    ),
                    tab = ChannelTabType.SHORTS,
                    pinnedInstanceUrl = null,
                )
                if (res is ApiResult.Success) {
                    discovered.addAll(res.data.videos.map { it.copy(isShort = true) })
                }
            }

            // 2. Include short-form items returned by trending feeds
            when (val trendingRes = videoRepository.getTrending(prefs = prefs, forceRefresh = forceRefresh)) {
                is ApiResult.Success -> {
                    discovered.addAll(trendingRes.data.filter { it.isShort })
                }

                is ApiResult.Failure -> {
                    if (discovered.isEmpty() && !prefs.autoFailover && prefs.preferredProvider != ApiProviderType.INVIDIOUS) {
                        _uiState.value = UiState.Error(ApiErrorMapper.toAppFailure(trendingRes.error))
                        _isRefreshing.value = false
                        return@launch
                    }
                }
            }

            // 3. Include Invidious /api/v1/popular shortVideo items when available
            if (prefs.autoFailover || prefs.preferredProvider == ApiProviderType.INVIDIOUS) {
                val popularRes = videoRepository.getPopular(prefs = prefs, forceRefresh = forceRefresh)
                if (popularRes is ApiResult.Success) {
                    discovered.addAll(popularRes.data.filter { it.isShort })
                } else if (popularRes is ApiResult.Failure && discovered.isEmpty()) {
                    _uiState.value = UiState.Error(ApiErrorMapper.toAppFailure(popularRes.error))
                    _isRefreshing.value = false
                    return@launch
                }
            }

            val unique = discovered.distinctBy { it.id }
            _uiState.value = if (unique.isEmpty()) {
                UiState.Empty(EmptyReason.SHORTS_FEED)
            } else {
                UiState.Success(unique)
            }
            _isRefreshing.value = false
        }
    }

    class Factory(
        private val videoRepository: UnifiedVideoRepository,
        private val localLibraryRepository: LocalLibraryRepository,
        private val preferencesProvider: () -> UserPreferences,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ShortsViewModel(videoRepository, localLibraryRepository, preferencesProvider) as T
        }
    }
}
