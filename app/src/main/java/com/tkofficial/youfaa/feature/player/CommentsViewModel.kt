package com.tkofficial.youfaa.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.CommentsPage
import com.tkofficial.youfaa.core.model.UiState
import com.tkofficial.youfaa.core.model.UserPreferences
import com.tkofficial.youfaa.core.network.UnifiedVideoRepository
import com.tkofficial.youfaa.core.network.mapper.ApiErrorMapper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class CommentsViewModel(
    private val videoRepository: UnifiedVideoRepository,
    private val preferencesProvider: () -> UserPreferences,
) : ViewModel() {

    private val _uiState = MutableStateFlow<UiState<CommentsPage>>(UiState.Loading)
    val uiState: StateFlow<UiState<CommentsPage>> = _uiState.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    private var activeVideoId: String? = null
    private var pinnedProvider: ApiProviderType? = null
    private var pinnedInstanceUrl: String? = null

    fun loadForVideo(videoId: String) {
        if (activeVideoId == videoId && _uiState.value is UiState.Success) return
        activeVideoId = videoId
        pinnedProvider = null
        pinnedInstanceUrl = null
        _uiState.value = UiState.Loading

        viewModelScope.launch {
            val prefs = preferencesProvider()
            when (val res = videoRepository.getComments(prefs, videoId)) {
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

    fun loadNextPage() {
        val videoId = activeVideoId ?: return
        val current = (_uiState.value as? UiState.Success)?.data ?: return
        val token = current.nextPageToken ?: return
        if (_isLoadingMore.value) return

        viewModelScope.launch {
            _isLoadingMore.value = true
            val prefs = preferencesProvider()
            when (
                val res = videoRepository.getComments(
                    prefs = prefs,
                    videoId = videoId,
                    nextPageToken = token,
                    pinnedProvider = pinnedProvider,
                    pinnedInstanceUrl = pinnedInstanceUrl,
                )
            ) {
                is ApiResult.Success -> {
                    val merged = (current.comments + res.data.payload.comments).distinctBy { it.id }
                    _uiState.value = UiState.Success(
                        current.copy(
                            comments = merged,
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
        private val videoRepository: UnifiedVideoRepository,
        private val preferencesProvider: () -> UserPreferences,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CommentsViewModel(videoRepository, preferencesProvider) as T
        }
    }
}
