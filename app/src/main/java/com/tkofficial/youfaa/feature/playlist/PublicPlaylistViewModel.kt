package com.tkofficial.youfaa.feature.playlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.Playlist
import com.tkofficial.youfaa.core.model.UiState
import com.tkofficial.youfaa.core.model.UserPreferences
import com.tkofficial.youfaa.core.network.UnifiedVideoRepository
import com.tkofficial.youfaa.core.network.mapper.ApiErrorMapper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PublicPlaylistViewModel(
    private val playlistId: String,
    private val videoRepository: UnifiedVideoRepository,
    private val preferencesProvider: () -> UserPreferences,
) : ViewModel() {

    private val _uiState = MutableStateFlow<UiState<Playlist>>(UiState.Loading)
    val uiState: StateFlow<UiState<Playlist>> = _uiState.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private var pinnedProvider: ApiProviderType? = null
    private var pinnedInstanceUrl: String? = null

    init {
        loadPlaylist()
    }

    fun loadPlaylist() {
        _uiState.value = UiState.Loading
        viewModelScope.launch {
            val prefs = preferencesProvider()
            when (val res = videoRepository.getPlaylist(prefs, playlistId)) {
                is ApiResult.Failure -> {
                    _uiState.value = UiState.Error(ApiErrorMapper.toAppFailure(res.error))
                }

                is ApiResult.Success -> {
                    pinnedProvider = res.data.provider
                    pinnedInstanceUrl = res.data.instanceUrl
                    _uiState.value = UiState.Success(res.data.payload)
                }
            }
        }
    }

    fun loadMore() {
        val current = (_uiState.value as? UiState.Success)?.data ?: return
        val token = current.nextPageToken ?: return
        if (_isLoadingMore.value) return

        viewModelScope.launch {
            _isLoadingMore.value = true
            val prefs = preferencesProvider()
            when (
                val res = videoRepository.getPlaylist(
                    prefs = prefs,
                    playlistId = playlistId,
                    nextPageToken = token,
                    pinnedProvider = pinnedProvider,
                    pinnedInstanceUrl = pinnedInstanceUrl,
                )
            ) {
                is ApiResult.Success -> {
                    val mergedVideos = (current.videos + res.data.payload.videos).distinctBy { it.id }
                    _uiState.value = UiState.Success(
                        current.copy(
                            videos = mergedVideos,
                            nextPageToken = res.data.payload.nextPageToken,
                        ),
                    )
                }
                is ApiResult.Failure -> {
                    _uiState.value = UiState.Success(current.copy(nextPageToken = null))
                }
            }
            _isLoadingMore.value = false
        }
    }

    class Factory(
        private val playlistId: String,
        private val videoRepository: UnifiedVideoRepository,
        private val preferencesProvider: () -> UserPreferences,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PublicPlaylistViewModel(playlistId, videoRepository, preferencesProvider) as T
        }
    }
}
