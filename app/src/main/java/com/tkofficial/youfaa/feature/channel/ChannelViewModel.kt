package com.tkofficial.youfaa.feature.channel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tkofficial.youfaa.core.database.LocalLibraryRepository
import com.tkofficial.youfaa.core.model.ApiProviderType
import com.tkofficial.youfaa.core.model.ApiResult
import com.tkofficial.youfaa.core.model.AppError
import com.tkofficial.youfaa.core.model.Channel
import com.tkofficial.youfaa.core.model.ChannelTabType
import com.tkofficial.youfaa.core.model.CommunityPost
import com.tkofficial.youfaa.core.model.Playlist
import com.tkofficial.youfaa.core.model.UiState
import com.tkofficial.youfaa.core.model.UserPreferences
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.network.UnifiedVideoRepository
import com.tkofficial.youfaa.core.network.mapper.ApiErrorMapper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ChannelTabPayload(
    val videos: List<Video> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val communityPosts: List<CommunityPost> = emptyList(),
    val nextPageToken: String? = null,
    val unsupportedMessage: Boolean = false,
)

class ChannelViewModel(
    private val channelId: String,
    private val videoRepository: UnifiedVideoRepository,
    private val localLibraryRepository: LocalLibraryRepository,
    private val preferencesProvider: () -> UserPreferences,
) : ViewModel() {

    private val _channelState = MutableStateFlow<UiState<Channel>>(UiState.Loading)
    val channelState: StateFlow<UiState<Channel>> = _channelState.asStateFlow()

    private val _selectedTab = MutableStateFlow(ChannelTabType.VIDEOS)
    val selectedTab: StateFlow<ChannelTabType> = _selectedTab.asStateFlow()

    private val _tabState = MutableStateFlow<UiState<ChannelTabPayload>>(UiState.Loading)
    val tabState: StateFlow<UiState<ChannelTabPayload>> = _tabState.asStateFlow()

    private val _isLoadingMore = MutableStateFlow(false)
    val isLoadingMore: StateFlow<Boolean> = _isLoadingMore.asStateFlow()

    val isSubscribed: StateFlow<Boolean> = localLibraryRepository.observeIsSubscribed(channelId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), false)

    private var pinnedInstanceUrl: String? = null

    init {
        loadChannel()
    }

    fun loadChannel() {
        _channelState.value = UiState.Loading
        viewModelScope.launch {
            val prefs = preferencesProvider()
            when (val res = videoRepository.getChannel(prefs, channelId)) {
                is ApiResult.Failure -> {
                    _channelState.value = UiState.Error(ApiErrorMapper.toAppFailure(res.error))
                }

                is ApiResult.Success -> {
                    val channel = res.data.payload
                    pinnedInstanceUrl = res.data.instanceUrl
                    _channelState.value = UiState.Success(channel)
                    if (channel.videos.isNotEmpty() && _selectedTab.value == ChannelTabType.VIDEOS) {
                        _tabState.value = UiState.Success(
                            ChannelTabPayload(
                                videos = channel.videos,
                                nextPageToken = channel.nextPageToken,
                            ),
                        )
                    } else {
                        selectTab(_selectedTab.value)
                    }
                }
            }
        }
    }

    fun selectTab(tab: ChannelTabType) {
        _selectedTab.value = tab
        val channel = (_channelState.value as? UiState.Success)?.data ?: return

        if (tab == ChannelTabType.VIDEOS && channel.videos.isNotEmpty()) {
            _tabState.value = UiState.Success(
                ChannelTabPayload(videos = channel.videos, nextPageToken = channel.nextPageToken),
            )
            return
        }

        _tabState.value = UiState.Loading
        viewModelScope.launch {
            val prefs = preferencesProvider()
            when (tab) {
                ChannelTabType.PLAYLISTS -> {
                    if (channel.provider == ApiProviderType.PIPED && channel.pipedTabTokens.containsKey(tab)) {
                        when (val res = videoRepository.getChannelPlaylistsTab(prefs, channel, pinnedInstanceUrl)) {
                            is ApiResult.Success -> _tabState.value = UiState.Success(ChannelTabPayload(playlists = res.data))
                            is ApiResult.Failure -> {
                                if (prefs.autoFailover) {
                                    when (val alt = videoRepository.getChannelPlaylists(prefs, channel.id)) {
                                        is ApiResult.Success -> _tabState.value = UiState.Success(ChannelTabPayload(playlists = alt.data))
                                        is ApiResult.Failure -> handleTabFailure(alt.error)
                                    }
                                } else {
                                    handleTabFailure(res.error)
                                }
                            }
                        }
                    } else {
                        when (val res = videoRepository.getChannelPlaylists(prefs, channel.id)) {
                            is ApiResult.Success -> _tabState.value = UiState.Success(ChannelTabPayload(playlists = res.data))
                            is ApiResult.Failure -> handleTabFailure(res.error)
                        }
                    }
                }

                ChannelTabType.COMMUNITY -> {
                    when (val res = videoRepository.getChannelCommunity(prefs, channel.id)) {
                        is ApiResult.Success -> _tabState.value = UiState.Success(ChannelTabPayload(communityPosts = res.data))
                        is ApiResult.Failure -> handleTabFailure(res.error)
                    }
                }

                else -> loadPipedOrInvidiousVideoTab(channel, tab)
            }
        }
    }

    fun loadMoreVideos() {
        val channel = (_channelState.value as? UiState.Success)?.data ?: return
        val currentTab = _selectedTab.value
        val payload = (_tabState.value as? UiState.Success)?.data ?: return
        val token = payload.nextPageToken ?: return
        if (_isLoadingMore.value) return

        viewModelScope.launch {
            _isLoadingMore.value = true
            val prefs = preferencesProvider()
            when (
                val res = videoRepository.getChannelVideosTab(
                    prefs = prefs,
                    channel = channel,
                    tab = currentTab,
                    pinnedInstanceUrl = pinnedInstanceUrl,
                    continuation = token,
                )
            ) {
                is ApiResult.Success -> {
                    val merged = (payload.videos + res.data.videos).distinctBy { it.id }
                    _tabState.value = UiState.Success(
                        payload.copy(videos = merged, nextPageToken = res.data.nextPageToken),
                    )
                }
                is ApiResult.Failure -> {
                    _tabState.value = UiState.Success(payload.copy(nextPageToken = null))
                }
            }
            _isLoadingMore.value = false
        }
    }

    fun toggleLocalSubscription() {
        val channel = (_channelState.value as? UiState.Success)?.data ?: return
        val currentlySubscribed = isSubscribed.value
        viewModelScope.launch {
            localLibraryRepository.toggleSubscription(channel, currentlySubscribed)
        }
    }

    private suspend fun loadPipedOrInvidiousVideoTab(channel: Channel, tab: ChannelTabType) {
        val prefs = preferencesProvider()
        when (
            val res = videoRepository.getChannelVideosTab(
                prefs = prefs,
                channel = channel,
                tab = tab,
                pinnedInstanceUrl = pinnedInstanceUrl,
            )
        ) {
            is ApiResult.Success -> {
                _tabState.value = UiState.Success(
                    ChannelTabPayload(
                        videos = res.data.videos,
                        nextPageToken = res.data.nextPageToken,
                    ),
                )
            }
            is ApiResult.Failure -> handleTabFailure(res.error)
        }
    }

    private fun handleTabFailure(error: AppError) {
        _tabState.value = if (error is AppError.UnsupportedEndpoint) {
            UiState.Success(ChannelTabPayload(unsupportedMessage = true))
        } else {
            UiState.Error(ApiErrorMapper.toAppFailure(error))
        }
    }

    class Factory(
        private val channelId: String,
        private val videoRepository: UnifiedVideoRepository,
        private val localLibraryRepository: LocalLibraryRepository,
        private val preferencesProvider: () -> UserPreferences,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ChannelViewModel(channelId, videoRepository, localLibraryRepository, preferencesProvider) as T
        }
    }
}
