package com.tkofficial.youfaa.feature.explore

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.tkofficial.youfaa.core.designsystem.LocalAppPreferences
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaColors
import com.tkofficial.youfaa.core.designsystem.LocalYouFaaDimens
import com.tkofficial.youfaa.core.model.UiState
import com.tkofficial.youfaa.core.model.Video
import com.tkofficial.youfaa.core.ui.components.EmptyState
import com.tkofficial.youfaa.core.ui.components.ErrorState
import com.tkofficial.youfaa.core.ui.components.LoadingSkeleton
import com.tkofficial.youfaa.core.ui.components.SoftIconButton
import com.tkofficial.youfaa.core.ui.components.ThemeChip
import com.tkofficial.youfaa.core.ui.components.VideoCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    viewModel: ExploreViewModel,
    onOpenSearch: () -> Unit,
    onSelectRegion: (String) -> Unit,
    onOpenVideo: (Video, List<Video>) -> Unit,
    onOpenChannel: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalYouFaaColors.current
    val dimens = LocalYouFaaDimens.current
    val prefs = LocalAppPreferences.current

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val activeSection by viewModel.activeSection.collectAsStateWithLifecycle()
    val activeHashtag by viewModel.activeHashtag.collectAsStateWithLifecycle()
    val pullState = rememberPullToRefreshState()

    val regions = listOf("US", "GB", "IN", "BD", "CA", "DE", "JP", "BR")
    val hashtags = listOf("music", "gaming", "tech", "news", "sports")

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = viewModel::refresh,
            state = pullState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullState,
                    isRefreshing = isRefreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                    containerColor = colors.elevatedCard,
                    color = colors.primary,
                )
            },
            modifier = Modifier
                .widthIn(max = dimens.contentMaxWidth)
                .fillMaxSize(),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = dimens.md,
                    end = dimens.md,
                    top = dimens.md,
                    bottom = dimens.navigationBottomClearance + 72.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(dimens.md),
            ) {
                item(key = "explore_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(dimens.xxs),
                        ) {
                            Text(
                                text = stringResource(R.string.explore_title),
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.textPrimary,
                            )
                            Text(
                                text = stringResource(R.string.explore_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                            )
                        }
                        SoftIconButton(
                            icon = Icons.Rounded.Search,
                            contentDescription = stringResource(R.string.action_search),
                            onClick = onOpenSearch,
                            modifier = Modifier.testTag("explore_search_button"),
                        )
                    }
                }

                item(key = "explore_sections") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(dimens.xs)) {
                        items(ExploreSection.entries) { section ->
                            ThemeChip(
                                label = stringResource(section.labelRes),
                                selected = activeHashtag == null && activeSection == section,
                                onClick = { viewModel.selectSection(section) },
                                modifier = Modifier.testTag("explore_category_${section.name.lowercase()}"),
                            )
                        }
                    }
                }

                item(key = "explore_regions") {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.xxs)) {
                        Text(
                            text = stringResource(R.string.explore_region_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(dimens.xs)) {
                            items(regions) { code ->
                                ThemeChip(
                                    label = code,
                                    selected = prefs.regionCode == code,
                                    onClick = {
                                        onSelectRegion(code)
                                        viewModel.refresh()
                                    },
                                )
                            }
                        }
                    }
                }

                item(key = "explore_hashtags") {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.xxs)) {
                        Text(
                            text = stringResource(R.string.explore_hashtags_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textSecondary,
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(dimens.xs)) {
                            items(hashtags) { tag ->
                                ThemeChip(
                                    label = "#$tag",
                                    selected = activeHashtag == tag,
                                    onClick = { viewModel.selectHashtag(tag) },
                                )
                            }
                        }
                    }
                }

                when (val state = uiState) {
                    UiState.Loading -> {
                        item(key = "explore_loading") { LoadingSkeleton(itemCount = 3) }
                    }

                    is UiState.Empty -> {
                        item(key = "explore_empty") {
                            EmptyState(
                                icon = Icons.Rounded.Explore,
                                title = stringResource(state.reason.titleRes),
                                message = stringResource(state.reason.messageRes),
                                actionLabel = stringResource(R.string.action_refresh),
                                onAction = viewModel::refresh,
                            )
                        }
                    }

                    is UiState.Error -> {
                        item(key = "explore_error") {
                            ErrorState(
                                failure = state.failure,
                                onRetry = viewModel::retry,
                            )
                        }
                    }

                    is UiState.Success -> {
                        items(state.data, key = { "exp_${it.id}" }) { video ->
                            VideoCard(
                                video = video,
                                onClick = { onOpenVideo(video, state.data) },
                                onChannelClick = {
                                    if (video.channelId.isNotBlank()) onOpenChannel(video.channelId)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
