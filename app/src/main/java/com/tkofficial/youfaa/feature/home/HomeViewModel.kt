package com.tkofficial.youfaa.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tkofficial.youfaa.core.database.LocalLibraryRepository
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.EmptyReason
import com.tkofficial.youfaa.core.model.SearchFilterType
import com.tkofficial.youfaa.core.model.UiState
import com.tkofficial.youfaa.core.model.UserPreferences
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.network.UnifiedVideoRepository
import com.tkofficial.youfaa.core.network.mapper.ApiErrorMapper
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HomeFeedCategory(val invidiousTrendingType: String?, val searchFallbackQuery: String?) {
    TRENDING(null, null),
    MUSIC("Music", "music"),
    GAMING("Gaming", "gaming"),
    TECH(null, "technology"),
    MOVIES("Movies", "movies"),
}

data class HomeFeedPayload(
    val trending: List<Video> = emptyList(),
    val subscriptionsFeed: List<Video> = emptyList(),
    val popular: List<Video> = emptyList(),
    val activeProviderLabel: String? = null,
    val activeInstanceUrl: String? = null,
    val nextPageToken: String? = null,
    val isLoadingMore: Boolean = false,
)

class HomeViewModel(
    private val videoRepository: UnifiedVideoRepository,
    private val localLibraryRepository: LocalLibraryRepository,
    private val preferencesProvider: () -> UserPreferences,
) : ViewModel() {

    private val _uiState = MutableStateFlow<UiState<HomeFeedPayload>>(UiState.Loading)
    val uiState: StateFlow<UiState<HomeFeedPayload>> = _uiState.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _selectedCategory = MutableStateFlow(HomeFeedCategory.TRENDING)
    val selectedCategory: StateFlow<HomeFeedCategory> = _selectedCategory.asStateFlow()

    val watchProgressMap: StateFlow<Map<String, Float>> = localLibraryRepository.watchProgress
        .map { list ->
            list.associate { entity ->
                val fraction = if (entity.durationMs > 0L) {
                    (entity.positionMs.toFloat() / entity.durationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                entity.videoId to fraction
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyMap())

    private var activeLoadJob: Job? = null
    private var categorySearchProvider: com.tkofficial.youfaa.core.model.ApiProviderType? = null
    private var categorySearchInstance: String? = null

    init {
        loadFeed(forceRefresh = false)
    }

    fun selectCategory(category: HomeFeedCategory) {
        if (_selectedCategory.value == category) return
        _selectedCategory.value = category
        loadFeed(forceRefresh = false)
    }

    fun refresh() {
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        loadFeed(forceRefresh = true)
    }

    fun retry() {
        _uiState.value = UiState.Loading
        loadFeed(forceRefresh = true)
    }

    fun loadMore() {
        val current = (_uiState.value as? UiState.Success)?.data ?: return
        val token = current.nextPageToken ?: return
        val category = _selectedCategory.value
        val query = category.searchFallbackQuery ?: return
        if (current.isLoadingMore) return

        viewModelScope.launch {
            _uiState.value = UiState.Success(current.copy(isLoadingMore = true))
            val prefs = preferencesProvider()
            when (
                val res = videoRepository.search(
                    prefs = prefs,
                    query = query,
                    filter = SearchFilterType.VIDEOS,
                    nextPageToken = token,
                    pinnedProvider = categorySearchProvider,
                    pinnedInstanceUrl = categorySearchInstance,
                )
            ) {
                is ApiResult.Success -> {
                    val combined = (current.trending + res.data.payload.videos).distinctBy { it.id }
                    _uiState.value = UiState.Success(
                        current.copy(
                            trending = combined,
                            nextPageToken = res.data.payload.nextPageToken,
                            isLoadingMore = false,
                        ),
                    )
                }

                is ApiResult.Failure -> {
                    _uiState.value = UiState.Success(current.copy(isLoadingMore = false, nextPageToken = null))
                }
            }
        }
    }

    private fun loadFeed(forceRefresh: Boolean) {
        activeLoadJob?.cancel()
        activeLoadJob = viewModelScope.launch {
            val prefs = preferencesProvider()
            val category = _selectedCategory.value

            val trendingResult = if (category == HomeFeedCategory.TECH) {
                // Piped trending has no Tech category param; use search for Tech category.
                val searchRes = videoRepository.search(
                    prefs = prefs,
                    query = "technology",
                    filter = SearchFilterType.VIDEOS,
                )
                when (searchRes) {
                    is ApiResult.Failure -> searchRes
                    is ApiResult.Success -> {
                        categorySearchProvider = searchRes.data.provider
                        categorySearchInstance = searchRes.data.instanceUrl
                        ApiResult.Success(
                            data = searchRes.data.payload.videos,
                            provider = searchRes.data.provider,
                            instanceUrl = searchRes.data.instanceUrl,
                        )
                    }
                }
            } else {
                categorySearchProvider = null
                categorySearchInstance = null
                videoRepository.getTrending(
                    prefs = prefs,
                    region = prefs.regionCode,
                    invidiousType = category.invidiousTrendingType,
                    forceRefresh = forceRefresh,
                )
            }

            when (trendingResult) {
                is ApiResult.Failure -> {
                    _uiState.value = UiState.Error(ApiErrorMapper.toAppFailure(trendingResult.error))
                }

                is ApiResult.Success -> {
                    val subIds = localLibraryRepository.localSubscriptions.first().map { it.channelId }
                    val subsFeed = if (subIds.isNotEmpty() && category == HomeFeedCategory.TRENDING) {
                        when (val res = videoRepository.getSubscriptionsFeed(prefs, subIds)) {
                            is ApiResult.Success -> res.data.take(12)
                            is ApiResult.Failure -> emptyList()
                        }
                    } else {
                        emptyList()
                    }

                    val popular = if (category == HomeFeedCategory.TRENDING) {
                        when (val popRes = videoRepository.getPopular(prefs, forceRefresh = false)) {
                            is ApiResult.Success -> popRes.data.take(10)
                            is ApiResult.Failure -> emptyList()
                        }
                    } else {
                        emptyList()
                    }

                    val videos = trendingResult.data.distinctBy { it.id }
                    if (videos.isEmpty() && subsFeed.isEmpty() && popular.isEmpty()) {
                        _uiState.value = UiState.Empty(EmptyReason.HOME_FEED)
                    } else {
                        _uiState.value = UiState.Success(
                            HomeFeedPayload(
                                trending = videos,
                                subscriptionsFeed = subsFeed,
                                popular = popular,
                                activeProviderLabel = trendingResult.provider?.displayName,
                                activeInstanceUrl = trendingResult.instanceUrl,
                                nextPageToken = null,
                            ),
                        )
                    }
                }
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
            return HomeViewModel(videoRepository, localLibraryRepository, preferencesProvider) as T
        }
    }
}
