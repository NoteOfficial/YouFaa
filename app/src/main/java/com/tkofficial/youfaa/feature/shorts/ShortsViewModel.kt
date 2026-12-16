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
import com.tkofficial.youfaa.core.model.SearchFilterType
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
            var lastFailure: ApiResult.Failure? = null

            // 1. Query channel shorts for locally followed channels if available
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
                    discovered.addAll(
                        trendingRes.data
                            .filter { it.isShort || (it.durationSeconds in 1L..60L && !it.isLive) }
                            .map { it.copy(isShort = true) },
                    )
                }

                is ApiResult.Failure -> {
                    lastFailure = trendingRes
                }
            }

            // 3. Include Invidious /api/v1/popular short items when available (non-fatal if unavailable)
            if (prefs.autoFailover || prefs.preferredProvider == ApiProviderType.INVIDIOUS) {
                when (val popularRes = videoRepository.getPopular(prefs = prefs, forceRefresh = forceRefresh)) {
                    is ApiResult.Success -> {
                        discovered.addAll(
                            popularRes.data
                                .filter { it.isShort || (it.durationSeconds in 1L..60L && !it.isLive) }
                                .map { it.copy(isShort = true) },
                        )
                    }

                    is ApiResult.Failure -> {
                        if (lastFailure == null) lastFailure = popularRes
                    }
                }
            }

            // 4. Query #shorts hashtag feed if trending/popular had sparse short-form clips
            if (discovered.distinctBy { it.id }.size < 10 && (prefs.autoFailover || prefs.preferredProvider == ApiProviderType.INVIDIOUS)) {
                when (val hashtagRes = videoRepository.getHashtag(prefs = prefs, tag = "shorts")) {
                    is ApiResult.Success -> {
                        discovered.addAll(
                            hashtagRes.data
                                .filter { !it.isLive && (it.isShort || it.durationSeconds in 0L..90L) }
                                .map { it.copy(isShort = true) },
                        )
                    }

                    is ApiResult.Failure -> {
                        if (lastFailure == null) lastFailure = hashtagRes
                    }
                }
            }

            // 5. Fallback to search("#shorts") across active provider so Shorts tab never stays empty
            if (discovered.distinctBy { it.id }.size < 10) {
                when (
                    val searchRes = videoRepository.search(
                        prefs = prefs,
                        query = "#shorts",
                        filter = SearchFilterType.VIDEOS,
                    )
                ) {
                    is ApiResult.Success -> {
                        val candidates = searchRes.data.payload.videos
                            .filter {
                                !it.isLive && (
                                    it.isShort ||
                                        it.durationSeconds in 1L..90L ||
                                        it.title.contains("#short", ignoreCase = true)
                                    )
                            }
                            .map { it.copy(isShort = true) }
                        discovered.addAll(candidates)
                    }

                    is ApiResult.Failure -> {
                        if (lastFailure == null) lastFailure = searchRes
                    }
                }
            }

            val unique = discovered.distinctBy { it.id }
            _uiState.value = when {
                unique.isNotEmpty() -> UiState.Success(unique)
                lastFailure != null -> UiState.Error(ApiErrorMapper.toAppFailure(lastFailure.error))
                else -> UiState.Empty(EmptyReason.SHORTS_FEED)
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
