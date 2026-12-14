package com.tkofficial.youfaa.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tkofficial.youfaa.core.database.LocalLibraryRepository
import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.EmptyReason
import com.tkofficial.youfaa.core.model.SearchFilterType
import com.tkofficial.youfaa.core.model.UiState
import com.tkofficial.youfaa.core.model.UserPreferences
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.network.UnifiedVideoRepository
import com.tkofficial.youfaa.core.network.mapper.ApiErrorMapper
import java.util.Locale
import kotlin.random.Random
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class HomeFeedCategory(val invidiousTrendingType: String?, val searchFallbackQuery: String?) {
    TRENDING(null, "viral trending video"),
    MUSIC("Music", "new trending music"),
    GAMING("Gaming", "trending gaming highlights"),
    TECH(null, "new technology review"),
    MOVIES("Movies", "new movie trailers"),
}

data class HomeFeedPayload(
    val trending: List<Video> = emptyList(),
    val subscriptionsFeed: List<Video> = emptyList(),
    val popular: List<Video> = emptyList(),
    val activeProviderLabel: String? = null,
    val activeInstanceUrl: String? = null,
    val nextPageToken: String? = null,
    val isLoadingMore: Boolean = false,
) {
    val canLoadMore: Boolean
        get() = !nextPageToken.isNullOrBlank()
}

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
    private var categorySearchProvider: ApiProviderType? = null
    private var categorySearchInstance: String? = null
    private val sessionSeed: Int = Random.nextInt(0, 10_000)
    private var refreshCounter: Int = 0
    private var activeQueryIndex: Int = 0
    private var activeSearchQuery: String? = null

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
        refreshCounter++
        loadFeed(forceRefresh = true)
    }

    fun retry() {
        _uiState.value = UiState.Loading
        refreshCounter++
        loadFeed(forceRefresh = true)
    }

    fun loadMore() {
        val current = (_uiState.value as? UiState.Success)?.data ?: return
        val token = current.nextPageToken ?: return
        if (current.isLoadingMore) return

        val category = _selectedCategory.value
        val prefs = preferencesProvider()
        val queries = viralQueriesFor(category, prefs.regionCode)
        val isRotateStep = token.startsWith(ROTATE_TOKEN_PREFIX)
        val query = if (isRotateStep) {
            val nextIdx = (activeQueryIndex + 1) % queries.size
            activeQueryIndex = nextIdx
            activeSearchQuery = queries[nextIdx]
            categorySearchProvider = null
            categorySearchInstance = null
            queries[nextIdx]
        } else {
            activeSearchQuery ?: queries[activeQueryIndex % queries.size]
        }
        val actualPageToken = if (isRotateStep) null else token

        viewModelScope.launch {
            _uiState.value = UiState.Success(current.copy(isLoadingMore = true))
            val res = videoRepository.search(
                prefs = prefs,
                query = query,
                filter = SearchFilterType.VIDEOS,
                nextPageToken = actualPageToken,
                pinnedProvider = if (isRotateStep) null else categorySearchProvider,
                pinnedInstanceUrl = if (isRotateStep) null else categorySearchInstance,
            )
            when (res) {
                is ApiResult.Success -> {
                    categorySearchProvider = res.data.provider
                    categorySearchInstance = res.data.instanceUrl
                    val existingIds = current.trending.asSequence().map { it.id }.toHashSet()
                    val freshVideos = filterNonLiveViral(res.data.payload.videos)
                        .filterNot { existingIds.contains(it.id) }
                    val combined = (current.trending + freshVideos).distinctBy { it.id }

                    // If current cursor ended or yielded zero new non-live videos, rotate to next viral topic
                    val remoteNext = res.data.payload.nextPageToken
                    val nextCursor = if (!remoteNext.isNullOrBlank() && freshVideos.isNotEmpty()) {
                        remoteNext
                    } else {
                        "${ROTATE_TOKEN_PREFIX}${activeQueryIndex + 1}"
                    }

                    _uiState.value = UiState.Success(
                        current.copy(
                            trending = combined,
                            nextPageToken = nextCursor,
                            isLoadingMore = false,
                        ),
                    )
                }

                is ApiResult.Failure -> {
                    // Rotate to another query on next scroll instead of terminating pagination permanently
                    _uiState.value = UiState.Success(
                        current.copy(
                            isLoadingMore = false,
                            nextPageToken = "${ROTATE_TOKEN_PREFIX}${activeQueryIndex + 1}",
                        ),
                    )
                }
            }
        }
    }

    private fun loadFeed(forceRefresh: Boolean) {
        activeLoadJob?.cancel()
        activeLoadJob = viewModelScope.launch {
            val prefs = preferencesProvider()
            val category = _selectedCategory.value
            val queries = viralQueriesFor(category, prefs.regionCode)
            val rotationOffset = (sessionSeed + refreshCounter) % queries.size
            activeQueryIndex = rotationOffset
            val primaryViralQuery = queries[rotationOffset]
            activeSearchQuery = primaryViralQuery

            val trendingDeferred = async {
                if (category == HomeFeedCategory.TECH) {
                    val searchRes = videoRepository.search(
                        prefs = prefs,
                        query = primaryViralQuery,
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
            }

            // Also fetch fresh viral search + global popular in parallel so non-live viral videos lead
            val viralSearchDeferred = async {
                if (category == HomeFeedCategory.TECH) null
                else videoRepository.search(
                    prefs = prefs,
                    query = primaryViralQuery,
                    filter = SearchFilterType.VIDEOS,
                )
            }
            val popularDeferred = async {
                if (category == HomeFeedCategory.TRENDING) {
                    videoRepository.getPopular(prefs, forceRefresh = forceRefresh)
                } else {
                    null
                }
            }
            val subsDeferred = async {
                if (category == HomeFeedCategory.TRENDING) {
                    val subIds = localLibraryRepository.localSubscriptions.first().map { it.channelId }
                    if (subIds.isNotEmpty()) {
                        when (val res = videoRepository.getSubscriptionsFeed(prefs, subIds)) {
                            is ApiResult.Success -> filterNonLiveViral(res.data).take(12)
                            is ApiResult.Failure -> emptyList()
                        }
                    } else {
                        emptyList()
                    }
                } else {
                    emptyList()
                }
            }

            val trendingResult = trendingDeferred.await()
            val viralSearchRes = viralSearchDeferred.await()
            val popularRes = popularDeferred.await()
            val subsFeed = subsDeferred.await()

            val nonLiveTrending = if (trendingResult is ApiResult.Success) {
                filterNonLiveViral(trendingResult.data)
            } else {
                emptyList()
            }
            val nonLivePopular = if (popularRes is ApiResult.Success) {
                filterNonLiveViral(popularRes.data)
            } else {
                emptyList()
            }
            val nonLiveViralSearch = if (viralSearchRes is ApiResult.Success) {
                categorySearchProvider = viralSearchRes.data.provider
                categorySearchInstance = viralSearchRes.data.instanceUrl
                filterNonLiveViral(viralSearchRes.data.payload.videos)
            } else {
                emptyList()
            }

            if (trendingResult is ApiResult.Failure &&
                nonLiveViralSearch.isEmpty() &&
                nonLivePopular.isEmpty() &&
                subsFeed.isEmpty()
            ) {
                _uiState.value = UiState.Error(ApiErrorMapper.toAppFailure(trendingResult.error))
                _isRefreshing.value = false
                return@launch
            }

            // Interleave viral search + regional trending + popular and rotate head slightly each session/refresh
            // so the user sees fresh trending viral videos at the top instead of the exact same static list.
            val mergedFeed = buildDiversifiedFeed(
                regionalTrending = nonLiveTrending,
                viralDiscovery = nonLiveViralSearch,
                popularFallback = nonLivePopular,
                seed = sessionSeed + refreshCounter,
            )

            val popularStrip = nonLivePopular
                .shuffled(Random(sessionSeed + refreshCounter + 7))
                .take(10)

            val nextToken = (viralSearchRes as? ApiResult.Success)
                ?.data
                ?.payload
                ?.nextPageToken
                ?.takeIf { it.isNotBlank() }
                ?: "${ROTATE_TOKEN_PREFIX}1"

            if (mergedFeed.isEmpty() && subsFeed.isEmpty() && popularStrip.isEmpty()) {
                _uiState.value = UiState.Empty(EmptyReason.HOME_FEED)
            } else {
                val successMeta = trendingResult as? ApiResult.Success
                _uiState.value = UiState.Success(
                    HomeFeedPayload(
                        trending = mergedFeed,
                        subscriptionsFeed = subsFeed,
                        popular = popularStrip,
                        activeProviderLabel = successMeta?.provider?.displayName,
                        activeInstanceUrl = successMeta?.instanceUrl,
                        nextPageToken = nextToken,
                    ),
                )
            }
            _isRefreshing.value = false
        }
    }

    private fun buildDiversifiedFeed(
        regionalTrending: List<Video>,
        viralDiscovery: List<Video>,
        popularFallback: List<Video>,
        seed: Int,
    ): List<Video> {
        val rng = Random(seed)
        val shuffledDiscovery = viralDiscovery.take(8).shuffled(rng) + viralDiscovery.drop(8)
        val rotatedRegional = if (regionalTrending.size > 3) {
            val shift = (seed and 0x7FFF) % regionalTrending.size.coerceAtMost(5)
            regionalTrending.drop(shift) + regionalTrending.take(shift)
        } else {
            regionalTrending
        }

        val combined = mutableListOf<Video>()
        val maxLen = maxOf(rotatedRegional.size, shuffledDiscovery.size)
        for (i in 0 until maxLen) {
            shuffledDiscovery.getOrNull(i)?.let(combined::add)
            rotatedRegional.getOrNull(i)?.let(combined::add)
        }
        popularFallback.forEach(combined::add)
        return combined.distinctBy { it.id }
    }

    private fun filterNonLiveViral(videos: List<Video>): List<Video> {
        return videos.filter { video ->
            !video.isLive && !(video.durationSeconds == 0L && video.title.contains("LIVE", ignoreCase = true))
        }
    }

    private fun viralQueriesFor(category: HomeFeedCategory, regionCode: String): List<String> {
        val region = regionCode.uppercase(Locale.US)
        return when (category) {
            HomeFeedCategory.TRENDING -> when (region) {
                "BD" -> listOf(
                    "bangla trending video new",
                    "bangladesh viral video today",
                    "bangla new song hit",
                    "bangla natok new 2025",
                    "cricket highlights today",
                    "trending viral video",
                )
                "IN" -> listOf(
                    "india viral trending video",
                    "hindi new trending song",
                    "cricket highlights trending",
                    "indian tech viral video",
                )
                else -> listOf(
                    "trending viral video",
                    "most popular music video",
                    "viral entertainment highlights",
                    "trending tech and science",
                )
            }
            HomeFeedCategory.MUSIC -> when (region) {
                "BD" -> listOf("bangla new hit song", "coke studio bangla", "trending music hits")
                else -> listOf("new trending music", "top music hits", "live acoustic session")
            }
            HomeFeedCategory.GAMING -> listOf("trending gaming highlights", "top esports moments", "new game gameplay")
            HomeFeedCategory.TECH -> listOf("new technology review", "smartphone review latest", "ai tech breakthrough")
            HomeFeedCategory.MOVIES -> when (region) {
                "BD" -> listOf("bangla new natok movie", "new official movie trailer", "cinema review trending")
                else -> listOf("new official movie trailers", "top cinema scenes", "film breakdown")
            }
        }
    }

    companion object {
        private const val ROTATE_TOKEN_PREFIX = "rotate_topic_"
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
