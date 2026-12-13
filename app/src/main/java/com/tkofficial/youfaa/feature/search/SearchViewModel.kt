package com.tkofficial.youfaa.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tkofficial.youfaa.core.database.LocalLibraryRepository
import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.EmptyReason
import com.tkofficial.youfaa.core.model.SearchFilterType
import com.tkofficial.youfaa.core.model.SearchResultPage
import com.tkofficial.youfaa.core.model.SearchSuggestion
import com.tkofficial.youfaa.core.model.UiState
import com.tkofficial.youfaa.core.model.UserPreferences
import com.tkofficial.youfaa.core.network.PaginationCoordinator
import com.tkofficial.youfaa.core.network.UnifiedVideoRepository
import com.tkofficial.youfaa.core.network.UrlValidator
import com.tkofficial.youfaa.core.network.mapper.ApiErrorMapper
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ResolvedNavigationTarget(
    val videoId: String? = null,
    val channelId: String? = null,
    val playlistId: String? = null,
)

class SearchViewModel(
    private val videoRepository: UnifiedVideoRepository,
    private val localLibraryRepository: LocalLibraryRepository,
    private val paginationCoordinator: PaginationCoordinator,
    private val preferencesProvider: () -> UserPreferences,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _filter = MutableStateFlow(SearchFilterType.ALL)
    val filter: StateFlow<SearchFilterType> = _filter.asStateFlow()

    private val _suggestions = MutableStateFlow<List<SearchSuggestion>>(emptyList())
    val suggestions: StateFlow<List<SearchSuggestion>> = _suggestions.asStateFlow()

    private val _resultsState = MutableStateFlow<UiState<SearchResultPage>>(UiState.Empty(EmptyReason.SEARCH))
    val resultsState: StateFlow<UiState<SearchResultPage>> = _resultsState.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private val _canLoadMore = MutableStateFlow(false)
    val canLoadMore: StateFlow<Boolean> = _canLoadMore.asStateFlow()

    val searchHistory = localLibraryRepository.searchHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), emptyList())

    private var suggestionJob: Job? = null
    private var searchJob: Job? = null
    private var pinnedProvider: ApiProviderType? = null
    private var pinnedInstanceUrl: String? = null

    fun onQueryChanged(newQuery: String) {
        _query.value = newQuery
        suggestionJob?.cancel()
        if (newQuery.trim().length < 2) {
            _suggestions.value = emptyList()
            if (newQuery.isBlank()) {
                searchJob?.cancel()
                _resultsState.value = UiState.Empty(EmptyReason.SEARCH)
                _canLoadMore.value = false
            }
            return
        }

        suggestionJob = viewModelScope.launch {
            delay(280L)
            val prefs = preferencesProvider()
            val historyMatches = searchHistory.value
                .filter { it.query.contains(newQuery.trim(), ignoreCase = true) }
                .take(3)
                .map { SearchSuggestion(it.query, isFromHistory = true) }

            val apiSuggestions = when (val res = videoRepository.getSuggestions(prefs, newQuery.trim())) {
                is ApiResult.Success -> res.data.map { SearchSuggestion(it, isFromHistory = false) }
                is ApiResult.Failure -> emptyList()
            }
            _suggestions.value = (historyMatches + apiSuggestions).distinctBy { it.text.lowercase() }.take(8)
        }
    }

    fun selectFilter(newFilter: SearchFilterType) {
        if (_filter.value == newFilter) return
        _filter.value = newFilter
        if (_query.value.isNotBlank()) {
            submitSearch(_query.value)
        }
    }

    fun submitSearch(
        rawQuery: String,
        onResolvedUrl: ((ResolvedNavigationTarget) -> Unit)? = null,
    ) {
        val clean = rawQuery.trim()
        if (clean.isEmpty()) return
        _query.value = clean
        _suggestions.value = emptyList()
        suggestionJob?.cancel()
        searchJob?.cancel()

        // Check if user pasted a direct video/channel/playlist URL
        if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
            val videoId = UrlValidator.extractVideoId(clean)
            val channelId = UrlValidator.extractChannelId(clean)
            val playlistId = UrlValidator.extractPlaylistId(clean)
            if (videoId != null || playlistId != null || (clean.contains("/channel/") && channelId != null)) {
                onResolvedUrl?.invoke(
                    ResolvedNavigationTarget(
                        videoId = videoId,
                        channelId = if (clean.contains("/channel/")) channelId else null,
                        playlistId = playlistId,
                    ),
                )
                return
            }
        }

        val pageKey = "search:${_filter.value.name}:$clean"
        _resultsState.value = UiState.Loading
        _canLoadMore.value = false
        pinnedProvider = null
        pinnedInstanceUrl = null

        searchJob = viewModelScope.launch {
            localLibraryRepository.recordSearchQuery(clean)
            val prefs = preferencesProvider()

            // Try Invidious resolveurl if user pasted an external handle/short URL
            if (clean.startsWith("https://", ignoreCase = true) && onResolvedUrl != null) {
                val resolved = videoRepository.resolveUrl(prefs, clean)
                if (resolved is ApiResult.Success) {
                    val dto = resolved.data
                    val target = ResolvedNavigationTarget(
                        videoId = UrlValidator.validateId(dto.videoId),
                        channelId = UrlValidator.validateId(dto.ucid),
                        playlistId = UrlValidator.validateId(dto.playlistId),
                    )
                    if (target.videoId != null || target.channelId != null || target.playlistId != null) {
                        onResolvedUrl(target)
                        return@launch
                    }
                }
            }

            val pageResult = paginationCoordinator.runInitial(pageKey) {
                when (val res = videoRepository.search(prefs, clean, _filter.value)) {
                    is ApiResult.Failure -> {
                        _resultsState.value = UiState.Error(ApiErrorMapper.toAppFailure(res.error))
                        null
                    }
                    is ApiResult.Success -> {
                        pinnedProvider = res.data.provider
                        pinnedInstanceUrl = res.data.instanceUrl
                        res.data.payload to res.data.payload.nextPageToken
                    }
                }
            } ?: return@launch

            val empty = pageResult.videos.isEmpty() && pageResult.channels.isEmpty() && pageResult.playlists.isEmpty()
            _resultsState.value = if (empty) {
                UiState.Empty(EmptyReason.DEFAULT)
            } else {
                UiState.Success(pageResult)
            }
            _canLoadMore.value = !pageResult.nextPageToken.isNullOrBlank()
        }
    }

    fun loadNextPage() {
        val current = (_resultsState.value as? UiState.Success)?.data ?: return
        val clean = _query.value.trim()
        if (clean.isEmpty() || _isLoadingMore.value) return
        val pageKey = "search:${_filter.value.name}:$clean"

        viewModelScope.launch {
            _isLoadingMore.value = true
            val prefs = preferencesProvider()
            val next = paginationCoordinator.runNextPage(pageKey) { token, _ ->
                when (
                    val res = videoRepository.search(
                        prefs = prefs,
                        query = clean,
                        filter = _filter.value,
                        nextPageToken = token,
                        pinnedProvider = pinnedProvider,
                        pinnedInstanceUrl = pinnedInstanceUrl,
                    )
                ) {
                    is ApiResult.Failure -> null
                    is ApiResult.Success -> res.data.payload to res.data.payload.nextPageToken
                }
            }

            if (next != null) {
                val merged = SearchResultPage(
                    videos = (current.videos + next.videos).distinctBy { it.id },
                    channels = (current.channels + next.channels).distinctBy { it.id },
                    playlists = (current.playlists + next.playlists).distinctBy { it.id },
                    nextPageToken = next.nextPageToken,
                    correctedQuery = current.correctedQuery,
                )
                _resultsState.value = UiState.Success(merged)
                _canLoadMore.value = !next.nextPageToken.isNullOrBlank()
            } else {
                _canLoadMore.value = false
            }
            _isLoadingMore.value = false
        }
    }

    fun removeSearchHistory(query: String) {
        viewModelScope.launch { localLibraryRepository.removeSearchQuery(query) }
    }

    fun clearSearchHistory() {
        viewModelScope.launch { localLibraryRepository.clearSearchHistory() }
    }

    class Factory(
        private val videoRepository: UnifiedVideoRepository,
        private val localLibraryRepository: LocalLibraryRepository,
        private val paginationCoordinator: PaginationCoordinator,
        private val preferencesProvider: () -> UserPreferences,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SearchViewModel(videoRepository, localLibraryRepository, paginationCoordinator, preferencesProvider) as T
        }
    }
}
