package com.tkofficial.youfaa.feature.explore

import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.EmptyReason
import com.tkofficial.youfaa.core.model.UiState
import com.tkofficial.youfaa.core.model.UserPreferences
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.network.UnifiedVideoRepository
import com.tkofficial.youfaa.core.network.mapper.ApiErrorMapper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class ExploreSection(@StringRes val labelRes: Int, val invidiousType: String? = null) {
    TRENDING(R.string.explore_section_trending, null),
    POPULAR(R.string.explore_section_popular, null),
    MUSIC(R.string.explore_section_music, "Music"),
    GAMING(R.string.explore_section_gaming, "Gaming"),
    MOVIES(R.string.explore_section_movies, "Movies"),
}

class ExploreViewModel(
    private val videoRepository: UnifiedVideoRepository,
    private val preferencesProvider: () -> UserPreferences,
) : ViewModel() {

    private val _uiState = MutableStateFlow<UiState<List<Video>>>(UiState.Loading)
    val uiState: StateFlow<UiState<List<Video>>> = _uiState.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _activeSection = MutableStateFlow(ExploreSection.TRENDING)
    val activeSection: StateFlow<ExploreSection> = _activeSection.asStateFlow()

    private val _activeHashtag = MutableStateFlow<String?>(null)
    val activeHashtag: StateFlow<String?> = _activeHashtag.asStateFlow()

    init {
        load(forceRefresh = false)
    }

    fun selectSection(section: ExploreSection) {
        _activeHashtag.value = null
        _activeSection.value = section
        _uiState.value = UiState.Loading
        load(forceRefresh = false)
    }

    fun selectHashtag(tag: String) {
        _activeHashtag.value = tag
        _uiState.value = UiState.Loading
        loadHashtag(tag)
    }

    fun refresh() {
        if (_isRefreshing.value) return
        _isRefreshing.value = true
        val tag = _activeHashtag.value
        if (tag != null) {
            loadHashtag(tag)
        } else {
            load(forceRefresh = true)
        }
    }

    fun retry() {
        _uiState.value = UiState.Loading
        val tag = _activeHashtag.value
        if (tag != null) {
            loadHashtag(tag)
        } else {
            load(forceRefresh = true)
        }
    }

    private fun load(forceRefresh: Boolean) {
        viewModelScope.launch {
            val prefs = preferencesProvider()
            val section = _activeSection.value
            val result = if (section == ExploreSection.POPULAR) {
                videoRepository.getPopular(prefs, forceRefresh = forceRefresh)
            } else {
                videoRepository.getTrending(
                    prefs = prefs,
                    region = prefs.regionCode,
                    invidiousType = section.invidiousType,
                    forceRefresh = forceRefresh,
                )
            }

            when (result) {
                is ApiResult.Failure -> {
                    _uiState.value = UiState.Error(ApiErrorMapper.toAppFailure(result.error))
                }
                is ApiResult.Success -> {
                    val nonLive = result.data.filterNot { it.isLive }.distinctBy { it.id }
                    if (nonLive.isNotEmpty()) {
                        _uiState.value = UiState.Success(nonLive)
                    } else {
                        val fallbackQuery = when (section) {
                            ExploreSection.MUSIC -> "trending new music hits"
                            ExploreSection.GAMING -> "trending gaming highlights"
                            ExploreSection.MOVIES -> "new movie trailers trending"
                            else -> if (prefs.regionCode.equals("BD", ignoreCase = true)) {
                                "bangla trending viral video"
                            } else {
                                "trending viral video"
                            }
                        }
                        val fallback = videoRepository.search(prefs, fallbackQuery)
                        val fallbackVideos = (fallback as? ApiResult.Success)
                            ?.data?.payload?.videos?.filterNot { it.isLive }?.distinctBy { it.id }
                            .orEmpty()
                        _uiState.value = if (fallbackVideos.isEmpty()) {
                            UiState.Empty(EmptyReason.EXPLORE_FEED)
                        } else {
                            UiState.Success(fallbackVideos)
                        }
                    }
                }
            }
            _isRefreshing.value = false
        }
    }

    private fun loadHashtag(tag: String) {
        viewModelScope.launch {
            val prefs = preferencesProvider()
            _uiState.value = when (val result = videoRepository.getHashtag(prefs, tag)) {
                is ApiResult.Failure -> UiState.Error(ApiErrorMapper.toAppFailure(result.error))
                is ApiResult.Success -> {
                    val items = result.data.distinctBy { it.id }
                    if (items.isEmpty()) UiState.Empty(EmptyReason.EXPLORE_FEED) else UiState.Success(items)
                }
            }
            _isRefreshing.value = false
        }
    }

    class Factory(
        private val videoRepository: UnifiedVideoRepository,
        private val preferencesProvider: () -> UserPreferences,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ExploreViewModel(videoRepository, preferencesProvider) as T
        }
    }
}
