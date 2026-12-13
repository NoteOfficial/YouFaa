package com.tkofficial.youfaa.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.model.SearchFilterType
import com.tkofficial.youfaa.core.model.UiState
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.ui.components.ChannelAvatar
import com.tkofficial.youfaa.core.ui.components.EmptyState
import com.tkofficial.youfaa.core.ui.components.ErrorState
import com.tkofficial.youfaa.core.ui.components.InsetSearchField
import com.tkofficial.youfaa.core.ui.components.LoadingSkeleton
import com.tkofficial.youfaa.core.ui.components.SoftButton
import com.tkofficial.youfaa.core.ui.components.SoftButtonVariant
import com.tkofficial.youfaa.core.ui.components.SoftCard
import com.tkofficial.youfaa.core.ui.components.SoftIconButton
import com.tkofficial.youfaa.core.ui.components.ThemeChip
import com.tkofficial.youfaa.core.ui.components.VideoCard

@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onBack: () -> Unit,
    onOpenVideo: (Video, List<Video>) -> Unit,
    onOpenVideoId: (String) -> Unit,
    onOpenChannel: (String) -> Unit,
    onOpenPlaylist: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val query by viewModel.query.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val resultsState by viewModel.resultsState.collectAsStateWithLifecycle()
    val history by viewModel.searchHistory.collectAsStateWithLifecycle()
    val isLoadingMore by viewModel.isLoadingMore.collectAsStateWithLifecycle()
    val canLoadMore by viewModel.canLoadMore.collectAsStateWithLifecycle()

    fun triggerSearch(text: String) {
        keyboardController?.hide()
        viewModel.submitSearch(text) { resolved ->
            when {
                resolved.videoId != null -> onOpenVideoId(resolved.videoId)
                resolved.channelId != null -> onOpenChannel(resolved.channelId)
                resolved.playlistId != null -> onOpenPlaylist(resolved.playlistId)
            }
        }
    }

    val filterLabels = listOf(
        SearchFilterType.ALL to stringResource(R.string.search_filter_all),
        SearchFilterType.VIDEOS to stringResource(R.string.search_filter_videos),
        SearchFilterType.CHANNELS to stringResource(R.string.search_filter_channels),
        SearchFilterType.PLAYLISTS to stringResource(R.string.search_filter_playlists),
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = dimens.contentMaxWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(dimens.md),
            verticalArrangement = Arrangement.spacedBy(dimens.sm),
        ) {
            item(key = "search_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                ) {
                    SoftIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back_icon),
                        onClick = onBack,
                        modifier = Modifier.testTag("search_back_button"),
                    )
                    InsetSearchField(
                        query = query,
                        onQueryChange = viewModel::onQueryChanged,
                        onSearch = ::triggerSearch,
                        placeholder = stringResource(R.string.search_hint),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("search_input_field"),
                    )
                }
            }

            item(key = "search_filters") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(dimens.xs)) {
                    items(filterLabels) { (type, label) ->
                        ThemeChip(
                            label = label,
                            selected = filter == type,
                            onClick = { viewModel.selectFilter(type) },
                        )
                    }
                }
            }

            if (suggestions.isNotEmpty()) {
                items(suggestions, key = { "sug_${it.text}" }) { suggestion ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { triggerSearch(suggestion.text) }
                            .padding(horizontal = 4.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                    ) {
                        Icon(
                            imageVector = if (suggestion.isFromHistory) Icons.Rounded.History else Icons.Rounded.Search,
                            contentDescription = null,
                            tint = colors.textSecondary,
                            modifier = Modifier.size(dimens.iconSm),
                        )
                        Text(
                            text = suggestion.text,
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            when (val state = resultsState) {
                UiState.Loading -> {
                    item(key = "search_loading") { LoadingSkeleton(itemCount = 3) }
                }

                is UiState.Error -> {
                    item(key = "search_error") {
                        ErrorState(
                            failure = state.failure,
                            onRetry = { triggerSearch(query) },
                        )
                    }
                }

                is UiState.Empty -> {
                    if (history.isNotEmpty() && query.isBlank()) {
                        item(key = "search_history_header") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = stringResource(R.string.search_history_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textSecondary,
                                )
                                SoftButton(
                                    text = stringResource(R.string.action_clear),
                                    onClick = viewModel::clearSearchHistory,
                                    variant = SoftButtonVariant.SECONDARY,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                        }
                        items(history, key = { "hist_${it.query}" }) { item ->
                            SoftCard(
                                contentPadding = PaddingValues(horizontal = dimens.md, vertical = dimens.xs),
                                onClick = { triggerSearch(item.query) },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.History,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(dimens.iconSm),
                                    )
                                    Text(
                                        text = item.query,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = colors.textPrimary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = { viewModel.removeSearchHistory(item.query) },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = stringResource(R.string.action_delete),
                                            tint = colors.textSecondary,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        item(key = "search_empty") {
                            EmptyState(
                                icon = Icons.Rounded.Search,
                                title = if (query.isBlank()) {
                                    stringResource(R.string.search_empty_title)
                                } else {
                                    stringResource(R.string.search_no_results_title)
                                },
                                message = if (query.isBlank()) {
                                    stringResource(R.string.search_empty_subtitle)
                                } else {
                                    stringResource(R.string.search_no_results_subtitle)
                                },
                            )
                        }
                    }
                }

                is UiState.Success -> {
                    val page = state.data
                    if (page.channels.isNotEmpty()) {
                        items(page.channels, key = { "ch_${it.id}" }) { channel ->
                            SoftCard(
                                onClick = { onOpenChannel(channel.id) },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                                ) {
                                    ChannelAvatar(name = channel.name, avatarUrl = channel.avatarUrl, size = 46.dp)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Text(
                                                text = channel.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = colors.textPrimary,
                                            )
                                            if (channel.verified) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Verified,
                                                    contentDescription = stringResource(R.string.cd_verified_badge),
                                                    tint = colors.primary,
                                                    modifier = Modifier.size(15.dp),
                                                )
                                            }
                                        }
                                        channel.subscriberCountText?.let { subText ->
                                            Text(
                                                text = subText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary,
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                    )
                                }
                            }
                        }
                    }

                    if (page.playlists.isNotEmpty()) {
                        items(page.playlists, key = { "pl_${it.id}" }) { playlist ->
                            SoftCard(
                                onClick = { onOpenPlaylist(playlist.id) },
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(dimens.sm),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlaylistPlay,
                                        contentDescription = null,
                                        tint = colors.primary,
                                        modifier = Modifier.size(dimens.iconLg),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = playlist.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = colors.textPrimary,
                                        )
                                        val plMeta = listOfNotNull(
                                            playlist.authorName,
                                            playlist.videoCount?.let {
                                                stringResource(R.string.playlist_videos_count, it)
                                            },
                                        ).joinToString(" · ")
                                        if (plMeta.isNotBlank()) {
                                            Text(
                                                text = plMeta,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary,
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = colors.textSecondary,
                                    )
                                }
                            }
                        }
                    }

                    items(page.videos, key = { "vid_${it.id}" }) { video ->
                        VideoCard(
                            video = video,
                            onClick = { onOpenVideo(video, page.videos) },
                            onChannelClick = {
                                if (video.channelId.isNotBlank()) onOpenChannel(video.channelId)
                            },
                        )
                    }

                    if (canLoadMore) {
                        item(key = "search_load_more") {
                            SoftButton(
                                text = stringResource(R.string.action_load_more),
                                onClick = viewModel::loadNextPage,
                                loading = isLoadingMore,
                                variant = SoftButtonVariant.TONAL,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}
